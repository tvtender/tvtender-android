package app.tvtender.tv.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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

/** A list or grid seen as rows of one height: what the glide needs to know, in pixels. */
private class Rows(val state: ScrollableState, val at: () -> Float, val goal: () -> Float, val view: () -> Int, val ready: () -> Boolean, val jumpTo: suspend (Float) -> Unit)

/** Follows the goal for as long as it's called, in one movement; a long way off, it goes there at once. */
private suspend fun Rows.follow() {
    fun far() = abs(goal() - at()) > view() * 2
    snapshotFlow { ready() }.first { it }
    jumpTo(goal())
    while (true) {
        snapshotFlow { abs(goal() - at()) >= 1f }.first { it }
        if (far()) { jumpTo(goal()); withFrameNanos { }; continue }
        state.scroll {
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
                if (abs(gap) < 0.5f && abs(v) < 60f) { scrollBy(goal - at()); break }
                scrollBy(goal + gap - pos)
                pos = goal + gap
            }
        }
        withFrameNanos { }
    }
}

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
        Rows(
            list,
            at = { list.firstVisibleItemIndex * row + list.firstVisibleItemScrollOffset },
            goal = { glideGoal(picked(), above, list.layoutInfo.totalItemsCount, row, view()) },
            view = ::view,
            ready = { list.layoutInfo.totalItemsCount > 0 && view() > 0 },
            jumpTo = { list.scrollToItem((it / row).toInt(), (it % row).toInt()) },
        ).follow()
    }
}

/** The same for a grid of posters: glides so [topRow] is the first row showing. All rows must be equally high. */
@Composable
fun GlideToRow(grid: LazyGridState, columns: Int, topRow: Int) {
    val top by rememberUpdatedState(topRow)
    LaunchedEffect(grid, columns) {
        // A row and the space under it, as laid out (the captions' height depends on the text size).
        fun row() = grid.layoutInfo.let { l -> (l.visibleItemsInfo.firstOrNull()?.size?.height ?: 0) + l.mainAxisItemSpacing }.toFloat().coerceAtLeast(1f)
        Rows(
            grid,
            at = { grid.firstVisibleItemIndex / columns * row() + grid.firstVisibleItemScrollOffset },
            goal = { top * row() },
            view = { grid.layoutInfo.viewportSize.height },
            ready = { grid.layoutInfo.visibleItemsInfo.isNotEmpty() },
            jumpTo = { grid.scrollToItem((it / row()).toInt() * columns) },
        ).follow()
    }
}

/** The same sideways, for a row of cards: glides so card [first] is at the left edge. */
@Composable
fun GlideToCard(row: LazyListState, first: Int, key: Any? = null) {
    val left by rememberUpdatedState(first)
    LaunchedEffect(row, key) {
        // A card and its gap, as laid out.
        fun size() = row.layoutInfo.let { l -> (l.visibleItemsInfo.firstOrNull()?.size ?: 0) + l.mainAxisItemSpacing }.toFloat().coerceAtLeast(1f)
        Rows(
            row,
            at = { row.firstVisibleItemIndex * size() + row.firstVisibleItemScrollOffset },
            goal = { left * size() },
            view = { row.layoutInfo.viewportSize.width },
            ready = { row.layoutInfo.visibleItemsInfo.isNotEmpty() },
            jumpTo = { row.scrollToItem((it / size()).toInt()) },
        ).follow()
    }
}

/** The first row showing when [row] is picked and [fit] whole rows fit: moves only as far as it must. */
@Composable
fun rememberTopRow(row: Int, fit: Int): Int {
    val top = remember { intArrayOf(row) }
    top[0] = top[0].coerceIn((row - fit + 1).coerceAtLeast(0), row)
    return top[0]
}
