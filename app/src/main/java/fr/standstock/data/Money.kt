package fr.standstock.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

object Money {
    /** 1234 → "12,34 €" */
    fun fmt(cents: Long): String {
        val neg = cents < 0
        val abs = kotlin.math.abs(cents)
        val euros = abs / 100
        val c = abs % 100
        val grouped = String.format(Locale.FRANCE, "%,d", euros).replace(' ', ' ').replace(' ', ' ')
        return (if (neg) "-" else "") + grouped + "," + c.toString().padStart(2, '0') + " €"
    }

    /** Version courte pour les graphiques : 1 234 € / 12,5 € */
    fun short(cents: Long): String =
        if (cents % 100 == 0L) "${cents / 100} €" else fmt(cents)

    /** "12,5" / "12.50" / "12 €" → 1250 ; null si invalide */
    fun parse(input: String): Long? {
        val cleaned = input.filterNot { it.isWhitespace() || it == '\u00A0' || it == '\u202F' || it == '€' }.replace(",", ".")
        if (cleaned.isEmpty()) return null
        return cleaned.toBigDecimalOrNull()
            ?.movePointRight(2)
            ?.setScale(0, RoundingMode.HALF_UP)
            ?.toLong()
            ?.takeIf { it >= 0 }
    }

    /** 1250 → "12,50" (pour pré-remplir un champ) */
    fun toInput(cents: Long): String =
        BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',')
}
