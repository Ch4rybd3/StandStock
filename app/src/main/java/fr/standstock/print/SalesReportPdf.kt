package fr.standstock.print

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import fr.standstock.data.MarketEvent
import fr.standstock.data.Money
import fr.standstock.data.PayMethod
import fr.standstock.data.Sale
import fr.standstock.data.SaleStatus
import fr.standstock.data.ShopInfo
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Rapport des ventes en A4 PAYSAGE (842 × 595 pt), prêt à imprimer :
 *  page 1 : récapitulatif jour par jour (carte / espèces / autre séparés) sur toute la durée de l'événement ;
 *  ensuite : le détail de chaque journée, vente par vente, avec un sous-total par jour.
 */
object SalesReportPdf {
    private const val W = 842f
    private const val H = 595f
    private const val M = 34f

    private val FOREST = 0xFF3F6B4E.toInt()
    private val INK = 0xFF2E2823.toInt()
    private val MUTED = 0xFF8A8076.toInt()
    private val LINE = 0xFFE2DACB.toInt()
    private val SAGE = 0xFFEEF5EA.toInt()
    private val TOTAL_BG = 0xFFF8EFD9.toInt()

    private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE)
    private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRANCE)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
    private val stampFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)

    private class Col(val title: String, val width: Float, val right: Boolean = true)

    fun write(
        context: Context,
        allSales: List<Sale>,
        event: MarketEvent?,
        periodLabel: String,
        shop: ShopInfo,
        zone: ZoneId = ZoneId.systemDefault(),
    ): File {
        val paid = allSales.filter { it.status == SaleStatus.PAID }.sortedBy { it.createdAt }
        val cancelledCount = allSales.count { it.status == SaleStatus.CANCELLED }
        fun dayOf(s: Sale) = Instant.ofEpochMilli(s.createdAt).atZone(zone).toLocalDate()
        val byDay = paid.groupBy(::dayOf)
        // Tous les jours de l'événement (même sans vente), + les jours de vente éventuels hors période
        val days: List<LocalDate> = ((event?.days(zone) ?: emptyList()) + byDay.keys).distinct().sorted()

        val doc = PdfDocument()
        var pageNo = 0
        lateinit var page: PdfDocument.Page
        lateinit var c: Canvas
        var y = 0f

        fun footer() {
            c.drawText("StandStock · ${shop.shopName.ifBlank { shop.makerName }}", M, H - 16f, paint(8f, MUTED))
            c.drawText("Page $pageNo", W - M, H - 16f, paint(8f, MUTED).apply { textAlign = Paint.Align.RIGHT })
        }
        fun newPage() {
            if (pageNo > 0) { footer(); doc.finishPage(page) }
            page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), ++pageNo).create())
            c = page.canvas
            y = M
        }
        fun ensure(space: Float, onNewPage: () -> Unit = {}) {
            if (y + space > H - 34f) { newPage(); onNewPage() }
        }

        // ── En-tête ────────────────────────────────────────────────────────
        newPage()
        c.drawText("Rapport des ventes", M, y + 20f, paint(22f, FOREST, bold = true, serif = true))
        c.drawText(shop.shopName.ifBlank { shop.makerName }, W - M, y + 12f, paint(11f, INK, bold = true).apply { textAlign = Paint.Align.RIGHT })
        c.drawText("Édité le " + stampFmt.format(Instant.now().atZone(zone)), W - M, y + 26f, paint(9f, MUTED).apply { textAlign = Paint.Align.RIGHT })
        y += 42f
        val subtitle = if (event != null) {
            val d = event.days(zone)
            val range = if (d.size == 1) dayFmt.format(d.first()) else "du ${dayFmt.format(d.first())} au ${dayFmt.format(d.last())}"
            listOf(event.name, event.location, event.tariff.label, "$range (${d.size} jour${if (d.size > 1) "s" else ""})")
                .filter { it.isNotBlank() }.joinToString("  ·  ")
        } else periodLabel
        c.drawText(subtitle, M, y, paint(11f, INK)); y += 22f

        // ── Récapitulatif par jour ─────────────────────────────────────────
        val recap = listOf(
            Col("Jour", 190f, right = false), Col("Ventes", 54f), Col("Articles", 60f),
            Col("Carte bancaire", 104f), Col("Espèces", 96f), Col("Autre", 80f), Col("Remises", 80f), Col("Total", 0f),
        )
        c.drawText("Récapitulatif par journée", M, y, paint(13f, FOREST, bold = true)); y += 10f
        y = tableHeader(c, y, recap)
        fun sumBy(list: List<Sale>, m: PayMethod) = list.filter { it.method == m }.sumOf { it.totalCents }
        days.forEach { d ->
            val list = byDay[d].orEmpty()
            ensure(20f) { y = tableHeader(c, y, recap) }
            y = row(
                c, y, recap, listOf(
                    dayFmt.format(d).replaceFirstChar { it.uppercase() }, list.size.toString(), list.sumOf { it.itemCount }.toString(),
                    Money.fmt(sumBy(list, PayMethod.CARD)), Money.fmt(sumBy(list, PayMethod.CASH)), Money.fmt(sumBy(list, PayMethod.OTHER)),
                    Money.fmt(list.sumOf { it.discountCents }), Money.fmt(list.sumOf { it.totalCents }),
                ),
            )
        }
        ensure(24f)
        y = row(
            c, y, recap, listOf(
                "TOTAL" + if (days.size > 1) " (${days.size} jours)" else "", paid.size.toString(), paid.sumOf { it.itemCount }.toString(),
                Money.fmt(sumBy(paid, PayMethod.CARD)), Money.fmt(sumBy(paid, PayMethod.CASH)), Money.fmt(sumBy(paid, PayMethod.OTHER)),
                Money.fmt(paid.sumOf { it.discountCents }), Money.fmt(paid.sumOf { it.totalCents }),
            ), total = true,
        )
        if (cancelledCount > 0) {
            y += 14f
            c.drawText("$cancelledCount vente(s) annulée(s), non comptée(s) dans ce rapport.", M, y, paint(9f, MUTED))
        }

        // ── Détail jour par jour ───────────────────────────────────────────
        val detail = listOf(
            Col("Heure", 50f, right = false), Col("N°", 50f, right = false), Col("Articles", 300f, right = false),
            Col("Qté", 40f), Col("Carte", 76f), Col("Espèces", 76f), Col("Autre", 66f), Col("Total", 0f),
        )
        days.filter { byDay[it].orEmpty().isNotEmpty() }.forEach { d ->
            val list = byDay.getValue(d)
            newPage()
            c.drawText(dayFmt.format(d).replaceFirstChar { it.uppercase() }, M, y + 14f, paint(14f, FOREST, bold = true, serif = true))
            c.drawText(
                "${list.size} vente(s) · ${Money.fmt(list.sumOf { it.totalCents })}", W - M, y + 14f,
                paint(10f, MUTED).apply { textAlign = Paint.Align.RIGHT },
            )
            y += 24f
            y = tableHeader(c, y, detail)
            list.forEach { s ->
                val items = s.items.joinToString(", ") { if (it.qty > 1) "${it.qty}× ${it.name}" else it.name } +
                    if (s.discountCents > 0) "  (remise ${Money.fmt(s.discountCents)})" else ""
                val amount = Money.fmt(s.totalCents)
                ensure(20f) { y = tableHeader(c, y, detail) }
                y = row(
                    c, y, detail, listOf(
                        timeFmt.format(Instant.ofEpochMilli(s.createdAt).atZone(zone)), s.id.toString(), items, s.itemCount.toString(),
                        if (s.method == PayMethod.CARD) amount else "", if (s.method == PayMethod.CASH) amount else "",
                        if (s.method == PayMethod.OTHER) amount else "", amount,
                    ),
                )
            }
            ensure(24f)
            y = row(
                c, y, detail, listOf(
                    "", "", "Sous-total ${shortDay.format(d)}", list.sumOf { it.itemCount }.toString(),
                    Money.fmt(sumBy(list, PayMethod.CARD)), Money.fmt(sumBy(list, PayMethod.CASH)),
                    Money.fmt(sumBy(list, PayMethod.OTHER)), Money.fmt(list.sumOf { it.totalCents }),
                ), total = true,
            )
        }

        footer()
        doc.finishPage(page)
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val name = (event?.name ?: periodLabel).replace(Regex("[^A-Za-z0-9À-ÿ _-]"), "").trim().replace(' ', '-').take(40)
        val file = File(dir, "Rapport-ventes-$name.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** Partage le rapport (mail, Drive, WhatsApp…). */
    fun share(context: Context, file: File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            putExtra(android.content.Intent.EXTRA_SUBJECT, file.nameWithoutExtension.replace('-', ' '))
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            android.content.Intent.createChooser(intent, "Envoyer le rapport").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    /** Envoie un PDF déjà généré à l'impression Android (A4 paysage). */
    fun print(context: Context, file: File) {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal,
                callback: LayoutResultCallback, extras: Bundle?,
            ) {
                if (cancellationSignal.isCanceled) { callback.onLayoutCancelled(); return }
                callback.onLayoutFinished(
                    PrintDocumentInfo.Builder(file.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true,
                )
            }
            override fun onWrite(
                pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal,
                callback: WriteResultCallback,
            ) {
                runCatching {
                    file.inputStream().use { input -> FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) } }
                }.onSuccess { callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) }
                    .onFailure { callback.onWriteFailed(it.message) }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        pm.print("Rapport des ventes", adapter, attrs)
    }

    // ── Tableaux ───────────────────────────────────────────────────────────
    private fun widths(cols: List<Col>): List<Float> {
        val fixed = cols.sumOf { it.width.toDouble() }.toFloat()
        val flex = cols.count { it.width == 0f }.coerceAtLeast(1)
        return cols.map { if (it.width == 0f) (W - 2 * M - fixed) / flex else it.width }
    }

    private fun tableHeader(c: Canvas, top: Float, cols: List<Col>): Float {
        c.drawRect(M, top, W - M, top + 20f, Paint().apply { color = SAGE })
        val p = paint(8.5f, FOREST, bold = true)
        var x = M
        widths(cols).forEachIndexed { i, w ->
            val col = cols[i]
            if (col.right) c.drawText(col.title.uppercase(Locale.FRANCE), x + w - 6f, top + 14f, Paint(p).apply { textAlign = Paint.Align.RIGHT })
            else c.drawText(col.title.uppercase(Locale.FRANCE), x + 6f, top + 14f, p)
            x += w
        }
        return top + 20f
    }

    private fun row(c: Canvas, top: Float, cols: List<Col>, values: List<String>, total: Boolean = false): Float {
        val h = 19f
        if (total) c.drawRect(M, top, W - M, top + h, Paint().apply { color = TOTAL_BG })
        val p = paint(9.5f, INK, bold = total)
        var x = M
        widths(cols).forEachIndexed { i, w ->
            val v = ellipsize(values.getOrElse(i) { "" }, p, w - 12f)
            if (cols[i].right) c.drawText(v, x + w - 6f, top + 13f, Paint(p).apply { textAlign = Paint.Align.RIGHT })
            else c.drawText(v, x + 6f, top + 13f, p)
            x += w
        }
        c.drawLine(M, top + h, W - M, top + h, Paint().apply { color = LINE; strokeWidth = 0.6f })
        return top + h
    }

    private fun ellipsize(t: String, p: Paint, maxW: Float): String {
        if (p.measureText(t) <= maxW) return t
        val n = p.breakText(t, true, maxW - p.measureText("…"), null)
        return t.take(n).trimEnd() + "…"
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false, serif: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
}
