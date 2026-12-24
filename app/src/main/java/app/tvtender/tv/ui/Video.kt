package app.tvtender.tv.ui

import android.content.Context
import android.media.AudioManager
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import app.tvtender.tv.data.Speed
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
    /** Closes every video connection now, rather than waiting for the player to wind it down. */
    fun cancelAll() = synchronized(calls) { calls.toList() }.forEach { it.cancel() }
}

// Follows TV Tender's /live redirect to the provider (OkHttp allows https to http) and counts connections.
private val videoHttp = http.newBuilder()
    // A live stream that sends nothing for this long has stalled: the player reconnects (its own quick retries).
    .readTimeout(8, TimeUnit.SECONDS)
    .eventListener(object : EventListener() {
        override fun callStart(call: Call) { VideoCalls.add(call) }
        override fun callEnd(call: Call) { VideoCalls.remove(call) }
        override fun callFailed(call: Call, ioe: IOException) { VideoCalls.remove(call) }
        override fun responseHeadersEnd(call: Call, response: okhttp3.Response) {
            Speed.switchStep(if (response.isRedirect) "TV Tender answered (redirect)" else "provider answered ${response.code}")
        }
    })
    .build()

/** The app's video player: TV Tender streams over [videoHttp], local files (the demo) directly. */
@OptIn(UnstableApi::class)
fun tvPlayer(context: Context): ExoPlayer {
    val http = OkHttpDataSource.Factory(videoHttp).setUserAgent(USER_AGENT)
    // A refusal from the provider (4xx) goes straight to keepPlaying, which paces the next tries; other
    // load errors keep ExoPlayer's own quick retries.
    val errors = object : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val e = info.exception
            if (e is HttpDataSource.InvalidResponseCodeException && e.responseCode in 400..499) return C.TIME_UNSET
            return super.getRetryDelayMsFor(info)
        }
    }
    // Starts once 1 s of video is in (ExoPlayer's default waits for 2.5 s, which on a live stream arriving in
    // real time is a still picture for a second or two on every channel change). After a stall it waits for
    // 3 s, so a shaky stream doesn't stop and start again straight away.
    val buffering = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
            DefaultLoadControl.DEFAULT_MAX_BUFFER_MS,
            1_000,
            3_000,
        )
        .build()
    return ExoPlayer.Builder(context)
        .setLoadControl(buffering)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).setLoadErrorHandlingPolicy(errors))
        .build()
        .apply {
            playWhenReady = true
            addListener(object : Player.Listener {
                private var playing = false
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) { playing = true; Speed.switchDone("playing (moving picture)") }
                    if (state == Player.STATE_BUFFERING && playing) Speed.log("stalled: waiting for more video")
                    if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) playing = false
                }
                override fun onRenderedFirstFrame() { Speed.switchStep("first still picture") }
            })
            addListener(SoundFocus(context, this))
        }
}

/**
 * Asks the TV for the sound whenever the player starts, so music from another app stops. While something else
 * needs it for a moment (the assistant), the channel goes quiet and keeps playing: pausing live TV would leave
 * a still picture.
 */
@Suppress("DEPRECATION") // the replacement needs Android 8; this does the same on all of them
private class SoundFocus(context: Context, private val player: Player) : Player.Listener, AudioManager.OnAudioFocusChangeListener {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var quietFrom = -1f // the volume to go back to, while quiet

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying || quietFrom >= 0f) return
        audio?.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
    }

    override fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                if (quietFrom < 0f) { quietFrom = player.volume; player.volume = quietFrom * 0.15f }
            // Back, or gone for good to something that's now playing over us: be heard again rather than stay quiet.
            else -> if (quietFrom >= 0f) { player.volume = quietFrom; quietFrom = -1f }
        }
    }

    // Stopped (the Home button, or between two channels): the sound is free again.
    override fun onPlaybackStateChanged(state: Int) {
        if (state != Player.STATE_IDLE) return
        onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        audio?.abandonAudioFocus(this)
    }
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
 * Small preview of [url], with sound, on [player], the app's one player: providers often allow one stream
 * at a time, so the preview never opens a second. Already playing [url] (opened from the full screen
 * player) just carries on; otherwise it waits [settleMs] after the url changes, so moving quickly
 * through a list doesn't start a stream for every row. A preview that fails, or that the provider hangs up
 * on, is tried again: after 3 seconds, then 10, then every 30.
 */
@Composable
fun ChannelPreview(player: ExoPlayer, url: String?, modifier: Modifier, settleMs: Long = 700, muted: Boolean = false) {
    var failed by remember { mutableStateOf(false) }
    var broken by remember(url) { mutableStateOf(0) } // failures in a row
    var retry by remember(url) { mutableStateOf(0) } // each bump connects again
    var playing by remember(url) { mutableStateOf(false) }
    DisposableEffect(player, url) {
        // Sound stays on (going from the player to the guide shouldn't go quiet), except where [muted] asks.
        player.volume = if (muted) 0f else 1f
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true; playing = false; broken++ }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) { failed = false; playing = true }
                if (state == Player.STATE_ENDED) { playing = false; broken++ } // live TV never ends: the provider hung up
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    // Home button: close the stream; back in the app, open it again.
    var resumed by remember { mutableStateOf(0) }
    var inBackground by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { inBackground = true; player.stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (inBackground) { inBackground = false; resumed++ } }
    // The first channel shown starts at once; after that, a pause so scrolling doesn't open every channel.
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(broken) {
        if (broken == 0) return@LaunchedEffect
        delay(when (broken) { 1 -> 3_000L; 2 -> 10_000L; else -> 30_000L })
        if (!inBackground) retry++
    }
    LaunchedEffect(playing) { if (playing) { delay(30_000); broken = 0 } } // steady again
    LaunchedEffect(url, resumed, retry) {
        if (url != null && player.isOn(url)) { first = false; return@LaunchedEffect }
        player.stop() // the old channel goes at once, the new one after a pause
        failed = false
        if (url == null) return@LaunchedEffect
        if (!first) delay(settleMs)
        first = false
        player.switchTo(url)
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        VideoSurface(player, Modifier.fillMaxSize())
        if (failed) Text("No preview", fontSize = 13.sp, color = Palette.muted)
    }
}

/**
 * True when the player is already loading or playing [url] without an error. A stream the provider has closed
 * (ended) isn't on: whoever wants it has to connect again.
 */
fun Player.isOn(url: String): Boolean =
    currentMediaItem?.localConfiguration?.uri?.toString() == url && playerError == null &&
        playbackState != Player.STATE_IDLE && playbackState != Player.STATE_ENDED

fun Player.playUrl(url: String) {
    setMediaItem(MediaItem.fromUri(url))
    prepare()
    playWhenReady = true
}

/**
 * Switches the player to [url]. The old stream's connection is closed first (waiting up to 2 seconds
 * for it), so a provider that allows one stream at a time doesn't refuse the new one. [force] reconnects
 * even when it's already on [url] (a stream that froze).
 */
suspend fun Player.switchTo(url: String, force: Boolean = false) {
    if (!force && isOn(url)) return
    Speed.switchStarted()
    stop()
    // The player closes its connection in its own time (on a real provider up to 2 s); cut it at once.
    VideoCalls.cancelAll()
    withTimeoutOrNull(2000) { VideoCalls.open.first { it == 0 } }
    Speed.switchStep("old stream closed")
    playUrl(url)
}
