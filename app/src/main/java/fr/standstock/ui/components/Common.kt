package fr.standstock.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.standstock.data.ImageStore
import fr.standstock.data.MarketEvent
import fr.standstock.data.Period
import fr.standstock.data.Product
import fr.standstock.ui.theme.Blush
import fr.standstock.ui.theme.Honey
import fr.standstock.ui.theme.Lavender
import fr.standstock.ui.theme.Sage
import fr.standstock.ui.theme.StockLow
import fr.standstock.ui.theme.StockOk
import fr.standstock.ui.theme.StockOut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private val dayFormat = SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRANCE)
private val shortDate = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
private val timeFormat = SimpleDateFormat("HH:mm", Locale.FRANCE)
fun fmtDay(ms: Long): String = dayFormat.format(Date(ms)).replaceFirstChar { it.uppercase() }
fun fmtDate(ms: Long): String = shortDate.format(Date(ms))
fun fmtTime(ms: Long): String = timeFormat.format(Date(ms))

/** Fond parchemin avec quelques halos pastel, façon lucioles. */
@Composable
fun FairyBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val bg = MaterialTheme.colorScheme.background
    Box(modifier.fillMaxSize().background(bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val glows = listOf(
                Triple(0.92f to 0.06f, 0.30f, Sage),
                Triple(0.08f to 0.92f, 0.28f, Blush),
                Triple(0.55f to 0.55f, 0.22f, Color(0xFFF1E4F5)),
                Triple(0.85f to 0.85f, 0.18f, Color(0xFFF8E7C2)),
            )
            glows.forEach { (pos, r, c) ->
                val center = Offset(size.width * pos.first, size.height * pos.second)
                val radius = size.minDimension * r * 1.6f
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent), center, radius),
                    radius = radius, center = center,
                )
            }
            // quelques petites étincelles dorées
            listOf(0.18f to 0.12f, 0.72f to 0.2f, 0.4f to 0.82f, 0.9f to 0.48f, 0.28f to 0.45f).forEach { (x, y) ->
                drawCircle(Honey.copy(alpha = 0.25f), radius = 3.dp.toPx(), center = Offset(size.width * x, size.height * y))
            }
        }
        content()
    }
}

@Composable
fun rememberProductImage(name: String?): ImageBitmap? {
    val context = LocalContext.current
    val state by produceState(initialValue = ImageStore.cached(name), name) {
        if (name != null && value == null) value = withContext(Dispatchers.IO) { ImageStore.load(context, name) }
        else if (name == null) value = null
    }
    return state
}

@Composable
fun ProductImage(
    imageName: String?,
    emoji: String,
    background: Color,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    emojiSize: Int = 40,
) {
    val img = rememberProductImage(imageName)
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(
            Brush.linearGradient(listOf(background, background.copy(alpha = 0.55f)))
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(emoji, fontSize = emojiSize.sp)
    }
}

@Composable
fun StockBadge(p: Product, modifier: Modifier = Modifier) {
    val (txt, color) = when {
        p.isOut -> "Épuisé" to StockOut
        p.isLow -> "Plus que ${p.stock}" to StockLow
        else -> "${p.stock} en stock" to StockOk
    }
    Surface(modifier, shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Text(
            txt, color = color, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp), maxLines = 1,
        )
    }
}

/** Largeur "téléphone" : moins de 600 dp (même seuil que la barre de navigation). */
@Composable
fun isCompact(): Boolean = LocalConfiguration.current.screenWidthDp < 600

/** Marge horizontale des écrans : plus serrée sur téléphone. */
@Composable
fun screenPadding(): Dp = if (isCompact()) 16.dp else 24.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    // On décide selon la largeur RÉELLEMENT disponible (tablette en portrait + barre latérale = ~700 dp) :
    // en dessous de 840 dp, titre et boutons sont empilés pour ne jamais écraser le titre.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        ScreenHeaderContent(title, subtitle, stacked = isCompact() || maxWidth < 840.dp, actions)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScreenHeaderContent(title: String, subtitle: String?, stacked: Boolean, actions: @Composable RowScope.() -> Unit) {
    val compact = isCompact()
    if (stacked) {
        // Téléphone : titre en haut, boutons en dessous (retour à la ligne si besoin)
        Column(Modifier.fillMaxWidth().padding(start = if (compact) 16.dp else 24.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Text(
                title, color = MaterialTheme.colorScheme.primary, maxLines = 1,
                style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
            )
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { actions() }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                if (subtitle != null) Text(
                    subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

/** Période + marché, sur une ligne (tablette) ou deux (téléphone). */
@Composable
fun SalesFilterBar(
    period: Period, onPeriod: (Period) -> Unit,
    events: List<MarketEvent>, eventId: Long?, onEvent: (Long?) -> Unit,
) {
    if (isCompact()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PeriodChips(period, onPeriod)
            EventFilter(events, eventId, onEvent)
        }
    } else {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            PeriodChips(period, onPeriod, Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            EventFilter(events, eventId, onEvent)
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(if (isCompact()) 16.dp else 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                trailing()
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
fun KpiCard(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier, hint: String? = null) {
    Card(
        modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        if (isCompact()) {
            // Téléphone : 2 cartes par ligne, icône au-dessus pour laisser la place au montant
            Column(Modifier.padding(14.dp)) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun EmptyState(emoji: String, title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 56.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        action()
    }
}

@Composable
fun PeriodChips(selected: Period, onSelect: (Period) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Period.entries.forEach { p ->
            FilterChip(
                selected = p == selected, onClick = { onSelect(p) }, label = { Text(p.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

/** Choix de l'ordre d'affichage des articles. */
@Composable
fun SortChip(selected: fr.standstock.data.ProductSort, onSelect: (fr.standstock.data.ProductSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = true,
            onClick = { open = true },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(18.dp)) },
            label = { Text(selected.label, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer),
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            fr.standstock.data.ProductSort.entries.forEach { s ->
                DropdownMenuItem(text = { Text(s.label) }, onClick = { onSelect(s); open = false })
            }
        }
    }
}

/** Sélecteur de marché : "Tous les marchés" ou un marché précis. */
@Composable
fun EventFilter(events: List<MarketEvent>, selectedId: Long?, onSelect: (Long?) -> Unit, allLabel: String = "Tous les marchés") {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selectedId != null,
            onClick = { open = true },
            leadingIcon = { Icon(Icons.Outlined.Event, null, Modifier.size(18.dp)) },
            label = { Text(events.firstOrNull { it.id == selectedId }?.name ?: allLabel, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(allLabel) }, onClick = { onSelect(null); open = false })
            events.forEach { e ->
                DropdownMenuItem(
                    text = { Text("${e.name} — ${fmtDate(e.date)}") },
                    onClick = { onSelect(e.id); open = false },
                )
            }
        }
    }
}

/** Barres horizontales (top articles, catégories…). */
@Composable
fun HorizontalBars(
    bars: List<fr.standstock.data.Bar>,
    valueLabel: (Long) -> String,
    modifier: Modifier = Modifier,
    defaultColor: Color = Lavender,
) {
    val max = (bars.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        bars.forEach { b ->
            val color = b.color?.let { Color(it) }?.let { darkenForBar(it) } ?: defaultColor
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(b.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (b.detail != null) Text(b.detail + "  ·  ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(valueLabel(b.value), style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(
                        Modifier.fillMaxWidth(b.value.toFloat() / max).height(10.dp).clip(CircleShape).background(color)
                    )
                }
            }
        }
    }
}

/** Les couleurs pastel des catégories sont trop pâles pour des barres : on les fonce un peu. */
fun darkenForBar(c: Color): Color = Color(
    red = c.red * 0.72f, green = c.green * 0.72f, blue = c.blue * 0.72f, alpha = 1f
)

/** Histogramme vertical simple (ventes par heure / jour / mois). */
@Composable
fun ColumnChart(
    bars: List<fr.standstock.data.Bar>,
    valueLabel: (Long) -> String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val max = (bars.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
    val labelEvery = when {
        bars.size <= 14 -> 1
        bars.size <= 31 -> 3
        else -> 5
    }
    Column(modifier) {
        Text(
            "max ${valueLabel(max)}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().height(180.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { b ->
                val frac = b.value.toFloat() / max
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(frac.coerceAtLeast(if (b.value > 0) 0.02f else 0f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.6f))))
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            bars.forEachIndexed { i, b ->
                Text(
                    if (i % labelEvery == 0) b.label else "",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    fontWeight = FontWeight.Normal,
                )
            }
        }
    }
}
