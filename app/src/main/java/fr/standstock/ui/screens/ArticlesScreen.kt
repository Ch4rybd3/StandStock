package fr.standstock.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.standstock.data.CATEGORY_COLORS
import fr.standstock.data.Category
import fr.standstock.data.Money
import fr.standstock.data.Product
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.components.EmptyState
import fr.standstock.ui.components.ProductImage
import fr.standstock.ui.components.ScreenHeader
import fr.standstock.ui.components.isCompact
import fr.standstock.ui.components.SortChip
import fr.standstock.data.sortedFor
import fr.standstock.data.Tariff
import fr.standstock.ui.components.StockBadge
import fr.standstock.ui.theme.StockLow
import fr.standstock.ui.theme.StockOut
import kotlinx.coroutines.launch

private enum class StockFilter(val label: String) { ALL("Tous"), LOW("Stock bas"), OUT("Épuisés"), INACTIVE("Masqués") }

@Composable
fun ArticlesScreen(vm: AppViewModel) {
    val products by vm.products.collectAsState()
    val categories by vm.categories.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var catFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var stockFilter by rememberSaveable { mutableStateOf(StockFilter.ALL) }
    var editing by remember { mutableStateOf<Product?>(null) }
    var showCategories by remember { mutableStateOf(false) }
    var showLabels by remember { mutableStateOf(false) }

    val catById = categories.associateBy { it.id }
    val sort by vm.articlesSort.collectAsState()
    val sold by vm.soldByProduct.collectAsState()
    val visible = products.filter { p ->
        (catFilter == null || p.categoryId == catFilter) &&
            (query.isBlank() || p.name.contains(query, true) || p.sku.contains(query, true)) &&
            when (stockFilter) {
                StockFilter.ALL -> true
                StockFilter.LOW -> p.isLow
                StockFilter.OUT -> p.isOut
                StockFilter.INACTIVE -> !p.active
            }
    }.sortedFor(sort, Tariff.STANDARD, sold)
    val stockValue = products.filter { it.active }.sumOf { it.priceCents * it.stock }
    val compact = isCompact()
    val hPad = if (compact) 16.dp else 20.dp

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            "Articles",
            "${products.size} articles · ${products.sumOf { it.stock }} pièces en stock · valeur ${Money.fmt(stockValue)}",
        ) {
            OutlinedButton(onClick = { showLabels = true }) {
                Icon(Icons.Outlined.QrCode2, null); Spacer(Modifier.width(6.dp)); Text("Étiquettes QR")
            }
            OutlinedButton(onClick = { showCategories = true }) {
                Icon(Icons.Outlined.Category, null); Spacer(Modifier.width(6.dp)); Text("Catégories")
            }
            Button(onClick = { editing = Product(name = "", priceCents = 0, categoryId = catFilter) }) {
                Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Nouvel article")
            }
        }

        val searchField = @Composable { m: Modifier ->
            OutlinedTextField(
                query, { query = it }, placeholder = { Text("Nom ou référence…") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Outlined.Close, null) } },
                singleLine = true, shape = CircleShape, modifier = m,
            )
        }
        if (compact) searchField(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = if (compact) 4.dp else 0.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!compact) searchField(Modifier.width(260.dp))
            SortChip(sort, vm::setArticlesSort)
            StockFilter.entries.forEach { f ->
                FilterChip(
                    stockFilter == f, { stockFilter = f }, label = { Text(f.label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = if (compact) 2.dp else 6.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(catFilter == null, { catFilter = null }, label = { Text("Toutes catégories") })
            categories.forEach { c ->
                FilterChip(
                    catFilter == c.id, { catFilter = if (catFilter == c.id) null else c.id },
                    label = { Text("${c.emoji} ${c.name}") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(c.color).copy(alpha = 0.35f), selectedContainerColor = Color(c.color),
                    ),
                )
            }
        }

        if (visible.isEmpty()) {
            EmptyState(
                if (products.isEmpty()) "🌱" else "🔎",
                if (products.isEmpty()) "Ton catalogue est vide" else "Aucun article ne correspond",
                if (products.isEmpty()) "Ajoute ta première création : photo, prix et quantité." else "Essaie un autre filtre.",
                Modifier.align(Alignment.CenterHorizontally),
            ) {
                if (products.isEmpty()) Button({ editing = Product(name = "", priceCents = 0) }) { Text("Ajouter un article") }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (compact) 300.dp else 340.dp),
                contentPadding = PaddingValues(if (compact) 12.dp else 20.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(visible, key = { it.id }) { p ->
                    ArticleCard(
                        p, catById[p.categoryId],
                        onEdit = { editing = p },
                        onStock = { delta -> vm.adjustStock(p.id, delta) },
                    )
                }
            }
        }
    }

    editing?.let { p ->
        ProductEditor(
            initial = p, categories = categories, vm = vm,
            onDismiss = { editing = null },
            onSave = { vm.saveProduct(it); editing = null },
            onDelete = { vm.deleteProduct(it); editing = null },
        )
    }
    if (showLabels) LabelsDialog(vm) { showLabels = false }
    if (showCategories) CategoriesDialog(categories, vm) { showCategories = false }
}

@Composable
private fun ArticleCard(p: Product, category: Category?, onEdit: () -> Unit, onStock: (Int) -> Unit) {
    val border = when {
        p.isOut -> StockOut.copy(alpha = 0.5f)
        p.isLow -> StockLow.copy(alpha = 0.5f)
        else -> Color.Transparent
    }
    Card(
        onClick = onEdit,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
        modifier = Modifier.alpha(if (p.active) 1f else 0.55f).border(1.5.dp, border, MaterialTheme.shapes.large),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProductImage(p.imageName, category?.emoji ?: "✨", Color(category?.color ?: 0xFFF1DDF0), Modifier.size(84.dp), emojiSize = 34)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(category?.name, p.sku.ifBlank { null }).joinToString(" · ").ifBlank { "Sans catégorie" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(Money.fmt(p.priceCents), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    if (p.marketPriceCents != null) Text(
                        "  · marché ${Money.fmt(p.marketPriceCents)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary, maxLines = 1,
                    )
                }
                Spacer(Modifier.height(4.dp))
                StockBadge(p)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledTonalIconButton({ onStock(+1) }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Add, "Ajouter 1 au stock") }
                Text("${p.stock}", style = MaterialTheme.typography.titleLarge)
                FilledTonalIconButton({ onStock(-1) }, Modifier.size(40.dp), enabled = p.stock > 0) { Icon(Icons.Outlined.Remove, "Retirer 1 du stock") }
            }
        }
    }
}

// ── Fiche article ──────────────────────────────────────────────────────────
@Composable
private fun ProductEditor(
    initial: Product,
    categories: List<Category>,
    vm: AppViewModel,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit,
    onDelete: (Product) -> Unit,
) {
    val isNew = initial.id == 0L
    var name by remember { mutableStateOf(initial.name) }
    var sku by remember { mutableStateOf(initial.sku) }
    var description by remember { mutableStateOf(initial.description) }
    var price by remember { mutableStateOf(if (isNew) "" else Money.toInput(initial.priceCents)) }
    var cost by remember { mutableStateOf(if (initial.costCents > 0) Money.toInput(initial.costCents) else "") }
    var marketPrice by remember { mutableStateOf(initial.marketPriceCents?.let { Money.toInput(it) } ?: "") }
    var stock by remember { mutableStateOf(if (isNew) "" else initial.stock.toString()) }
    var lowStock by remember { mutableStateOf(initial.lowStock.toString()) }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var imageName by remember { mutableStateOf(initial.imageName) }
    var active by remember { mutableStateOf(initial.active) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { vm.importImage(uri)?.let { imageName = it } }
    }

    val priceCents = Money.parse(price)
    val valid = name.isNotBlank() && priceCents != null
    val cat = categories.firstOrNull { it.id == categoryId }
    val compact = isCompact()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = if (compact) RectangleShape else MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            // Téléphone : plein écran ; tablette : fenêtre centrée
            modifier = if (compact) Modifier.fillMaxSize()
            else Modifier.widthIn(max = 820.dp).fillMaxWidth(0.94f).padding(vertical = 24.dp),
        ) {
            Column(Modifier.padding(if (compact) 16.dp else 24.dp)) {
                Text(if (isNew) "Nouvel article" else "Modifier l'article", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                BoxWithConstraints(if (compact) Modifier.weight(1f) else Modifier.weight(1f, fill = false)) {
                    val twoCols = maxWidth >= 600.dp
                    val photo = @Composable {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(if (compact) 150.dp else 200.dp).clip(MaterialTheme.shapes.large).clickable {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            ) {
                                ProductImage(imageName, cat?.emoji ?: "✨", Color(cat?.color ?: 0xFFF1DDF0), Modifier.fillMaxSize(), emojiSize = 64)
                                Surface(
                                    Modifier.align(Alignment.BottomEnd).padding(8.dp), shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                ) { Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.padding(8.dp)) }
                            }
                            if (imageName != null) TextButton({ imageName = null }) { Text("Retirer la photo") }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(active, { active = it })
                                Spacer(Modifier.width(8.dp))
                                Text(if (active) "Visible en caisse" else "Masqué en caisse")
                            }
                        }
                    }
                    val fields = @Composable {
                        // Sur tablette les champs défilent seuls ; sur téléphone tout l'écran défile
                        Column(
                            if (twoCols) Modifier.verticalScroll(rememberScrollState()) else Modifier,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(name, { name = it }, label = { Text("Nom *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    price, { price = it }, label = { Text("Prix salon *") }, suffix = { Text("€") }, singleLine = true,
                                    isError = price.isNotEmpty() && priceCents == null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    marketPrice, { marketPrice = it }, label = { Text("Prix marché") }, suffix = { Text("€") }, singleLine = true,
                                    placeholder = { Text(price.ifBlank { "= salon" }) },
                                    isError = marketPrice.isNotEmpty() && Money.parse(marketPrice) == null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                "Le prix appliqué en caisse dépend du type d'événement en cours (Salon ou Marché). " +
                                    "Laisse « Prix marché » vide pour garder le même prix partout.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                cost, { cost = it }, label = { Text("Coût de revient (pour la marge)") }, suffix = { Text("€") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    stock, { stock = it.filter(Char::isDigit) }, label = { Text("Quantité en stock") }, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    lowStock, { lowStock = it.filter(Char::isDigit) }, label = { Text("Alerte si ≤") }, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                                )
                            }
                            Text("Catégorie", style = MaterialTheme.typography.titleSmall)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(categoryId == null, { categoryId = null }, label = { Text("Aucune") })
                                categories.forEach { c ->
                                    FilterChip(
                                        categoryId == c.id, { categoryId = c.id }, label = { Text("${c.emoji} ${c.name}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color(c.color).copy(alpha = 0.35f), selectedContainerColor = Color(c.color),
                                        ),
                                    )
                                }
                            }
                            OutlinedTextField(sku, { sku = it }, label = { Text("Référence (facultatif)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(description, { description = it }, label = { Text("Description / notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    if (twoCols) Row { photo(); Spacer(Modifier.width(20.dp)); Box(Modifier.weight(1f).heightIn(max = 440.dp)) { fields() } }
                    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        photo(); Spacer(Modifier.height(12.dp)); fields()
                    }
                }
                Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isNew) TextButton({ confirmDelete = true }) {
                        if (!compact) {
                            Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text("Supprimer", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onDismiss) { Text("Annuler") }
                    Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
                    Button(
                        enabled = valid,
                        onClick = {
                            onSave(
                                initial.copy(
                                    name = name, sku = sku, description = description, categoryId = categoryId,
                                    priceCents = priceCents ?: 0, costCents = Money.parse(cost) ?: 0,
                                    marketPriceCents = Money.parse(marketPrice)?.takeIf { it > 0 && it != priceCents },
                                    stock = stock.toIntOrNull() ?: 0, lowStock = lowStock.toIntOrNull() ?: 2,
                                    imageName = imageName, active = active,
                                )
                            )
                        },
                    ) { Text("Enregistrer") }
                }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Supprimer « ${initial.name} » ?") },
        text = { Text("Les ventes passées restent dans l'historique. Pour simplement le retirer de la caisse, tu peux plutôt le masquer.") },
        confirmButton = { Button({ onDelete(initial); confirmDelete = false }) { Text("Supprimer") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Annuler") } },
    )
}

// ── Catégories ─────────────────────────────────────────────────────────────
private val EMOJIS = listOf("🍄", "🎄", "🧲", "✨", "🌿", "🦊", "🐝", "🌸", "🧚", "🏡", "🕯️", "🎁", "⭐", "🌙", "🦋", "🐌")

@Composable
private fun CategoriesDialog(categories: List<Category>, vm: AppViewModel, onDismiss: () -> Unit) {
    var edit by remember { mutableStateOf<Category?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catégories") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { c ->
                    Surface(
                        onClick = { edit = c }, shape = MaterialTheme.shapes.medium, color = Color(c.color).copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.emoji, fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(c.name, Modifier.weight(1f))
                            Icon(Icons.Outlined.Edit, null)
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { edit = Category(name = "", color = CATEGORY_COLORS[categories.size % CATEGORY_COLORS.size], emoji = "✨", position = categories.size) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Nouvelle catégorie") }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Fermer") } },
    )

    edit?.let { c ->
        var name by remember(c) { mutableStateOf(c.name) }
        var emoji by remember(c) { mutableStateOf(c.emoji) }
        var color by remember(c) { mutableStateOf(c.color) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (c.id == 0L) "Nouvelle catégorie" else "Modifier la catégorie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Symbole", style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EMOJIS.forEach { e ->
                            Box(
                                Modifier.size(42.dp).clip(CircleShape)
                                    .background(if (e == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                    .clickable { emoji = e },
                                contentAlignment = Alignment.Center,
                            ) { Text(e, fontSize = 22.sp) }
                        }
                    }
                    Text("Couleur", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CATEGORY_COLORS.forEach { col ->
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).background(Color(col))
                                    .border(if (col == color) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    .clickable { color = col },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button({ vm.saveCategory(c.copy(name = name, emoji = emoji, color = color)); edit = null }, enabled = name.isNotBlank()) {
                    Text("Enregistrer")
                }
            },
            dismissButton = {
                Row {
                    if (c.id != 0L) TextButton({ vm.deleteCategory(c.id); edit = null }) {
                        Text("Supprimer", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton({ edit = null }) { Text("Annuler") }
                }
            },
        )
    }
}
