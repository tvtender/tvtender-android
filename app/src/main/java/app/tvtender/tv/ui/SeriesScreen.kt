package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.data.Episode
import app.tvtender.tv.data.Film
import app.tvtender.tv.data.FilmLibrary
import app.tvtender.tv.data.SeriesProgressStore
import coil.compose.AsyncImage

private enum class SeriesArea { Play, Seasons, Episodes }

/** "S1 E3". */
fun Episode.tag(): String = "S$season E$number"

/**
 * One series: its details and a Play button (Continue S1 E3, or the next episode), the seasons, then the
 * season's episodes.
 *
 * Keys: Up/Down move between Play, the seasons and the episodes; Left/Right pick a season; OK plays.
 */
@Composable
fun SeriesScreen(
    library: FilmLibrary,
    progress: SeriesProgressStore,
    show: Film,
    startEpisode: Int?,
    onPlay: (Episode, startMs: Long) -> Unit,
    onBack: () -> Unit,
) {
    var data by remember { mutableStateOf(library.cachedSeries(show.id)) }
    var loaded by remember { mutableStateOf(data != null) }
    LaunchedEffect(show.id) { if (data == null) { data = runCatching { library.series(show) }.getOrNull(); loaded = true } }
    val last = remember { progress.last(show.id) }
    val watched = remember { progress.watched }
    val episodes = data?.episodes.orEmpty()
    val seasons = remember(data) { data?.seasons.orEmpty() }

    // What Play plays: the episode part-watched, else the one after the last finished, else the first.
    val lastEp = last?.let { l -> episodes.firstOrNull { it.id == l.film.id } }
    val lastPart = last != null && lastEp != null && !last.finished
    val upNext: Episode? = when {
        lastEp == null -> episodes.firstOrNull()
        lastPart -> lastEp
        else -> data?.next(lastEp) ?: episodes.firstOrNull()
    }
    fun startOf(ep: Episode): Long = if (lastPart && ep.id == lastEp?.id) last!!.positionMs else 0L

    val anchor = episodes.firstOrNull { it.id == startEpisode } ?: upNext
    var season by remember(seasons) { mutableIntStateOf(seasons.indexOf(anchor?.season).coerceAtLeast(0)) }
    val inSeason = remember(data, season) { episodes.filter { it.season == seasons.getOrNull(season) } }
    var pick by remember(inSeason) { mutableIntStateOf(inSeason.indexOfFirst { it.id == anchor?.id }.coerceAtLeast(0)) }
    var area by remember { mutableStateOf(if (startEpisode != null) SeriesArea.Episodes else SeriesArea.Play) }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect } }
    BackHandler(onBack = onBack)

    val info = data?.info
    Box(
        Modifier.fillMaxSize().background(Palette.bg).focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (e.isHeldOk()) return@onKeyEvent true
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                when (area) {
                    SeriesArea.Play -> when {
                        ok -> { upNext?.let { onPlay(it, startOf(it)) }; true }
                        e.key == Key.DirectionDown -> { if (inSeason.isNotEmpty()) area = if (seasons.size > 1) SeriesArea.Seasons else SeriesArea.Episodes; true }
                        else -> false
                    }
                    SeriesArea.Seasons -> when {
                        e.key == Key.DirectionLeft -> { if (season > 0) season--; true }
                        e.key == Key.DirectionRight -> { if (season < seasons.lastIndex) season++; true }
                        e.key == Key.DirectionUp -> { area = SeriesArea.Play; true }
                        ok || e.key == Key.DirectionDown -> { if (inSeason.isNotEmpty()) area = SeriesArea.Episodes; true }
                        else -> false
                    }
                    SeriesArea.Episodes -> when (e.key) {
                        Key.DirectionUp -> { if (pick > 0) pick-- else area = if (seasons.size > 1) SeriesArea.Seasons else SeriesArea.Play; true }
                        Key.DirectionDown -> { if (pick < inSeason.lastIndex) pick++; true }
                        Key.ChannelUp, Key.PageUp -> { pick = (pick - 5).coerceAtLeast(0); true }
                        Key.ChannelDown, Key.PageDown -> { pick = (pick + 5).coerceAtMost(inSeason.lastIndex); true }
                        Key.DirectionLeft -> { if (season > 0) season--; true }
                        Key.DirectionRight -> { if (season < seasons.lastIndex) season++; true }
                        else -> if (ok) { inSeason.getOrNull(pick)?.let { onPlay(it, startOf(it)) }; true } else false
                    }
                }
            }
            .focusable(),
    ) {
        info?.backdrop?.let { b ->
            AsyncImage(b, null, contentScale = ContentScale.Crop, alpha = 0.3f, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Palette.bg, Palette.bg.copy(alpha = 0.85f), Palette.bg.copy(alpha = 0.4f)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Palette.bg), startY = 300f)))
        }
        Column(Modifier.fillMaxSize().padding(start = 56.dp, top = 36.dp, end = 56.dp)) {
            Row {
                FilmPoster(show, focused = false, poster = info?.poster ?: show.poster, caption = false, modifier = Modifier.width(120.dp))
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(show.name, fontSize = 28.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(metaLine(show, info), fontSize = 15.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    val plot = info?.plot.orEmpty()
                    Text(
                        plot.ifBlank { if (loaded) "No description for this series." else "" },
                        fontSize = 15.sp, color = Palette.text.copy(alpha = 0.85f), lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(760.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    if (upNext != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        val label = when {
                            lastPart -> "▶  Continue ${upNext.tag()}"
                            else -> "▶  Play ${upNext.tag()}"
                        }
                        Chip(label, on = area == SeriesArea.Play, strong = true)
                        if (lastPart && last!!.durationMs > 0) {
                            Spacer(Modifier.width(14.dp))
                            Text("${lengthText(((last.durationMs - last.positionMs) / 1000).toInt())} left", fontSize = 13.sp, color = Palette.muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            when {
                !loaded -> Text("Loading…", fontSize = 16.sp, color = Palette.muted)
                data == null -> Text("Couldn't load this series. Check the TV's internet connection.", fontSize = 16.sp, color = Palette.muted)
                episodes.isEmpty() -> Text("No episodes in this series yet.", fontSize = 16.sp, color = Palette.muted)
                else -> {
                    if (seasons.size > 1) {
                        val row = rememberLazyListState()
                        LaunchedEffect(season) { row.animateScrollToItem((season - 2).coerceAtLeast(0)) }
                        LazyRow(state = row, userScrollEnabled = false, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(seasons) { i, s ->
                                Chip("Season $s", on = area == SeriesArea.Seasons && i == season, picked = i == season)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    EpisodeList(inSeason, pick, area == SeriesArea.Episodes, watched, lastEp?.takeIf { lastPart }?.id, last?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f } ?: 0f)
                }
            }
        }
    }
}

/** A button or season tab, drawn by hand: the screen handles the keys itself. */
@Composable
private fun Chip(label: String, on: Boolean, picked: Boolean = false, strong: Boolean = false) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        Modifier.height(if (strong) 44.dp else 36.dp).clip(shape)
            .background(if (on) Palette.highlight else if (picked || strong) Palette.panel2 else Color.Transparent)
            .border(1.dp, if (on || !(picked || strong)) Color.Transparent else Palette.border, shape)
            .padding(horizontal = if (strong) 20.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = if (strong) 16.sp else 15.sp, fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal,
            color = if (on) Palette.onHighlight else if (picked || strong) Palette.text else Palette.muted,
        )
    }
}

@Composable
private fun EpisodeList(episodes: List<Episode>, pick: Int, active: Boolean, watched: Set<Int>, partId: Int?, partFraction: Float) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (pick - 2).coerceAtLeast(0))
    LaunchedEffect(pick, episodes) {
        val first = list.firstVisibleItemIndex
        val visible = list.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
        if (pick < first + 1 || pick > first + visible - 2) list.animateScrollToItem((pick - 2).coerceAtLeast(0))
    }
    LazyColumn(state = list, userScrollEnabled = false, modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        itemsIndexed(episodes, key = { _, e -> e.id }) { i, e ->
            val on = active && i == pick
            val here = i == pick
            // The picked episode opens up: its still (when there is one) and its plot.
            val still = if (here) e.image else null
            Row(
                Modifier.fillMaxWidth().height(if (still != null) 104.dp else if (here && e.plot.isNotBlank()) 72.dp else 48.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${e.number}", fontSize = 16.sp, color = if (on) Palette.onHighlightMuted else Palette.dim, modifier = Modifier.width(40.dp))
                if (still != null) {
                    AsyncImage(
                        still, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(156.dp).height(88.dp).clip(RoundedCornerShape(2.dp)).background(Palette.panel2),
                    )
                    Spacer(Modifier.width(18.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(e.title, fontSize = 16.sp, color = onFocus(on), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (here && e.plot.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            e.plot, fontSize = 13.sp, color = if (on) Palette.onHighlightMuted else Palette.muted,
                            maxLines = if (still != null) 2 else 1, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp,
                        )
                    }
                }
                if (e.id == partId && partFraction > 0f) {
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.width(80.dp).height(3.dp).background(if (on) Palette.onHighlightMuted.copy(alpha = 0.3f) else Palette.border)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(partFraction.coerceIn(0f, 1f)).background(Palette.accent))
                    }
                }
                if (e.id in watched) {
                    Spacer(Modifier.width(14.dp))
                    Icon(Icons.Filled.CheckCircle, "Watched", Modifier.size(18.dp), tint = Palette.ok)
                }
                if (e.durationSecs > 0) {
                    Spacer(Modifier.width(14.dp))
                    Text(lengthText(e.durationSecs), fontSize = 14.sp, color = if (on) Palette.onHighlightMuted else Palette.muted)
                }
            }
        }
    }
}
