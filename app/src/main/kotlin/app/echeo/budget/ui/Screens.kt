package app.echeo.budget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import app.echeo.budget.AppModel
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import app.echeo.budget.Budget
import app.echeo.budget.Engine
import app.echeo.budget.Kind
import app.echeo.budget.Money
import app.echeo.budget.Operation
import app.echeo.budget.Recurring
import app.echeo.budget.monthName
import app.echeo.budget.short
import app.echeo.budget.title
import java.time.format.DateTimeFormatter

private val listPadding = PaddingValues(top = 4.dp, bottom = 16.dp)

@Composable
private fun MonthHeader(model: AppModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { model.month = model.month.minusMonths(1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mois précédent")
        }
        Column(Modifier.weight(1f).clickable { model.month = model.current }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(model.month.title(), fontSize = 20.sp, fontWeight = FontWeight.Medium)
            if (model.month != model.current) Muted("Revenir au mois en cours")
        }
        IconButton(onClick = { model.month = model.month.plusMonths(1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mois suivant")
        }
    }
}

@Composable
private fun AmountLine(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Muted(label, Modifier.weight(1f))
        Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

/** Toute la zone est un bouton : solde en grand et crayon bien visible. */
@Composable
private fun BalanceButton(budget: Budget, onClick: () -> Unit) {
    val date = budget.balanceDate?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    Row(
        Modifier.fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = "Modifier le solde", role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Muted(if (date == null) "Solde à saisir" else "Solde au $date")
            Text(Money.format(budget.balanceCents), fontSize = 26.sp, fontWeight = FontWeight.Medium)
        }
        Box(
            Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Edit, "Modifier le solde", Modifier.size(26.dp), MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
fun MonthScreen(model: AppModel, onEdit: (Operation) -> Unit) {
    val budget = model.budget
    val month = model.month
    val extra = LocalExtra.current
    val ops = Engine.visible(budget, month, model.current)
    val (pointed, pending) = ops.partition { it.pointed }
    val forecast = Engine.forecast(budget, month, model.current)
    var askBalance by remember { mutableStateOf(false) }
    var showPointed by rememberSaveable { mutableStateOf(false) }

    // Le bloc du solde reste en haut, sauf si l'écran est trop bas (paysage).
    val pinned = LocalConfiguration.current.screenHeightDp >= 500
    val balancePanel: @Composable () -> Unit = {
        Panel {
            if (month == model.current) {
                BalanceButton(budget) { askBalance = true }
            } else if (month > model.current) {
                AmountLine("Solde attendu au départ", Money.format(Engine.openingBalance(budget, month, model.current)))
            }
            val past = month < model.current
            val source = if (past) ops else pending
            AmountLine(
                if (past) "Revenus du mois" else "À recevoir",
                Money.signed(source.filter { it.kind == Kind.REVENU }.sumOf { it.amountCents }),
                extra.income,
            )
            AmountLine(
                if (past) "Charges du mois" else "À payer",
                Money.signed(-source.filter { it.kind == Kind.CHARGE }.sumOf { it.amountCents }),
                extra.charge,
            )
            // Résultat toujours visible, même quand l'anneau a défilé ; absent des mois passés.
            if (forecast != null) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Solde fin de mois", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        Money.format(forecast),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (forecast < 0) extra.charge else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    Column {
        MonthHeader(model)
        if (pinned) balancePanel()
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = listPadding) {
            if (!pinned) item { balancePanel() }
            item {
                Panel {
                    CompactDonut(
                        Engine.breakdown(budget, ops, Kind.CHARGE),
                        if (forecast == null) "Bilan du mois" else "Solde fin de mois",
                        forecast ?: ops.sumOf { it.signedCents },
                    )
                }
            }
            if (ops.isEmpty()) {
                item {
                    Panel {
                        Text("Aucune opération ce mois-ci.")
                        Muted("Ajoutez vos charges et revenus dans l'onglet « Échéances », avec le bouton +.")
                        if (budget.recurrings.isEmpty() && budget.operations.isEmpty()) {
                            TextButton(onClick = model::loadSample) { Text("Essayer avec des données d'exemple") }
                        }
                    }
                }
            } else {
                item { Muted("À pointer (${pending.size})", Modifier.padding(start = 24.dp, top = 8.dp, bottom = 2.dp)) }
                val (punctual, fixed) = pending.partition { it.punctual }
                listOf("Fixes" to fixed, "Ponctuelles" to punctual).forEach { (title, list) ->
                    if (list.isNotEmpty()) {
                        item(key = title) { GroupTitle("$title (${list.size})") }
                        items(list, key = { it.id }) { OperationRow(model, it, onEdit) }
                    }
                }
                item {
                    TextButton(onClick = { showPointed = !showPointed }, modifier = Modifier.padding(start = 12.dp)) {
                        Text("Pointées (${pointed.size}) ${if (showPointed) "▴" else "▾"}")
                    }
                }
                if (showPointed) items(pointed, key = { it.id }) { OperationRow(model, it, onEdit) }
            }
        }
    }
    if (askBalance) BalanceDialog(model) { askBalance = false }
}

@Composable
private fun OperationRow(model: AppModel, op: Operation, onEdit: (Operation) -> Unit) {
    val extra = LocalExtra.current
    val category = model.budget.categories.firstOrNull { it.id == op.categoryId }
    val toggle by rememberUpdatedState { model.toggle(op) }
    var offset by remember(op.id, op.pointed) { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }

    Box {
        if (offset > 0f) {
            Text(
                if (op.pointed) "Dépointer" else "Pointer",
                Modifier.align(Alignment.CenterStart).padding(start = 24.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        // Glissement vers la droite : pointe ou dépointe, puis la ligne revient à sa place.
        Box(
            Modifier.offset { IntOffset(offset.roundToInt(), 0) }.draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { offset = (offset + it).coerceIn(0f, threshold * 1.5f) },
                onDragStopped = {
                    if (offset >= threshold) toggle()
                    offset = 0f
                },
            ),
        ) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CheckCircle(op.pointed, op.label) { model.toggle(op) }
                        Column(Modifier.weight(1f).clickable { onEdit(op) }.padding(horizontal = 12.dp)) {
                            Text(
                                op.label,
                                fontSize = 17.sp,
                                color = if (op.pointed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                            val carried = if (op.month < model.month) "Report de ${op.month.monthName()} · " else ""
                            val series = model.budget.recurrings.firstOrNull { it.id == op.recurringId && it.duration != null }
                            val rank = series?.let { " · ${Engine.installment(it, op.month)}/${it.duration}" }.orEmpty()
                            Muted("$carried${category?.name ?: "Autre"} · ${op.day.coerceAtMost(op.month.lengthOfMonth())}$rank")
                        }
                        Text(
                            Money.signed(op.signedCents),
                            color = if (op.kind == Kind.REVENU) extra.income else extra.charge,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
        }
    }
}

@Composable
private fun CheckCircle(checked: Boolean, label: String, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(48.dp).clickable(onClick = onClick)
            .semantics { contentDescription = if (checked) "Dépointer $label" else "Pointer $label" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(30.dp)
                .background(if (checked) primary else Color.Transparent, CircleShape)
                .border(2.dp, if (checked) primary else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = 24.dp, top = 8.dp, bottom = 2.dp),
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun ScheduleScreen(model: AppModel, onEdit: (Recurring) -> Unit, onEditOperation: (Operation) -> Unit) {
    val sorted = model.budget.recurrings.sortedWith(compareBy({ it.kind }, { it.day }, { it.label }))
    val fixed = sorted.filter { it.duration == null }
    // Les opérations étalées terminées ne sont plus listées.
    val spread = sorted.filter { r ->
        r.duration != null && r.start.plusMonths(r.duration - 1L) >= model.current
    }
    // Les ponctuelles d'un seul mois restent listées tant qu'elles ne sont pas pointées.
    val single = model.budget.operations
        .filter { it.recurringId == null && !it.pointed && !it.skipped }
        .sortedBy { it.date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) {
        item { ScreenTitle("Échéances") }
        item { GroupTitle("Fixes") }
        if (fixed.isEmpty()) item { Panel { Muted("Ajoutez une opération avec le bouton +.") } }
        items(fixed, key = { it.id }) { r ->
            RecurringRow(r, "${r.frequency.label} · le ${r.day}", onEdit)
        }
        if (spread.isNotEmpty()) {
            item { GroupTitle("Ponctuelles sur plusieurs mois") }
            items(spread, key = { it.id }) { r ->
                RecurringRow(r, "${r.duration} mois à partir de ${r.start.title().lowercase()} · le ${r.day}", onEdit)
            }
        }
        if (single.isNotEmpty()) {
            item { GroupTitle("Ponctuelles d'un mois") }
            items(single, key = { it.id }) { op ->
                EntryRow(op.label, op.date.short(), op.signedCents) { onEditOperation(op) }
            }
        }
    }
}

@Composable
private fun RecurringRow(r: Recurring, detail: String, onEdit: (Recurring) -> Unit) {
    EntryRow(r.label, detail, if (r.kind == Kind.REVENU) r.amountCents else -r.amountCents) { onEdit(r) }
}

@Composable
private fun EntryRow(label: String, detail: String, signedCents: Long, onClick: () -> Unit) {
    val extra = LocalExtra.current
    Panel(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 17.sp)
                Muted(detail)
            }
            Text(
                Money.signed(signedCents),
                color = if (signedCents >= 0) extra.income else extra.charge,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Deux barres à la même échelle, puis la différence entre revenus et charges. */
@Composable
private fun IncomeVersusCharges(income: Long, charges: Long) {
    val extra = LocalExtra.current
    val largest = maxOf(income, charges)
    val difference = income - charges
    Panel {
        AmountBar("Revenus", Money.signed(income), income, largest, extra.income)
        AmountBar("Charges", Money.signed(-charges), charges, largest, extra.charge)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Différence", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(
                Money.signed(difference),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = if (difference < 0) extra.charge else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AmountBar(label: String, value: String, cents: Long, largest: Long, color: Color) {
    val shape = RoundedCornerShape(7.dp)
    AmountLine(label, value, color)
    Box(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(14.dp).background(MaterialTheme.colorScheme.surfaceVariant, shape)) {
        if (cents > 0) {
            Box(Modifier.fillMaxWidth(cents.toFloat() / largest).height(14.dp).background(color, shape))
        }
    }
}

@Composable
fun SummaryScreen(model: AppModel) {
    val ops = Engine.visible(model.budget, model.month, model.current)
    Column {
        MonthHeader(model)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) {
            item {
                IncomeVersusCharges(
                    ops.filter { it.kind == Kind.REVENU }.sumOf { it.amountCents },
                    ops.filter { it.kind == Kind.CHARGE }.sumOf { it.amountCents },
                )
            }
            listOf(Kind.CHARGE to "Charges", Kind.REVENU to "Revenus").forEach { (kind, title) ->
                item {
                    val slices = Engine.breakdown(model.budget, ops, kind, max = 100)
                    Panel {
                        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        if (slices.isEmpty()) Muted("Rien ce mois-ci.")
                        else CompactDonut(slices, "Total", slices.sumOf { it.cents }, showAmounts = true)
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenTitle(text: String) {
    Text(text, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), contentPadding = PaddingValues(14.dp)) {
        Text(text)
    }
}

@Composable
fun SpacedRow(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}
