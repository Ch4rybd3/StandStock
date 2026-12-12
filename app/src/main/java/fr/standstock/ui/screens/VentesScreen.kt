package fr.standstock.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import fr.standstock.print.SalesReportPdf
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.standstock.data.Money
import fr.standstock.data.Period
import fr.standstock.data.PayMethod
import fr.standstock.data.Sale
import fr.standstock.data.SaleStatus
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.components.EmptyState
import fr.standstock.ui.components.EventFilter
import fr.standstock.ui.components.PeriodChips
import fr.standstock.ui.components.SalesFilterBar
import fr.standstock.ui.components.ScreenHeader
import fr.standstock.ui.components.isCompact
import fr.standstock.ui.components.fmtDay
import fr.standstock.ui.components.fmtTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VentesScreen(vm: AppViewModel) {
    val sales by vm.filteredSales.collectAsState()
    val filter by vm.filter.collectAsState()
    val events by vm.events.collectAsState()
    var detail by remember { mutableStateOf<Sale?>(null) }
    var reportFile by remember { mutableStateOf<java.io.File?>(null) }
    var generating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(vm::exportCsv)
    }

    val paid = sales.filter { it.status == SaleStatus.PAID }
    val byDay = sales.groupBy { fmtDay(it.createdAt) }
    val eventNames = events.associate { it.id to it.name }
    val compact = isCompact()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ventes", "${paid.size} ventes · ${Money.fmt(paid.sumOf { it.totalCents })}") {
            Button(
                onClick = {
                    generating = true
                    scope.launch {
                        runCatching { vm.buildSalesReport() }
                            .onSuccess { reportFile = it }
                            .onFailure { vm.toast("Rapport impossible : ${it.message}") }
                        generating = false
                    }
                },
                enabled = !generating && (sales.isNotEmpty() || filter.eventId != null),
            ) { Icon(Icons.Outlined.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Rapport PDF") }
            OutlinedButton(
                onClick = {
                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.FRANCE).format(Date())
                    csvLauncher.launch("ventes-standstock-$stamp.csv")
                },
                enabled = sales.isNotEmpty(),
            ) { Icon(Icons.Outlined.FileDownload, null); Spacer(Modifier.width(6.dp)); Text("Exporter (CSV)") }
        }
        SalesFilterBar(
            filter.period, { vm.setFilter(filter.copy(period = it)) },
            // Choisir un marché affiche toutes ses journées (période « Tout »)
            events, filter.eventId, { vm.setFilter(filter.copy(eventId = it, period = if (it != null) Period.ALL else filter.period)) },
        )

        if (sales.isEmpty()) {
            EmptyState("🧾", "Aucune vente sur cette période", "Les ventes encaissées en caisse apparaîtront ici.", Modifier.align(Alignment.CenterHorizontally))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(if (compact) 12.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                byDay.forEach { (day, list) ->
                    item(key = "h-$day") {
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(day, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                            Text(
                                Money.fmt(list.filter { it.status == SaleStatus.PAID }.sumOf { it.totalCents }),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    items(list, key = { it.id }) { s -> SaleRow(s, s.eventId?.let { eventNames[it] }) { detail = s } }
                }
            }
        }
    }

    var receiptFor by remember { mutableStateOf<Sale?>(null) }
    detail?.let { s ->
        SaleDetailDialog(
            s, s.eventId?.let { eventNames[it] }, onDismiss = { detail = null },
            onReceipt = { receiptFor = s; detail = null },
        ) {
            vm.cancelSale(s); detail = null
        }
    }
    receiptFor?.let { s -> ReceiptDialog(s, vm) { receiptFor = null } }

    reportFile?.let { f ->
        val ev = filter.eventId?.let { id -> events.firstOrNull { it.id == id } }
        AlertDialog(
            onDismissRequest = { reportFile = null },
            icon = { Icon(Icons.Outlined.PictureAsPdf, null, tint = MaterialTheme.colorScheme.secondary) },
            title = { Text("Rapport des ventes prêt") },
            text = {
                Text(
                    (ev?.let { "« ${it.name} » sur ${it.durationDays} jour(s)" } ?: filter.period.label) +
                        " — A4 paysage : récapitulatif carte / espèces par journée, puis le détail de chaque jour.",
                )
            },
            confirmButton = {
                Row {
                    TextButton({ SalesReportPdf.share(context, f); reportFile = null }) {
                        Icon(Icons.Outlined.Share, null); Spacer(Modifier.width(4.dp)); Text("Envoyer")
                    }
                    Button({ SalesReportPdf.print(context, f); reportFile = null }) {
                        Icon(Icons.Outlined.Print, null); Spacer(Modifier.width(4.dp)); Text("Imprimer")
                    }
                }
            },
            dismissButton = { TextButton({ reportFile = null }) { Text("Fermer") } },
        )
    }
}

private fun methodIcon(m: PayMethod) = when (m) {
    PayMethod.CARD -> Icons.Outlined.CreditCard
    PayMethod.CASH -> Icons.Outlined.Payments
    PayMethod.OTHER -> Icons.Outlined.AccountBalanceWallet
}

@Composable
private fun SaleRow(s: Sale, eventName: String?, onClick: () -> Unit) {
    val cancelled = s.status == SaleStatus.CANCELLED
    Card(
        onClick = onClick, shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().alpha(if (cancelled) 0.55f else 1f),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(
                    if (s.method == PayMethod.CARD) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(methodIcon(s.method), null) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    s.items.joinToString(", ") { if (it.qty > 1) "${it.qty}× ${it.name}" else it.name },
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(fmtTime(s.createdAt), s.method.label, eventName, if (cancelled) "ANNULÉE" else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                Money.fmt(s.totalCents), style = MaterialTheme.typography.titleMedium,
                textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            )
        }
    }
}

@Composable
private fun SaleDetailDialog(s: Sale, eventName: String?, onDismiss: () -> Unit, onReceipt: () -> Unit, onCancelSale: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(methodIcon(s.method), null) },
        title = { Text("Vente n° ${s.id}") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text("${fmtDay(s.createdAt)} à ${fmtTime(s.createdAt)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (eventName != null) Text("Marché : $eventName", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                s.items.forEach { i ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text("${i.qty} × ${i.name}", Modifier.weight(1f))
                        Text(Money.fmt(i.lineTotal))
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                if (s.discountCents > 0) Row { Text("Remise", Modifier.weight(1f)); Text("- " + Money.fmt(s.discountCents)) }
                Row {
                    Text("Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(Money.fmt(s.totalCents), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text("Paiement : ${s.method.label} · ${s.status.label}")
                if (s.txCode != null) Text("Code transaction SumUp : ${s.txCode}", style = MaterialTheme.typography.bodySmall)
                if (s.status == SaleStatus.PAID && s.method == PayMethod.CARD) {
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Text(
                            "Pour rembourser le client, utilise l'app SumUp (historique des transactions). Ici, l'annulation remet seulement les articles en stock.",
                            Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onReceipt) { Text("Reçu PDF") }
                TextButton(onDismiss) { Text("Fermer") }
            }
        },
        dismissButton = {
            if (s.status == SaleStatus.PAID) TextButton({ confirm = true }) {
                Icon(Icons.Outlined.Undo, null); Spacer(Modifier.width(4.dp)); Text("Annuler")
            }
        },
    )
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Annuler cette vente ?") },
        text = { Text("Les articles seront remis en stock et la vente ne comptera plus dans le bilan.") },
        confirmButton = { Button({ confirm = false; onCancelSale() }) { Text("Oui, annuler") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Non") } },
    )
}
