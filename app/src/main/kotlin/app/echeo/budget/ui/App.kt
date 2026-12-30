package app.echeo.budget.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.echeo.budget.AppModel
import app.echeo.budget.MainActivity
import kotlinx.coroutines.delay

private enum class Tab(val label: String) { MOIS("Mois"), ECHEANCES("Échéances"), BILAN("Bilan"), REGLAGES("Réglages") }

@Composable
fun App(model: AppModel, onBiometric: () -> Unit, onLockChanged: () -> Unit) {
    EcheoTheme(model.theme, model.accent) { dark ->
        val view = LocalView.current
        LaunchedEffect(dark) {
            val window = (view.context as MainActivity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (model.locked) LockScreen(model, onBiometric) else Main(model, onLockChanged)
        }
    }
}

@Composable
private fun Main(model: AppModel, onLockChanged: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.MOIS) }
    var form by remember { mutableStateOf<Form?>(null) }

    BackHandler(enabled = tab != Tab.MOIS) { tab = Tab.MOIS }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            model.message?.let { text ->
                Snackbar(
                    Modifier.padding(12.dp),
                    action = { TextButton(onClick = { model.message = null }) { Text("OK") } },
                ) { Text(text) }
            }
        },
        bottomBar = {
            BottomAppBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                actions = {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = {
                                Icon(
                                    when (t) {
                                        Tab.MOIS -> Icons.Filled.DateRange
                                        Tab.ECHEANCES -> Icons.Filled.Refresh
                                        Tab.BILAN -> Icons.Filled.Info
                                        Tab.REGLAGES -> Icons.Filled.Settings
                                    },
                                    null,
                                )
                            },
                            label = { Text(t.label, fontSize = 11.sp, maxLines = 1) },
                        )
                    }
                },
                // L'ajout se fait depuis « Échéances » ; l'accueil reste dégagé.
                floatingActionButton = if (tab != Tab.ECHEANCES) null else {
                    {
                        FloatingActionButton(
                            onClick = { form = Form.New },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Icon(Icons.Filled.Add, "Ajouter une opération") }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.MOIS -> MonthScreen(model) { form = Form.EditOperation(it) }
                Tab.ECHEANCES -> ScheduleScreen(
                    model,
                    onEdit = { form = Form.EditRecurring(it) },
                    onEditOperation = { form = Form.EditOperation(it) },
                )
                Tab.BILAN -> SummaryScreen(model)
                Tab.REGLAGES -> SettingsScreen(model, onLockChanged)
            }
        }
    }
    form?.let { FormSheet(model, it) { form = null } }
}

@Composable
fun PinField(label: String, value: String, onChange: (String) -> Unit) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(8)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}

@Composable
private fun LockScreen(model: AppModel, onBiometric: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (model.settings.biometric) {
            delay(300)
            onBiometric()
        }
    }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Échéo", fontSize = 28.sp)
        PinField("Code", pin) { pin = it; error = "" }
        if (error.isNotEmpty()) Text(error, color = LocalExtra.current.charge)
        Button(onClick = {
            if (model.settings.checkPin(pin)) {
                model.locked = false
            } else {
                val wait = model.settings.blockedForMillis
                error = if (wait > 0) "Trop d'essais. Attendez ${wait / 1000 + 1} secondes." else "Code incorrect."
                pin = ""
            }
        }) { Text("Déverrouiller") }
        if (model.settings.biometric) TextButton(onClick = onBiometric) { Text("Utiliser l'empreinte") }
    }
}
