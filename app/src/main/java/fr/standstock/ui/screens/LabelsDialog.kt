package fr.standstock.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.standstock.data.Category
import fr.standstock.data.Money
import fr.standstock.data.PriceTag
import fr.standstock.data.Product
import fr.standstock.data.QrPayload
import fr.standstock.print.Label
import fr.standstock.print.LabelPriceMode
import fr.standstock.print.LabelRenderer
import fr.standstock.print.LabelSize
import fr.standstock.print.LabelsPrintAdapter
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.components.ProductImage
import fr.standstock.ui.components.isCompact

/**
 * Préparation d'une planche d'étiquettes QR (A4) : choix des articles et/ou des gammes de prix,
 * nombre d'exemplaires, taille des étiquettes, aperçu puis impression.
 */
@Composable
fun LabelsDialog(vm: AppViewModel, onClose: () -> Unit) {
    val products by vm.products.collectAsState()
    val categories by vm.categories.collectAsState()
    val tags by vm.priceTags.collectAsState()
    val context = LocalContext.current

    var tab by remember { mutableIntStateOf(0) }
    var labelSize by remember { mutableStateOf(runCatching { LabelSize.valueOf(vm.labelSize) }.getOrDefault(LabelSize.MEDIUM)) }
    var page by remember { mutableIntStateOf(0) }
    var priceMode by remember { mutableStateOf(LabelPriceMode.STANDARD) }
    val productCopies = remember { mutableStateMapOf<Long, Int>() }
    val tagCopies = remember { mutableStateMapOf<Long, Int>() }
    var editingTag by remember { mutableStateOf<PriceTag?>(null) }

    val catById = categories.associateBy { it.id }
    val active = products.filter { it.active }

    val labels: List<Label> = buildList {
        active.forEach { p ->
            val txt = priceText(priceMode, p.priceCents, p.marketPriceCents)
            repeat(productCopies[p.id] ?: 0) { add(Label(p.name, txt, QrPayload.product(p), catById[p.categoryId]?.name)) }
        }
        tags.forEach { t ->
            val txt = priceText(priceMode, t.priceCents, t.marketPriceCents)
            repeat(tagCopies[t.id] ?: 0) { add(Label(t.label, txt, QrPayload.tag(t), catById[t.categoryId]?.name)) }
        }
    }
    val pages = LabelRenderer.pageCount(labels, labelSize)
    val currentPage = page.coerceIn(0, (pages - 1).coerceAtLeast(0))
    val compact = isCompact()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                // ── En-tête ────────────────────────────────────────────────
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = if (compact) 12.dp else 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!compact) {
                        Icon(Icons.Outlined.QrCode2, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Étiquettes QR", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        Text(
                            "${labels.size} étiquette(s) · $pages page(s) A4",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { LabelsPrintAdapter.print(context, labels, labelSize) },
                        enabled = labels.isNotEmpty(),
                    ) { Icon(Icons.Outlined.Print, null); Spacer(Modifier.width(6.dp)); Text(if (compact) "Imprimer" else "Imprimer / PDF") }
                    Spacer(Modifier.width(if (compact) 0.dp else 8.dp))
                    IconButton(onClose) { Icon(Icons.Outlined.Close, "Fermer") }
                }

                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= 840.dp
                    val selection = @Composable { m: Modifier ->
                        Column(m) {
                            TabRow(selectedTabIndex = tab.coerceAtMost(1), containerColor = Color.Transparent) {
                                Tab(tab != 1, { tab = 0 }, text = { Text("Articles") })
                                Tab(tab == 1, { tab = 1 }, text = { Text("Gammes de prix") })
                            }
                            if (tab == 1) TagSelection(tags, catById, tagCopies, onEdit = { editingTag = it })
                            else ProductSelection(active, catById, productCopies)
                        }
                    }
                    val preview = @Composable { m: Modifier ->
                        Column(m.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LabelSize.entries.forEach { s ->
                                    FilterChip(
                                        s == labelSize, { labelSize = s; vm.labelSize = s.name }, label = { Text(s.label) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LabelPriceMode.entries.forEach { m ->
                                    FilterChip(
                                        m == priceMode, { priceMode = m }, label = { Text(m.label) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer),
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Box(
                                Modifier.weight(1f).aspectRatio(LabelRenderer.PAGE_W / LabelRenderer.PAGE_H, matchHeightConstraintsFirst = true)
                                    .shadow(4.dp).background(Color.White),
                            ) {
                                if (labels.isEmpty()) {
                                    Text(
                                        "Choisis des articles ou des gammes\npour voir l'aperçu",
                                        Modifier.align(Alignment.Center), color = Color.Gray,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                } else {
                                    val labelsSnapshot = labels
                                    val pageSnapshot = currentPage
                                    val sizeSnapshot = labelSize
                                    Canvas(Modifier.fillMaxSize()) {
                                        drawIntoCanvas { c ->
                                            val nc = c.nativeCanvas
                                            val scale = size.width / LabelRenderer.PAGE_W
                                            nc.save(); nc.scale(scale, scale)
                                            LabelRenderer.drawPage(nc, labelsSnapshot, sizeSnapshot, pageSnapshot)
                                            nc.restore()
                                        }
                                    }
                                }
                            }
                            if (pages > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton({ page = currentPage - 1 }, enabled = currentPage > 0) { Icon(Icons.Outlined.ChevronLeft, "Page précédente") }
                                Text("Page ${currentPage + 1} / $pages")
                                IconButton({ page = currentPage + 1 }, enabled = currentPage < pages - 1) { Icon(Icons.Outlined.ChevronRight, "Page suivante") }
                            }
                        }
                    }
                    if (wide) Row(Modifier.fillMaxSize()) {
                        selection(Modifier.weight(1f).fillMaxHeight())
                        preview(Modifier.weight(1f).fillMaxHeight())
                    } else Column(Modifier.fillMaxSize()) {
                        // Téléphone / portrait : un onglet par étape, l'aperçu en plein écran
                        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                            Tab(tab == 0, { tab = 0 }, text = { Text("Articles", maxLines = 1) })
                            Tab(tab == 1, { tab = 1 }, text = { Text("Gammes", maxLines = 1) })
                            Tab(tab == 2, { tab = 2 }, text = { Text("Aperçu (${labels.size})", maxLines = 1) })
                        }
                        when (tab) {
                            0 -> ProductSelection(active, catById, productCopies)
                            1 -> TagSelection(tags, catById, tagCopies, onEdit = { editingTag = it })
                            else -> preview(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    editingTag?.let { t ->
        PriceTagEditor(
            t, categories,
            onDismiss = { editingTag = null },
            onSave = { vm.savePriceTag(it); editingTag = null },
            onDelete = { vm.deletePriceTag(it.id); tagCopies.remove(it.id); editingTag = null },
        )
    }
}

private fun priceText(mode: LabelPriceMode, standard: Long, market: Long?): String? = when (mode) {
    LabelPriceMode.NONE -> null
    LabelPriceMode.STANDARD -> Money.fmt(standard)
    LabelPriceMode.MARKET -> Money.fmt(market ?: standard)
    LabelPriceMode.BOTH -> if (market == null || market == standard) Money.fmt(standard)
    else "Salon ${Money.short(standard)} · Marché ${Money.short(market)}"
}

@Composable
private fun CopiesStepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton({ onChange((value - 1).coerceAtLeast(0)) }, Modifier.size(36.dp), enabled = value > 0) {
            Icon(Icons.Outlined.Remove, "Moins")
        }
        Text("$value", Modifier.width(36.dp), style = MaterialTheme.typography.titleMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        FilledTonalIconButton({ onChange((value + 1).coerceAtMost(999)) }, Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Add, "Plus")
        }
    }
}

@Composable
private fun ProductSelection(products: List<Product>, catById: Map<Long, Category>, copies: MutableMap<Long, Int>) {
    var query by remember { mutableStateOf("") }
    val visible = products.filter { query.isBlank() || it.name.contains(query, true) || it.sku.contains(query, true) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(query, { query = it }, placeholder = { Text("Rechercher…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton({ visible.forEach { copies[it.id] = 1 } }) { Text("1 par article") }
            TextButton({ visible.forEach { copies[it.id] = it.stock } }) { Text("1 par pièce") }
            TextButton({ visible.forEach { copies.remove(it.id) } }) { Text("Aucun") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(visible, key = { it.id }) { p ->
                val c = catById[p.categoryId]
                val n = copies[p.id] ?: 0
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (n > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                ) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(n > 0, { checked -> if (checked) copies[p.id] = 1 else copies.remove(p.id) })
                        ProductImage(p.imageName, c?.emoji ?: "✨", Color(c?.color ?: 0xFFF1DDF0), Modifier.size(44.dp), corner = 10.dp, emojiSize = 20)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Money.fmt(p.priceCents)} · ${p.stock} en stock", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CopiesStepper(n) { v -> if (v == 0) copies.remove(p.id) else copies[p.id] = v }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagSelection(
    tags: List<PriceTag>, catById: Map<Long, Category>, copies: MutableMap<Long, Int>, onEdit: (PriceTag) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Une gamme = un QR générique (ex. « Aimant ») à coller sur toutes les petites pièces au même prix. " +
                "Le scan ajoute l'article au panier sans fiche individuelle (pas de suivi de stock).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FilledTonalButton({ onEdit(PriceTag(label = "", priceCents = 0)) }) {
            Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Nouvelle gamme de prix")
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(tags, key = { it.id }) { t ->
                val n = copies[t.id] ?: 0
                val c = catById[t.categoryId]
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (n > 0) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surface,
                ) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(n > 0, { checked -> if (checked) copies[t.id] = 1 else copies.remove(t.id) })
                        Box(
                            Modifier.size(44.dp).background(Color(c?.color ?: 0xFFF8E7C2), MaterialTheme.shapes.small),
                            contentAlignment = Alignment.Center,
                        ) { Text(Money.short(t.priceCents), style = MaterialTheme.typography.labelMedium) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(Money.fmt(t.priceCents), t.marketPriceCents?.let { "marché ${Money.fmt(it)}" }, c?.name).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton({ onEdit(t) }) { Icon(Icons.Outlined.Edit, "Modifier") }
                        CopiesStepper(n) { v -> if (v == 0) copies.remove(t.id) else copies[t.id] = v }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceTagEditor(
    initial: PriceTag, categories: List<Category>,
    onDismiss: () -> Unit, onSave: (PriceTag) -> Unit, onDelete: (PriceTag) -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var price by remember { mutableStateOf(if (initial.priceCents > 0) Money.toInput(initial.priceCents) else "") }
    var marketPrice by remember { mutableStateOf(initial.marketPriceCents?.let { Money.toInput(it) } ?: "") }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    val cents = Money.parse(price)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Nouvelle gamme de prix" else "Modifier la gamme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    price, { price = it }, label = { Text("Prix salon *") }, suffix = { Text("€") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    marketPrice, { marketPrice = it }, label = { Text("Prix marché (facultatif)") }, suffix = { Text("€") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    label, { label = it.take(40) }, label = { Text("Libellé (ex. Aimant, Petite boule)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Catégorie (pour le bilan)", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(categoryId == null, { categoryId = null }, label = { Text("Aucune") })
                    categories.forEach { c ->
                        FilterChip(
                            categoryId == c.id, { categoryId = c.id }, label = { Text("${c.emoji} ${c.name}") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(c.color)),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                {
                    val finalLabel = label.trim().ifBlank { "Article à ${Money.fmt(cents ?: 0)}" }
                    onSave(
                        initial.copy(
                            label = finalLabel, priceCents = cents ?: 0, categoryId = categoryId,
                            marketPriceCents = Money.parse(marketPrice)?.takeIf { it > 0 && it != cents },
                        )
                    )
                },
                enabled = (cents ?: 0) in 1..1_000_000,
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            Row {
                if (initial.id != 0L) TextButton({ onDelete(initial) }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
                TextButton(onDismiss) { Text("Annuler") }
            }
        },
    )
}
