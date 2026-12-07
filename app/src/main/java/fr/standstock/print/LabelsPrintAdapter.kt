package fr.standstock.print

import android.content.Context
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileOutputStream

/** Envoie les planches d'étiquettes au système d'impression Android (imprimante ou "Enregistrer en PDF"). */
class LabelsPrintAdapter(
    private val labels: List<Label>,
    private val size: LabelSize,
    private val fileName: String,
) : PrintDocumentAdapter() {

    private val pages get() = LabelRenderer.pageCount(labels, size)

    override fun onLayout(
        oldAttributes: PrintAttributes?, newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) { callback.onLayoutCancelled(); return }
        val info = PrintDocumentInfo.Builder(fileName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pages)
            .build()
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pageRanges: Array<out PageRange>, destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal, callback: WriteResultCallback,
    ) {
        val doc = PdfDocument()
        try {
            for (i in 0 until pages) {
                if (cancellationSignal.isCanceled) { callback.onWriteCancelled(); return }
                if (!pageRanges.any { it == PageRange.ALL_PAGES || i in it.start..it.end }) continue
                val page = doc.startPage(
                    PdfDocument.PageInfo.Builder(LabelRenderer.PAGE_W.toInt(), LabelRenderer.PAGE_H.toInt(), i + 1).create()
                )
                LabelRenderer.drawPage(page.canvas, labels, size, i)
                doc.finishPage(page)
            }
            FileOutputStream(destination.fileDescriptor).use { doc.writeTo(it) }
            callback.onWriteFinished(pageRanges)
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        } finally {
            doc.close()
        }
    }

    companion object {
        fun print(context: Context, labels: List<Label>, size: LabelSize) {
            val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            pm.print("Étiquettes StandStock", LabelsPrintAdapter(labels, size, "etiquettes-standstock.pdf"), attrs)
        }
    }
}
