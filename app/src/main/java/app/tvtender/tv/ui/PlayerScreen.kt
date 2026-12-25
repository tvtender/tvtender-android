package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.runtime.produceState
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.NowNext
import kotlinx.coroutines.delay

/** What's shown over the video. */
enum class Overlay { None, Channels, Options, Audio, Subtitles, Sleep }

/** Overlays whose items take focus (the rest are keys on the video box). */
private val Overlay.hasItems get() = this == Overlay.Options || this == Overlay.Audio || this == Overlay.Subtitles || this == Overlay.Sleep

private const val PAGE = 8

/**
 * Full screen video. The remote works like the usual IPTV players:
 * - Up/Down (or channel keys): previous/next channel in the list it was started from
 * - Left: channel list over the video (the stream carries on until OK picks another)
 * - Right: back to the channel watched before
 * - OK/Info: channel name and what's on
 * - Back: TV guide · Menu, or OK held (many remotes have no Menu): options (with audio and subtitle choices when the channel has them)
 * A channel that fails or freezes is tried again for as long as it's on screen (see [keepPlaying]).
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
    /** Every channel a number key can reach; [onOtherChannel] plays one that isn't in [channels]. */
    allChannels: List<Channel> = channels,
    onOtherChannel: (Channel) -> Unit = {},
    /** Back, when the player was opened from somewhere other than the guide (Sports); else Back opens the guide. */
    onBack: ((Channel) -> Unit)? = null,
    reports: app.tvtender.tv.data.TroubleReports? = null,
) {
    var index by remember { mutableIntStateOf(channels.indexOf(start).coerceAtLeast(0)) }
    var previous by remember { mutableIntStateOf(-1) }
    var banner by remember { mutableIntStateOf(0) } // bumps to show the channel name again
    var overlay by remember { mutableStateOf(startOverlay) }
    var pick by remember { mutableIntStateOf(index) } // selection in the channel list
    val channel = channels.getOrElse(index) { start }

    // The app's one player (see tvPlayer): the guide's preview may already be playing this channel.
    LaunchedEffect(player) { player.volume = 1f }
    LaunchedEffect(channel.id) {
        onWatching(channel)
        onWantGuide(channel)
    }
    // Starts the channel and keeps it going: retries, frozen streams, lost internet, the Home button.
    val playback = keepPlaying(player, streamUrl(channel))
    val error = troubleText(playback, channel.name)
    MatchFrameRate(player, channel.id, film = false)
    // The person who runs TV Tender hears about channels that won't play.
    if (reports != null) {
        val current by androidx.compose.runtime.rememberUpdatedState(channel.id to playback)
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(reports) {
            while (true) {
                val (id, p) = current
                // Offline is the TV's own trouble: neither playing nor the channel's fault.
                // Nor is anything news while another app is in front: the stream is closed then.
                val shown = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                if (shown && p.trouble != Trouble.Offline) reports.update(id, p.trouble?.reportAs, p.failures, playing = p.trouble == null && !p.loading)
                delay(1_000)
            }
        }
        androidx.compose.runtime.DisposableEffect(reports) { onDispose { reports.leave() } }
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { reports.leave() }
    }
    LaunchedEffect(banner, channel.id) { delay(4000); banner = -1 }

    val view = androidx.compose.ui.platform.LocalView.current
    val focus = remember { FocusRequester() }
    // The options panel takes focus while it's open; everything else is keys on the video box.
    LaunchedEffect(overlay.hasItems) { if (!overlay.hasItems) runCatching { focus.requestFocus() } }
    val tracks = rememberTracks(player)
    val audio = audioChoices(tracks)
    val subtitles = subtitleChoices(tracks)
    // The TV keyboard can come back from the setup screen when the video starts: close it.
    LaunchedEffect(Unit) {
        repeat(3) {
            view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
            delay(400)
        }
    }
    BackHandler { onBack?.invoke(channel) ?: onGuide(channel) } // in an overlay, Back closes it instead (onPreviewKeyEvent below)

    fun goTo(i: Int) {
        if (channels.isEmpty()) return
        val to = i.mod(channels.size)
        if (to == index) return
        previous = index
        index = to
        banner++
    }

    // Number keys: a channel in this list plays here; any other one starts the player on its own group.
    val numbers = rememberNumberEntry(allChannels) { ch ->
        val i = channels.indexOfFirst { it.id == ch.id }
        if (i >= 0) goTo(i) else onOtherChannel(ch)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onPreviewKeyEvent {
                if (overlay == Overlay.None && numbers.onKey(it)) return@onPreviewKeyEvent true
                // Back closes an overlay (seen here first, whatever has focus inside it).
                if (it.key == Key.Back && overlay != Overlay.None) {
                    // From the audio or subtitle list, Back goes back to the options.
                    if (it.type == KeyEventType.KeyUp) overlay = if (overlay.hasItems && overlay != Overlay.Options) Overlay.Options else Overlay.None
                    return@onPreviewKeyEvent true
                }
                // Menu opens and closes the options. Its key-up is taken too: Android would otherwise open
                // its own (empty) options menu, and the next Back would only close that.
                if (it.key == Key.Menu) {
                    if (it.type == KeyEventType.KeyDown) overlay = if (overlay.hasItems) Overlay.None else Overlay.Options
                    return@onPreviewKeyEvent true
                }
                false
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (overlay) {
                    Overlay.Options, Overlay.Audio, Overlay.Subtitles, Overlay.Sleep -> false // their items have focus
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
                        Key.DirectionCenter, Key.Enter, Key.Info -> { if (it.isHeldOk()) overlay = Overlay.Options else banner++; true }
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
        if (overlay == Overlay.None) {
            LoadingOverlay(playback.loading, Modifier.fillMaxSize())
        }
        if ((banner >= 0 || error != null) && overlay == Overlay.None) {
            Banner(channel, guide(channel), error, Modifier.align(Alignment.BottomStart))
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
                audio = audio.takeIf { it.size > 1 }?.firstOrNull { it.selected }?.label ?: if (audio.size > 1) "" else null,
                subtitles = subtitles.firstOrNull { it.selected }?.label,
                onAudio = { overlay = Overlay.Audio },
                onSubtitles = { overlay = Overlay.Subtitles },
                onSleep = { overlay = Overlay.Sleep },
            )
            Overlay.Audio -> TrackOverlay("Audio", audio) { choose(player, androidx.media3.common.C.TRACK_TYPE_AUDIO, it); overlay = Overlay.None }
            Overlay.Subtitles -> TrackOverlay("Subtitles", subtitles) { choose(player, androidx.media3.common.C.TRACK_TYPE_TEXT, it); overlay = Overlay.None }
            Overlay.Sleep -> SleepOverlay { overlay = Overlay.None }
            Overlay.None -> {}
        }
        NumberBox(numbers, Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = 40.dp))
    }
}

/**
 * Channel name and what's on, along the bottom of the video over a dark fade: shown for a few seconds on a
 * channel change or OK, and for as long as there's a problem ([error], in amber).
 */
@Composable
private fun Banner(channel: Channel, guide: NowNext?, error: String?, modifier: Modifier) {
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(15_000); value = System.currentTimeMillis() } }
    Box(
        modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.3f to Color.Black.copy(alpha = 0.75f),
                    0.55f to Color.Black,
                    1f to Color.Black,
                ),
            )
            .padding(start = 48.dp, end = 48.dp, top = 120.dp, bottom = 36.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel, Modifier.size(width = 72.dp, height = 44.dp))
            Spacer(Modifier.width(20.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${channel.number}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                    Spacer(Modifier.width(10.dp))
                    Text(channel.name, fontSize = 16.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val p = guide?.now
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p?.title ?: channel.name, fontSize = 26.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (p != null) ProgramTags(p.flags, Modifier.padding(start = 12.dp))
                }
                // The episode line (or a game's matchup) when the guide has one.
                p?.subTitle?.takeIf { it.isNotBlank() && it != p.title }?.let {
                    Text(it, fontSize = 16.sp, color = SUBTITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                }
                if (p != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${p.start} – ${p.end}", fontSize = 14.sp, color = Palette.muted)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(width = 120.dp, height = 2.dp).background(Palette.border)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(p.progressAt(now)).background(Palette.accent))
                    }
                    if (p.endMs > now) {
                        Spacer(Modifier.width(12.dp))
                        Text("${minutes(p.endMs - now)} left", fontSize = 14.sp, color = Palette.muted)
                    }
                    guide.next?.let {
                        Spacer(Modifier.width(28.dp))
                        Text("NEXT", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.dim, letterSpacing = 1.sp)
                        Spacer(Modifier.width(10.dp))
                        Text("${it.start}  ${it.title}", fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                error?.let { Spacer(Modifier.height(6.dp)); Text(it, fontSize = 16.sp, color = Palette.amber) }
            }
        }
    }
}

/** Channel list down the left of the video; [pick] is the selection, [playing] the channel on screen. */
@Composable
private fun ChannelOverlay(channels: List<Channel>, pick: Int, playing: Int, guide: (Channel) -> NowNext?, onWant: (Channel) -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (pick - 3).coerceAtLeast(0))
    GlideToPick(list, { pick }, 52.dp)
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .width(440.dp)
                .fillMaxHeight()
                .background(Palette.bg.copy(alpha = 0.96f))
                .padding(start = 20.dp, end = 12.dp, top = 28.dp, bottom = 16.dp),
        ) {
            Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("CHANNELS · ${channels.size}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp)
                Spacer(Modifier.width(12.dp))
                Text("OK to watch · Back to close", fontSize = 12.sp, color = Palette.dim)
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(state = list) {
                itemsIndexed(channels, key = { _, c -> c.id }) { i, c ->
                    LaunchedEffect(c.id) { onWant(c) }
                    val sel = i == pick
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (sel) Palette.highlight else Color.Transparent)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!app.tvtender.tv.data.GuideLook.hideNumbers) Text("${c.number}", fontSize = 14.sp, color = if (sel) Palette.onHighlightMuted else Palette.dim, maxLines = 1, modifier = Modifier.width(40.dp))
                        ChannelLogo(c, Modifier.size(width = 40.dp, height = 24.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                c.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = when { sel -> Palette.onHighlight; i == playing -> Palette.accent; else -> Palette.text },
                            )
                            val now = guide(c)?.now?.title
                            if (now != null) Text(now, fontSize = 13.sp, color = if (sel) Palette.onHighlightMuted else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.border))
    }
}

/** Menu key: a few things to do with the channel on screen, on a card like the home screen's menu. */
@Composable
private fun OptionsOverlay(
    channel: Channel,
    favourite: Boolean,
    onFavourite: () -> Unit,
    onGuide: () -> Unit,
    onChannels: () -> Unit,
    onSettings: () -> Unit,
    /** The audio track playing, when there's more than one to choose from; null hides the item. */
    audio: String? = null,
    /** The subtitles showing ("Off" or a language), when the channel has any; null hides the item. */
    subtitles: String? = null,
    onAudio: () -> Unit = {},
    onSubtitles: () -> Unit = {},
    onSleep: () -> Unit = {},
) {
    val first = remember { FocusRequester() }
    // The first item may not be placed yet on the first frame: try for a moment.
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.BottomStart) {
        val shape = RoundedCornerShape(6.dp)
        Column(
            Modifier
                .ignoreOpeningOk()
                .padding(start = 32.dp, bottom = 32.dp)
                .width(320.dp)
                .clip(shape)
                .background(Palette.panel)
                .border(1.dp, Palette.border, shape)
                .padding(vertical = 16.dp, horizontal = 6.dp),
        ) {
            Row(Modifier.padding(start = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(channel, Modifier.size(width = 34.dp, height = 20.dp))
                Spacer(Modifier.width(10.dp))
                Text("${channel.number}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                Spacer(Modifier.width(8.dp))
                Text(channel.name, fontSize = 15.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Option(
                if (favourite) "Remove from favorites" else "Add to favorites",
                if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline, Palette.amber, Modifier.focusRequester(first), onFavourite,
            )
            Option("TV guide", Icons.Filled.EventNote, onClick = onGuide)
            Option("Channel groups", Icons.Filled.List, onClick = onChannels)
            if (audio != null) Option(if (audio.isEmpty()) "Audio" else "Audio · $audio", Icons.Filled.Audiotrack, onClick = onAudio)
            if (subtitles != null) Option("Subtitles · $subtitles", Icons.Filled.Subtitles, onClick = onSubtitles)
            Option(sleepText(), Icons.Filled.Bedtime, onClick = onSleep)
            Option("Settings", Icons.Filled.Settings, onClick = onSettings)
        }
    }
}

/** "Sleep timer · 23 min left". */
@Composable
internal fun sleepText(): String {
    app.tvtender.tv.data.Rest.tick // read, so the minutes count down on screen
    return "Sleep timer · " + app.tvtender.tv.data.Rest.sleepLabel(android.os.SystemClock.elapsedRealtime())
}

/** Sets or stops the sleep timer. */
@Composable
internal fun SleepOverlay(onDone: () -> Unit) {
    val rest = app.tvtender.tv.data.Rest
    val choices = rest.SLEEP_CHOICES.map { TrackChoice(rest.lengthLabel(it), null, it, it == 0 && rest.sleepAt == null) }
    TrackOverlay("Sleep timer", choices) { rest.sleepIn(it.index, android.os.SystemClock.elapsedRealtime()); onDone() }
}

/** A list of audio or subtitle tracks over the video, the one playing ticked and selected first. */
@Composable
internal fun TrackOverlay(title: String, choices: List<TrackChoice>, onPick: (TrackChoice) -> Unit) {
    val first = remember { FocusRequester() }
    val start = choices.indexOfFirst { it.selected }.coerceAtLeast(0)
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.BottomStart) {
        val shape = RoundedCornerShape(6.dp)
        Column(
            Modifier
                .ignoreOpeningOk()
                .padding(start = 32.dp, bottom = 32.dp)
                .width(320.dp)
                .clip(shape)
                .background(Palette.panel)
                .border(1.dp, Palette.border, shape)
                .padding(vertical = 16.dp, horizontal = 6.dp),
        ) {
            Text(title.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(start = 14.dp, bottom = 10.dp))
            if (choices.isEmpty()) Text("Nothing to choose here.", fontSize = 15.sp, color = Palette.muted, modifier = Modifier.padding(start = 14.dp))
            choices.forEachIndexed { i, c ->
                TvRow({ onPick(c) }, (if (i == start) Modifier.focusRequester(first) else Modifier).fillMaxWidth()) { focused ->
                    Text(c.label, fontSize = 16.sp, color = onFocus(focused), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (c.selected) Text("✓", fontSize = 15.sp, color = if (focused) Palette.onHighlight else Palette.accent)
                }
            }
        }
    }
}

@Composable
private fun Option(label: String, icon: ImageVector, tint: Color? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvRow(onClick, modifier.fillMaxWidth()) { focused ->
        Icon(icon, contentDescription = null, tint = if (focused) Palette.onHighlight else tint ?: Palette.muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 16.sp, color = onFocus(focused))
    }
}
