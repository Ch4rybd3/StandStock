package fr.standstock.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import fr.standstock.data.CartLine
import fr.standstock.data.Category
import fr.standstock.data.Money
import fr.standstock.data.Product
import fr.standstock.data.Tariff
import fr.standstock.data.sortedFor
import fr.standstock.ui.components.SortChip
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.components.EmptyState
import fr.standstock.ui.components.ProductImage
import fr.standstock.ui.components.StockBadge
import fr.standstock.ui.components.findActivity
import fr.standstock.ui.theme.Honey

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaisseScreen(vm: AppViewModel) {
    val products by vm.products.collectAsState()
    val categories by vm.categories.collectAsState()
    val cart by vm.cart.collectAsState()
    val discount by vm.discount.collectAsState()
    val events by vm.events.collectAsState()
    val activeEventId by vm.activeEventId.collectAsState()
    val tariff by vm.activeTariff.collectAsState()

    var query by rememberSaveable { mutableStateOf("") }
    var catFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFree by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showScanner = true
        else vm.toast("Autorise l'accès à la caméra pour scanner les étiquettes")
    }
    val openScanner: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) showScanner = true
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    val sort by vm.caisseSort.collectAsState()
    val sold by vm.soldByProduct.collectAsState()
    val visible = products.filter { p ->
        p.active && (catFilter == null || p.categoryId == catFilter) &&
            (query.isBlank() || p.name.contains(query, true) || p.sku.contains(query, true))
    }.sortedFor(sort, tariff, sold)
    val catById = categories.associateBy { it.id }
    val qtyById = cart.filter { it.productId != null }.associate { it.productId!! to it.qty }
    val activeEvent = events.firstOrNull { it.id == activeEventId }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = maxWidth >= 760.dp
        val compact = maxWidth < 600.dp
        val cartWidth = if (maxWidth >= 1100.dp) 400.dp else 340.dp
        Row(Modifier.fillMaxSize()) {
            // ── Catalogue ──────────────────────────────────────────────────
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val searchField = @Composable { m: Modifier ->
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        placeholder = { Text("Rechercher…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Outlined.Close, null) } },
                        singleLine = true, shape = CircleShape, modifier = m,
                    )
                }
                val titleBlock = @Composable { m: Modifier ->
                    Column(m) {
                        Text(
                            "Caisse", color = MaterialTheme.colorScheme.primary, maxLines = 1,
                            style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Event, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                activeEvent?.name ?: "Aucun marché sélectionné",
                                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = if (tariff == Tariff.MARKET) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "Tarif ${tariff.short}", style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp), maxLines = 1,
                                )
                            }
                        }
                    }
                }
                val scanButton = @Composable {
                    Button(
                        onClick = openScanner,
                        modifier = Modifier.height(if (compact) 48.dp else 56.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, null)
                        Spacer(Modifier.width(8.dp)); Text("Scanner")
                    }
                }
                if (compact) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            titleBlock(Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            scanButton()
                        }
                        Spacer(Modifier.height(8.dp))
                        searchField(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        titleBlock(Modifier.weight(1f))
                        searchField(Modifier.width(260.dp))
                        Spacer(Modifier.width(10.dp))
                        scanButton()
                    }
                }
                CategoryChips(categories, catFilter, sort = { SortChip(sort, vm::setCaisseSort) }) { catFilter = it }

                if (products.none { it.active }) {
                    EmptyState(
                        "🌿", "Aucun article pour l'instant",
                        "Ajoute tes créations dans l'onglet « Articles » pour les vendre ici.",
                        Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(if (compact) 140.dp else 160.dp),
                        contentPadding = PaddingValues(start = if (compact) 12.dp else 20.dp, end = if (compact) 12.dp else 20.dp, top = 8.dp, bottom = if (split) 20.dp else 100.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(visible, key = { it.id }) { p ->
                            ProductTile(p, catById[p.categoryId], qtyById[p.id] ?: 0, tariff) { vm.addToCart(p) }
                        }
                        item(key = "free") { FreeAmountTile { showFree = true } }
                    }
                }
            }

            // ── Panier (tablette) ──────────────────────────────────────────
            if (split) {
                Surface(
                    Modifier.width(cartWidth).fillMaxHeight().padding(12.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                ) {
                    CartPanel(vm, cart, discount)
                }
            }
        }

        // ── Panier (téléphone / petite fenêtre) ────────────────────────────
        if (!split) {
            AnimatedVisibility(cart.isNotEmpty(), Modifier.align(Alignment.BottomCenter).padding(16.dp)) {
                Button(
                    onClick = { showSheet = true },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Icon(Icons.Outlined.ShoppingBasket, null)
                    Spacer(Modifier.width(10.dp))
                    Text("Panier · ${cart.sumOf { it.qty }} art.", Modifier.weight(1f))
                    Text(Money.fmt(vm.total), style = MaterialTheme.typography.titleLarge)
                }
            }
            if (showSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Box(Modifier.fillMaxWidth().height(560.dp)) { CartPanel(vm, cart, discount) { showSheet = false } }
                }
            }
        }
    }

    if (showScanner) ScannerDialog(vm) { showScanner = false }

    if (showFree) FreeAmountDialog(onDismiss = { showFree = false }) { label, cents ->
        vm.addFreeAmount(label, cents); showFree = false
    }
}

@Composable
private fun CategoryChips(categories: List<Category>, selected: Long?, sort: @Composable () -> Unit = {}, onSelect: (Long?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sort()
        FilterChip(
            selected = selected == null, onClick = { onSelect(null) }, label = { Text("✨ Tout") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
        )
        categories.forEach { c ->
            FilterChip(
                selected = selected == c.id, onClick = { onSelect(if (selected == c.id) null else c.id) },
                label = { Text("${c.emoji} ${c.name}") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color(c.color).copy(alpha = 0.35f),
                    selectedContainerColor = Color(c.color),
                ),
            )
        }
    }
}

@Composable
private fun ProductTile(p: Product, category: Category?, inCart: Int, tariff: Tariff, onClick: () -> Unit) {
    val soldOut = p.stock - inCart <= 0
    Card(
        onClick = onClick,
        enabled = !soldOut,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            disabledContainerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.alpha(if (p.isOut) 0.5f else 1f),
    ) {
        Box {
            Column {
                ProductImage(
                    p.imageName, category?.emoji ?: "✨", Color(category?.color ?: 0xFFF1DDF0),
                    Modifier.fillMaxWidth().aspectRatio(1.15f), corner = 0.dp, emojiSize = 48,
                )
                Column(Modifier.padding(12.dp)) {
                    Text(
                        p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.height(40.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Money.fmt(p.priceFor(tariff)), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    StockBadge(p)
                }
            }
            if (inCart > 0) {
                Badge(
                    containerColor = Honey, contentColor = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp),
                ) { Text("$inCart", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun FreeAmountTile(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().aspectRatio(0.78f),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Outlined.Add, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(8.dp))
            Text("Montant libre", style = MaterialTheme.typography.titleSmall)
            Text("article hors catalogue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ── Panneau panier ─────────────────────────────────────────────────────────
@Composable
private fun CartPanel(vm: AppViewModel, cart: List<CartLine>, discount: Long, onPaid: () -> Unit = {}) {
    val activity = LocalContext.current.findActivity()
    var showCash by remember { mutableStateOf(false) }
    var showDiscount by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val subtotal = cart.sumOf { it.lineTotal }
    val total = (subtotal - discount).coerceAtLeast(0)

    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ShoppingBasket, null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(8.dp))
            Text("Panier", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (cart.isNotEmpty()) IconButton({ confirmClear = true }) { Icon(Icons.Outlined.DeleteSweep, "Vider le panier") }
        }
        Spacer(Modifier.height(8.dp))

        if (cart.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🧺", fontSize = 48.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Touche un article\npour l'ajouter", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cart, key = { it.key }) { l -> CartLineRow(l, vm) }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        TotalRow("Sous-total", Money.fmt(subtotal))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { showDiscount = true }, enabled = cart.isNotEmpty(), contentPadding = PaddingValues(0.dp)) {
                Icon(Icons.Outlined.LocalOffer, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (discount > 0) "Remise" else "Ajouter une remise")
            }
            Spacer(Modifier.weight(1f))
            if (discount > 0) Text("- " + Money.fmt(discount), color = MaterialTheme.colorScheme.secondary)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Total", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(Money.fmt(total), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = { activity?.let { vm.startCardPayment(it) }; onPaid() },
            enabled = cart.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = MaterialTheme.shapes.large,
        ) {
            Icon(Icons.Outlined.CreditCard, null)
            Spacer(Modifier.width(10.dp))
            Text("Payer par carte", fontSize = 18.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { showCash = true }, enabled = cart.isNotEmpty(),
                modifier = Modifier.weight(1f).height(54.dp), shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
            ) {
                Icon(Icons.Outlined.Payments, null)
                Spacer(Modifier.width(8.dp))
                Text("Espèces")
            }
            OutlinedButton(
                onClick = { vm.payOther(); onPaid() }, enabled = cart.isNotEmpty(),
                modifier = Modifier.height(54.dp), shape = MaterialTheme.shapes.large,
            ) { Text("Autre") }
        }
    }

    if (showCash) CashDialog(total, onDismiss = { showCash = false }) { received ->
        showCash = false; vm.payCash(received); onPaid()
    }
    if (showDiscount) DiscountDialog(subtotal, discount, onDismiss = { showDiscount = false }) {
        vm.setDiscount(it); showDiscount = false
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Vider le panier ?") },
        confirmButton = { Button({ vm.clearCart(); confirmClear = false }) { Text("Vider") } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Annuler") } },
    )
}

@Composable
private fun CartLineRow(l: CartLine, vm: AppViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${Money.fmt(l.unitPriceCents)} × ${l.qty}  =  ${Money.fmt(l.lineTotal)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton({ vm.changeQty(l.key, -1) }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Remove, "Moins") }
        Text("${l.qty}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(34.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        FilledTonalIconButton({ vm.changeQty(l.key, +1) }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Add, "Plus") }
    }
}

@Composable
private fun ColumnScope.TotalRow(label: String, value: String) {
    Row {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value)
    }
}

// ── Dialogues ─────────────────────────────────────────────────────────────
@Composable
private fun CashDialog(totalCents: Long, onDismiss: () -> Unit, onConfirm: (Long?) -> Unit) {
    var input by remember { mutableStateOf("") }
    val received = Money.parse(input)
    val quick = listOf(totalCents, 500L, 1000L, 2000L, 5000L).filter { it >= totalCents }.distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Payments, null, tint = MaterialTheme.colorScheme.tertiary) },
        title = { Text("Paiement en espèces") },
        text = {
            Column {
                Text("À encaisser", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.fmt(totalCents), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("Montant reçu (facultatif)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.forEach { q ->
                        FilterChip(
                            selected = received == q, onClick = { input = Money.toInput(q) },
                            label = { Text(if (q == totalCents) "Compte juste" else Money.short(q)) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    input, { input = it }, label = { Text("Reçu") }, suffix = { Text("€") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (received != null && received >= totalCents) {
                    Spacer(Modifier.height(12.dp))
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("À rendre", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(Money.fmt(received - totalCents), style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                } else if (received != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Il manque ${Money.fmt(totalCents - received)}", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(received) },
                enabled = received == null || received >= totalCents,
            ) { Text("Encaisser") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscountDialog(subtotal: Long, current: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var percent by remember { mutableStateOf(current == 0L) }
    var roundUp by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf(if (current > 0) Money.toInput(current) else "") }
    val value: Long? = if (percent) {
        input.replace(",", ".").toDoubleOrNull()?.takeIf { it in 0.0..100.0 }?.let { pct ->
            val discounted = subtotal * (100.0 - pct) / 100.0
            // Arrondi du TOTAL à l'euro supérieur (ex. 47,30 € → 48,00 €)
            val newTotal = if (roundUp) (kotlin.math.ceil(discounted / 100.0) * 100).toLong() else kotlin.math.round(discounted).toLong()
            (subtotal - newTotal.coerceAtMost(subtotal)).coerceAtLeast(0)
        }
    } else Money.parse(input)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.LocalOffer, null, tint = MaterialTheme.colorScheme.secondary) },
        title = { Text("Remise") },
        text = {
            Column {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(!percent, { percent = false; input = "" }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("En euros") }
                    SegmentedButton(percent, { percent = true; input = "" }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("En %") }
                }
                Spacer(Modifier.height(12.dp))
                if (percent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("5", "10", "15", "20").forEach { p ->
                            FilterChip(input == p, { input = p }, label = { Text("$p %") })
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(roundUp, { roundUp = it })
                        Text("Arrondir le total à l'euro supérieur")
                    }
                    Spacer(Modifier.height(4.dp))
                }
                OutlinedTextField(
                    input, { input = it }, singleLine = true,
                    label = { Text(if (percent) "Pourcentage" else "Montant") },
                    suffix = { Text(if (percent) "%" else "€") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (value != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Remise : ${Money.fmt(value)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Nouveau total : ${Money.fmt((subtotal - value).coerceAtLeast(0))}", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = { Button({ onConfirm(value ?: 0) }) { Text("Appliquer") } },
        dismissButton = {
            Row {
                if (current > 0) TextButton({ onConfirm(0) }) { Text("Retirer") }
                TextButton(onDismiss) { Text("Annuler") }
            }
        },
    )
}

@Composable
private fun FreeAmountDialog(onDismiss: () -> Unit, onConfirm: (String, Long) -> Unit) {
    var label by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val cents = Money.parse(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Montant libre") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(label, { label = it }, label = { Text("Libellé (facultatif)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    amount, { amount = it }, label = { Text("Prix") }, suffix = { Text("€") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { Button({ cents?.let { onConfirm(label, it) } }, enabled = (cents ?: 0) > 0) { Text("Ajouter") } },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}
