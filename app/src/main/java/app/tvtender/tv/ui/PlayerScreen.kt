package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.NowNext
import kotlinx.coroutines.delay

/** What's shown over the video. */
enum class Overlay { None, Channels, Options }

private const val PAGE = 8

/**
 * Full screen video. The remote works like the usual IPTV players:
 * - Up/Down (or channel keys): previous/next channel in the list it was started from
 * - Left: channel list over the video (the stream carries on until OK picks another)
 * - Right: back to the channel watched before
 * - OK/Info: channel name and what's on
 * - Back: TV guide · Menu: options
 * A channel that stops is tried again a few times before saying so.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    channels: List<Channel>,
    start: Channel,
    player: ExoPlayer,
    streamUrl: (Channel) -> String,
    guide: (Channel) -> NowNext? = { null },
    onWantGuide: (Channel) -> Unit = {},
    onWatching: (Channel) -> Unit = {},
    onGuide: (Channel) -> Unit = {},
    isFavourite: (Channel) -> Boolean = { false },
    onToggleFavourite: (Channel) -> Unit = {},
    onChannels: (Channel) -> Unit = {},
    onSettings: () -> Unit = {},
    startOverlay: Overlay = Overlay.None,
) {
    var index by remember { mutableIntStateOf(channels.indexOf(start).coerceAtLeast(0)) }
    var previous by remember { mutableIntStateOf(-1) }
    var banner by remember { mutableIntStateOf(0) } // bumps to show the channel name again
    var error by remember { mutableStateOf<String?>(null) }
    var retries by remember { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf(startOverlay) }
    var pick by remember { mutableIntStateOf(index) } // selection in the channel list
    val channel = channels.getOrElse(index) { start }

    // The app's one player (see tvPlayer): the guide's preview may already be playing this channel.
    DisposableEffect(player) {
        player.volume = 1f
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "Can't play ${channels.getOrNull(index)?.name ?: "this channel"} right now."
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) { error = null; retries = 0 }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(channel.id) {
        onWatching(channel)
        onWantGuide(channel)
        error = null
        retries = 0
        val url = streamUrl(channel)
        player.switchTo(url)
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

    val view = androidx.compose.ui.platform.LocalView.current
    val focus = remember { FocusRequester() }
    // The options panel takes focus while it's open; everything else is keys on the video box.
    LaunchedEffect(overlay == Overlay.Options) { if (overlay != Overlay.Options) runCatching { focus.requestFocus() } }
    // The TV keyboard can come back from the setup screen when the video starts: close it.
    LaunchedEffect(Unit) {
        repeat(3) {
            view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
            delay(400)
        }
    }
    BackHandler { onGuide(channel) } // in an overlay, Back closes it instead (onPreviewKeyEvent below)

    fun goTo(i: Int) {
        if (channels.isEmpty()) return
        val to = i.mod(channels.size)
        if (to == index) return
        previous = index
        index = to
        banner++
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onPreviewKeyEvent {
                // Back closes an overlay (seen here first, whatever has focus inside it).
                if (it.key == Key.Back && overlay != Overlay.None) {
                    if (it.type == KeyEventType.KeyUp) overlay = Overlay.None
                    return@onPreviewKeyEvent true
                }
                // Menu opens and closes the options. Its key-up is taken too: Android would otherwise open
                // its own (empty) options menu, and the next Back would only close that.
                if (it.key == Key.Menu) {
                    if (it.type == KeyEventType.KeyDown) overlay = if (overlay == Overlay.Options) Overlay.None else Overlay.Options
                    return@onPreviewKeyEvent true
                }
                false
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (overlay) {
                    Overlay.Options -> false // its items have focus
                    Overlay.Channels -> when (it.key) {
                        Key.DirectionUp -> { pick = (pick - 1).mod(channels.size); true }
                        Key.DirectionDown -> { pick = (pick + 1).mod(channels.size); true }
                        Key.ChannelUp, Key.PageUp, Key.MediaRewind -> { pick = (pick - PAGE).coerceAtLeast(0); true }
                        Key.ChannelDown, Key.PageDown, Key.MediaFastForward -> { pick = (pick + PAGE).coerceAtMost(channels.lastIndex); true }
                        Key.DirectionCenter, Key.Enter -> { goTo(pick); overlay = Overlay.None; true }
                        Key.DirectionRight, Key.DirectionLeft -> { overlay = Overlay.None; true }
                        else -> false
                    }
                    Overlay.None -> when (it.key) {
                        Key.DirectionUp, Key.ChannelUp -> { goTo(index - 1); true }
                        Key.DirectionDown, Key.ChannelDown -> { goTo(index + 1); true }
                        Key.DirectionLeft -> { pick = index; overlay = Overlay.Channels; true }
                        Key.DirectionRight -> { if (previous in channels.indices) goTo(previous); true }
                        Key.DirectionCenter, Key.Enter, Key.Info -> { banner++; true }
                        // Many boxes keep the Guide button for Android TV's own app; Back opens the guide too.
                        Key.Guide -> { onGuide(channel); true }
                        else -> false
                    }
                }
            }
            .focusable(),
    ) {
        // Not focusable: the remote's keys go to the Compose box above, and no keyboard is ever asked for.
        VideoSurface(player, Modifier.fillMaxSize())
        if ((banner >= 0 || error != null) && overlay == Overlay.None) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(48.dp)
                    .background(Palette.panel.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text("${channel.number}  ${channel.name}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                guide(channel)?.let { g ->
                    g.now?.let { Text("Now  ${it.start}–${it.end}  ${it.title}", fontSize = 17.sp, color = Palette.text) }
                    g.next?.let { Text("Next  ${it.start}  ${it.title}", fontSize = 15.sp, color = Palette.muted) }
                }
                error?.let {
                    Text(if (retries < 3) "$it Trying again…" else "$it Try another channel, or try again later.", fontSize = 16.sp, color = Palette.amber)
                }
            }
        }
        when (overlay) {
            Overlay.Channels -> ChannelOverlay(channels, pick, index, guide, onWantGuide)
            Overlay.Options -> OptionsOverlay(
                channel,
                favourite = isFavourite(channel),
                onFavourite = { onToggleFavourite(channel) },
                onGuide = { onGuide(channel) },
                onChannels = { onChannels(channel) },
                onSettings = onSettings,
            )
            Overlay.None -> {}
        }
    }
}

/** Channel list down the left of the video; [pick] is the selection, [playing] the channel on screen. */
@Composable
private fun ChannelOverlay(channels: List<Channel>, pick: Int, playing: Int, guide: (Channel) -> NowNext?, onWant: (Channel) -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (pick - 3).coerceAtLeast(0))
    LaunchedEffect(pick) { list.animateScrollToItem((pick - 3).coerceAtLeast(0)) }
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .width(520.dp)
                .fillMaxHeight()
                .background(Palette.bg)
                .padding(start = 32.dp, end = 20.dp, top = 28.dp, bottom = 20.dp),
        ) {
            Text("Channels", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.text)
            Text("OK to watch  ·  Back to close", fontSize = 14.sp, color = Palette.muted)
            Spacer(Modifier.height(14.dp))
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(channels, key = { _, c -> c.id }) { i, c ->
                    LaunchedEffect(c.id) { onWant(c) }
                    val sel = i == pick
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) Palette.accent else Color.Transparent)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${c.number}", fontSize = 17.sp, color = if (sel) Palette.text else Palette.muted, modifier = Modifier.width(52.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val now = guide(c)?.now?.title
                            if (now != null) Text(now, fontSize = 14.sp, color = if (sel) Palette.text else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (i == playing) Icon(Icons.Filled.PlayArrow, contentDescription = "Playing", tint = if (sel) Palette.text else Palette.accent, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        Box(Modifier.width(120.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Palette.bg, Color.Transparent))))
    }
}

/** Menu key: a few things to do with the channel on screen. */
@Composable
private fun OptionsOverlay(
    channel: Channel,
    favourite: Boolean,
    onFavourite: () -> Unit,
    onGuide: () -> Unit,
    onChannels: () -> Unit,
    onSettings: () -> Unit,
) {
    val first = remember { FocusRequester() }
    // The first item may not be placed yet on the first frame: try for a moment.
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Column(
            Modifier
                .padding(48.dp)
                .width(420.dp)
                .background(Palette.panel, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "${channel.number}  ${channel.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.text,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
            )
            Option(
                if (favourite) "Remove from favourites" else "Add to favourites",
                if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline, Palette.amber, Modifier.focusRequester(first), onFavourite,
            )
            Option("TV guide", Icons.Filled.EventNote, onClick = onGuide)
            Option("Channel list", Icons.Filled.List, onClick = onChannels)
            Option("Settings", Icons.Filled.Settings, onClick = onSettings)
        }
    }
}

@Composable
private fun Option(label: String, icon: ImageVector, tint: Color? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier,
        leadingContent = { Icon(icon, contentDescription = null, tint = tint ?: LocalContentColor.current, modifier = Modifier.size(22.dp)) },
        headlineContent = { Text(label, fontSize = 17.sp) },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Palette.text,
            focusedContainerColor = Palette.accent,
            focusedContentColor = Palette.text,
        ),
    )
}
