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
import androidx.compose.material3.AlertDialog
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
import app.echeo.budget.title
import java.time.LocalDate
import java.time.format.DateTimeFormatter

sealed interface Form {
    data object New : Form
    data class EditOperation(val op: Operation) : Form
    data class EditRecurring(val recurring: Recurring) : Form
}

private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)

private fun parseDate(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim(), dateFormat) }
    .getOrNull()?.takeIf { it.year in 2000..2100 }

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormSheet(model: AppModel, form: Form, onClose: () -> Unit) {
    val op = (form as? Form.EditOperation)?.op
    val recurring = (form as? Form.EditRecurring)?.recurring
    val oneMonthOnly = op?.recurringId != null

    var fixed by remember { mutableStateOf(recurring != null) }
    var kind by remember { mutableStateOf(op?.kind ?: recurring?.kind ?: Kind.CHARGE) }
    var label by remember { mutableStateOf(op?.label ?: recurring?.label ?: "") }
    var amount by remember { mutableStateOf((op?.amountCents ?: recurring?.amountCents)?.let(Money::editable) ?: "") }
    var categoryId by remember { mutableStateOf(op?.categoryId ?: recurring?.categoryId) }
    var frequency by remember { mutableStateOf(recurring?.frequency ?: Frequency.MENSUELLE) }
    var start by remember { mutableStateOf(recurring?.start ?: maxOf(model.month, model.current)) }
    var day by remember { mutableStateOf((recurring?.day ?: LocalDate.now().dayOfMonth).toString()) }
    var date by remember {
        val initial = op?.date
            ?: if (model.month == model.current) LocalDate.now() else model.month.atDay(1)
        mutableStateOf(initial.format(dateFormat))
    }
    var tried by remember { mutableStateOf(false) }
    var newCategory by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val cents = Money.parse(amount)?.takeIf { it > 0 }
    val dayNumber = day.toIntOrNull()?.takeIf { it in 1..31 }
    val parsedDate = parseDate(date)
    val categories = model.budget.categories.filter { it.kind == kind }
    val selected = categories.firstOrNull { it.id == categoryId } ?: categories.first()

    fun save() {
        tried = true
        if (cents == null || (!oneMonthOnly && label.isBlank())) return
        if (oneMonthOnly) {
            model.update(Engine.saveOperation(model.budget, op!!.copy(amountCents = cents)))
        } else if (fixed) {
            val d = dayNumber ?: return
            model.update(
                Engine.saveRecurring(
                    model.budget,
                    Recurring(recurring?.id ?: model.newId(), label.trim(), cents, kind, selected.id, d, frequency, start),
                ),
            )
        } else {
            val d = parsedDate ?: return
            val base = op ?: Operation(
                model.newId(), null, java.time.YearMonth.from(d), d.dayOfMonth, "", 0, kind, selected.id,
            )
            model.update(
                Engine.saveOperation(
                    model.budget,
                    base.copy(
                        month = java.time.YearMonth.from(d), day = d.dayOfMonth, label = label.trim(),
                        amountCents = cents, kind = kind, categoryId = selected.id,
                    ),
                ),
            )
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
                Muted("Le montant change pour ce mois uniquement. Le reste se modifie dans « Fixes ».")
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
                Field("Montant (€)", amount, { amount = it }, KeyboardType.Decimal, tried && cents == null)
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
                    Field("Jour prévu (1 à 31)", day, { day = it }, KeyboardType.Number, tried && dayNumber == null)
                    Muted(if (recurring == null) "Première échéance" else "Mois de départ")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { start = start.minusMonths(1) }, enabled = start > model.current) { Text("‹") }
                        Text(start.title(), Modifier.padding(top = 12.dp))
                        TextButton(onClick = { start = start.plusMonths(1) }) { Text("›") }
                    }
                } else {
                    Field("Date (jj/mm/aaaa)", date, { date = it }, KeyboardType.Text, tried && parsedDate == null)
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
