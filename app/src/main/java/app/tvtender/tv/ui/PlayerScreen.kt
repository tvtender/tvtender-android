package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import kotlinx.coroutines.delay

/**
 * Full screen video. Up/Down (or channel keys) change channel within the list it was started from,
 * Back goes back to the list. A channel that stops is tried again a few times before saying so.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    channels: List<Channel>,
    start: Channel,
    streamUrl: (Channel) -> String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var index by remember { mutableIntStateOf(channels.indexOf(start).coerceAtLeast(0)) }
    var banner by remember { mutableIntStateOf(0) } // bumps to show the channel name again
    var error by remember { mutableStateOf<String?>(null) }
    var retries by remember { mutableIntStateOf(0) }
    val channel = channels.getOrElse(index) { start }

    val player = remember {
        // TV Tender answers /live/... with a redirect to the provider, often from https to http.
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(app.tvtender.tv.data.USER_AGENT)
        ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build().apply { playWhenReady = true }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "Can't play ${channels.getOrNull(index)?.name ?: "this channel"} right now."
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) { error = null; retries = 0 }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(channel.id) {
        error = null
        retries = 0
        player.setMediaItem(MediaItem.fromUri(streamUrl(channel)))
        player.prepare()
    }
    // Try again a few times: provider streams often drop for a moment.
    LaunchedEffect(error) {
        if (error != null && retries < 3) {
            delay(3000)
            retries++
            player.prepare()
        }
    }
    LaunchedEffect(banner, channel.id) { delay(4000); banner = -1 }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onBack)

    fun zap(step: Int) {
        if (channels.isEmpty()) return
        index = (index + step).mod(channels.size)
        banner++
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionUp, Key.ChannelUp -> { zap(-1); true }
                    Key.DirectionDown, Key.ChannelDown -> { zap(1); true }
                    Key.DirectionCenter, Key.Enter, Key.Info -> { banner++; true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        AndroidView(
            factory = { PlayerView(it).apply { useController = false; this.player = player; keepScreenOn = true } },
            modifier = Modifier.fillMaxSize(),
        )
        if (banner >= 0 || error != null) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(48.dp)
                    .background(Palette.panel.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text("${channel.number}  ${channel.name}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                error?.let {
                    Text(if (retries < 3) "$it Trying again…" else "$it Try another channel, or try again later.", fontSize = 16.sp, color = Palette.amber)
                }
            }
        }
    }
}
