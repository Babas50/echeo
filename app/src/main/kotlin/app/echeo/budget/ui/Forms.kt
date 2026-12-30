package app.echeo.budget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.echeo.budget.AppModel
import app.echeo.budget.Category
import app.echeo.budget.Engine
import app.echeo.budget.Frequency
import app.echeo.budget.Kind
import app.echeo.budget.Money
import app.echeo.budget.Operation
import app.echeo.budget.Recurring
import app.echeo.budget.parseDate
import app.echeo.budget.short
import app.echeo.budget.title
import java.time.LocalDate
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

sealed interface Form {
    data object New : Form
    data class EditOperation(val op: Operation) : Form
    data class EditRecurring(val recurring: Recurring) : Form
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    error: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Date saisie au clavier ou choisie dans un calendrier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit, error: Boolean) {
    var picking by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter { it.isDigit() || it == '/' }.take(10)) },
        label = { Text(label) },
        placeholder = { Text("jj/mm/aaaa") },
        singleLine = true,
        isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            IconButton(onClick = { picking = true }) { Icon(Icons.Filled.DateRange, "Ouvrir le calendrier") }
        },
        supportingText = { Text("jj/mm/aaaa, ou le calendrier") },
        modifier = Modifier.fillMaxWidth(),
    )
    if (picking) {
        // Le calendrier de Material travaille en millisecondes à minuit UTC.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = parseDate(value)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().short())
                    }
                    picking = false
                }) { Text("Choisir") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Annuler") } },
        ) {
            DatePicker(state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormSheet(model: AppModel, form: Form, onClose: () -> Unit) {
    val op = (form as? Form.EditOperation)?.op
    val recurring = (form as? Form.EditRecurring)?.recurring
    val oneMonthOnly = op?.recurringId != null

    var fixed by remember { mutableStateOf(recurring != null && recurring.duration == null) }
    var kind by remember { mutableStateOf(op?.kind ?: recurring?.kind ?: Kind.CHARGE) }
    var label by remember { mutableStateOf(op?.label ?: recurring?.label ?: "") }
    var amount by remember { mutableStateOf((op?.amountCents ?: recurring?.amountCents)?.let(Money::editable) ?: "") }
    var categoryId by remember { mutableStateOf(op?.categoryId ?: recurring?.categoryId) }
    var frequency by remember { mutableStateOf(recurring?.frequency ?: Frequency.MENSUELLE) }
    var duration by remember { mutableStateOf((recurring?.duration ?: 1).toString()) }
    val initialDate = remember {
        val date = op?.date
            ?: recurring?.let { it.start.atDay(it.day.coerceAtMost(it.start.lengthOfMonth())) }
            ?: if (model.month == model.current) LocalDate.now() else model.month.atDay(1)
        date.short()
    }
    var date by remember { mutableStateOf(initialDate) }
    var tried by remember { mutableStateOf(false) }
    var newCategory by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val cents = Money.parse(amount)?.takeIf { it > 0 }
    val parsedDate = parseDate(date)
    val months = duration.toIntOrNull()?.takeIf { it in 1..120 }
    // La première échéance d'une opération fixe ne peut pas être déplacée dans le passé.
    val dateTooOld = fixed && date != initialDate && parsedDate != null && YearMonth.from(parsedDate) < model.current
    val categories = model.budget.categories.filter { it.kind == kind }
    val selected = categories.firstOrNull { it.id == categoryId } ?: categories.first()

    fun save() {
        tried = true
        if (cents == null || (!oneMonthOnly && label.isBlank())) return
        if (oneMonthOnly) {
            model.update(Engine.saveOperation(model.budget, op!!.copy(amountCents = cents)))
            onClose()
            return
        }
        val d = parsedDate ?: return
        val month = YearMonth.from(d)
        if (fixed) {
            if (dateTooOld) return
            // Date inchangée : on garde le jour prévu, même s'il dépasse la fin du mois affiché.
            val day = if (recurring != null && date == initialDate) recurring.day else d.dayOfMonth
            model.update(
                Engine.saveRecurring(
                    model.budget,
                    Recurring(recurring?.id ?: model.newId(), label.trim(), cents, kind, selected.id, day, frequency, month),
                ),
            )
        } else {
            val n = months ?: return
            val spread = Recurring(
                recurring?.id ?: model.newId(), label.trim(), cents, kind, selected.id, d.dayOfMonth,
                Frequency.MENSUELLE, month, n,
            )
            if (recurring != null) {
                model.update(Engine.saveRecurring(model.budget, spread))
            } else if (n > 1) {
                model.update(
                    if (op == null) Engine.saveRecurring(model.budget, spread)
                    else Engine.spread(model.budget, op, spread),
                )
            } else {
                val base = op ?: Operation(model.newId(), null, month, d.dayOfMonth, "", 0, kind, selected.id)
                model.update(
                    Engine.saveOperation(
                        model.budget,
                        base.copy(
                            month = month, day = d.dayOfMonth, label = label.trim(),
                            amountCents = cents, kind = kind, categoryId = selected.id,
                        ),
                    ),
                )
            }
        }
        onClose()
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (oneMonthOnly) {
                Text("${op!!.label} — ${op.month.title()}", style = MaterialTheme.typography.titleLarge)
                Muted("Le montant change pour ce mois uniquement. Le reste se modifie dans l'onglet « Fixes ».")
                Field("Montant (€)", amount, { amount = it }, KeyboardType.Decimal, tried && cents == null)
            } else {
                if (form is Form.New) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!fixed, { fixed = false }, { Text("Ponctuelle") })
                        FilterChip(fixed, { fixed = true }, { Text("Fixe") })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(kind == Kind.CHARGE, { kind = Kind.CHARGE }, { Text("− Charge") })
                    FilterChip(kind == Kind.REVENU, { kind = Kind.REVENU }, { Text("+ Revenu") })
                }
                Field("Libellé", label, { label = it }, error = tried && label.isBlank())
                Field(
                    if (!fixed && (months ?: 1) > 1) "Montant par mois (€)" else "Montant (€)",
                    amount, { amount = it }, KeyboardType.Decimal, tried && cents == null,
                )
                Muted("Catégorie")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { c ->
                        FilterChip(
                            selected = c.id == selected.id,
                            onClick = { categoryId = c.id },
                            label = { Text(c.name) },
                            leadingIcon = { Dot(LocalExtra.current.category(c.color)) },
                        )
                    }
                    TextButton(onClick = { newCategory = true }) { Text("+ Nouvelle catégorie") }
                }
                if (fixed) {
                    Muted("Fréquence")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Frequency.entries.forEach { f -> FilterChip(f == frequency, { frequency = f }, { Text(f.label) }) }
                    }
                    DateField("Première échéance", date, { date = it }, tried && (parsedDate == null || dateTooOld))
                    if (dateTooOld) Muted("Choisissez une date à partir du mois en cours.")
                } else {
                    DateField(
                        if ((months ?: 1) > 1) "Date de la première échéance" else "Date",
                        date, { date = it }, tried && parsedDate == null,
                    )
                    Field(
                        "Durée (nombre de mois)", duration, { duration = it.filter(Char::isDigit).take(3) },
                        KeyboardType.Number, tried && months == null,
                    )
                    if (cents != null && months != null && months > 1) {
                        Muted("Total : ${Money.format(cents * months)} sur $months mois.")
                    }
                }
            }
            Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer") }
            if (op != null || recurring != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Supprimer", color = LocalExtra.current.charge)
                }
            }
        }
    }

    if (newCategory) {
        CategoryDialog(model, kind, null, onSaved = { categoryId = it }, onDismiss = { newCategory = false })
    }
    if (confirmDelete) {
        Confirm(
            title = "Supprimer ?",
            text = when {
                recurring != null -> "Les échéances non pointées à partir de ce mois seront supprimées. L'historique est conservé."
                oneMonthOnly -> "Seule l'échéance de ${op!!.month.title()} sera supprimée."
                else -> "Cette opération sera supprimée."
            },
            action = "Supprimer",
            onConfirm = {
                if (recurring != null) model.update(Engine.deleteRecurring(model.budget, recurring.id))
                else model.update(Engine.deleteOperation(model.budget, op!!))
                onClose()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    model: AppModel,
    kind: Kind,
    category: Category?,
    onSaved: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(category?.name ?: "") }
    var color by remember { mutableStateOf(category?.color ?: 0) }
    val colors = LocalExtra.current.categories
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (category == null) "Nouvelle catégorie" else "Modifier la catégorie") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Nom", name, { name = it.take(24) })
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    colors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(40.dp)
                                .background(c, CircleShape)
                                .border(if (i == color) 4.dp else 0.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (i == color) 1f else 0f), CircleShape)
                                .clickable { color = i }
                                .semantics { contentDescription = "Couleur ${i + 1}" },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val saved = Category(category?.id ?: model.newId(), name.trim(), kind, color)
                    val list = model.budget.categories
                    model.update(
                        model.budget.copy(
                            categories = if (category == null) list + saved else list.map { if (it.id == saved.id) saved else it },
                        ),
                    )
                    onSaved(saved.id)
                    onDismiss()
                },
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
fun BalanceDialog(model: AppModel, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val cents = Money.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Solde bancaire actuel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Muted("Actuel : ${Money.format(model.budget.balanceCents)}")
                Field("Nouveau solde (€)", text, { text = it }, KeyboardType.Text, text.isNotEmpty() && cents == null)
                Muted("Pensez à pointer les opérations déjà passées en banque. Un solde négatif commence par « - ».")
            }
        },
        confirmButton = {
            TextButton(enabled = cents != null, onClick = { model.setBalance(cents!!); onDismiss() }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
