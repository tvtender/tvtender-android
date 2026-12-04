package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Text
import app.tvtender.tv.R
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.Programme
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.util.Date

private const val HALF_HOUR = 30 * 60_000L
private const val WINDOW = 5 * HALF_HOUR // two and a half hours across the screen
private val ROW = 42.dp
private val CHANNEL_COL = 180.dp
private const val GUIDE_PAGE = 8 // rows on screen

/**
 * TV guide: one row per channel, programmes as blocks sized by length on a 2½-hour window.
 * Left/Right move between programmes (the window follows), Up/Down change channel at the same time,
 * OK plays the channel, Rewind/Fast forward (or channel keys) page up/down, Back goes to the channel groups. With [player] and [previewUrl], the selected channel plays muted top left (on the app's one player). [programmes] may be empty until loaded ([onWant]).
 */
@Composable
fun GuideScreen(
    title: String,
    channels: List<Channel>,
    programmes: (Channel) -> List<Programme>,
    onWant: (Channel) -> Unit = {},
    startChannel: Int? = null,
    onPlay: (Channel) -> Unit = {},
    player: ExoPlayer? = null,
    previewUrl: ((Channel) -> String)? = null,
    loading: Boolean = false,
    onBack: (Channel?) -> Unit = {},
) {
    val context = LocalContext.current
    val timeFormat = remember { android.text.format.DateFormat.getTimeFormat(context) }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }
    var row by remember { mutableIntStateOf(channels.indexOfFirst { it.id == startChannel }.coerceAtLeast(0)) }
    // The time the selection follows: moving up/down picks the programme on at this time.
    var at by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var windowStart by remember { mutableLongStateOf(System.currentTimeMillis() / HALF_HOUR * HALF_HOUR) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (row - 2).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val channel = channels.getOrNull(row)
    BackHandler { onBack(channel) }
    val rowProgs = channel?.let(programmes).orEmpty()
    val selected = rowProgs.firstOrNull { it.startMs <= at && it.endMs > at }

    fun keepVisible(start: Long, end: Long) {
        if (start < windowStart) windowStart = maxOf(start / HALF_HOUR * HALF_HOUR, now / HALF_HOUR * HALF_HOUR - 2 * HALF_HOUR)
        else if (minOf(end, start + 2 * HALF_HOUR) > windowStart + WINDOW) windowStart = (start / HALF_HOUR * HALF_HOUR) - HALF_HOUR
    }
    fun step(dir: Int) {
        val cur = selected
        val target = if (dir > 0) rowProgs.firstOrNull { it.startMs >= (cur?.endMs ?: at) } else rowProgs.lastOrNull { it.endMs <= (cur?.startMs ?: at) && it.endMs > now - 2 * HALF_HOUR }
        if (target != null) { at = maxOf(target.startMs, now.coerceAtMost(target.endMs - 1)).coerceIn(target.startMs, target.endMs - 1); keepVisible(target.startMs, target.endMs) }
        else { at = (at + dir * HALF_HOUR).coerceAtLeast(now - 2 * HALF_HOUR); keepVisible(at, at + HALF_HOUR) }
    }
    LaunchedEffect(row) { list.animateScrollToItem((row - 2).coerceAtLeast(0)) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.bg)
            .focusRequester(focus)
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionUp -> { row = (row - 1).coerceAtLeast(0); true }
                    Key.DirectionDown -> { row = (row + 1).coerceAtMost(channels.lastIndex); true }
                    Key.ChannelUp, Key.PageUp, Key.MediaRewind -> { row = (row - GUIDE_PAGE).coerceAtLeast(0); true }
                    Key.ChannelDown, Key.PageDown, Key.MediaFastForward -> { row = (row + GUIDE_PAGE).coerceAtMost(channels.lastIndex); true }
                    Key.DirectionRight -> { step(1); true }
                    Key.DirectionLeft -> { step(-1); true }
                    Key.DirectionCenter, Key.Enter -> { channel?.let(onPlay); true }
                    else -> false
                }
            }
            .focusable()
            .padding(horizontal = 32.dp, vertical = 16.dp),
    ) {
        // What's selected
        Row(Modifier.fillMaxWidth().height(128.dp)) {
            if (player != null && previewUrl != null) {
                ChannelPreview(player, channel?.let(previewUrl), Modifier.size(width = 228.dp, height = 128.dp).clip(RoundedCornerShape(8.dp)))
                Spacer(Modifier.width(24.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, color = Palette.muted)
                Spacer(Modifier.height(6.dp))
                Text(selected?.title ?: channel?.name.orEmpty(), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                val onNow = selected != null && selected.startMs <= now && selected.endMs > now
                Text(
                    listOfNotNull(
                        channel?.let { "${it.number}  ${it.name}" },
                        selected?.let { "${timeFormat.format(Date(it.startMs))}–${timeFormat.format(Date(it.endMs))}" },
                        if (onNow) "on now" else null,
                    ).joinToString("  ·  "),
                    fontSize = 16.sp, color = if (onNow) Palette.accent else Palette.muted,
                )
                Spacer(Modifier.height(8.dp))
                Text(selected?.description.orEmpty().ifBlank { if (selected != null) "" else if (loading) "Loading the guide…" else "No guide for this time" }, fontSize = 15.sp, color = Palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.End) {
                Image(painterResource(R.drawable.logo), contentDescription = "TV Tender", modifier = Modifier.height(28.dp))
                Spacer(Modifier.weight(1f))
                Text(
                    if (selected != null && selected.startMs <= now && selected.endMs > now) "OK to watch  ·  Back for channel groups" else "Back for channel groups",
                    fontSize = 13.sp, color = Palette.muted,
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gridWidth = maxWidth - CHANNEL_COL
            val x = { t: Long -> gridWidth * ((t - windowStart).toFloat() / WINDOW) }
            Column {
                // Time ruler
                Row(Modifier.height(28.dp)) {
                    Box(Modifier.width(CHANNEL_COL)) {
                        Text(Date(windowStart).let { android.text.format.DateFormat.format("EEE d MMM", it).toString() }, fontSize = 14.sp, color = Palette.muted, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                    }
                    Box(Modifier.width(gridWidth).fillMaxHeight()) {
                        for (i in 0 until 5) {
                            val t = windowStart + i * HALF_HOUR
                            Text(timeFormat.format(Date(t)), fontSize = 14.sp, color = Palette.muted, modifier = Modifier.offset(x = x(t) + 6.dp, y = 4.dp))
                        }
                    }
                }
                Box {
                    LazyColumn(state = list) {
                        itemsIndexed(channels, key = { _, c -> c.id }) { i, ch ->
                            LaunchedEffect(ch.id) { onWant(ch) }
                            GuideRow(ch, programmes(ch), i == row, at, now, windowStart, gridWidth, x)
                        }
                    }
                    // Now line
                    if (now in windowStart..(windowStart + WINDOW)) {
                        Box(Modifier.offset(x = CHANNEL_COL + x(now) - 1.dp).width(2.dp).fillMaxHeight().background(Palette.amber))
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideRow(
    ch: Channel,
    progs: List<Programme>,
    isRow: Boolean,
    at: Long,
    now: Long,
    windowStart: Long,
    gridWidth: Dp,
    x: (Long) -> Dp,
) {
    Row(Modifier.height(ROW).padding(vertical = 2.dp)) {
        Row(
            Modifier.width(CHANNEL_COL).fillMaxHeight().padding(end = 6.dp).clip(RoundedCornerShape(3.dp))
                .background(if (isRow) Palette.panel2 else Palette.panel).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${ch.number}", fontSize = 14.sp, color = Palette.muted, modifier = Modifier.width(28.dp))
            Box(Modifier.size(width = 36.dp, height = 24.dp), contentAlignment = Alignment.Center) {
                if (ch.logo != null) AsyncImage(ch.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                else Text(ch.name.take(3).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Palette.muted)
            }
            Spacer(Modifier.width(6.dp))
            Text(ch.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.width(gridWidth).fillMaxHeight().clip(RoundedCornerShape(3.dp))) {
            val end = windowStart + WINDOW
            val shown = progs.filter { it.endMs > windowStart && it.startMs < end }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(end = 3.dp).clip(RoundedCornerShape(3.dp)).background(Palette.panel)
                    .then(if (isRow) Modifier.border(2.dp, Palette.accent, RoundedCornerShape(3.dp)) else Modifier), contentAlignment = Alignment.CenterStart) {
                    Text(ch.name, fontSize = 14.sp, color = Palette.muted, modifier = Modifier.padding(horizontal = 12.dp))
                }
            }
            shown.forEach { p ->
                val left = x(maxOf(p.startMs, windowStart))
                val width = x(minOf(p.endMs, end)) - left
                val selected = isRow && p.startMs <= at && p.endMs > at
                val airing = p.startMs <= now && p.endMs > now
                Box(
                    Modifier.offset(x = left).width(width).fillMaxHeight().padding(end = 3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            when {
                                selected -> Palette.accent
                                airing -> Palette.panel2
                                p.endMs <= now -> Palette.bg
                                else -> Palette.panel
                            },
                        )
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(p.title, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (p.endMs <= now && !selected) Palette.muted else Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

