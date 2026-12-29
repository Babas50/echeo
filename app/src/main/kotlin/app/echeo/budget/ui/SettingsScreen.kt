package app.echeo.budget.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.echeo.budget.AppModel
import app.echeo.budget.BuildConfig
import app.echeo.budget.Budget
import app.echeo.budget.Category
import app.echeo.budget.Codec
import app.echeo.budget.Engine
import app.echeo.budget.Kind
import app.echeo.budget.MainActivity
import app.echeo.budget.OTHER_CHARGE
import app.echeo.budget.OTHER_INCOME
import app.echeo.budget.ThemeMode
import app.echeo.budget.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

private fun InputStream.readLimited(max: Int = 5_000_000): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        require(out.size() + n <= max) { "Fichier trop volumineux." }
        out.write(buffer, 0, n)
    }
    return out.toString("UTF-8")
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Panel {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(model: AppModel, onLockChanged: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        ScreenTitle("Réglages")
        Section("Apparence") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m -> FilterChip(model.theme == m, { model.chooseTheme(m) }, { Text(m.label) }) }
            }
            Muted("Couleur d'accent")
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                accents.forEachIndexed { i, a ->
                    Box(
                        Modifier.size(44.dp)
                            .border(2.dp, if (model.accent == i) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                            .padding(5.dp)
                            .background(a.light, CircleShape)
                            .clickable { model.chooseAccent(i) }
                            .semantics { contentDescription = "Accent ${a.name}" },
                    )
                }
            }
        }
        CategoriesSection(model)
        SecuritySection(model, onLockChanged)
        BackupSection(model)
        UpdateSection()
        Section("Version ${BuildConfig.VERSION_NAME}") {
            val history = remember {
                runCatching { context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() } }
                    .getOrDefault("Historique indisponible.")
            }
            var open by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { open = !open }) { Text(if (open) "Notes de version ▴" else "Notes de version ▾") }
            if (open) {
                history.lines().filter { it.isNotBlank() }.forEach { line ->
                    if (line.startsWith("## ")) {
                        Text(line.removePrefix("## "), fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        Muted(line.replaceFirst("- ", "• "))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesSection(model: AppModel) {
    var open by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pair<Kind, Category?>?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    Section("Catégories") {
        TextButton(onClick = { open = !open }) { Text(if (open) "Masquer" else "Gérer les catégories") }
        if (open) {
            listOf(Kind.CHARGE to "Charges", Kind.REVENU to "Revenus").forEach { (kind, title) ->
                Muted(title)
                model.budget.categories.filter { it.kind == kind }.forEach { c ->
                    val fixed = c.id == OTHER_CHARGE || c.id == OTHER_INCOME
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(LocalExtra.current.category(c.color))
                        Text(c.name, Modifier.weight(1f).padding(start = 10.dp))
                        TextButton(onClick = { editing = kind to c }) { Text("Modifier") }
                        if (!fixed) TextButton(onClick = { deleting = c }) { Text("Supprimer") }
                    }
                }
                TextButton(onClick = { editing = kind to null }) { Text("+ Ajouter") }
            }
        }
    }
    editing?.let { (kind, category) -> CategoryDialog(model, kind, category, onSaved = {}, onDismiss = { editing = null }) }
    deleting?.let { c ->
        Confirm(
            "Supprimer « ${c.name} » ?",
            "Ses opérations passeront dans « Autre ».",
            "Supprimer",
            onConfirm = { model.update(Engine.deleteCategory(model.budget, c.id)) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun SecuritySection(model: AppModel, onLockChanged: () -> Unit) {
    val activity = LocalContext.current as MainActivity
    var hasPin by remember { mutableStateOf(model.settings.hasPin) }
    var biometric by remember { mutableStateOf(model.settings.biometric) }
    var choosing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }

    Section("Verrouillage") {
        if (!hasPin) {
            Muted("Désactivé.")
            TextButton(onClick = { choosing = true }) { Text("Définir un code") }
        } else {
            Muted("Un code protège l'ouverture de l'application.")
            if (activity.fingerprintAvailable()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Déverrouiller par empreinte", Modifier.weight(1f))
                    Switch(biometric, { biometric = it; model.settings.biometric = it })
                }
            }
            SpacedRow {
                TextButton(onClick = { choosing = true }) { Text("Changer le code") }
                TextButton(onClick = { removing = true }) { Text("Désactiver") }
            }
        }
    }
    if (choosing) {
        var first by remember { mutableStateOf("") }
        var second by remember { mutableStateOf("") }
        val valid = first.length in 4..8 && first.all { it.isDigit() } && first == second
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Code de 4 à 8 chiffres") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PinField("Code", first) { first = it }
                    PinField("Confirmation", second) { second = it }
                    Muted("Un code oublié oblige à réinstaller l'application et à importer une sauvegarde.")
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    model.settings.setPin(first)
                    hasPin = true
                    choosing = false
                    onLockChanged()
                }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { choosing = false }) { Text("Annuler") } },
        )
    }
    if (removing) {
        Confirm(
            "Désactiver le verrouillage ?",
            "Toute personne ayant votre téléphone déverrouillé pourra lire votre budget.",
            "Désactiver",
            onConfirm = { model.settings.removePin(); hasPin = false; biometric = false; onLockChanged() },
            onDismiss = { removing = false },
        )
    }
}

@Composable
private fun BackupSection(model: AppModel) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Budget?>(null) }
    var erasing by remember { mutableStateOf(false) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        model.message = try {
            context.contentResolver.openOutputStream(uri, "wt")!!.use {
                it.write(Codec.encode(model.budget).toByteArray(Charsets.UTF_8))
            }
            "Sauvegarde enregistrée."
        } catch (e: Exception) {
            "Export impossible : ${e.message}"
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            pending = Codec.decode(context.contentResolver.openInputStream(uri)!!.use { it.readLimited() })
        } catch (e: Exception) {
            model.message = "Ce fichier n'a pas pu être importé. ${e.message.orEmpty()}"
        }
    }

    Section("Sauvegarde") {
        Muted("Le fichier exporté n'est pas chiffré : conservez-le en lieu sûr.")
        SpacedRow {
            TextButton(onClick = { model.pickingFile = true; export.launch("echeo-sauvegarde-${LocalDate.now()}.json") }) { Text("Exporter") }
            TextButton(onClick = { model.pickingFile = true; import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) { Text("Importer") }
        }
        TextButton(onClick = { erasing = true }) { Text("Tout effacer", color = LocalExtra.current.charge) }
    }
    if (erasing) {
        Confirm(
            "Tout effacer ?",
            "Le solde, les opérations et les catégories personnalisées seront définitivement supprimés.",
            "Effacer",
            onConfirm = { model.eraseAll() },
            onDismiss = { erasing = false },
        )
    }
    pending?.let { imported ->
        Confirm(
            "Remplacer les données ?",
            "Les données actuelles seront remplacées par la sauvegarde (${imported.recurrings.size} opérations fixes).",
            "Remplacer",
            onConfirm = { model.replaceAll(imported); model.message = "Sauvegarde importée." },
            onDismiss = { pending = null },
        )
    }
}

@Composable
private fun UpdateSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var release by remember { mutableStateOf<Updater.Release?>(null) }

    fun run(work: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                work()
            } catch (e: Exception) {
                status = "Échec : ${e.message ?: "connexion impossible"}"
            } finally {
                busy = false
            }
        }
    }

    Section("Mise à jour") {
        if (!Updater.enabled) {
            Muted("La mise à jour intégrée sera active dès que le dépôt de publication sera créé.")
            return@Section
        }
        Muted("Seul moment où l'application utilise internet. Aucune donnée n'est envoyée.")
        if (status.isNotEmpty()) Text(status)
        val found = release
        if (found == null) {
            TextButton(enabled = !busy, onClick = {
                run {
                    status = "Recherche…"
                    release = withContext(Dispatchers.IO) { Updater.check() }
                    status = release?.let { "Version ${it.version} disponible." } ?: "Vous avez la dernière version."
                }
            }) { Text("Vérifier les mises à jour") }
        } else {
            if (found.notes.isNotBlank()) Muted(found.notes)
            TextButton(enabled = !busy, onClick = {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    status = "Autorisez l'installation pour Échéo, puis appuyez de nouveau."
                    context.startActivity(
                        Intent(SystemSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                    )
                } else {
                    run {
                        status = "Téléchargement…"
                        withContext(Dispatchers.IO) { Updater.install(context, Updater.download(context, found)) }
                        status = "Confirmez l'installation."
                    }
                }
            }) { Text("Télécharger et installer") }
        }
    }
}
