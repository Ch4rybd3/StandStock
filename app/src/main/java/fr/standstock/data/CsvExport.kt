package fr.standstock.data

import android.content.Context
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Export des ventes en CSV (séparateur « ; », lisible dans Excel / LibreOffice) :
 *  1. récapitulatif par mode de paiement (nombre de ventes + total),
 *  2. une section par mode de paiement (une ligne par article) avec son sous-total,
 *  3. les ventes annulées à part (non comptées).
 */
object CsvExport {
    fun exportSales(context: Context, target: Uri, sales: List<Sale>, events: List<MarketEvent>, periodLabel: String = ""): Int {
        val df = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
        val tf = SimpleDateFormat("HH:mm", Locale.FRANCE)
        val eventNames = events.associate { it.id to it.name }
        fun esc(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
        fun eur(c: Long) = Money.toInput(c)
        val cols = 12
        fun row(vararg v: String) = v.toList().let { it + List((cols - it.size).coerceAtLeast(0)) { "" } }.joinToString(";")

        val paid = sales.filter { it.status == SaleStatus.PAID }.sortedBy { it.createdAt }
        val cancelled = sales.filter { it.status == SaleStatus.CANCELLED }.sortedBy { it.createdAt }
        val sb = StringBuilder("﻿") // BOM pour Excel

        sb.appendLine(row(esc("Export StandStock"), esc(periodLabel), esc("Généré le " + df.format(Date()) + " à " + tf.format(Date()))))
        sb.appendLine()
        sb.appendLine(row(esc("RÉCAPITULATIF PAR MODE DE PAIEMENT")))
        sb.appendLine(row("Mode de paiement", "Nombre de ventes", "Articles", "Remises", "Total encaissé"))
        PayMethod.entries.forEach { m ->
            val list = paid.filter { it.method == m }
            sb.appendLine(row(m.label, list.size.toString(), list.sumOf { it.itemCount }.toString(),
                eur(list.sumOf { it.discountCents }), eur(list.sumOf { it.totalCents })))
        }
        sb.appendLine(row("TOTAL", paid.size.toString(), paid.sumOf { it.itemCount }.toString(),
            eur(paid.sumOf { it.discountCents }), eur(paid.sumOf { it.totalCents })))

        // Récapitulatif par journée (carte / espèces / autre séparés)
        val byDay = paid.groupBy { df.format(Date(it.createdAt)) }
        if (byDay.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(row(esc("RÉCAPITULATIF PAR JOUR")))
            sb.appendLine(row("Jour", "Ventes", "Carte", "Espèces", "Autre", "Remises", "Total"))
            byDay.forEach { (day, list) ->
                fun m(pm: PayMethod) = eur(list.filter { it.method == pm }.sumOf { it.totalCents })
                sb.appendLine(row(day, list.size.toString(), m(PayMethod.CARD), m(PayMethod.CASH), m(PayMethod.OTHER),
                    eur(list.sumOf { it.discountCents }), eur(list.sumOf { it.totalCents })))
            }
        }

        val header = row("Date", "Heure", "Vente", "Marché", "Article", "Catégorie", "Quantité", "Prix unitaire",
            "Total ligne", "Paiement", "Statut", "Code SumUp")

        fun appendSale(s: Sale) {
            val d = Date(s.createdAt)
            val common = arrayOf(df.format(d), tf.format(d), s.id.toString(), esc(s.eventId?.let { eventNames[it] }))
            s.items.forEach { i ->
                sb.appendLine(row(*common, esc(i.name), esc(i.categoryName), i.qty.toString(), eur(i.unitPriceCents),
                    eur(i.lineTotal), s.method.label, s.status.label, esc(s.txCode)))
            }
            if (s.discountCents > 0) {
                sb.appendLine(row(*common, esc("Remise"), esc(""), "1", eur(-s.discountCents), eur(-s.discountCents),
                    s.method.label, s.status.label, esc(s.txCode)))
            }
        }

        PayMethod.entries.forEach { m ->
            val list = paid.filter { it.method == m }
            if (list.isEmpty()) return@forEach
            sb.appendLine()
            sb.appendLine(row(esc("PAIEMENTS : ${m.label.uppercase(Locale.FRANCE)}")))
            sb.appendLine(header)
            list.forEach(::appendSale)
            sb.appendLine(row("", "", "", "", esc("SOUS-TOTAL ${m.label.uppercase(Locale.FRANCE)}"), "",
                list.sumOf { it.itemCount }.toString(), "", eur(list.sumOf { it.totalCents }), m.label))
        }

        if (cancelled.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(row(esc("VENTES ANNULÉES (non comptées dans les totaux)")))
            sb.appendLine(header)
            cancelled.forEach(::appendSale)
        }

        sb.appendLine()
        sb.appendLine(row("", "", "", "", esc("TOTAL GÉNÉRAL"), "", paid.sumOf { it.itemCount }.toString(), "",
            eur(paid.sumOf { it.totalCents })))

        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
            ?: error("Impossible d'écrire le fichier")
        return sales.size
    }
}
