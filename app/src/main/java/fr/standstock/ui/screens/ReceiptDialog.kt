package fr.standstock.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.standstock.data.Money
import fr.standstock.data.Sale
import fr.standstock.print.DocType
import fr.standstock.print.ReceiptOptions
import fr.standstock.print.ReceiptPdf
import fr.standstock.ui.AppViewModel
import kotlinx.coroutines.launch

/** Choix du document (reçu / facture), du client et des certificats, puis partage du PDF. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDialog(sale: Sale, vm: AppViewModel, onDismiss: () -> Unit) {
    val shop by vm.shopInfo.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(DocType.RECEIPT) }
    var customer by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var certified by remember { mutableStateOf(setOf<Long>()) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Outlined.PictureAsPdf, null, tint = MaterialTheme.colorScheme.secondary) },
        title = { Text("Reçu / facture PDF") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Vente n° ${ReceiptPdf.number(sale)} · ${Money.fmt(sale.totalCents)}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (shop.shopName.isBlank() && shop.makerName.isBlank()) {
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Text(
                            "Astuce : renseigne le nom de la boutique, l'adresse et le SIRET dans Réglages → Ma boutique pour qu'ils apparaissent sur le PDF.",
                            Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    DocType.entries.forEachIndexed { i, t ->
                        SegmentedButton(type == t, { type = t }, SegmentedButtonDefaults.itemShape(i, DocType.entries.size)) {
                            Text(if (t == DocType.RECEIPT) "Reçu" else "Facture")
                        }
                    }
                }
                OutlinedTextField(
                    customer, { customer = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (type == DocType.INVOICE) "Nom du client" else "Nom du client (facultatif)") },
                )
                OutlinedTextField(
                    contact, { contact = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("E-mail ou téléphone (facultatif)") },
                )

                Text("Certificat d'authenticité", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Une page par pièce cochée, avec sa photo, sa description et ta signature.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                sale.items.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(item.id in certified, { on -> certified = if (on) certified + item.id else certified - item.id })
                        Text(
                            "${item.name}  ·  ${Money.fmt(item.unitPriceCents)}", Modifier.weight(1f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    val options = ReceiptOptions(type, customer.trim(), contact.trim(), certified)
                    scope.launch {
                        runCatching {
                            val file = vm.buildReceipt(sale, options)
                            ReceiptPdf.share(context, file, sale, shop, options)
                        }.onFailure { vm.toast("PDF impossible : ${it.message}") }
                        busy = false
                        onDismiss()
                    }
                },
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Send, null)
                Spacer(Modifier.width(8.dp))
                Text("Créer et envoyer")
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("Annuler") } },
    )
}
