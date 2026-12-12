package fr.standstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalMall
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.standstock.data.Money
import fr.standstock.data.Period
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.components.ColumnChart
import fr.standstock.ui.components.EmptyState
import fr.standstock.ui.components.EventFilter
import fr.standstock.ui.components.HorizontalBars
import fr.standstock.ui.components.KpiCard
import fr.standstock.ui.components.PeriodChips
import fr.standstock.ui.components.ProductImage
import fr.standstock.ui.components.SalesFilterBar
import fr.standstock.ui.components.ScreenHeader
import fr.standstock.ui.components.isCompact
import fr.standstock.ui.components.SectionCard
import fr.standstock.ui.components.StockBadge
import fr.standstock.ui.theme.Forest
import fr.standstock.ui.theme.Honey
import fr.standstock.ui.theme.Lavender
import fr.standstock.ui.theme.StockOk

@Composable
fun DashboardScreen(vm: AppViewModel) {
    val stats by vm.stats.collectAsState()
    val filter by vm.filter.collectAsState()
    val events by vm.events.collectAsState()
    val products by vm.products.collectAsState()
    val categories by vm.categories.collectAsState()

    val lowStock = products.filter { it.active && (it.isLow || it.isOut) }.sortedBy { it.stock }
    val catById = categories.associateBy { it.id }
    val subtitle = buildString {
        append(filter.period.label)
        filter.eventId?.let { id -> events.firstOrNull { it.id == id }?.let { append(" · ${it.name}") } }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Bilan", subtitle)
        SalesFilterBar(
            filter.period, { vm.setFilter(filter.copy(period = it)) },
            // Choisir un marché affiche toutes ses journées (période « Tout »)
            events, filter.eventId, { vm.setFilter(filter.copy(eventId = it, period = if (it != null) Period.ALL else filter.period)) },
        )
        Spacer(Modifier.height(16.dp))

        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = if (isCompact()) 12.dp else 20.dp)) {
            val cols = when {
                maxWidth >= 1000.dp -> 4
                maxWidth >= 360.dp -> 2
                else -> 1
            }
            val twoPanels = maxWidth >= 840.dp

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // ── Indicateurs ────────────────────────────────────────────
                val kpis = listOfNotNull(
                    Triple("Chiffre d'affaires", Money.fmt(stats.revenueCents), Icons.Outlined.Euro to Forest),
                    Triple("Ventes", "${stats.salesCount}", Icons.Outlined.ShoppingBasket to Lavender),
                    Triple("Panier moyen", Money.fmt(stats.avgBasketCents), Icons.Outlined.LocalMall to Honey),
                    Triple("Articles vendus", "${stats.itemsSold}", Icons.Outlined.AutoAwesome to StockOk),
                )
                kpis.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { (label, value, iconTint) ->
                            KpiCard(label, value, iconTint.first, iconTint.second, Modifier.weight(1f))
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (stats.marginCents != null || stats.discountCents > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        stats.marginCents?.let {
                            KpiCard(
                                "Marge estimée", Money.fmt(it), Icons.Outlined.Spa, Forest, Modifier.weight(1f),
                                hint = "selon les coûts de revient saisis",
                            )
                        }
                        if (stats.discountCents > 0) KpiCard(
                            "Remises accordées", Money.fmt(stats.discountCents), Icons.Outlined.Payments, Lavender, Modifier.weight(1f),
                        )
                    }
                }

                if (stats.salesCount == 0) {
                    EmptyState(
                        "🌙", "Pas encore de ventes ici",
                        "Change la période ou le marché, ou encaisse ta première vente !",
                        Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    SectionCard(stats.timelineTitle, icon = Icons.Outlined.ShowChart, modifier = Modifier.fillMaxWidth()) {
                        ColumnChart(stats.timeline, Money::short)
                    }

                    val top = @Composable { m: Modifier ->
                        SectionCard("Meilleures ventes", m, icon = Icons.Outlined.AutoAwesome) {
                            HorizontalBars(stats.topProducts, Money::fmt)
                        }
                    }
                    val cats = @Composable { m: Modifier ->
                        SectionCard("Par catégorie", m, icon = Icons.Outlined.Category) {
                            HorizontalBars(stats.byCategory, Money::fmt)
                            Spacer(Modifier.height(20.dp))
                            Text("Moyens de paiement", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            HorizontalBars(stats.byMethod, Money::fmt, defaultColor = Honey)
                        }
                    }
                    if (twoPanels) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        top(Modifier.weight(1f)); cats(Modifier.weight(1f))
                    } else { top(Modifier.fillMaxWidth()); cats(Modifier.fillMaxWidth()) }
                }

                // ── Stock à surveiller (indépendant de la période) ─────────
                SectionCard(
                    "Stock à surveiller", Modifier.fillMaxWidth(), icon = Icons.Outlined.WarningAmber,
                    trailing = { Text("${lowStock.size}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.tertiary) },
                ) {
                    if (lowStock.isEmpty()) Text("Tout va bien, aucun article en rupture 🌿", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    lowStock.take(12).forEach { p ->
                        val c = catById[p.categoryId]
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProductImage(p.imageName, c?.emoji ?: "✨", Color(c?.color ?: 0xFFF1DDF0), Modifier.size(40.dp), corner = 10.dp, emojiSize = 18)
                            Spacer(Modifier.width(12.dp))
                            Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            StockBadge(p)
                        }
                    }
                    if (lowStock.size > 12) Text("… et ${lowStock.size - 12} autres (voir Articles → Stock bas)", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
