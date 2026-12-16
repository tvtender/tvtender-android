package app.tvtender.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import app.tvtender.tv.data.AppTheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

// TV Tender's blue and amber on a cool near-black; flat surfaces, hairlines, one pale highlight.
// Settings → Appearance picks the background (dark or black) and the accent colour: the colours below read
// AppTheme's Compose state, so a change repaints every screen at once.
object Palette {
    private val black get() = AppTheme.background == AppTheme.Background.Black

    val bg get() = if (black) Color(0xFF000000) else Color(0xFF0E1115)
    val panel get() = if (black) Color(0xFF0C0E11) else Color(0xFF171B21)
    val panel2 get() = if (black) Color(0xFF15191E) else Color(0xFF1E242B)
    val border get() = if (black) Color(0xFF1C2128) else Color(0xFF232A32)
    val text = Color(0xFFE8ECF1)
    val muted = Color(0xFF8A95A2)
    val dim = Color(0xFF5F6A76)
    /** Guide cells: a little see-through, so the now line shows behind them. */
    val cell get() = if (black) Color(0xE00D1013) else Color(0xE0181D23)
    val cellOn get() = if (black) Color(0xE615191E) else Color(0xE61E242B)
    /** The one highlight: a pale bar with dark text, easy to see from across the room. */
    val highlight = Color(0xFFE3EBF4)
    val onHighlight = Color(0xFF0B1520)
    val onHighlightMuted = Color(0xFF4C5C6D)
    val accent get() = AppTheme.accent.color
    val brand = Color(0xFF115EA3)
    val amber = Color(0xFFF5A524)
    val ok = Color(0xFF54B054)
}

@Composable
fun TvTenderTheme(content: @Composable () -> Unit) {
    // Settings → Appearance → Text size: every sp in the app grows with the font scale.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * AppTheme.textSize.scale)) {
        Themed(content)
    }
}

@Composable
private fun Themed(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.accent,
            onPrimary = Color.White,
            secondary = Palette.amber,
            background = Palette.bg,
            onBackground = Palette.text,
            surface = Palette.panel,
            onSurface = Palette.text,
            surfaceVariant = Palette.panel2,
            onSurfaceVariant = Palette.muted,
            border = Palette.border,
        ),
        content = content,
    )
}
