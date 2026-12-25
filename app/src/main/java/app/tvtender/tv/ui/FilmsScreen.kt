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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.data.Category
import app.tvtender.tv.data.Film
import app.tvtender.tv.data.FilmInfo
import app.tvtender.tv.data.FilmLibrary
import app.tvtender.tv.data.FilmSort
import app.tvtender.tv.data.FilmProgressStore
import app.tvtender.tv.data.VodShelf
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Continue watching: the films this TV stopped part-way through, newest first. */
const val CONTINUE = "continue"
private const val COLS = 6

private enum class Area { Categories, Grid, Sort }

/**
 * Films: categories on the left (like the guide's groups), a grid of posters on the right, and the focused
 * film's details above it.
 *
 * Keys (handled here, like the home screen):
 * - Categories: Up/Down pick (the posters follow), OK or Right go to the posters, Back or Left close Films.
 * - Posters: arrows move (holding Up or Down speeds up), OK opens the film, Back (or Left on the first column)
 *   returns to the categories. Up from the top row reaches Sort.
 * - Sort: OK, Left or Right change the order; Down or Back return to the posters.
 */
@Composable
fun FilmsScreen(
    library: FilmLibrary,
    progress: VodShelf,
    startCategory: String?,
    startFilm: Int?,
    onOpen: (Film, category: String) -> Unit,
    onBack: () -> Unit,
) {
    var cats by remember { mutableStateOf(library.categories) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (cats == null) cats = runCatching { library.loadCategories() }.getOrElse { failed = true; emptyList() }
    }
    val resume = remember { progress.continueWatching() }
    val watched = remember { progress.ticked }
    val resumeById = remember(resume) { resume.associateBy { it.film.id } }
    val groups = remember(cats) {
        (if (resume.isNotEmpty()) listOf(Category(CONTINUE, "Continue watching", resume.size)) else emptyList()) + cats.orEmpty()
    }
    var catPick by remember(groups) { mutableIntStateOf(groups.indexOfFirst { it.id == startCategory }.coerceAtLeast(0)) }
    val catId = groups.getOrNull(catPick)?.id
    var area by remember { mutableStateOf(if (startFilm != null) Area.Grid else Area.Categories) }

    // The category's films. Moving through the categories waits a moment, so passing one doesn't load it.
    var films by remember { mutableStateOf<List<Film>?>(null) }
    var gridPick by remember { mutableIntStateOf(0) }
    var placed by remember { mutableStateOf(startFilm == null) }
    var sort by remember { mutableStateOf(library.sort) }
    // The category's list couldn't be loaded; OK asks again (bumps [attempt]).
    var listFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(catId, attempt) {
        if (catId == null) return@LaunchedEffect
        listFailed = false
        val ready = if (catId == CONTINUE) resume.map { it.film } else library.cached(catId)
        if (ready != null) films = ready
        else {
            films = null
            delay(300)
            // Not runCatching: moving to another category cancels this load, and a caught cancellation would
            // write an empty list over the category that's showing by then.
            films = try {
                library.films(catId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                listFailed = true
                emptyList()
            }
        }
        if (!placed) {
            val shown = if (catId == CONTINUE) films.orEmpty() else library.sort.apply(films.orEmpty())
            gridPick = shown.indexOfFirst { it.id == startFilm }.coerceAtLeast(0)
            placed = true
        }
    }
    val sortable = catId != CONTINUE
    // Sorted off the main thread; the posters keep the last order until the new one is ready.
    val list by produceState(films.orEmpty(), films, sort, sortable) {
        val all = films.orEmpty()
        value = if (!sortable || sort == FilmSort.Default) all else withContext(Dispatchers.Default) { sort.apply(all) }
    }
    fun resort(to: FilmSort) { sort = to; library.sort = to; gridPick = 0 }
    if (gridPick > list.lastIndex) gridPick = list.lastIndex.coerceAtLeast(0)
    val focused = if (area == Area.Grid) list.getOrNull(gridPick) else list.firstOrNull()

    // The focused film's plot, once focus has stayed on it for a moment.
    var info by remember { mutableStateOf<FilmInfo?>(null) }
    LaunchedEffect(focused?.id) {
        info = null
        val f = focused ?: return@LaunchedEffect
        delay(500)
        info = runCatching { library.info(f) }.getOrNull()
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect } }
    BackHandler { when (area) { Area.Sort -> area = Area.Grid; Area.Grid -> area = Area.Categories; Area.Categories -> onBack() } }

    Row(
        Modifier.fillMaxSize().background(Palette.bg).focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (e.isHeldOk()) return@onKeyEvent true
                when (area) {
                    Area.Categories -> when (e.key) {
                        Key.DirectionUp -> { if (catPick > 0) { catPick--; gridPick = 0 }; true }
                        Key.DirectionDown -> { if (catPick < groups.lastIndex) { catPick++; gridPick = 0 }; true }
                        Key.DirectionRight, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (listFailed && e.key != Key.DirectionRight) attempt++ else if (list.isNotEmpty()) area = Area.Grid
                            true
                        }
                        Key.DirectionLeft -> { onBack(); true }
                        else -> false
                    }
                    Area.Sort -> when (e.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionRight -> { resort(sort.next); true }
                        Key.DirectionLeft -> { resort(FilmSort.entries[(sort.ordinal + FilmSort.entries.size - 1) % FilmSort.entries.size]); true }
                        Key.DirectionDown -> { area = Area.Grid; true }
                        else -> true
                    }
                    Area.Grid -> when (e.key) {
                        Key.DirectionLeft -> { if (gridPick % COLS == 0) area = Area.Categories else gridPick--; true }
                        Key.DirectionRight -> { if (gridPick % COLS < COLS - 1 && gridPick < list.lastIndex) gridPick++; true }
                        // Held down, Up and Down speed up: a row at a time, then two, then four.
                        Key.DirectionUp -> {
                            val rows = rowsFor(e.nativeKeyEvent.repeatCount)
                            if (gridPick >= COLS) gridPick = (gridPick - rows * COLS).coerceAtLeast(gridPick % COLS)
                            else if (sortable && e.nativeKeyEvent.repeatCount == 0) area = Area.Sort
                            true
                        }
                        // Down from a row with nothing straight below goes to the last film.
                        Key.DirectionDown -> {
                            val rows = rowsFor(e.nativeKeyEvent.repeatCount)
                            if (gridPick / COLS < list.lastIndex / COLS) gridPick = (gridPick + rows * COLS).coerceAtMost(list.lastIndex)
                            true
                        }
                        Key.ChannelUp, Key.PageUp -> { gridPick = (gridPick - 2 * COLS).coerceAtLeast(gridPick % COLS); true }
                        Key.ChannelDown, Key.PageDown -> { gridPick = (gridPick + 2 * COLS).coerceAtMost(list.lastIndex); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { list.getOrNull(gridPick)?.let { f -> onOpen(f, catId ?: "") }; true }
                        else -> false
                    }
                }
            }
            .focusable(),
    ) {
        // The categories show while one is being picked; browsing the posters gives them the whole screen.
        if (area == Area.Categories) {
            FilmCategories(library.kind.title.uppercase(), groups, catPick, focused = true)
            Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.border))
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
        HeadlineBackdrop(info?.backdrop)
        Column(Modifier.fillMaxSize().padding(start = if (area == Area.Categories) 28.dp else 48.dp, top = 20.dp, end = if (area == Area.Categories) 28.dp else 48.dp)) {
            FilmHeadline(focused, info)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                if (area != Area.Categories) { Text("◂ ", fontSize = 13.sp, color = Palette.dim) }
                Text(groups.getOrNull(catPick)?.name.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                Spacer(Modifier.width(10.dp))
                if (films != null) Text(library.kind.count(list.size), fontSize = 13.sp, color = Palette.dim)
                Spacer(Modifier.weight(1f))
                if (sortable && list.size > 1) SortChip(sort, area == Area.Sort)
            }
            Spacer(Modifier.height(10.dp))
            when {
                failed -> Note("Couldn't load the ${library.kind.plural}. Check the TV's internet connection.")
                cats != null && groups.isEmpty() -> Note("No ${library.kind.plural} on this TV.")
                films == null -> Note("Loading…")
                listFailed -> Note("Couldn't load this category. Press OK to try again.")
                list.isEmpty() -> Note("No ${library.kind.plural} in this category.")
                else -> PosterGrid(list, gridPick, area == Area.Grid, area != Area.Categories, resumeById.mapValues { (_, p) -> p.fraction }, watched)
            }
        }
        }
    }
}

/** Up and Down held: how many rows each repeat moves. */
private fun rowsFor(repeat: Int) = when { repeat >= 20 -> 4; repeat >= 6 -> 2; else -> 1 }

/** "Sort: A–Z" at the right of the category's name; Up from the top row reaches it. */
@Composable
private fun SortChip(sort: FilmSort, on: Boolean) {
    val shape = RoundedCornerShape(15.dp)
    Row(
        Modifier.height(30.dp).clip(shape).background(if (on) Palette.highlight else Palette.panel2)
            .border(1.dp, if (on) Color.Transparent else Palette.border, shape).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Sort", fontSize = 13.sp, color = if (on) Palette.onHighlightMuted else Palette.dim)
        Spacer(Modifier.width(8.dp))
        Text(if (on) "◂  ${sort.label}  ▸" else sort.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) Palette.onHighlight else Palette.text)
    }
}

/**
 * The focused title's backdrop behind the details at the top, on the right: faded into the background to the
 * left and below, so the text stays easy to read and the posters sit on plain background.
 */
@Composable
internal fun HeadlineBackdrop(url: String?) {
    androidx.compose.animation.Crossfade(url, animationSpec = androidx.compose.animation.core.tween(450), label = "backdrop") { u ->
        if (u == null) return@Crossfade
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.7f).fillMaxHeight(0.5f)) {
                AsyncImage(u, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, alpha = 0.5f, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Palette.bg, 0.45f to Palette.bg.copy(alpha = 0.55f), 1f to Color.Transparent)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Palette.bg.copy(alpha = 0.6f), 1f to Palette.bg)))
            }
        }
    }
}

private val app.tvtender.tv.data.FilmProgress.fraction: Float
    get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 16.sp, color = Palette.muted, modifier = Modifier.padding(top = 24.dp))
}

@Composable
private fun FilmCategories(title: String, groups: List<Category>, pick: Int, focused: Boolean) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (pick - 3).coerceAtLeast(0))
    GlideToPick(list, { pick }, 44.dp)
    Column(Modifier.width(259.dp).fillMaxHeight().padding(top = 28.dp, bottom = 16.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(14.dp))
        LazyColumn(state = list, userScrollEnabled = false) {
            itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                val on = i == pick && focused
                Row(
                    Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (i == pick) Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) Palette.onHighlight else Palette.accent))
                    else Spacer(Modifier.width(5.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(g.name, fontSize = 16.sp, color = if (on) Palette.onHighlight else Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (g.id == CONTINUE) Text("${g.count}", fontSize = 13.sp, color = if (on) Palette.onHighlightMuted else Palette.dim)
                }
            }
        }
    }
}

/** The focused film: title, then year · length · rating · genre, then two lines of plot. */
@Composable
private fun FilmHeadline(film: Film?, info: FilmInfo?) {
    Column(Modifier.fillMaxWidth().height(118.dp)) {
        if (film == null) return@Column
        Text(film.name, fontSize = 26.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(metaLine(film, info), fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(info?.plot.orEmpty(), fontSize = 14.sp, color = Palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
    }
}

internal fun metaLine(film: Film, info: FilmInfo?, episodes: String? = null): String = listOfNotNull(
    info?.year ?: film.year,
    film.note,
    info?.durationSecs?.takeIf { it > 0 }?.let { lengthText(it) },
    info?.seasons?.takeIf { it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
    episodes,
    (info?.rating ?: film.rating)?.let { "★ $it" },
    info?.genre?.takeIf { it.isNotBlank() },
).joinToString("  ·  ")

fun lengthText(secs: Int): String {
    val m = secs / 60
    return when { m < 60 -> "$m min"; m % 60 == 0 -> "${m / 60} h"; else -> "${m / 60} h ${m % 60} min" }
}

/** "48:40" or "1:19:20". */
fun clockText(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun PosterGrid(films: List<Film>, pick: Int, active: Boolean, wide: Boolean, resume: Map<Int, Float>, watched: Set<Int>) {
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = (pick / COLS * COLS))
    // Six posters across. Next to the categories they shrink so two whole rows fit;
    // browsing (categories hidden) they fill the width and the rows scroll.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 14.dp
        val rowGap = 12.dp
        val caption = 24.dp
        val byWidth = (maxWidth - gap * (COLS - 1)) / COLS
        val byHeight = ((maxHeight - rowGap) / 2 - caption) * 2f / 3f
        val cell = if (wide) byWidth else minOf(byWidth, byHeight)
        val rowHeight = cell * 1.5f + caption + rowGap
        val fit = ((maxHeight + rowGap) / rowHeight).toInt().coerceAtLeast(1)
        // The focused row stays wholly in view.
        GlideToRow(state, COLS, rememberTopRow(pick / COLS, fit))
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLS),
            state = state,
            userScrollEnabled = false,
            // Room under the last row, so it can come up to the top like any other and none is cut in half.
            contentPadding = PaddingValues(bottom = (maxHeight - rowHeight * fit + rowGap).coerceAtLeast(0.dp)),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(rowGap),
            modifier = Modifier.width(cell * COLS + gap * (COLS - 1)).fillMaxHeight(),
        ) {
            itemsIndexed(films, key = { _, f -> f.id }) { i, f ->
                FilmPoster(f, focused = active && i == pick, progress = resume[f.id], watched = f.id in watched)
            }
        }
    }
}

@Composable
fun FilmPoster(film: Film, focused: Boolean, progress: Float? = null, watched: Boolean = false, poster: String? = film.poster, caption: Boolean = true, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(shape).background(Palette.panel2)
                .border(if (focused) 3.dp else 1.dp, if (focused) Palette.highlight else Palette.border, shape),
        ) {
            // The name until the poster arrives (or when there's none).
            Text(
                film.name, fontSize = 13.sp, color = Palette.muted, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(8.dp),
            )
            if (poster != null) AsyncImage(poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(if (focused) 3.dp else 1.dp))
            if (watched) Icon(Icons.Filled.CheckCircle, "Watched", Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape), tint = Palette.ok)
            if (progress != null && progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Palette.accent))
            }
        }
        if (caption) {
            Spacer(Modifier.height(5.dp))
            Text(film.name, fontSize = 12.sp, color = if (focused) Palette.text else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------- One film ----------

/** A film's page: backdrop, poster, details, and Play (or Resume / Start over). Back returns to the films. */
@Composable
fun FilmDetailsScreen(
    library: FilmLibrary,
    progress: FilmProgressStore,
    film: Film,
    onPlay: (startMs: Long) -> Unit,
    onBack: () -> Unit,
) {
    var info by remember { mutableStateOf<FilmInfo?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(film.id) { info = runCatching { library.info(film) }.getOrNull(); loaded = true }
    val saved = remember { progress.get(film.id) }
    val watched = remember { film.id in progress.watched }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    BackHandler(onBack = onBack)

    // Opened by OK going down on a poster: the same press coming up mustn't press Play.
    Box(Modifier.fillMaxSize().ignoreOpeningOk().background(Palette.bg)) {
        info?.backdrop?.let { b ->
            AsyncImage(b, null, contentScale = ContentScale.Crop, alpha = 0.35f, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Palette.bg, Palette.bg.copy(alpha = 0.85f), Palette.bg.copy(alpha = 0.3f)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Palette.bg), startY = 500f)))
        }
        Row(Modifier.fillMaxSize().padding(start = 64.dp, top = 56.dp, end = 64.dp)) {
            FilmPoster(film, focused = false, poster = info?.poster ?: film.poster, caption = false, modifier = Modifier.width(220.dp))
            Spacer(Modifier.width(40.dp))
            Column(Modifier.weight(1f)) {
                Text(film.name, fontSize = 34.sp, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 40.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(metaLine(film, info), fontSize = 16.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (watched) {
                        Spacer(Modifier.width(14.dp))
                        Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp), tint = Palette.ok)
                        Spacer(Modifier.width(6.dp))
                        Text("Watched", fontSize = 16.sp, color = Palette.muted)
                    }
                }
                Spacer(Modifier.height(16.dp))
                val plot = info?.plot.orEmpty()
                if (plot.isNotBlank()) Text(plot, fontSize = 16.sp, color = Palette.text.copy(alpha = 0.85f), lineHeight = 24.sp, maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(680.dp))
                else if (loaded) Text("No description for this movie.", fontSize = 16.sp, color = Palette.muted)
                Spacer(Modifier.height(12.dp))
                info?.director?.takeIf { it.isNotBlank() }?.let { Text("Director  $it", fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                info?.cast?.takeIf { it.isNotBlank() }?.let { Text("Cast  $it", fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(680.dp)) }
                Spacer(Modifier.height(28.dp))
                Row {
                    if (saved != null) {
                        TvButton("▶  Resume from ${clockText(saved.positionMs)}", { onPlay(saved.positionMs) }, Modifier.focusRequester(first))
                        Spacer(Modifier.width(12.dp))
                        TvButton("Start over", { progress.clear(film.id); onPlay(0) })
                    } else {
                        TvButton("▶  Play", { onPlay(0) }, Modifier.focusRequester(first))
                    }
                }
                if (saved != null && saved.durationMs > 0) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(220.dp).height(3.dp).background(Palette.border)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(saved.fraction).background(Palette.accent))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("${lengthText(((saved.durationMs - saved.positionMs) / 1000).toInt())} left", fontSize = 13.sp, color = Palette.muted)
                    }
                }
            }
        }
    }
}

// ---------- Playing a film ----------

private enum class FilmPanel { None, Pick, Audio, Subtitles, Sleep }

/**
 * A film playing full screen on the app's one player. OK pauses and plays, Left/Right skip back and forward
 * (holding goes faster), Down opens audio and subtitles, Back returns to the film's page. Where it got to is
 * saved every 15 seconds and on the way out, for Resume.
 */
@Composable
fun FilmPlayerScreen(
    player: ExoPlayer,
    url: String,
    film: Film,
    startMs: Long,
    onSave: (positionMs: Long, durationMs: Long) -> Unit,
    onExit: () -> Unit,
    /** Played to the end (a series plays its next episode here). */
    onEnded: () -> Unit = onExit,
    /** The next episode ("S1 E4 · Title"): near the end a countdown offers it, with Play now and Cancel. */
    upNext: String? = null,
    /** A second line under the title (an episode's "S2 E3 · The Crossing"). */
    subtitle: String? = null,
    /** The details line, plot and backdrop, loaded when the player opens. */
    details: suspend () -> PlayerDetails? = { null },
) {
    val scope = rememberCoroutineScope()
    var pos by remember { mutableLongStateOf(startMs) }
    var dur by remember { mutableLongStateOf(0L) }
    var buffered by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    // What went wrong last, and how many quiet retries in a row: a dropped connection is tried again
    // from the same spot before anything is shown, and without internet it waits to come back.
    val online by rememberOnline(androidx.compose.ui.platform.LocalContext.current)
    var trouble by remember { mutableStateOf<Trouble?>(null) }
    var retries by remember { mutableIntStateOf(0) }
    var steady by remember { mutableStateOf(false) }
    var seekTo by remember { mutableStateOf<Long?>(null) }
    // Holding Left or Right moves this marker instead of the film; letting go jumps there once.
    var preview by remember { mutableStateOf<Long?>(null) }
    // A Left or Right press waiting for its key-up: a short press skips 10 seconds (-1 back, 1 ahead).
    var tap by remember { mutableIntStateOf(0) }
    // Where the film was when the hold began: the marker is measured from here.
    var holdFrom by remember { mutableLongStateOf(0L) }
    var showUntil by remember { mutableLongStateOf(System.currentTimeMillis() + 4000) }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var panel by remember { mutableStateOf(FilmPanel.None) }
    var stoppedAt by remember { mutableStateOf<Long?>(null) }
    // The countdown to the next episode: when it plays, and whether Cancel was picked.
    var nextAt by remember { mutableStateOf<Long?>(null) }
    var nextCancelled by remember { mutableStateOf(false) }
    var nextChoice by remember { mutableIntStateOf(0) } // 0 Play now, 1 Cancel
    // The bar's buttons: which one is highlighted, or null while Left and Right skip.
    var btn by remember { mutableStateOf<Int?>(null) }
    var about by remember { mutableStateOf<PlayerDetails?>(null) }
    LaunchedEffect(Unit) { about = runCatching { details() }.getOrNull() }
    val meta = about?.meta?.takeIf { it.isNotBlank() }
    // When the film was paused (0 while it plays). Paused for a while, the backdrop takes the frozen picture's place.
    var pausedSince by remember { mutableLongStateOf(0L) }

    fun save() { if (dur > 0) onSave(player.currentPosition, dur) }
    fun goNext() { nextAt = null; if (dur > 0) onSave(dur, dur); onEnded() }
    fun cancelNext() { nextAt = null; nextCancelled = true }
    fun start(from: Long) {
        failed = false
        trouble = null
        loading = true
        scope.launch {
            player.switchTo(url, force = true)
            if (from > 0) player.seekTo(from)
        }
    }

    LaunchedEffect(url) { player.volume = 1f; start(startMs) }
    MatchFrameRate(player, url, film = true)
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val t = troubleOf(error, online)
                // Type and status only: messages can hold the stream address, which carries the login.
                val status = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
                android.util.Log.i("TvPlayback", "film error ${error.errorCodeName} ${status ?: ""} -> $t, retry ${retries + 1}")
                trouble = t
                steady = false
                loading = false
                // Retry quietly unless the TV can't play it at all, or three tries in a row have failed.
                failed = t == Trouble.CantPlay || (t != Trouble.Offline && retries >= MAX_RETRIES)
            }
            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { failed = false; trouble = null; steady = true }
                if (state == Player.STATE_ENDED) {
                    if (upNext != null && !nextCancelled) {
                        if (nextAt == null) nextAt = System.currentTimeMillis() + 10_000
                    } else {
                        if (dur > 0) onSave(dur, dur) // watched
                        if (upNext != null) onExit() else onEnded()
                    }
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    // The next quiet try, from where it stopped: after 2, 4, then 8 seconds, or as soon as the internet is back.
    LaunchedEffect(trouble, retries, online, failed) {
        val t = trouble ?: return@LaunchedEffect
        if (!online) { trouble = Trouble.Offline; return@LaunchedEffect } // runs again when the TV reconnects
        if (failed && t != Trouble.Offline) return@LaunchedEffect // waits for OK
        delay(if (t == Trouble.Offline) 1_000L else 2_000L shl retries.coerceAtMost(2))
        retries++
        start(seekTo ?: pos)
    }
    // Playing steadily for a while: earlier hiccups no longer count.
    LaunchedEffect(steady) { if (steady) { delay(30_000); retries = 0 } }
    // The clock for the bar, and the saved position.
    LaunchedEffect(Unit) {
        var lastSave = System.currentTimeMillis()
        while (true) {
            delay(250)
            clock = System.currentTimeMillis()
            pos = player.currentPosition
            dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: dur
            buffered = player.bufferedPosition
            playing = player.isPlaying
            seekTo?.let { t -> if (kotlin.math.abs(pos - t) < 1500 && !loading) seekTo = null }
            if (clock - lastSave > 15_000 && playing) { save(); lastSave = clock }
            // The closing seconds of an episode: count down to the next one.
            if (upNext != null && !nextCancelled && nextAt == null && playing && dur > 60_000 && dur - pos <= 12_000) nextAt = clock + 10_000
            nextAt?.let { if (clock >= it) goNext() }
            val stopped = !playing && !loading && !failed
            if (!stopped) pausedSince = 0L else if (pausedSince == 0L) pausedSince = clock
            // The buttons go away with the bar while the film plays.
            if (btn != null && playing && clock > showUntil && panel == FilmPanel.None) btn = null
        }
    }
    // Home button: save and close the stream; back in the app, carry on from there.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { save(); stoppedAt = player.currentPosition; player.stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { stoppedAt?.let { start(it); stoppedAt = null } }

    val tracks = rememberTracks(player)
    val audio = audioChoices(tracks)
    val subtitles = subtitleChoices(tracks)

    fun exit() { save(); onExit() }
    fun wake() { showUntil = System.currentTimeMillis() + 5000 }
    BackHandler {
        when {
            nextAt != null -> cancelNext()
            panel != FilmPanel.None -> { panel = FilmPanel.None; wake() }
            btn != null -> { btn = null; showUntil = 0 }
            else -> exit()
        }
    }

    val ctls = listOfNotNull(
        Ctl.Back, Ctl.PlayPause, Ctl.Fwd,
        if (upNext != null) Ctl.Next else Ctl.StartOver,
        Ctl.Subtitles.takeIf { subtitles.isNotEmpty() },
        Ctl.Audio.takeIf { audio.size > 1 },
    )
    fun playPause() {
        if (failed) { retries = 0; start(seekTo ?: pos) }
        else if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(ms: Long) {
        val from = seekTo ?: pos
        val to = (from + ms).coerceIn(0, if (dur > 0) dur - 1000 else Long.MAX_VALUE)
        seekTo = to
        player.seekTo(to)
        wake()
    }
    fun press(c: Ctl) {
        when (c) {
            Ctl.Back -> seekBy(-10_000)
            Ctl.Fwd -> seekBy(10_000)
            Ctl.PlayPause -> playPause()
            Ctl.StartOver -> seekBy(-(seekTo ?: pos))
            Ctl.Next -> { save(); onEnded() }
            Ctl.Subtitles -> panel = FilmPanel.Subtitles
            Ctl.Audio -> panel = FilmPanel.Audio
        }
        wake()
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(panel) { if (panel == FilmPanel.None) runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus)
            .onPreviewKeyEvent {
                if (it.key == Key.Menu) { // Android would open its own empty menu on the key-up
                    if (it.type == KeyEventType.KeyDown && panel == FilmPanel.None) panel = FilmPanel.Pick
                    return@onPreviewKeyEvent true
                }
                false
            }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && pausedSince != 0L) pausedSince = System.currentTimeMillis()
                val dir = when (e.key) { Key.DirectionLeft, Key.MediaRewind -> -1; Key.DirectionRight, Key.MediaFastForward -> 1; else -> 0 }
                // Left or Right let go: jump to the marker, or skip 10 seconds after a short press.
                if (e.type == KeyEventType.KeyUp && dir != 0) {
                    val target = preview
                    return@onKeyEvent when {
                        target != null -> { preview = null; tap = 0; seekBy(target - (seekTo ?: pos)); true }
                        tap != 0 -> { seekBy(tap * 10_000L); tap = 0; true }
                        else -> false
                    }
                }
                if (e.type != KeyEventType.KeyDown || panel != FilmPanel.None) return@onKeyEvent false
                if (e.isHeldOk()) return@onKeyEvent true // held, it would pause and play over and over
                if (nextAt != null) return@onKeyEvent when (e.key) {
                    Key.DirectionLeft, Key.DirectionRight -> { nextChoice = 1 - nextChoice; true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (nextChoice == 0) goNext() else cancelNext(); true }
                    else -> true
                }
                val repeat = e.nativeKeyEvent.repeatCount
                val heldMs = e.nativeKeyEvent.eventTime - e.nativeKeyEvent.downTime
                val open = btn?.coerceAtMost(ctls.lastIndex)
                // The bar's buttons are up: Left and Right move between them, OK presses one.
                if (open != null) when (e.key) {
                    Key.DirectionLeft -> { btn = (open - 1).coerceAtLeast(0); wake(); return@onKeyEvent true }
                    Key.DirectionRight -> { btn = (open + 1).coerceAtMost(ctls.lastIndex); wake(); return@onKeyEvent true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { press(ctls[open]); return@onKeyEvent true }
                    Key.DirectionUp, Key.DirectionDown, Key.Info -> { wake(); return@onKeyEvent true }
                    else -> {}
                }
                when (e.key) {
                    // OK pauses (or plays) and brings up the buttons, on Pause.
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { playPause(); btn = ctls.indexOf(Ctl.PlayPause); wake(); true }
                    Key.MediaPlayPause, Key.Spacebar -> { playPause(); wake(); true }
                    Key.MediaPlay -> { player.play(); true }
                    Key.MediaPause -> { player.pause(); wake(); true }
                    Key.DirectionLeft, Key.MediaRewind, Key.DirectionRight, Key.MediaFastForward -> {
                        if (repeat == 0) tap = dir // decided on the key-up
                        else {
                            tap = 0
                            if (preview == null) holdFrom = seekTo ?: pos
                            preview = (holdFrom + dir * holdDistance(heldMs)).coerceIn(0, if (dur > 0) dur - 1000 else Long.MAX_VALUE)
                            wake()
                        }
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown, Key.Info -> { btn = ctls.indexOf(Ctl.PlayPause); wake(); true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        VideoSurface(player, Modifier.fillMaxSize())
        val idle = pausedSince != 0L && clock - pausedSince > PAUSED_BACKDROP_MS && panel == FilmPanel.None && nextAt == null
        androidx.compose.animation.AnimatedVisibility(
            idle && about?.backdrop != null,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(1200)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(about?.backdrop, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
            }
        }
        if (panel == FilmPanel.None) LoadingOverlay((loading || trouble != null) && !failed && trouble != Trouble.Offline, Modifier.fillMaxSize())
        val paused = !playing && !loading && !failed
        // Said only once the quiet retries are over (or straight away without internet).
        val problem = when {
            trouble == Trouble.Offline -> "This TV has lost its internet connection. It carries on by itself when it's back."
            !failed -> null
            trouble == Trouble.CantPlay -> "This won't play on this TV. Press Back to choose something else."
            trouble == Trouble.Refused -> "The provider won't play this right now. Press OK to try again."
            else -> "The provider isn't responding. Press OK to try again."
        }
        val counting = nextAt
        if (counting != null && upNext != null) {
            NextUp(upNext, ((counting - clock + 999) / 1000).coerceAtLeast(0).toInt(), nextChoice, Modifier.align(Alignment.BottomEnd))
        } else if ((paused || problem != null || preview != null || btn != null || clock < showUntil || seekTo != null) && panel == FilmPanel.None) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val time = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
            val at = seekTo ?: pos
            Box(Modifier.fillMaxWidth().height(110.dp).align(Alignment.TopStart).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))) {
                Text(time.format(java.util.Date(clock)), fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 56.dp))
            }
            FilmBar(
                title = film.name, subtitle = subtitle, meta = meta, hideMeta = preview != null, plot = about?.plot?.takeIf { paused && it.isNotBlank() }, pos = at, dur = dur, buffered = buffered, preview = preview, problem = problem,
                endsAt = if (dur > 0) "Ends at " + time.format(java.util.Date(clock + (dur - at))) else null,
                ctls = ctls, focused = btn?.coerceAtMost(ctls.lastIndex), playing = playing || loading,
                nextTag = upNext?.substringBefore("  ·  "),
                subtitles = subtitles.firstOrNull { it.selected }?.label ?: "Off",
                audio = audio.firstOrNull { it.selected }?.label ?: "",
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
        when (panel) {
            FilmPanel.Pick -> TrackPick(
                audio = audio.takeIf { it.size > 1 }?.firstOrNull { it.selected }?.label ?: if (audio.size > 1) "" else null,
                subtitles = if (subtitles.isEmpty()) null else subtitles.firstOrNull { it.selected }?.label,
                onAudio = { panel = FilmPanel.Audio },
                onSubtitles = { panel = FilmPanel.Subtitles },
                onSleep = { panel = FilmPanel.Sleep },
            )
            FilmPanel.Audio -> TrackOverlay("Audio", audio) { choose(player, C.TRACK_TYPE_AUDIO, it); panel = FilmPanel.None; wake() }
            FilmPanel.Subtitles -> TrackOverlay("Subtitles", subtitles) { choose(player, C.TRACK_TYPE_TEXT, it); panel = FilmPanel.None; wake() }
            FilmPanel.Sleep -> SleepOverlay { panel = FilmPanel.None; wake() }
            FilmPanel.None -> {}
        }
    }
}

/** "Up next" over the end of an episode: the countdown, Play now and Cancel. */
@Composable
private fun NextUp(label: String, seconds: Int, choice: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.padding(end = 48.dp, bottom = 48.dp).width(420.dp).clip(shape).background(Palette.panel.copy(alpha = 0.95f))
            .border(1.dp, Palette.border, shape).padding(20.dp),
    ) {
        Text("UP NEXT", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 18.sp, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text("Starts in $seconds s", fontSize = 14.sp, color = Palette.muted)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("▶  Play now", "Cancel").forEachIndexed { i, t ->
                val on = i == choice
                val s = RoundedCornerShape(2.dp)
                Box(
                    Modifier.height(40.dp).clip(s).background(if (on) Palette.highlight else Palette.panel2)
                        .border(1.dp, if (on) Color.Transparent else Palette.border, s).padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(t, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = onFocus(on)) }
            }
        }
    }
}

/** What the player shows about the title: the details line, and, while paused, the plot and backdrop. */
data class PlayerDetails(val meta: String? = null, val plot: String? = null, val backdrop: String? = null)

/** Paused this long, the backdrop fades in over the frozen picture. */
private const val PAUSED_BACKDROP_MS = 3 * 60_000L

/**
 * How far the skip marker has moved after holding Left or Right for [heldMs]: slowly at first, so a short
 * hold lands near (about a minute after 2 s), then faster (7 minutes after 5 s, then 5 minutes a second).
 * Rounded to 10 seconds.
 */
internal fun holdDistance(heldMs: Long): Long {
    val t = heldMs.coerceAtLeast(0)
    val ms = when {
        t <= 2_000 -> 10_000 + t * 25
        t <= 5_000 -> 60_000 + (t - 2_000) * 120
        else -> 420_000 + (t - 5_000) * 300
    }
    return ms / 10_000 * 10_000
}

/** Quiet tries after a failure before the player says so. */
private const val MAX_RETRIES = 3

/** The player's buttons, left to right. */
private enum class Ctl { Back, PlayPause, Fwd, StartOver, Next, Subtitles, Audio }

/** The bar over the bottom of a film: title, details, progress, the end time and the buttons. */
@Composable
private fun FilmBar(
    title: String, subtitle: String?, meta: String?, hideMeta: Boolean, plot: String?, pos: Long, dur: Long, buffered: Long, preview: Long?, problem: String?,
    endsAt: String?, ctls: List<Ctl>, focused: Int?, playing: Boolean, nextTag: String?, subtitles: String, audio: String,
    modifier: Modifier,
) {
    Box(modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.92f)))) {
        Column(Modifier.fillMaxWidth().padding(start = 56.dp, end = 56.dp, top = 80.dp, bottom = 32.dp)) {
            Text(title, fontSize = 26.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            // Under the marker's label while it's out: the line keeps its space so nothing moves.
            if (meta != null) Text(meta, fontSize = 14.sp, color = Color.White.copy(alpha = if (hideMeta) 0f else 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            // Paused: what it's about.
            if (plot != null) Text(
                plot, fontSize = 15.sp, lineHeight = 21.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp).widthIn(max = 760.dp),
            )
            if (problem != null) Text(problem, fontSize = 14.sp, color = Palette.amber, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(10.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f))) {
                    if (dur > 0) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((buffered.toFloat() / dur).coerceIn(0f, 1f)).background(Color.White.copy(alpha = 0.4f)))
                        Box(Modifier.fillMaxHeight().fillMaxWidth((pos.toFloat() / dur).coerceIn(0f, 1f)).background(Palette.accent))
                        // The stretch the marker will jump over.
                        if (preview != null) Row(Modifier.fillMaxSize()) {
                            val a = (minOf(pos, preview).toFloat() / dur).coerceIn(0.0001f, 0.9998f)
                            val b = (maxOf(pos, preview).toFloat() / dur).coerceIn(a + 0.0001f, 0.9999f)
                            Spacer(Modifier.weight(a))
                            Box(Modifier.weight(b - a).fillMaxHeight().background(Palette.accent.copy(alpha = 0.45f)))
                            Spacer(Modifier.weight(1f - b))
                        }
                    }
                }
                if (dur > 0) Row(Modifier.fillMaxWidth()) {
                    val f = (pos.toFloat() / dur).coerceIn(0.0001f, 0.9999f)
                    Spacer(Modifier.weight(f))
                    // Where the film is: a hollow ring while the marker is out.
                    if (preview == null) Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                    else Box(Modifier.size(10.dp).border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape))
                    Spacer(Modifier.weight(1f - f))
                }
                if (dur > 0 && preview != null) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
                    val f = (preview.toFloat() / dur).coerceIn(0f, 1f)
                    val x = maxWidth * f
                    Box(Modifier.offset(x = x - 1.5.dp).width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                    // Where letting go lands, and how far that is.
                    val w = 104.dp
                    val ahead = preview >= pos
                    Column(
                        Modifier.offset(x = (x - w / 2).coerceIn(0.dp, maxWidth - w), y = (-44).dp).width(w).requiredHeight(56.dp)
                            .clip(RoundedCornerShape(5.dp)).background(Color.White).padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(clockText(preview), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF111111))
                        Text((if (ahead) "+" else "−") + clockText(kotlin.math.abs(preview - pos)), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = if (ahead) Color(0xFF3A8F55) else Color(0xFFC0583A))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Text(clockText(pos), fontSize = 14.sp, color = Color.White)
                Text(endsAt ?: "", fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Text(if (dur > 0) "−${clockText(dur - pos)}" else "", fontSize = 14.sp, color = Color.White)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ctls.forEachIndexed { i, c ->
                    if (c == Ctl.Subtitles || (c == Ctl.Audio && Ctl.Subtitles !in ctls)) Spacer(Modifier.weight(1f))
                    val on = i == focused
                    when (c) {
                        Ctl.Back -> CtlButton(Icons.Filled.Replay10, null, null, on)
                        Ctl.PlayPause -> CtlButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, null, on)
                        Ctl.Fwd -> CtlButton(Icons.Filled.Forward10, null, null, on)
                        Ctl.StartOver -> CtlButton(Icons.Filled.SkipPrevious, "Start over", null, on)
                        Ctl.Next -> CtlButton(Icons.Filled.SkipNext, "Next episode", nextTag, on)
                        Ctl.Subtitles -> CtlButton(Icons.Filled.Subtitles, "Subtitles", subtitles, on)
                        Ctl.Audio -> CtlButton(Icons.Filled.Audiotrack, "Audio", audio.ifBlank { null }, on)
                    }
                }
            }
        }
    }
}

@Composable
private fun CtlButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String?, value: String?, on: Boolean) {
    val fg = if (on) Palette.onHighlight else Color.White
    Row(
        Modifier.height(38.dp).then(if (label == null) Modifier.width(38.dp) else Modifier).clip(RoundedCornerShape(19.dp))
            .background(if (on) Palette.highlight else Color.White.copy(alpha = 0.14f))
            .padding(horizontal = if (label == null) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, Modifier.size(20.dp), tint = fg)
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = fg)
            if (value != null) {
                Spacer(Modifier.width(5.dp))
                Text(value, fontSize = 12.sp, color = fg.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
            }
        }
    }
}

/** Audio, Subtitles and the sleep timer, over the bottom of the film; each opens its list. */
@Composable
private fun TrackPick(audio: String?, subtitles: String?, onAudio: () -> Unit, onSubtitles: () -> Unit, onSleep: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.BottomStart) {
        val shape = RoundedCornerShape(6.dp)
        Column(
            Modifier.padding(start = 32.dp, bottom = 32.dp).width(320.dp).clip(shape).background(Palette.panel)
                .border(1.dp, Palette.border, shape).padding(vertical = 16.dp, horizontal = 6.dp),
        ) {
            var firstUsed = false
            if (audio != null) {
                TvRow(onAudio, Modifier.focusRequester(first).fillMaxWidth()) { f -> Text(if (audio.isBlank()) "Audio" else "Audio · $audio", fontSize = 16.sp, color = onFocus(f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                firstUsed = true
            }
            if (subtitles != null) {
                TvRow(onSubtitles, (if (firstUsed) Modifier else Modifier.focusRequester(first)).fillMaxWidth()) { f ->
                    Text("Subtitles · $subtitles", fontSize = 16.sp, color = onFocus(f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                firstUsed = true
            }
            TvRow(onSleep, (if (firstUsed) Modifier else Modifier.focusRequester(first)).fillMaxWidth()) { f -> Text(sleepText(), fontSize = 16.sp, color = onFocus(f), maxLines = 1) }
        }
    }
}
