package fr.standstock.print

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import fr.standstock.data.Money

/** Une étiquette à imprimer. */
data class Label(
    val title: String,
    val priceText: String?,   // null = étiquette sans prix
    val payload: String,
    val subtitle: String? = null,
)

/** Prix imprimé sur les étiquettes. Le QR, lui, ne contient jamais le prix. */
enum class LabelPriceMode(val label: String) {
    NONE("Sans prix"),
    STANDARD("Prix salon"),
    MARKET("Prix marché"),
    BOTH("Les deux"),
}

/** Formats d'étiquettes sur une feuille A4 (portrait). */
enum class LabelSize(val label: String, val cols: Int, val rows: Int) {
    SMALL("Petites · 40 par page", 5, 8),
    MEDIUM("Moyennes · 24 par page", 4, 6),
    LARGE("Grandes · 12 par page", 3, 4);

    val perPage get() = cols * rows
}

/**
 * Dessine les planches d'étiquettes. Le même code sert à l'aperçu à l'écran et au PDF imprimé.
 * Unité : point PostScript (1/72 pouce). A4 = 595 × 842 pt.
 */
object LabelRenderer {
    const val PAGE_W = 595f
    const val PAGE_H = 842f
    private const val MM = 72f / 25.4f
    private const val MARGIN = 8 * MM

    private val qrCache = object : LinkedHashMap<String, BitMatrix>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BitMatrix>?) = size > 300
    }

    fun pageCount(labels: List<Label>, size: LabelSize) =
        if (labels.isEmpty()) 0 else (labels.size + size.perPage - 1) / size.perPage

    fun qrMatrix(payload: String): BitMatrix = synchronized(qrCache) {
        qrCache.getOrPut(payload) {
            QRCodeWriter().encode(
                payload, BarcodeFormat.QR_CODE, 0, 0,
                mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0),
            )
        }
    }

    /** Dessine un QR code vectoriel (un rectangle par module) : net à toutes les tailles. */
    fun drawQr(canvas: Canvas, payload: String, left: Float, top: Float, side: Float, paint: Paint) {
        val m = qrMatrix(payload)
        val n = m.width
        val cell = side / n
        for (y in 0 until n) {
            var x = 0
            while (x < n) {
                if (m.get(x, y)) {
                    var run = x
                    while (run + 1 < n && m.get(run + 1, y)) run++ // fusion des modules contigus
                    canvas.drawRect(left + x * cell, top + y * cell, left + (run + 1) * cell + 0.15f, top + (y + 1) * cell + 0.15f, paint)
                    x = run + 1
                } else x++
            }
        }
    }

    fun drawPage(canvas: Canvas, labels: List<Label>, size: LabelSize, pageIndex: Int) {
        val cellW = (PAGE_W - 2 * MARGIN) / size.cols
        val cellH = (PAGE_H - 2 * MARGIN) / size.rows

        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 0.5f; color = 0xFFBDB6A8.toInt()
            pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1E1E.toInt(); style = Paint.Style.FILL }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3A322B.toInt(); typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(titlePaint).apply { color = 0xFF8A8076.toInt() }
        val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2F5A3E.toInt(); typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val start = pageIndex * size.perPage
        val pageLabels = labels.drop(start).take(size.perPage)

        // Lignes de découpe (toute la grille, même les cases vides)
        for (r in 0..size.rows) canvas.drawLine(MARGIN, MARGIN + r * cellH, PAGE_W - MARGIN, MARGIN + r * cellH, cut)
        for (c in 0..size.cols) canvas.drawLine(MARGIN + c * cellW, MARGIN, MARGIN + c * cellW, PAGE_H - MARGIN, cut)

        pageLabels.forEachIndexed { i, label ->
            val col = i % size.cols
            val row = i / size.cols
            val x = MARGIN + col * cellW
            val y = MARGIN + row * cellH
            val pad = cellW * 0.08f
            val cx = x + cellW / 2

            val priceSize = cellH * 0.13f
            val titleSize = cellH * 0.068f
            val subSize = cellH * 0.055f
            pricePaint.textSize = priceSize
            titlePaint.textSize = titleSize
            subPaint.textSize = subSize

            val textBlock = (if (label.priceText != null) priceSize else 0f) + titleSize * 2.3f + (if (label.subtitle != null) subSize * 1.2f else 0f)
            val qrSide = minOf(cellW - 2 * pad, cellH - 2 * pad - textBlock)
            val qrTop = y + pad
            drawQr(canvas, label.payload, cx - qrSide / 2, qrTop, qrSide, ink)

            var ty = qrTop + qrSide + titleSize * 1.25f
            wrap(label.title, titlePaint, cellW - 2 * pad, 2).forEach { line ->
                canvas.drawText(line, cx, ty, titlePaint); ty += titleSize * 1.1f
            }
            if (label.subtitle != null) {
                canvas.drawText(ellipsize(label.subtitle, subPaint, cellW - 2 * pad), cx, ty, subPaint)
            }
            label.priceText?.let { txt ->
                // "Salon 12 € · Marché 10 €" peut être long : on réduit la taille si besoin
                while (pricePaint.measureText(txt) > cellW - 2 * pad && pricePaint.textSize > 6f) pricePaint.textSize -= 0.5f
                canvas.drawText(txt, cx, y + cellH - pad, pricePaint)
            }
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        val n = paint.breakText(text, true, maxW - paint.measureText("…"), null)
        return text.take(n).trimEnd() + "…"
    }

    /** Coupe le texte en au plus [maxLines] lignes, la dernière avec "…" si besoin. */
    private fun wrap(text: String, paint: Paint, maxW: Float, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""
        var i = 0
        while (i < words.size) {
            val candidate = if (current.isEmpty()) words[i] else "$current ${words[i]}"
            if (paint.measureText(candidate) <= maxW || current.isEmpty()) {
                current = candidate; i++
            } else {
                lines += current; current = ""
                if (lines.size == maxLines - 1) {
                    lines += ellipsize(words.drop(i).joinToString(" "), paint, maxW)
                    return lines
                }
            }
        }
        if (current.isNotEmpty()) lines += ellipsize(current, paint, maxW)
        return lines.take(maxLines)
    }
}
