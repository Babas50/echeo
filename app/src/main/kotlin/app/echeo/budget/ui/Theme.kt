package app.echeo.budget.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.echeo.budget.ThemeMode

data class Accent(val name: String, val light: Color, val dark: Color)

// Ni vert ni rouge : ces couleurs sont réservées aux revenus et aux charges.
val accents = listOf(
    Accent("Violet", Color(0xFF5B45C9), Color(0xFFB4A6FF)),
    Accent("Bleu", Color(0xFF0B62C4), Color(0xFF6DB3FF)),
    Accent("Ocre", Color(0xFF8A5A0A), Color(0xFFE3AE55)),
    Accent("Turquoise", Color(0xFF00727A), Color(0xFF5DD3DA)),
    Accent("Prune", Color(0xFF8E2F76), Color(0xFFEE9AD6)),
    Accent("Ardoise", Color(0xFF45546A), Color(0xFFAEBDD4)),
)

private val lightCategories = listOf(
    0xFF5B45C9, 0xFF2878B8, 0xFFC28313, 0xFFB54A85, 0xFF2F8F83, 0xFF8A6D4B, 0xFF6C7A2E, 0xFF77738A,
).map { Color(it) }
private val darkCategories = listOf(
    0xFFB4A6FF, 0xFF6FB8EF, 0xFFF2C063, 0xFFE58FC0, 0xFF6FD0C2, 0xFFD3B08A, 0xFFBFD070, 0xFFA5A1B3,
).map { Color(it) }

data class Extra(val income: Color, val charge: Color, val categories: List<Color>) {
    fun category(index: Int?): Color = categories[index?.coerceIn(categories.indices) ?: categories.lastIndex]
}

val LocalExtra = staticCompositionLocalOf { Extra(Color.Green, Color.Red, lightCategories) }

@Composable
fun EcheoTheme(mode: ThemeMode, accentIndex: Int, content: @Composable (dark: Boolean) -> Unit) {
    val dark = when (mode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.CLAIR -> false
        ThemeMode.SOMBRE -> true
    }
    val accent = accents.getOrElse(accentIndex) { accents[0] }
    val primary = if (dark) accent.dark else accent.light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val background = if (dark) Color(0xFF121116) else Color(0xFFE7E3DC)
    val card = if (dark) Color(0xFF1D1B24) else Color(0xFFF3F0EA)
    val text = if (dark) Color(0xFFF1EFF7) else Color(0xFF26232D)
    val muted = if (dark) Color(0xFFA5A1B3) else Color(0xFF57535F)
    val soft = if (dark) Color(0xFF2C2937) else Color(0xFFDDD8CF)
    val scheme = base.copy(
        primary = primary,
        onPrimary = if (dark) Color(0xFF17121F) else Color.White,
        primaryContainer = primary,
        onPrimaryContainer = if (dark) Color(0xFF17121F) else Color.White,
        secondaryContainer = soft,
        onSecondaryContainer = text,
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = soft,
        onSurfaceVariant = muted,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = card,
        surfaceContainerHighest = soft,
    )
    val extra = Extra(
        income = if (dark) Color(0xFF62D39A) else Color(0xFF127A47),
        charge = if (dark) Color(0xFFFF8F8F) else Color(0xFFB8303A),
        categories = if (dark) darkCategories else lightCategories,
    )
    CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = scheme) { content(dark) }
    }
}
