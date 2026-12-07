package fr.standstock.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fr.standstock.data.MarketEvent
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.components.ScreenHeader
import fr.standstock.ui.components.isCompact
import fr.standstock.ui.components.SectionCard
import fr.standstock.ui.components.findActivity
import fr.standstock.ui.components.fmtDate
import fr.standstock.ui.components.fmtDay
import fr.standstock.ui.components.fmtTime
import fr.standstock.ui.theme.StockOk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReglagesScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Réglages")
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = if (isCompact()) 12.dp else 20.dp)) {
            if (maxWidth >= 900.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        EventsSection(vm); SumUpSection(vm)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        BackupSection(vm); CatalogSection(vm); AboutSection()
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    EventsSection(vm); SumUpSection(vm); BackupSection(vm); CatalogSection(vm); AboutSection()
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ── Marchés ───────────────────────────────────────────────────────────────
@Composable
private fun EventsSection(vm: AppViewModel) {
    val events by vm.events.collectAsState()
    val activeId by vm.activeEventId.collectAsState()
    var editing by remember { mutableStateOf<MarketEvent?>(null) }
    var deleting by remember { mutableStateOf<MarketEvent?>(null) }

    SectionCard("Marché en cours", Modifier.fillMaxWidth(), icon = Icons.Outlined.Storefront) {
        Text(
            "Les ventes sont rattachées au marché sélectionné, pour comparer tes salons dans le bilan.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(activeId == null, { vm.setActiveEvent(null) })
            Text("Aucun (vente hors marché)")
        }
        events.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(activeId == e.id, { vm.setActiveEvent(e.id) })
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        listOf(fmtDate(e.date), e.location).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton({ editing = e }) { Icon(Icons.Outlined.Edit, "Modifier") }
                IconButton({ deleting = e }) { Icon(Icons.Outlined.Delete, "Supprimer") }
            }
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton({ editing = MarketEvent(name = "") }) {
            Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Nouveau marché")
        }
    }

    editing?.let { e ->
        var name by remember(e) { mutableStateOf(e.name) }
        var location by remember(e) { mutableStateOf(e.location) }
        var notes by remember(e) { mutableStateOf(e.notes) }
        var daysOffset by remember(e) { mutableStateOf(0) }
        val date = if (e.id == 0L) System.currentTimeMillis() + daysOffset * 86_400_000L else e.date
        AlertDialog(
            onDismissRequest = { editing = null },
            icon = { Icon(Icons.Outlined.Event, null) },
            title = { Text(if (e.id == 0L) "Nouveau marché" else "Modifier le marché") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nom (ex. Marché de Noël de Colmar)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("Lieu") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (e.id == 0L) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Aujourd'hui", 1 to "Demain", 7 to "Dans 7 j").forEach { (d, l) ->
                                androidx.compose.material3.FilterChip(daysOffset == d, { daysOffset = d }, label = { Text(l) })
                            }
                        }
                    }
                    Text("Date : ${fmtDay(date)}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes (emplacement, prix du stand…)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    { vm.saveEvent(e.copy(name = name, location = location, notes = notes, date = date), makeActive = e.id == 0L); editing = null },
                    enabled = name.isNotBlank(),
                ) { Text(if (e.id == 0L) "Créer et sélectionner" else "Enregistrer") }
            },
            dismissButton = { TextButton({ editing = null }) { Text("Annuler") } },
        )
    }
    deleting?.let { e ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Supprimer « ${e.name} » ?") },
            text = { Text("Les ventes de ce marché sont conservées mais ne lui seront plus rattachées.") },
            confirmButton = { Button({ vm.deleteEvent(e.id); deleting = null }) { Text("Supprimer") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Annuler") } },
        )
    }
}

// ── SumUp ─────────────────────────────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SumUpSection(vm: AppViewModel) {
    val state by vm.sumup.collectAsState()
    val activity = LocalContext.current.findActivity()
    var key by remember(state.affiliateKey) { mutableStateOf(state.affiliateKey) }
    var showKey by remember { mutableStateOf(false) }

    SectionCard("Paiement carte (SumUp)", Modifier.fillMaxWidth(), icon = Icons.Outlined.CreditCard) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (state.loggedIn) StockOk.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (state.loggedIn) Icons.Outlined.CheckCircle else Icons.Outlined.CreditCard, null,
                    tint = if (state.loggedIn) StockOk else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (state.loggedIn) "Compte connecté" + (state.merchantCode?.let { " ($it)" } ?: "")
                    else "Aucun compte SumUp connecté",
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mode démo", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Simule le terminal pour s'entraîner, sans vrai paiement.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(state.demoMode, vm::setDemoMode)
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        OutlinedTextField(
            key, { key = it }, label = { Text("Clé affiliée SumUp") }, singleLine = true,
            placeholder = { Text("sup_afk_…") },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton({ showKey = !showKey }) {
                    Icon(if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (key != state.affiliateKey) {
            TextButton({ vm.setAffiliateKey(key) }) { Text("Enregistrer la clé") }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (!state.loggedIn) {
                Button({ vm.setAffiliateKey(key); activity?.let(vm::sumUpLogin) }, enabled = key.isNotBlank()) {
                    Icon(Icons.Outlined.Login, null); Spacer(Modifier.width(6.dp)); Text("Se connecter")
                }
            } else {
                FilledTonalButton({ activity?.let(vm::openCardReader) }) {
                    Icon(Icons.Outlined.Bluetooth, null); Spacer(Modifier.width(6.dp)); Text("Terminal")
                }
                OutlinedButton(vm::prepareReader) { Text("Réveiller") }
                TextButton(vm::sumUpLogout) {
                    Icon(Icons.Outlined.Logout, null); Spacer(Modifier.width(6.dp)); Text("Déconnecter")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "La clé affiliée se crée sur me.sumup.com → Paramètres développeur, avec l'identifiant d'application « fr.standstock ». " +
                "Le terminal (Solo, Air, Solo Lite…) s'appaire ensuite via le bouton « Terminal ».",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ── Sauvegarde ────────────────────────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupSection(vm: AppViewModel) {
    val last by vm.lastBackupAt.collectAsState()
    var pendingRestore by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::exportBackup)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestore = uri
    }

    SectionCard("Sauvegarde", Modifier.fillMaxWidth(), icon = Icons.Outlined.Backup) {
        Text(
            "Tout reste sur la tablette. Pense à faire une sauvegarde après chaque marché " +
                "(sur une clé USB, Google Drive, ou envoyée par e‑mail).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (last > 0) "Dernière sauvegarde : ${fmtDay(last)} à ${fmtTime(last)}" else "Aucune sauvegarde pour l'instant",
            style = MaterialTheme.typography.titleSmall,
            color = if (last == 0L || System.currentTimeMillis() - last > 7 * 86_400_000L) MaterialTheme.colorScheme.tertiary else StockOk,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                val stamp = SimpleDateFormat("yyyy-MM-dd_HH'h'mm", Locale.FRANCE).format(Date())
                exportLauncher.launch("standstock-sauvegarde-$stamp.zip")
            }) { Icon(Icons.Outlined.Backup, null); Spacer(Modifier.width(6.dp)); Text("Sauvegarder") }
            OutlinedButton({ restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) {
                Icon(Icons.Outlined.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restaurer")
            }
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            icon = { Icon(Icons.Outlined.Restore, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Restaurer cette sauvegarde ?") },
            text = { Text("Toutes les données actuelles (articles, ventes, marchés, photos) seront remplacées par celles du fichier.") },
            confirmButton = { Button({ vm.restoreBackup(uri); pendingRestore = null }) { Text("Remplacer mes données") } },
            dismissButton = { TextButton({ pendingRestore = null }) { Text("Annuler") } },
        )
    }
}

// ── Catalogue externe ─────────────────────────────────────────────────────
@Composable
private fun CatalogSection(vm: AppViewModel) {
    var updateStock by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importCatalog(it, updateStock) }
    }
    SectionCard("Catalogue externe", Modifier.fillMaxWidth(), icon = Icons.Outlined.CloudDownload) {
        Text(
            "Importe un catalogue (fichier JSON exporté depuis ton site, par exemple). Les articles existants sont " +
                "mis à jour (par référence ou nom), les nouveaux sont créés. La synchronisation directe avec le site viendra plus tard.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(updateStock, { updateStock = it })
            Text("Écraser aussi les quantités en stock")
        }
        OutlinedButton({ launcher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
            Icon(Icons.Outlined.CloudDownload, null); Spacer(Modifier.width(6.dp)); Text("Importer un catalogue")
        }
    }
}

@Composable
private fun AboutSection() {
    SectionCard("À propos", Modifier.fillMaxWidth()) {
        Text("StandStock 1.0 — caisse & stock pour stands de créateurs 🍄")
        Text(
            "Fonctionne entièrement hors ligne ; seul le paiement carte passe par SumUp.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
