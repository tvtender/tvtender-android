package app.tvtender.tv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

/** Why the channel on screen isn't playing. */
enum class Trouble(
    /** What TV Tender calls it in a report; null isn't reported (the TV has no internet to send it over). */
    val reportAs: String?,
) { Offline(null), Refused("refused"), NotResponding("no_answer"), Stopped("stopped"), CantPlay("cant_play") }

/**
 * What [keepPlaying] reports: the trouble, if any, how many tries in a row have failed, and whether the
 * channel is still loading (connecting or buffering, with nothing wrong yet).
 */
data class PlaybackState(val trouble: Trouble?, val failures: Int, val loading: Boolean = false)

private const val TAG = "TvPlayback"

/** A stream that hasn't moved for this long is restarted. */
private const val STUCK_MS = 12_000L
/** After this long playing without a hitch, the failure count starts again from zero. */
private const val STEADY_MS = 30_000L

/** Wait before the next try: quick at first, then every 30 seconds for as long as the channel is on screen. */
private fun backoffMs(failures: Int): Long = when (failures) {
    0, 1 -> 2_000
    2 -> 4_000
    3 -> 8_000
    else -> 30_000
}

/**
 * Plays [url] on [player] and keeps it playing:
 * - a stream that fails is tried again, quickly at first and then every 30 seconds, never giving up while
 *   it's on screen. Each try goes through TV Tender's /live address again, so the server can pick another
 *   of the provider's addresses;
 * - a stream that stops moving without an error (the connection stays open but nothing arrives) is restarted;
 * - without internet it waits, and starts again as soon as the TV is back online;
 * - when the app goes to the background (Home button) the stream is closed, so it doesn't hold the provider's
 *   connection or keep playing sound; it reconnects when the app comes back.
 */
@OptIn(UnstableApi::class)
@Composable
fun keepPlaying(player: ExoPlayer, url: String): PlaybackState {
    val online by rememberOnline(LocalContext.current)
    var trouble by remember(url) { mutableStateOf<Trouble?>(null) }
    var failures by remember(url) { mutableIntStateOf(0) }
    var ready by remember(url) { mutableStateOf(false) }
    var kick by remember(url) { mutableIntStateOf(0) } // each bump reconnects
    var inBackground by remember { mutableStateOf(false) }
    var playerState by remember { mutableIntStateOf(player.playbackState) }

    fun fail(t: Trouble) {
        trouble = t
        ready = false
        failures++
        Log.i(TAG, "$t, failure $failures in a row")
    }

    LaunchedEffect(url, kick) {
        if (inBackground) return@LaunchedEffect
        if (kick > 0) Log.i(TAG, "reconnecting (try ${kick + 1})")
        player.switchTo(url, force = kick > 0)
    }

    DisposableEffect(player, url) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                // A live stream that fell too far behind just starts again from the live edge.
                if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                // Type and status only: messages can hold the stream address, which carries the login.
                val status = (e.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                Log.i(TAG, "player error ${e.errorCodeName} ${e.cause?.javaClass?.simpleName.orEmpty()} ${status ?: ""}")
                fail(troubleOf(e, online))
            }

            override fun onPlaybackStateChanged(state: Int) {
                playerState = state
                if (state == Player.STATE_READY) {
                    trouble = null
                    ready = true
                }
                // Live TV never ends: the provider closed the connection, so reconnect.
                if (state == Player.STATE_ENDED && !inBackground) fail(Trouble.Stopped)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Next try. Keyed on the failure count too, so a second failure of the same kind schedules another try.
    LaunchedEffect(trouble, failures, online) {
        val t = trouble ?: return@LaunchedEffect
        if (!online) {
            trouble = Trouble.Offline // wait: this runs again when the TV is back online
            return@LaunchedEffect
        }
        // The provider hanging up on a stream that was playing is usually a one-off: straight back, no pause.
        delay(
            when {
                t == Trouble.Offline -> 1_000
                t == Trouble.Stopped && failures == 1 -> 0
                else -> backoffMs(failures)
            },
        )
        kick++
    }

    // Playing steadily for a while: forget earlier failures.
    LaunchedEffect(ready) {
        if (ready) {
            delay(STEADY_MS)
            failures = 0
        }
    }

    // A stream that stops moving without an error: the picture freezes, or it buffers for ever.
    LaunchedEffect(url, kick) {
        var everReady = false
        var lastPos = -1L
        var stuckFor = 0L
        while (true) {
            delay(2_000)
            val state = player.playbackState
            if (state == Player.STATE_READY) everReady = true
            val pos = player.currentPosition
            // Also while there's trouble: a new try can connect and then never get anywhere. (Between tries the
            // player is idle, so the wait for the next one doesn't count.)
            val stuck = !inBackground && player.playWhenReady && when (state) {
                Player.STATE_BUFFERING -> true
                Player.STATE_READY -> pos == lastPos
                else -> false
            }
            lastPos = pos
            stuckFor = if (stuck) stuckFor + 2_000 else 0
            if (stuckFor >= STUCK_MS) {
                player.stop()
                fail(if (everReady) Trouble.Stopped else Trouble.NotResponding)
                return@LaunchedEffect // the next try starts a fresh watch
            }
        }
    }

    // Home button: close the stream. Back in the app: reconnect.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        inBackground = true
        player.stop()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (inBackground) {
            inBackground = false
            trouble = null
            failures = 0
            kick++
        }
    }

    val loading = trouble == null && !inBackground && playerState != Player.STATE_READY && playerState != Player.STATE_ENDED
    return PlaybackState(trouble, failures, loading)
}

@OptIn(UnstableApi::class)
internal fun troubleOf(e: PlaybackException, online: Boolean): Trouble {
    if (!online) return Trouble.Offline
    val http = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    return when {
        http != null && http.responseCode in 400..499 -> Trouble.Refused
        e.errorCode in 4000..4999 -> Trouble.CantPlay // the TV can't decode it
        e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> Trouble.CantPlay
        else -> Trouble.NotResponding
    }
}

/** True while the TV has a network connection; changes as it drops and comes back. */
@Composable
internal fun rememberOnline(context: Context): State<Boolean> {
    val cm = remember { context.getSystemService(ConnectivityManager::class.java) }
    val online = remember { mutableStateOf(cm?.activeNetwork != null) }
    DisposableEffect(cm) {
        if (cm == null) return@DisposableEffect onDispose { }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online.value = true }
            override fun onLost(network: Network) { online.value = false }
        }
        cm.registerDefaultNetworkCallback(callback)
        onDispose { cm.unregisterNetworkCallback(callback) }
    }
    return online
}

/** The line shown over the video while [state] has trouble. */
fun troubleText(state: PlaybackState, channelName: String): String? {
    val t = state.trouble ?: return null
    if (t == Trouble.Offline) return "This TV has lost its internet connection. $channelName comes back by itself when it reconnects."
    val what = when (t) {
        Trouble.Refused -> "The provider won't play $channelName right now."
        Trouble.NotResponding -> "$channelName isn't responding."
        Trouble.Stopped -> "$channelName stopped."
        Trouble.CantPlay -> "$channelName won't play on this TV."
        Trouble.Offline -> ""
    }
    return if (state.failures < 3) "$what Trying again…" else "$what Still trying. Press Up or Down for another channel."
}
