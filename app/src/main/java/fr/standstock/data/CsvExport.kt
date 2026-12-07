package fr.standstock.data

import android.content.Context
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Export des ventes en CSV (une ligne par article), lisible dans Excel / LibreOffice. */
object CsvExport {
    fun exportSales(context: Context, target: Uri, sales: List<Sale>, events: List<MarketEvent>): Int {
        val df = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
        val tf = SimpleDateFormat("HH:mm", Locale.FRANCE)
        val eventNames = events.associate { it.id to it.name }
        fun esc(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
        fun eur(c: Long) = Money.toInput(c)

        val sb = StringBuilder("﻿") // BOM pour Excel
        sb.append("Date;Heure;Vente;Marché;Article;Catégorie;Quantité;Prix unitaire;Total ligne;Paiement;Statut;Code SumUp\n")
        sales.sortedBy { it.createdAt }.forEach { s ->
            val d = Date(s.createdAt)
            val common = listOf(df.format(d), tf.format(d), s.id.toString(), esc(s.eventId?.let { eventNames[it] }))
            s.items.forEach { i ->
                sb.append((common + listOf(
                    esc(i.name), esc(i.categoryName), i.qty.toString(), eur(i.unitPriceCents), eur(i.lineTotal),
                    s.method.label, s.status.label, esc(s.txCode)
                )).joinToString(";")).append('\n')
            }
            if (s.discountCents > 0) {
                sb.append((common + listOf(
                    esc("Remise"), esc(""), "1", eur(-s.discountCents), eur(-s.discountCents),
                    s.method.label, s.status.label, esc(s.txCode)
                )).joinToString(";")).append('\n')
            }
        }
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
            ?: error("Impossible d'écrire le fichier")
        return sales.size
    }
}
