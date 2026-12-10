package fr.standstock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.standstock.data.Money
import fr.standstock.data.PayMethod
import fr.standstock.ui.components.FairyBackground
import fr.standstock.ui.screens.ArticlesScreen
import fr.standstock.ui.screens.CaisseScreen
import fr.standstock.ui.screens.DashboardScreen
import fr.standstock.ui.screens.ReceiptDialog
import fr.standstock.ui.screens.ReglagesScreen
import fr.standstock.ui.screens.VentesScreen
import fr.standstock.ui.theme.Forest
import fr.standstock.ui.theme.Sage
import kotlinx.coroutines.delay

enum class Dest(val label: String, val icon: ImageVector) {
    CAISSE("Caisse", Icons.Outlined.PointOfSale),
    ARTICLES("Articles", Icons.Outlined.Inventory2),
    VENTES("Ventes", Icons.Outlined.Receipt),
    STATS("Bilan", Icons.Outlined.Insights),
    REGLAGES("Réglages", Icons.Outlined.Settings),
}

@Composable
fun StandStockRoot(vm: AppViewModel) {
    var dest by rememberSaveable { mutableStateOf(Dest.CAISSE) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    FairyBackground {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val wide = maxWidth >= 600.dp
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        header = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 12.dp)) {
                                Box(
                                    Modifier.size(52.dp).clip(CircleShape).background(Sage),
                                    contentAlignment = Alignment.Center,
                                ) { Text("🍄", fontSize = 26.sp) }
                                Spacer(Modifier.height(4.dp))
                                Text("StandStock", style = MaterialTheme.typography.labelMedium, color = Forest)
                            }
                        },
                    ) {
                        Spacer(Modifier.weight(1f))
                        Dest.entries.forEach { d ->
                            NavigationRailItem(
                                selected = dest == d,
                                onClick = { dest = d },
                                icon = { Icon(d.icon, null) },
                                label = { Text(d.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Scaffold(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbar) },
                        contentWindowInsets = WindowInsets(0),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) { pad ->
                        Box(Modifier.padding(pad).fillMaxSize()) { DestContent(dest, vm, wide) }
                    }
                }
            } else {
                Scaffold(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbar) },
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            Dest.entries.forEach { d ->
                                NavigationBarItem(
                                    selected = dest == d, onClick = { dest = d },
                                    icon = { Icon(d.icon, null) }, label = { Text(d.label) },
                                )
                            }
                        }
                    },
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) { DestContent(dest, vm, wide) }
                }
            }
        }
    }

    PaymentDialogs(vm)
}

@Composable
private fun DestContent(dest: Dest, vm: AppViewModel, wide: Boolean) {
    when (dest) {
        Dest.CAISSE -> CaisseScreen(vm)
        Dest.ARTICLES -> ArticlesScreen(vm)
        Dest.VENTES -> VentesScreen(vm)
        Dest.STATS -> DashboardScreen(vm)
        Dest.REGLAGES -> ReglagesScreen(vm)
    }
}

@Composable
private fun PaymentDialogs(vm: AppViewModel) {
    val done by vm.saleDone.collectAsState()
    val unknown by vm.unknownPayment.collectAsState()
    val demo by vm.demoCheckout.collectAsState()
    var receiptSale by remember { mutableStateOf<fr.standstock.data.Sale?>(null) }
    val scope = rememberCoroutineScope()

    receiptSale?.let { s -> ReceiptDialog(s, vm) { receiptSale = null } }

    done?.let { d ->
        LaunchedEffect(d) { delay(if (d.changeCents != null && d.changeCents > 0) 10000 else 6000); vm.dismissSaleDone() }
        AlertDialog(
            onDismissRequest = vm::dismissSaleDone,
            icon = { Icon(Icons.Outlined.CheckCircle, null, tint = Forest, modifier = Modifier.size(56.dp)) },
            title = { Text("Merci ! ✨", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        Money.fmt(d.totalCents), style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        when (d.method) {
                            PayMethod.CARD -> "Paiement carte accepté — stock mis à jour"
                            PayMethod.CASH -> "Payé en espèces — stock mis à jour"
                            PayMethod.OTHER -> "Vente enregistrée — stock mis à jour"
                        },
                        textAlign = TextAlign.Center,
                    )
                    if (d.changeCents != null && d.changeCents > 0) {
                        Spacer(Modifier.height(16.dp))
                        Text("À rendre", style = MaterialTheme.typography.titleMedium)
                        Text(Money.fmt(d.changeCents), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            },
            confirmButton = { Button(onClick = vm::dismissSaleDone) { Text("Vente suivante") } },
            dismissButton = {
                if (d.saleId != null) OutlinedButton(onClick = {
                    vm.dismissSaleDone()
                    scope.launch { receiptSale = vm.loadSale(d.saleId) }
                }) { Text("Envoyer un reçu") }
            },
        )
    }

    unknown?.let {
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Outlined.HelpOutline, null, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text("Paiement incertain") },
            text = {
                Text(
                    "SumUp n'a pas pu confirmer le paiement (connexion perdue ?).\n\n" +
                        "Ouvre l'app SumUp ou regarde le terminal : la transaction apparaît‑elle comme réussie ?"
                )
            },
            confirmButton = { Button(onClick = { vm.resolveUnknownPayment(true) }) { Text("Oui, c'est payé") } },
            dismissButton = { OutlinedButton(onClick = { vm.resolveUnknownPayment(false) }) { Text("Non, pas payé") } },
        )
    }

    demo?.let { amount ->
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Outlined.CreditCard, null, tint = MaterialTheme.colorScheme.secondary) },
            title = { Text("Terminal simulé") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("Mode démo : aucun vrai paiement n'est effectué.", textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(Money.fmt(amount), style = MaterialTheme.typography.displaySmall)
                }
            },
            confirmButton = {
                Button(onClick = { vm.finishDemo(true) }) { Text("Simuler un paiement réussi") }
            },
            dismissButton = {
                TextButton(
                    onClick = { vm.finishDemo(false) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Simuler un refus") }
            },
        )
    }
}
