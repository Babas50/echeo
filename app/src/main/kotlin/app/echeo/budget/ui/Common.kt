package app.echeo.budget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.echeo.budget.Engine
import app.echeo.budget.Money
import kotlin.math.roundToInt

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
}

@Composable
fun Dot(color: Color) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
}

/** Petit anneau à gauche, légende à droite ; les montants sont affichés dans le Bilan. */
@Composable
fun CompactDonut(slices: List<Engine.Slice>, centerLabel: String, centerCents: Long, showAmounts: Boolean = false) {
    val extra = LocalExtra.current
    val total = slices.sumOf { it.cents }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.Center) {
            Ring(slices, 144.dp, 14.dp)
            Column(Modifier.width(108.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    centerLabel,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                val amount = Money.format(centerCents)
                Text(
                    amount,
                    fontSize = if (amount.length > 11) 14.sp else 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (centerCents < 0) extra.charge else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            slices.forEach {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Dot(extra.category(it.color))
                    Column(Modifier.weight(1f)) {
                        Text(it.name, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (showAmounts) Muted(Money.format(it.cents))
                    }
                    Text(
                        "${(100.0 * it.cents / total).roundToInt()} %",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Ring(slices: List<Engine.Slice>, diameter: Dp, thickness: Dp) {
    val extra = LocalExtra.current
    val track = MaterialTheme.colorScheme.surfaceVariant
    val total = slices.sumOf { it.cents }
    val description = slices.joinToString { "${it.name} ${Money.format(it.cents)}" }
    Canvas(Modifier.size(diameter).semantics { contentDescription = "Répartition : $description" }) {
        val width = thickness.toPx()
        val arc = Size(size.width - width, size.height - width)
        val origin = Offset(width / 2, width / 2)
        if (total == 0L) {
            drawArc(track, 0f, 360f, false, origin, arc, style = Stroke(width))
        } else {
            var start = -90f
            slices.forEach {
                val sweep = 360f * it.cents / total
                val gap = if (slices.size > 1) minOf(2f, sweep / 2) else 0f
                drawArc(extra.category(it.color), start, sweep - gap, false, origin, arc, style = Stroke(width))
                start += sweep
            }
        }
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
