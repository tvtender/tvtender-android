package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.data.Episode
import app.tvtender.tv.data.Film
import app.tvtender.tv.data.FilmInfo
import app.tvtender.tv.data.FilmProgress
import kotlinx.coroutines.delay

/**
 * One part-watched movie, or one series with where it got to. For a series, [progress]'s film is the episode
 * last played; a finished episode means the next one is up.
 */
data class ContinueItem(val progress: FilmProgress, val isSeries: Boolean) {
    /** The movie, or the series: what the poster and details are of. */
    val title: Film get() = progress.series ?: progress.film
    val key: String get() = (if (isSeries) "s" else "m") + title.id
    /** A series whose last episode was watched to the end: the next one is up, from the start. */
    val upNext: Boolean get() = isSeries && progress.finished
    val leftMs: Long get() = (progress.durationMs - progress.positionMs).coerceAtLeast(0)
    val fraction: Float? get() = if (upNext || progress.durationMs <= 0) null else (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    /** "S2 E5" for the episode last played. */
    val episodeTag: String get() = "S${progress.season} E${progress.episode}"
}

private const val CW_COLS = 6

/**
 * Continue watching, from the menu: movies and series part-way through, newest first.
 *
 * Keys: arrows move; OK resumes; OK held opens Resume / Start over / Details / Remove. Back closes the options,
 * then the screen.
 */
@Composable
fun ContinueScreen(
    items: List<ContinueItem>,
    startKey: String?,
    info: suspend (ContinueItem) -> FilmInfo?,
    /** The episode after a finished one, for "Next: S1 E4"; null when unknown. */
    nextEpisode: suspend (ContinueItem) -> Episode?,
    onResume: (ContinueItem) -> Unit,
    onStartOver: (ContinueItem) -> Unit,
    onDetails: (ContinueItem) -> Unit,
    onRemove: (ContinueItem) -> Unit,
    onBack: () -> Unit,
) {
    var list by remember { mutableStateOf(items) }
    var pick by remember { mutableIntStateOf(list.indexOfFirst { it.key == startKey }.coerceAtLeast(0)) }
    if (pick > list.lastIndex) pick = list.lastIndex.coerceAtLeast(0)
    val focused = list.getOrNull(pick)

    // The episodes that are up next, for their captions.
    val nexts = remember { mutableStateMapOf<String, Episode>() }
    LaunchedEffect(Unit) {
        list.filter { it.upNext }.forEach { c -> runCatching { nextEpisode(c) }.getOrNull()?.let { nexts[c.key] = it } }
    }

    // The focused title's details, once focus has stayed on it for a moment.
    var about by remember { mutableStateOf<FilmInfo?>(null) }
    LaunchedEffect(focused?.key) {
        about = null
        val c = focused ?: return@LaunchedEffect
        delay(400)
        about = runCatching { info(c) }.getOrNull()
    }

    // The options for the title OK was held on.
    var options by remember { mutableStateOf<ContinueItem?>(null) }
    var optPick by remember { mutableIntStateOf(0) }
    var okDown by remember { mutableStateOf(false) } // OK went down here (not the press in the menu that opened this)
    var held by remember { mutableStateOf(false) }
    fun optionsFor(c: ContinueItem): List<Option> {
        val pos = clockText(c.progress.positionMs)
        val next = nexts[c.key]
        return buildList {
            when {
                c.upNext -> add(Option(Icons.Filled.PlayArrow, next?.let { "Play S${it.season} E${it.number}" } ?: "Play the next episode") { onResume(c) })
                c.isSeries -> {
                    add(Option(Icons.Filled.PlayArrow, "Resume ${c.episodeTag} from $pos") { onResume(c) })
                    add(Option(Icons.Filled.SkipPrevious, "Start ${c.episodeTag} over") { onStartOver(c) })
                }
                else -> {
                    add(Option(Icons.Filled.PlayArrow, "Resume from $pos") { onResume(c) })
                    add(Option(Icons.Filled.SkipPrevious, "Start over") { onStartOver(c) })
                }
            }
            add(Option(Icons.Filled.Info, "Details") { onDetails(c) })
            add(Option(Icons.Filled.Delete, "Remove from Continue watching", warn = true) {
                onRemove(c)
                options = null
                list = list.filter { it.key != c.key }
                if (list.isEmpty()) onBack()
            })
        }
    }
    val opts = options?.let { optionsFor(it) }.orEmpty()

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect } }
    BackHandler { if (options != null) options = null else onBack() }

    Box(
        Modifier.fillMaxSize().background(Palette.bg).focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                // OK: a short press acts when it's let go; held, it opens the options (like the guide's favourites).
                if (ok) {
                    if (e.type == KeyEventType.KeyDown) {
                        if (e.nativeKeyEvent.repeatCount == 0) okDown = true
                        else if (okDown && !held && options == null) {
                            held = true
                            focused?.let { options = it; optPick = 0 }
                        }
                    } else if (e.type == KeyEventType.KeyUp) {
                        val mine = okDown
                        okDown = false
                        when {
                            !mine -> {}
                            held -> held = false
                            options != null -> opts.getOrNull(optPick)?.action?.invoke()
                            else -> focused?.let(onResume)
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (options != null) {
                    when (e.key) {
                        Key.DirectionUp -> optPick = (optPick - 1).coerceAtLeast(0)
                        Key.DirectionDown -> optPick = (optPick + 1).coerceAtMost(opts.lastIndex)
                    }
                    return@onPreviewKeyEvent e.key != Key.Back
                }
                when (e.key) {
                    Key.DirectionLeft -> { if (pick % CW_COLS == 0) onBack() else pick--; true }
                    Key.DirectionRight -> { if (pick % CW_COLS < CW_COLS - 1 && pick < list.lastIndex) pick++; true }
                    Key.DirectionUp -> { if (pick >= CW_COLS) pick -= CW_COLS; true }
                    Key.DirectionDown -> { if (pick / CW_COLS < list.lastIndex / CW_COLS) pick = (pick + CW_COLS).coerceAtMost(list.lastIndex); true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        HeadlineBackdrop(about?.backdrop)
        Column(Modifier.fillMaxSize().padding(start = 48.dp, top = 20.dp, end = 48.dp)) {
            Headline(focused, about, focused?.let { nexts[it.key] })
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Continue watching", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                Spacer(Modifier.width(10.dp))
                Text(if (list.size == 1) "1 title" else "${list.size} titles", fontSize = 13.sp, color = Palette.dim)
                Spacer(Modifier.weight(1f))
                Text("OK to resume  ·  hold OK for more", fontSize = 13.sp, color = Palette.dim)
            }
            Spacer(Modifier.height(10.dp))
            ContinueGrid(list, pick, nexts)
        }
        if (options != null) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            OptionsCard(options!!, opts, optPick)
        }
    }
}

private class Option(val icon: ImageVector, val label: String, val warn: Boolean = false, val action: () -> Unit)

/** The focused title: name, details, where it got to (in the accent color), then two lines of plot. */
@Composable
private fun Headline(c: ContinueItem?, info: FilmInfo?, next: Episode?) {
    Column(Modifier.fillMaxWidth().height(146.dp)) {
        if (c == null) return@Column
        Text(c.title.name, fontSize = 26.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(metaLine(c.title, info), fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(whereText(c, next), fontSize = 14.sp, color = Palette.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(info?.plot.orEmpty(), fontSize = 14.sp, color = Palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
    }
}

/** "Resume from 47:12  ·  42 min left", "S2 E5 · Title  ·  Resume from 12:04", or "Up next: S1 E4 · Title". */
private fun whereText(c: ContinueItem, next: Episode?): String {
    val p = c.progress
    return when {
        c.upNext -> next?.let { n -> "Up next: S${n.season} E${n.number}" + if (n.title.isNotBlank()) "  ·  ${n.title}" else "" } ?: "Up next: the next episode"
        c.isSeries -> listOfNotNull(c.episodeTag + if (p.film.name.isNotBlank()) "  ·  ${p.film.name}" else "", "Resume from ${clockText(p.positionMs)}").joinToString("  ·  ")
        else -> "Resume from ${clockText(p.positionMs)}" + if (p.durationMs > 0) "  ·  ${leftText(c.leftMs)}" else ""
    }
}

private fun leftText(ms: Long) = "${lengthText((ms / 1000).toInt().coerceAtLeast(60))} left"

/** Under each poster: what's left, or the episode that's up next. */
private fun captionText(c: ContinueItem, next: Episode?): String = when {
    c.upNext -> next?.let { "Next: S${it.season} E${it.number}" } ?: "Next episode"
    c.isSeries -> c.episodeTag + if (c.progress.durationMs > 0) "  ·  ${leftText(c.leftMs)}" else ""
    c.progress.durationMs > 0 -> leftText(c.leftMs)
    else -> "Resume from ${clockText(c.progress.positionMs)}"
}

@Composable
private fun ContinueGrid(list: List<ContinueItem>, pick: Int, nexts: Map<String, Episode>) {
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = (pick / CW_COLS * CW_COLS))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 14.dp
        val rowGap = 14.dp
        val caption = 40.dp
        val cell = (maxWidth - gap * (CW_COLS - 1)) / CW_COLS
        val rowHeight = cell * 1.5f + caption + rowGap
        val fit = ((maxHeight + rowGap) / rowHeight).toInt().coerceAtLeast(1)
        GlideToRow(state, CW_COLS, rememberTopRow(pick / CW_COLS, fit))
        LazyVerticalGrid(
            columns = GridCells.Fixed(CW_COLS),
            state = state,
            userScrollEnabled = false,
            // Room under the last row, so it can come up to the top like any other and none is cut in half.
            contentPadding = PaddingValues(bottom = (maxHeight - rowHeight * fit + rowGap).coerceAtLeast(0.dp)),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(rowGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(list, key = { _, c -> c.key }) { i, c ->
                val on = i == pick
                Column {
                    Box {
                        FilmPoster(c.title, focused = on, progress = c.fraction, caption = false)
                        if (c.isSeries) Text(
                            "SERIES", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = Palette.text,
                            modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(3.dp)).background(Palette.bg.copy(alpha = 0.85f)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(c.title.name, fontSize = 13.sp, color = if (on) Palette.text else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(captionText(c, nexts[c.key]), fontSize = 12.sp, color = Palette.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun OptionsCard(c: ContinueItem, opts: List<Option>, pick: Int) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier.offset(x = 48.dp, y = 150.dp).width(320.dp).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape)
            .padding(vertical = 10.dp, horizontal = 6.dp),
    ) {
        Text(c.title.name.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        Text(captionText(c, null).takeUnless { c.upNext } ?: "Up next", fontSize = 12.sp, color = Palette.dim, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
        opts.forEachIndexed { i, o ->
            val on = i == pick
            val color = when { on -> Palette.onHighlight; o.warn -> Color(0xFFF08A8A); else -> Palette.text }
            Row(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(3.dp)).background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(o.icon, null, tint = color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(12.dp))
                Text(o.label, fontSize = 16.sp, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
