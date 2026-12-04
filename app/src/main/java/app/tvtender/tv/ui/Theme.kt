package app.tvtender.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

// Same palette as the TV Tender admin and site.
object Palette {
    val bg = Color(0xFF161616)
    val panel = Color(0xFF232323)
    val panel2 = Color(0xFF2E2E2E)
    val border = Color(0xFF3D3D3D)
    val text = Color(0xFFFFFFFF)
    val muted = Color(0xFFADADAD)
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
