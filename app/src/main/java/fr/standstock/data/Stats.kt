package fr.standstock.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Period(val label: String) {
    TODAY("Aujourd'hui"), WEEK("7 jours"), MONTH("30 jours"), YEAR("12 mois"), ALL("Tout");

    /** Bornes [début, fin] en millisecondes. */
    fun range(zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val today = LocalDate.now(zone)
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val start = when (this) {
            TODAY -> today
            WEEK -> today.minusDays(6)
            MONTH -> today.minusDays(29)
            YEAR -> today.minusMonths(12).plusDays(1)
            ALL -> LocalDate.of(2000, 1, 1)
        }.atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }
}

data class SalesFilter(val period: Period = Period.TODAY, val eventId: Long? = null)

data class Bar(val label: String, val value: Long, val color: Long? = null, val detail: String? = null)

data class Stats(
    val revenueCents: Long = 0,
    val salesCount: Int = 0,
    val itemsSold: Int = 0,
    val avgBasketCents: Long = 0,
    val discountCents: Long = 0,
    val marginCents: Long? = null,
    val timeline: List<Bar> = emptyList(),
    val timelineTitle: String = "",
    val topProducts: List<Bar> = emptyList(),
    val byCategory: List<Bar> = emptyList(),
    val byMethod: List<Bar> = emptyList(),
)

object StatsCalculator {

    private val dayFmt = DateTimeFormatter.ofPattern("dd/MM", Locale.FRANCE)
    private val monthFmt = DateTimeFormatter.ofPattern("MMM yy", Locale.FRANCE)

    fun compute(
        allSales: List<Sale>,
        products: List<Product>,
        categories: List<Category>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Stats {
        val sales = allSales.filter { it.status == SaleStatus.PAID }
        if (sales.isEmpty()) return Stats()

        val revenue = sales.sumOf { it.totalCents }
        val items = sales.flatMap { it.items }
        val itemsSold = items.sumOf { it.qty }

        // Marge estimée : seulement si des coûts de revient ont été renseignés
        val costById = products.associate { it.id to it.costCents }
        val knownCost = items.filter { it.productId != null && (costById[it.productId] ?: 0) > 0 }
        val margin = if (knownCost.isEmpty()) null else {
            revenue - items.sumOf { i -> (i.productId?.let { costById[it] } ?: 0L) * i.qty }
        }

        // Courbe temporelle : par heure si une seule journée, par jour si ≤ 62 jours, sinon par mois
        val dates = sales.map { Instant.ofEpochMilli(it.createdAt).atZone(zone) }
        val firstDay = dates.minOf { it.toLocalDate() }
        val lastDay = dates.maxOf { it.toLocalDate() }
        val spanDays = java.time.temporal.ChronoUnit.DAYS.between(firstDay, lastDay)

        val (timeline, title) = when {
            spanDays == 0L -> {
                val byHour = sales.groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).hour }
                val from = minOf(byHour.keys.min(), 9)
                val to = maxOf(byHour.keys.max(), 18)
                (from..to).map { h -> Bar("${h}h", byHour[h].orEmpty().sumOf { it.totalCents }) } to "Ventes par heure"
            }
            spanDays <= 62 -> {
                val byDay = sales.groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() }
                generateSequence(firstDay) { it.plusDays(1) }.takeWhile { !it.isAfter(lastDay) }
                    .map { d -> Bar(d.format(dayFmt), byDay[d].orEmpty().sumOf { it.totalCents }) }
                    .toList() to "Chiffre d'affaires par jour"
            }
            else -> {
                val byMonth = sales.groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate().withDayOfMonth(1) }
                generateSequence(firstDay.withDayOfMonth(1)) { it.plusMonths(1) }.takeWhile { !it.isAfter(lastDay) }
                    .map { d -> Bar(d.format(monthFmt), byMonth[d].orEmpty().sumOf { it.totalCents }) }
                    .toList() to "Chiffre d'affaires par mois"
            }
        }

        val catColor = categories.associate { it.name to it.color }
        val top = items.groupBy { it.productId?.toString() ?: "libre:${it.name}" }
            .map { (_, list) ->
                val qty = list.sumOf { it.qty }
                Bar(list.first().name, list.sumOf { it.lineTotal }, catColor[list.first().categoryName], "$qty vendu" + if (qty > 1) "s" else "")
            }
            .sortedByDescending { it.value }.take(8)

        val byCategory = items.groupBy { it.categoryName ?: "Sans catégorie" }
            .map { (name, list) -> Bar(name, list.sumOf { it.lineTotal }, catColor[name], "${list.sumOf { it.qty }} art.") }
            .sortedByDescending { it.value }

        val byMethod = sales.groupBy { it.method }
            .map { (m, list) -> Bar(m.label, list.sumOf { it.totalCents }, null, "${list.size} vente" + if (list.size > 1) "s" else "") }
            .sortedByDescending { it.value }

        return Stats(
            revenueCents = revenue,
            salesCount = sales.size,
            itemsSold = itemsSold,
            avgBasketCents = revenue / sales.size,
            discountCents = sales.sumOf { it.discountCents },
            marginCents = margin,
            timeline = timeline,
            timelineTitle = title,
            topProducts = top,
            byCategory = byCategory,
            byMethod = byMethod,
        )
    }
}
