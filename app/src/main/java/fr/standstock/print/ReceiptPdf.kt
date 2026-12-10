package fr.standstock.print

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import fr.standstock.data.ImageStore
import fr.standstock.data.Money
import fr.standstock.data.Product
import fr.standstock.data.Sale
import fr.standstock.data.SaleItem
import fr.standstock.data.SaleStatus
import fr.standstock.data.ShopInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DocType(val title: String, val fileLabel: String) {
    RECEIPT("Reçu de paiement", "Recu"),
    INVOICE("Facture", "Facture"),
}

data class ReceiptOptions(
    val type: DocType = DocType.RECEIPT,
    val customerName: String = "",
    val customerContact: String = "",
    /** Lignes de la vente (SaleItem.id) pour lesquelles joindre un certificat d'authenticité. */
    val certificateItemIds: Set<Long> = emptySet(),
)

/**
 * Reçu / facture A4 + certificats d'authenticité (une page par pièce), en PDF partageable.
 * Unités : points (A4 = 595 × 842).
 */
object ReceiptPdf {
    private const val W = 595f
    private const val H = 842f
    private const val M = 48f

    private val FOREST = 0xFF3F6B4E.toInt()
    private val INK = 0xFF2E2823.toInt()
    private val MUTED = 0xFF8A8076.toInt()
    private val LINE = 0xFFE2DACB.toInt()
    private val GOLD = 0xFFC99A3B.toInt()
    private val SAGE = 0xFFEEF5EA.toInt()

    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
    private val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)
    private val longDate = SimpleDateFormat("d MMMM yyyy", Locale.FRANCE)

    fun number(sale: Sale): String =
        SimpleDateFormat("yyyy", Locale.FRANCE).format(Date(sale.createdAt)) + "-" + sale.id.toString().padStart(6, '0')

    fun write(
        context: Context, sale: Sale, shop: ShopInfo, eventName: String?,
        products: List<Product>, options: ReceiptOptions,
    ): File {
        val doc = PdfDocument()
        var pageNo = 0
        fun newPage(): PdfDocument.Page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), ++pageNo).create())

        // ── Reçu / facture ─────────────────────────────────────────────────
        var page = newPage()
        var c = page.canvas
        var y = drawHeader(c, shop)
        y += 26f

        val title = paint(22f, FOREST, bold = true, serif = true)
        c.drawText(options.type.title.uppercase(Locale.FRANCE), M, y, title)
        val right = paint(11f, INK).apply { textAlign = Paint.Align.RIGHT }
        c.drawText("N° ${number(sale)}", W - M, y - 8f, right)
        c.drawText(dateTimeFmt.format(Date(sale.createdAt)), W - M, y + 6f, right)
        y += 20f
        if (eventName != null) { c.drawText("Vente réalisée : $eventName", M, y, paint(10f, MUTED)); y += 14f }
        if (sale.status == SaleStatus.CANCELLED) {
            c.drawText("VENTE ANNULÉE", M, y + 4f, paint(14f, 0xFFB3261E.toInt(), bold = true)); y += 20f
        }
        if (options.customerName.isNotBlank() || options.customerContact.isNotBlank()) {
            y += 8f
            c.drawText("Client", M, y, paint(9f, MUTED)); y += 13f
            if (options.customerName.isNotBlank()) { c.drawText(options.customerName, M, y, paint(11f, INK, bold = true)); y += 14f }
            if (options.customerContact.isNotBlank()) { c.drawText(options.customerContact, M, y, paint(10f, INK)); y += 14f }
        }
        y += 14f

        // Tableau des articles
        val colQty = W - M - 190f
        val colPu = W - M - 100f
        val colTot = W - M
        fun tableHeader(cv: Canvas, top: Float): Float {
            val bg = Paint().apply { color = SAGE }
            cv.drawRect(M, top, W - M, top + 22f, bg)
            val h = paint(9.5f, FOREST, bold = true)
            cv.drawText("DÉSIGNATION", M + 8f, top + 15f, h)
            cv.drawText("QTÉ", colQty, top + 15f, Paint(h).apply { textAlign = Paint.Align.CENTER })
            cv.drawText("PRIX UNIT.", colPu, top + 15f, Paint(h).apply { textAlign = Paint.Align.RIGHT })
            cv.drawText("TOTAL", colTot - 8f, top + 15f, Paint(h).apply { textAlign = Paint.Align.RIGHT })
            return top + 22f
        }
        y = tableHeader(c, y)
        val itemPaint = paint(10.5f, INK)
        val sep = Paint().apply { color = LINE; strokeWidth = 0.6f }
        for (item in sale.items) {
            val lines = wrap(item.name, itemPaint, colQty - M - 40f, 3)
            val rowH = 10f + lines.size * 13f
            if (y + rowH > H - 160f) { // nouvelle page si besoin
                doc.finishPage(page); page = newPage(); c = page.canvas; y = tableHeader(c, M)
            }
            var ly = y + 15f
            lines.forEach { c.drawText(it, M + 8f, ly, itemPaint); ly += 13f }
            c.drawText("${item.qty}", colQty, y + 15f, Paint(itemPaint).apply { textAlign = Paint.Align.CENTER })
            c.drawText(Money.fmt(item.unitPriceCents), colPu, y + 15f, Paint(itemPaint).apply { textAlign = Paint.Align.RIGHT })
            c.drawText(Money.fmt(item.lineTotal), colTot - 8f, y + 15f, Paint(itemPaint).apply { textAlign = Paint.Align.RIGHT })
            y += rowH
            c.drawLine(M, y, W - M, y, sep)
        }

        // Totaux
        y += 18f
        val lbl = paint(10.5f, MUTED).apply { textAlign = Paint.Align.RIGHT }
        val vl = paint(10.5f, INK).apply { textAlign = Paint.Align.RIGHT }
        if (sale.discountCents > 0) {
            c.drawText("Sous-total", colPu, y, lbl); c.drawText(Money.fmt(sale.subtotalCents), colTot - 8f, y, vl); y += 16f
            c.drawText("Remise", colPu, y, lbl); c.drawText("- " + Money.fmt(sale.discountCents), colTot - 8f, y, vl); y += 18f
        }
        val boxTop = y - 4f
        c.drawRoundRect(RectF(colQty - 40f, boxTop, W - M, boxTop + 30f), 6f, 6f, Paint().apply { color = FOREST })
        c.drawText(if (sale.status == SaleStatus.PAID) "TOTAL PAYÉ" else "TOTAL", colPu, boxTop + 20f,
            paint(11f, 0xFFFFFFFF.toInt(), bold = true).apply { textAlign = Paint.Align.RIGHT })
        c.drawText(Money.fmt(sale.totalCents), colTot - 8f, boxTop + 20f,
            paint(13f, 0xFFFFFFFF.toInt(), bold = true).apply { textAlign = Paint.Align.RIGHT })
        y = boxTop + 50f

        // Paiement
        c.drawText("Mode de paiement : ${sale.method.label}", M, y, paint(10.5f, INK)); y += 14f
        c.drawText("Payé le ${dateTimeFmt.format(Date(sale.createdAt))}", M, y, paint(10f, MUTED)); y += 14f
        sale.txCode?.let { c.drawText("Référence de transaction SumUp : $it", M, y, paint(10f, MUTED)); y += 14f }

        // Pied de page
        var fy = H - M - 10f
        val foot = paint(9f, MUTED).apply { textAlign = Paint.Align.CENTER }
        if (shop.legalNote.isNotBlank()) { c.drawText(shop.legalNote, W / 2, fy, foot); fy -= 13f }
        if (shop.thanks.isNotBlank()) c.drawText(shop.thanks, W / 2, fy - 6f, paint(11f, FOREST, serif = true).apply {
            textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        })
        doc.finishPage(page)

        // ── Certificats d'authenticité ─────────────────────────────────────
        sale.items.filter { it.id in options.certificateItemIds }.forEach { item ->
            val p = newPage()
            drawCertificate(context, p.canvas, item, products.firstOrNull { it.id == item.productId }, sale, shop, options)
            doc.finishPage(p)
        }

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "StandStock-${options.type.fileLabel}-${number(sale)}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** Ouvre le menu de partage Android (mail, SMS/MMS, WhatsApp, Drive, impression…). */
    fun share(context: Context, file: File, sale: Sale, shop: ShopInfo, options: ReceiptOptions) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val from = shop.shopName.ifBlank { shop.makerName }.ifBlank { "StandStock" }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${options.type.title} n° ${number(sale)} — $from")
            putExtra(
                Intent.EXTRA_TEXT,
                "Bonjour${options.customerName.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""},\n\n" +
                    "Vous trouverez ci-joint votre ${options.type.title.lowercase(Locale.FRANCE)} " +
                    "(${Money.fmt(sale.totalCents)}, ${dateFmt.format(Date(sale.createdAt))}).\n\n" +
                    (shop.thanks.ifBlank { "Merci !" }) + "\n$from",
            )
            if (options.customerContact.contains("@")) putExtra(Intent.EXTRA_EMAIL, arrayOf(options.customerContact.trim()))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Envoyer le PDF").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    // ── Dessin ─────────────────────────────────────────────────────────────
    private fun drawHeader(c: Canvas, shop: ShopInfo): Float {
        var y = M + 6f
        val name = shop.shopName.ifBlank { shop.makerName }.ifBlank { "Ma boutique" }
        c.drawText(name, M, y + 16f, paint(20f, FOREST, bold = true, serif = true)); y += 26f
        val info = paint(9.5f, MUTED)
        listOfNotNull(
            shop.makerName.takeIf { it.isNotBlank() && it != name },
            shop.address.takeIf { it.isNotBlank() },
            shop.city.takeIf { it.isNotBlank() },
            listOf(shop.phone, shop.email).filter { it.isNotBlank() }.joinToString("  ·  ").ifBlank { null },
            shop.website.takeIf { it.isNotBlank() },
            shop.siret.takeIf { it.isNotBlank() }?.let { "SIRET : $it" },
        ).forEach { c.drawText(it, M, y + 8f, info); y += 12.5f }
        y += 8f
        c.drawLine(M, y, W - M, y, Paint().apply { color = GOLD; strokeWidth = 1.2f })
        return y
    }

    private fun drawCertificate(
        context: Context, c: Canvas, item: SaleItem, product: Product?, sale: Sale, shop: ShopInfo, options: ReceiptOptions,
    ) {
        // Double cadre doré
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = GOLD; strokeWidth = 2f }
        c.drawRect(M - 18f, M - 18f, W - M + 18f, H - M + 18f, frame)
        c.drawRect(M - 12f, M - 12f, W - M + 12f, H - M + 12f, Paint(frame).apply { strokeWidth = 0.7f })

        var y = M + 30f
        val center = Paint.Align.CENTER
        val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
        c.drawCircle(W / 2, y - 6f, 4f, gold); c.drawCircle(W / 2 - 14f, y - 6f, 2.2f, gold); c.drawCircle(W / 2 + 14f, y - 6f, 2.2f, gold)
        y += 34f
        c.drawText("Certificat d'authenticité", W / 2, y, paint(28f, FOREST, bold = true, serif = true).apply { textAlign = center }); y += 22f
        c.drawText("Pièce artisanale · fabriquée à la main en France", W / 2, y, paint(11f, MUTED).apply {
            textAlign = center; typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }); y += 30f

        // Photo de la pièce
        val photo = product?.imageName?.let { loadBitmap(ImageStore.file(context, it), 900) }
        if (photo != null) {
            val side = 230f
            val dst = RectF(W / 2 - side / 2, y, W / 2 + side / 2, y + side)
            c.drawBitmap(photo, centerCrop(photo), dst, Paint(Paint.FILTER_BITMAP_FLAG))
            c.drawRect(dst, Paint(frame).apply { strokeWidth = 1f })
            y += side + 26f
        } else y += 6f

        c.drawText(item.name, W / 2, y, paint(18f, INK, bold = true, serif = true).apply { textAlign = center }); y += 20f
        val details = listOfNotNull(
            product?.sku?.takeIf { it.isNotBlank() }?.let { "Réf. $it" },
            item.categoryName,
        ).joinToString("  ·  ")
        if (details.isNotBlank()) { c.drawText(details, W / 2, y, paint(10f, MUTED).apply { textAlign = center }); y += 16f }
        product?.description?.takeIf { it.isNotBlank() }?.let { d ->
            wrap(d, paint(10f, INK), W - 2 * M - 40f, 4).forEach {
                c.drawText(it, W / 2, y, paint(10f, INK).apply { textAlign = center }); y += 13f
            }
        }
        y += 16f

        // Texte du certificat
        val body = paint(11.5f, INK).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL) }
        wrap(shop.certificateText, body, W - 2 * M - 20f, 10).forEach { c.drawText(it, M + 10f, y, body); y += 16f }
        y += 14f

        val info = paint(10f, INK)
        if (options.customerName.isNotBlank()) { c.drawText("Acquéreur : ${options.customerName}", M + 10f, y, info); y += 15f }
        c.drawText("Date d'acquisition : ${dateFmt.format(Date(sale.createdAt))}", M + 10f, y, info); y += 15f
        c.drawText("Référence de vente : n° ${number(sale)}", M + 10f, y, info)

        // Signature
        val sy = H - M - 40f
        val place = shop.city.ifBlank { "" }
        c.drawText(
            (if (place.isNotBlank()) "Fait à $place, le " else "Fait le ") + longDate.format(Date(sale.createdAt)),
            W - M - 10f, sy - 54f, paint(10.5f, INK).apply { textAlign = Paint.Align.RIGHT },
        )
        c.drawLine(W - M - 200f, sy, W - M - 10f, sy, Paint().apply { color = MUTED; strokeWidth = 0.6f })
        c.drawText(shop.makerName.ifBlank { shop.shopName }.ifBlank { "Signature de l'artisan" }, W - M - 105f, sy + 14f,
            paint(10f, MUTED).apply { textAlign = Paint.Align.CENTER })
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false, serif: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun loadBitmap(f: File, max: Int): Bitmap? {
        if (!f.exists()) return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        var s = 1
        while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= max) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun centerCrop(b: Bitmap): Rect {
        val side = minOf(b.width, b.height)
        val l = (b.width - side) / 2
        val t = (b.height - side) / 2
        return Rect(l, t, l + side, t + side)
    }

    private fun wrap(text: String, p: Paint, maxW: Float, maxLines: Int): List<String> {
        val out = mutableListOf<String>()
        text.split("\n").forEach { para ->
            var cur = ""
            para.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { w ->
                val cand = if (cur.isEmpty()) w else "$cur $w"
                if (p.measureText(cand) <= maxW || cur.isEmpty()) cur = cand else { out += cur; cur = w }
            }
            if (cur.isNotEmpty()) out += cur
        }
        return if (out.size <= maxLines) out else out.take(maxLines - 1) + (out[maxLines - 1].trimEnd() + "…")
    }
}
