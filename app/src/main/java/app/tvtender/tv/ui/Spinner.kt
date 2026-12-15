package app.tvtender.tv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** A ring with a turning blue arc. */
@Composable
fun Spinner(modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition(label = "spinner").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "turn",
    )
    Canvas(modifier.size(56.dp)) {
        val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
        val inset = stroke.width / 2
        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke.width, size.height - stroke.width)
        val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
        drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, topLeft, arcSize, style = stroke)
        rotate(turn) { drawArc(Palette.accent, -90f, 100f, false, topLeft, arcSize, style = stroke) }
    }
}

/**
 * Shown in the middle of the video while a channel is loading. Waits [afterMs] first, so a channel that
 * starts quickly never flashes it.
 */
@Composable
fun LoadingOverlay(loading: Boolean, modifier: Modifier = Modifier, afterMs: Long = 500) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        show = false
        if (loading) {
            delay(afterMs)
            show = true
        }
    }
    if (!show) return
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(18.dp)) { Spinner() }
    }
}
