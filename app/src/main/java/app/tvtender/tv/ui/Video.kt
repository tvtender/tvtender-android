package app.tvtender.tv.ui

import android.content.Context
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import app.tvtender.tv.data.USER_AGENT
import app.tvtender.tv.data.http
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.EventListener
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Open video connections. Providers often allow one stream at a time, so a channel change waits for
 * the old connection to close before opening the new one ([switchTo]).
 */
private object VideoCalls {
    private val calls = mutableSetOf<Call>()
    val open = MutableStateFlow(0)
    fun add(c: Call) = synchronized(calls) { calls.add(c); open.value = calls.size }
    fun remove(c: Call) = synchronized(calls) { calls.remove(c); open.value = calls.size }
}

// Follows TV Tender's /live redirect to the provider (OkHttp allows https to http) and counts connections.
private val videoHttp = http.newBuilder()
    .readTimeout(15, TimeUnit.SECONDS)
    .eventListener(object : EventListener() {
        override fun callStart(call: Call) { VideoCalls.add(call) }
        override fun callEnd(call: Call) { VideoCalls.remove(call) }
        override fun callFailed(call: Call, ioe: IOException) { VideoCalls.remove(call) }
    })
    .build()

/** The app's video player: TV Tender streams over [videoHttp], local files (the demo) directly. */
@OptIn(UnstableApi::class)
fun tvPlayer(context: Context): ExoPlayer {
    val http = OkHttpDataSource.Factory(videoHttp).setUserAgent(USER_AGENT)
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
        .build()
        .apply { playWhenReady = true }
}

/** Video surface that never takes focus: the remote's keys stay with the Compose screen. */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(player: Player, modifier: Modifier) {
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                this.player = player
                keepScreenOn = true
                isFocusable = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
        },
        modifier = modifier,
    )
}

/**
 * Small muted preview of [url] on [player], the app's one player: providers often allow one stream
 * at a time, so the preview never opens a second. Already playing [url] (opened from the full screen
 * player) just carries on; otherwise it waits [settleMs] after the url changes, so moving quickly
 * through a list doesn't start a stream for every row.
 */
@Composable
fun ChannelPreview(player: ExoPlayer, url: String?, modifier: Modifier, settleMs: Long = 700) {
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        player.volume = 0f
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) failed = false }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    LaunchedEffect(url) {
        if (url != null && player.isOn(url)) return@LaunchedEffect
        player.stop() // the old channel goes at once, the new one after a pause
        failed = false
        if (url == null) return@LaunchedEffect
        delay(settleMs)
        player.switchTo(url)
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        VideoSurface(player, Modifier.fillMaxSize())
        if (failed) Text("No preview", fontSize = 13.sp, color = Palette.muted)
    }
}

/** True when the player is already loading or playing [url] without an error. */
fun Player.isOn(url: String): Boolean =
    currentMediaItem?.localConfiguration?.uri?.toString() == url && playerError == null && playbackState != Player.STATE_IDLE

fun Player.playUrl(url: String) {
    setMediaItem(MediaItem.fromUri(url))
    prepare()
    playWhenReady = true
}

/**
 * Switches the player to [url]. The old stream's connection is closed first (waiting up to 2 seconds
 * for it), so a provider that allows one stream at a time doesn't refuse the new one.
 */
suspend fun Player.switchTo(url: String) {
    if (isOn(url)) return
    stop()
    withTimeoutOrNull(2000) { VideoCalls.open.first { it == 0 } }
    playUrl(url)
}
