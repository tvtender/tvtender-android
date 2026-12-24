package app.tvtender.tv.ui

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.exp

/** How eagerly a list follows its pick (per second): a single step settles in about a fifth of a second. */
private const val PULL = 22f

/** One frame of a glide towards 0 that never overshoots: ([gap], [speed]) after [dt] seconds. */
internal fun glideStep(gap: Float, speed: Float, dt: Float): Pair<Float, Float> {
    val c = speed + PULL * gap
    val fade = exp(-PULL * dt)
    return (gap + c * dt) * fade to (speed - PULL * c * dt) * fade
}

/** Where a list of [count] rows sits (pixels from its top) with [pick] [above] rows down the screen, stopping at both ends. */
internal fun glideGoal(pick: Int, above: Int, count: Int, row: Float, view: Int): Float =
    ((pick - above) * row).coerceIn(0f, (count * row - view).coerceAtLeast(0f))

/**
 * Keeps [pick] [above] rows down the list: the list glides under it a row at a time, like TiviMate. It's one
 * movement that follows the pick wherever it goes, so holding Up or Down scrolls steadily (starting a new
 * animation for every step would never get going). A long way off, or in another list ([key]), it goes there
 * at once. All rows must be [rowHeight] high.
 */
@Composable
fun GlideToPick(list: LazyListState, pick: () -> Int, rowHeight: Dp, above: Int = 3, key: Any? = null) {
    val picked by rememberUpdatedState(pick)
    val row = with(LocalDensity.current) { rowHeight.roundToPx().toFloat() }
    LaunchedEffect(list, key, row) {
        fun view() = list.layoutInfo.viewportSize.height
        fun goal() = glideGoal(picked(), above, list.layoutInfo.totalItemsCount, row, view())
        fun at() = list.firstVisibleItemIndex * row + list.firstVisibleItemScrollOffset
        fun far() = abs(goal() - at()) > view() * 2
        suspend fun jump() = goal().let { list.scrollToItem((it / row).toInt(), (it % row).toInt()) }
        snapshotFlow { list.layoutInfo.totalItemsCount > 0 && view() > 0 }.first { it }
        jump()
        while (true) {
            snapshotFlow { abs(goal() - at()) >= 1f }.first { it }
            if (far()) { jump(); withFrameNanos { }; continue }
            list.scroll {
                var pos = at()
                var speed = 0f
                var last = withFrameNanos { it }
                while (!far()) {
                    val time = withFrameNanos { it }
                    // The list changed under us (a refresh): go on from where it is now.
                    if (abs(at() - pos) > 2f) pos = at()
                    val goal = goal()
                    val (gap, v) = glideStep(pos - goal, speed, (time - last) / 1e9f)
                    last = time
                    speed = v
                    if (abs(gap) < 0.5f && abs(v) < row) { scrollBy(goal - at()); break }
                    scrollBy(goal + gap - pos)
                    pos = goal + gap
                }
            }
            withFrameNanos { }
        }
    }
}
