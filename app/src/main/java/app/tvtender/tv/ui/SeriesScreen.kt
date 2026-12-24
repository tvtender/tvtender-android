package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
 * One series: its details and a Play button (Continue S1 E3, or the next episode), the seasons, then a row of
 * the season's episodes, each with its picture.
 *
 * Keys: Up/Down move between Play, the seasons and the episodes; Left/Right pick a season or an episode (past
 * the last one comes the next season); OK plays.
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
    var land by remember(data) { mutableStateOf(anchor?.id) } // the episode to be on when its season opens
    var pick by remember(inSeason) { mutableIntStateOf(inSeason.indexOfFirst { it.id == land }.coerceAtLeast(0)) }
    fun toSeason(i: Int, episode: Int? = anchor?.id) { if (i in seasons.indices) { land = episode; season = i } }
    fun move(by: Int) {
        val to = pick + by
        when {
            to in inSeason.indices -> pick = to
            by == 1 -> toSeason(season + 1, null)
            by == -1 -> toSeason(season - 1, episodes.lastOrNull { it.season == seasons.getOrNull(season - 1) }?.id)
            else -> pick = to.coerceIn(0, inSeason.lastIndex.coerceAtLeast(0))
        }
    }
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
                        e.key == Key.DirectionLeft -> { toSeason(season - 1); true }
                        e.key == Key.DirectionRight -> { toSeason(season + 1); true }
                        e.key == Key.DirectionUp -> { area = SeriesArea.Play; true }
                        ok || e.key == Key.DirectionDown -> { if (inSeason.isNotEmpty()) area = SeriesArea.Episodes; true }
                        else -> false
                    }
                    SeriesArea.Episodes -> when (e.key) {
                        Key.DirectionUp -> { area = if (seasons.size > 1) SeriesArea.Seasons else SeriesArea.Play; true }
                        Key.DirectionDown -> true
                        Key.DirectionLeft -> { move(-1); true }
                        Key.DirectionRight -> { move(1); true }
                        Key.ChannelUp, Key.PageUp, Key.MediaRewind -> { move(-CARDS); true }
                        Key.ChannelDown, Key.PageDown, Key.MediaFastForward -> { move(CARDS); true }
                        else -> if (ok) { inSeason.getOrNull(pick)?.let { onPlay(it, startOf(it)) }; true } else false
                    }
                }
            }
            .focusable(),
    ) {
        // The show's picture fills the top right, fading into the page; without one, its poster stands there.
        val backdrop = info?.backdrop
        if (backdrop != null) Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).aspectRatio(16f / 9f)) {
            AsyncImage(backdrop, null, contentScale = ContentScale.Crop, alpha = 0.7f, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Palette.bg, 0.25f to Palette.bg.copy(alpha = 0.8f), 0.7f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.7f to Palette.bg.copy(alpha = 0.94f), 1f to Palette.bg)))
        } else if (loaded) FilmPoster(show, focused = false, poster = info?.poster ?: show.poster, caption = false, modifier = Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = SIDE).width(130.dp))
        Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
            Column(Modifier.padding(start = SIDE).width(560.dp)) {
                Text(show.name, fontSize = 30.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                val count = episodes.size.takeIf { it > 0 }?.let { if (it == 1) "1 episode" else "$it episodes" }
                Text(metaLine(show, info, count), fontSize = 15.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Text(
                    info?.plot.orEmpty().ifBlank { if (loaded) "No description for this series." else "" },
                    fontSize = 14.sp, color = Palette.text.copy(alpha = 0.85f), lineHeight = 20.sp, minLines = 2, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(14.dp))
                if (upNext != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip("▶  ${if (lastPart) "Continue" else "Play"} ${upNext.tag()}", on = area == SeriesArea.Play, strong = true)
                    if (lastPart && last!!.durationMs > 0) {
                        Spacer(Modifier.width(14.dp))
                        Text("${lengthText(((last.durationMs - last.positionMs) / 1000).toInt())} left", fontSize = 13.sp, color = Palette.muted)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            when {
                !loaded -> Text("Loading…", fontSize = 16.sp, color = Palette.muted, modifier = Modifier.padding(start = SIDE))
                data == null -> Text("Couldn't load this series. Check the TV's internet connection.", fontSize = 16.sp, color = Palette.muted, modifier = Modifier.padding(start = SIDE))
                episodes.isEmpty() -> Text("No episodes in this series yet.", fontSize = 16.sp, color = Palette.muted, modifier = Modifier.padding(start = SIDE))
                else -> {
                    if (seasons.size > 1) {
                        val row = rememberLazyListState()
                        LaunchedEffect(season) { row.animateScrollToItem((season - 2).coerceAtLeast(0)) }
                        LazyRow(state = row, userScrollEnabled = false, contentPadding = PaddingValues(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(seasons) { i, s ->
                                Chip(if (s == 0) "Specials" else "Season $s", on = area == SeriesArea.Seasons && i == season, picked = i == season)
                            }
                        }
                    } else Text("EPISODES", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(start = SIDE))
                    Spacer(Modifier.height(12.dp))
                    val active = area == SeriesArea.Episodes
                    EpisodeRow(
                        inSeason, pick, active, watched, lastEp?.takeIf { lastPart }?.id,
                        last?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f } ?: 0f,
                        fallback = backdrop ?: info?.poster ?: show.poster,
                    )
                    // What the picked episode is about; the space stays when there's nothing, so the row never jumps.
                    if (inSeason.any { it.plot.isNotBlank() }) Text(
                        if (active) inSeason.getOrNull(pick)?.plot.orEmpty() else "", fontSize = 14.sp, lineHeight = 20.sp, color = Palette.muted,
                        minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = SIDE, end = SIDE, top = 12.dp).width(780.dp),
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

private const val CARDS = 4 // episodes on screen
private val SIDE = 48.dp
private val CARD_GAP = 16.dp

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

/** The season's episodes side by side, gliding so the picked one is on screen; the next one peeks in at the right. */
@Composable
private fun EpisodeRow(episodes: List<Episode>, pick: Int, active: Boolean, watched: Set<Int>, partId: Int?, partFraction: Float, fallback: String?) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val card = (maxWidth - SIDE * 2 - CARD_GAP * (CARDS - 1)) / CARDS
        key(episodes) {
            val state = rememberLazyListState()
            GlideToCard(state, rememberTopRow(pick, CARDS).coerceAtMost((episodes.size - CARDS).coerceAtLeast(0)))
            LazyRow(state = state, userScrollEnabled = false, contentPadding = PaddingValues(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(CARD_GAP)) {
                itemsIndexed(episodes, key = { _, e -> e.id }) { i, e ->
                    EpisodeCard(e, active && i == pick, e.id in watched, if (e.id == partId) partFraction else 0f, fallback, Modifier.width(card))
                }
            }
        }
    }
}

/** Providers often have no name for an episode, only "Episode 3". */
internal fun episodeName(e: Episode): String =
    if (e.title.isBlank() || e.title.equals("Episode ${e.number}", ignoreCase = true)) "Episode ${e.number}" else "${e.number}. ${e.title}"

/** "Nov 14, 2026" from "2026-11-14". */
internal fun airedText(day: String?): String? = day?.let {
    runCatching { java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.US).format(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { isLenient = false }.parse(it)!!) }.getOrNull()
}

@Composable
private fun EpisodeCard(e: Episode, focused: Boolean, watched: Boolean, part: Float, fallback: String?, modifier: Modifier) {
    val shape = RoundedCornerShape(3.dp)
    var broken by remember(e.image) { mutableStateOf(e.image == null) }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Palette.panel2).border(if (focused) 3.dp else 1.dp, if (focused) Palette.highlight else Palette.border, shape)) {
            val inside = Modifier.fillMaxSize().padding(if (focused) 3.dp else 1.dp)
            if (!broken) AsyncImage(e.image, null, contentScale = ContentScale.Crop, modifier = inside, onError = { broken = true })
            else {
                // No picture of this episode: the show's own, dimmed, with the number on it.
                if (fallback != null) AsyncImage(fallback, null, contentScale = ContentScale.Crop, alpha = 0.3f, modifier = inside)
                Text("${e.number}", fontSize = 40.sp, fontWeight = FontWeight.Light, color = Palette.text, modifier = Modifier.align(Alignment.Center))
            }
            if (watched) Icon(Icons.Filled.CheckCircle, "Watched", Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape), tint = Palette.ok)
            if (e.durationSecs > 0) Text(
                lengthText(e.durationSecs), fontSize = 12.sp, color = Palette.text,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 9.dp).clip(shape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (part > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).background(Palette.accent))
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(episodeName(e), fontSize = 15.sp, color = if (focused) Palette.text else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        airedText(e.aired)?.let { Text(it, fontSize = 12.sp, color = Palette.dim, maxLines = 1) }
    }
}
