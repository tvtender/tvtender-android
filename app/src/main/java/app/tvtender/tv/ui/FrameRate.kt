package app.tvtender.tv.ui

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import app.tvtender.tv.data.Watching
import kotlin.math.abs
import kotlin.math.roundToInt

/** One of the TV's screen modes at the size it's on now. */
internal data class ScreenRate(val id: Int, val hz: Float)

private val STANDARD = listOf(24000f / 1001, 24f, 25f, 30000f / 1001, 30f, 50f, 60000f / 1001, 60f)

/**
 * Pictures a second from the times of a run of frames, as one of the usual rates; null when it's none of them.
 * Skipped frames (gaps) don't count.
 */
internal fun frameRateOf(timesUs: List<Long>): Float? {
    val gaps = timesUs.zipWithNext { a, b -> b - a }.filter { it > 0 }.sorted()
    if (gaps.size < 24) return null
    val middle = gaps[gaps.size / 2]
    val normal = gaps.filter { it > middle * 0.75 && it < middle * 1.25 }
    return standardRate((1_000_000.0 / normal.average()).toFloat())
}

internal fun standardRate(fps: Float): Float? = STANDARD.minByOrNull { abs(it - fps) }?.takeIf { abs(it - fps) / it < 0.01f }

/** Whether each picture stays on screen for the same time: [hz] is a whole number of times [fps]. */
private fun fits(hz: Float, fps: Float, within: Float): Boolean {
    val times = (hz / fps).roundToInt()
    return times >= 1 && abs(hz / (times * fps) - 1) < within
}

/**
 * The mode to switch to for video of [fps], or null to stay: the one in use already fits, or none does. A tenth of a
 * percent off (59.94 on 60) is one repeated picture in 16 seconds, not worth a black screen. Faster modes come first,
 * so menus over the video stay smooth.
 */
internal fun rateFor(fps: Float, now: ScreenRate, all: List<ScreenRate>): ScreenRate? {
    if (fits(now.hz, fps, 0.002f)) return null
    val order = compareBy<ScreenRate>({ !fits(it.hz, fps, 0.0005f) }, { it.hz < 48 }, { abs(it.hz - now.hz) })
    return all.filter { fits(it.hz, fps, 0.002f) }.minWithOrNull(order)
}

/** The TV's modes at its present size, and the one in use. */
@Suppress("DEPRECATION") // the replacement needs Android 11
internal fun screenRates(activity: Activity): Pair<ScreenRate, List<ScreenRate>> {
    val display = activity.windowManager.defaultDisplay
    val now = display.mode
    val same = display.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
    return ScreenRate(now.modeId, now.refreshRate) to same.map { ScreenRate(it.modeId, it.refreshRate) }
}

private fun use(activity: Activity, mode: Int) {
    val w = activity.window
    if (w.attributes.preferredDisplayModeId == mode) return
    w.attributes = w.attributes.apply { preferredDisplayModeId = mode }
}

/** Back to the TV's own rate after a video that had a slow one (24 or 25 a second makes menus jerky), or always. */
fun releaseFrameRate(activity: Activity, always: Boolean = false) {
    if (always || screenRates(activity).first.hz < 48) use(activity, 0)
}

private const val FRAMES = 60

/**
 * Settings → Watching → Match frame rate, for the video of [key] on [player]: works out its rate from the first two
 * seconds or so of pictures (live streams don't say) and switches the TV once if another mode suits it better.
 */
@OptIn(UnstableApi::class)
@Composable
fun MatchFrameRate(player: ExoPlayer, key: Any, film: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    val on = Watching.frameRate == Watching.FrameRate.Everything || (film && Watching.frameRate == Watching.FrameRate.Films)
    DisposableEffect(player, key, on) {
        if (!on) return@DisposableEffect onDispose { }
        val main = Handler(Looper.getMainLooper())
        val times = ArrayList<Long>(FRAMES)
        var done = false
        val listener = VideoFrameMetadataListener { timeUs, _, _, _ -> // on the player's own thread
            if (done) return@VideoFrameMetadataListener
            val last = times.lastOrNull()
            if (last != null && (timeUs <= last || timeUs - last > 500_000)) times.clear() // a jump: start again
            times += timeUs
            if (times.size < FRAMES) return@VideoFrameMetadataListener
            done = true
            val fps = frameRateOf(times)
            main.post {
                val (now, all) = screenRates(activity)
                val to = fps?.let { rateFor(it, now, all) }
                Log.i("TvPlayback", "video ${fps ?: "?"} fps, screen ${now.hz} Hz" + if (to == null) ", stays" else ", switching to ${to.hz}")
                if (to != null) use(activity, to.id)
            }
        }
        player.setVideoFrameMetadataListener(listener)
        onDispose {
            player.clearVideoFrameMetadataListener(listener)
            main.removeCallbacksAndMessages(null)
        }
    }
}
