package app.tvtender.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

// TV Tender's blue and amber on a cool near-black; flat surfaces, hairlines, one pale highlight.
object Palette {
    val bg = Color(0xFF0E1115)
    val panel = Color(0xFF171B21)
    val panel2 = Color(0xFF1E242B)
    val border = Color(0xFF232A32)
    val text = Color(0xFFE8ECF1)
    val muted = Color(0xFF8A95A2)
    val dim = Color(0xFF5F6A76)
    /** Guide cells: a little see-through, so the now line shows behind them. */
    val cell = Color(0xE0181D23)
    val cellOn = Color(0xE61E242B)
    /** The one highlight: a pale bar with dark text, easy to see from across the room. */
    val highlight = Color(0xFFE3EBF4)
    val onHighlight = Color(0xFF0B1520)
    val onHighlightMuted = Color(0xFF4C5C6D)
    val accent = Color(0xFF479EF5)
    val brand = Color(0xFF115EA3)
    val amber = Color(0xFFF5A524)
    val ok = Color(0xFF54B054)
}

@Composable
fun TvTenderTheme(content: @Composable () -> Unit) {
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
