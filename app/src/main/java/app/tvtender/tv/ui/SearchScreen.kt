package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.Programme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Calendar
import java.util.Date

private const val MAX_RESULTS = 60

private data class Found(val query: String, val channels: List<Channel>, val shows: List<Pair<Channel, Programme>>, val titles: List<VodHit>)

/** A movie or a series that Search can find. */
data class VodHit(val film: app.tvtender.tv.data.Film, val series: Boolean) {
    /** The name as Search compares it, worked out once. */
    internal val key = plain(film.name)
}

/**
 * Search from the menu: channels by name or number on the left, programmes in the guide (on now or later)
 * in the middle, and movies and series on the right when this TV gets them. OK on a channel, or on a
 * programme that's on now, plays it; a later programme opens the guide on its channel; a movie or series
 * opens its page.
 */
@Composable
fun SearchScreen(
    channels: List<Channel>,
    programmes: (Channel) -> List<Programme>,
    onPlay: (Channel) -> Unit = {},
    onGuide: (Channel) -> Unit = {},
    onBack: () -> Unit = {},
    initialQuery: String = "",
    /** Every movie and series this TV may see, or null when it gets none. Loaded once, when Search opens. */
    titles: (suspend () -> List<VodHit>)? = null,
    onOpenTitle: (VodHit, query: String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val timeFormat = remember { android.text.format.DateFormat.getTimeFormat(context) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var edit by remember { mutableStateOf(TextFieldValue(initialQuery, TextRange(initialQuery.length))) }
    val query = edit.text.trim()
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }

    // Movies and series load in the background while the query is typed.
    val index by produceState<List<VodHit>?>(null) {
        val load = titles ?: return@produceState
        value = runCatching { withContext(Dispatchers.Default) { load() } }.getOrDefault(emptyList())
    }

    // Searched off the main thread, a moment after typing stops: the guide can hold tens of thousands of programmes.
    val found by produceState<Found?>(null, query, channels, index) {
        if (query.isEmpty()) { value = null; return@produceState }
        delay(200)
        value = withContext(Dispatchers.Default) { search(query, channels, programmes, System.currentTimeMillis(), index.orEmpty()) }
    }
    val hasTitles = titles != null

    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().background(Palette.bg).padding(start = 56.dp, end = 56.dp, top = 36.dp)) {
        Text("SEARCH", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        var focused by remember { mutableStateOf(false) }
        BasicTextField(
            value = edit,
            onValueChange = { edit = it },
            singleLine = true,
            textStyle = TextStyle(fontSize = 24.sp, color = Palette.text),
            cursorBrush = SolidColor(Palette.accent),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.moveFocus(FocusDirection.Down) }),
            // Down leaves the field for the results; Left/Right still move the cursor.
            modifier = Modifier.fillMaxWidth().focusRequester(field).onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) { keyboard?.hide(); focusManager.moveFocus(FocusDirection.Down) } else false
            },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().background(Palette.panel, RoundedCornerShape(2.dp))
                        .border(if (focused) 2.dp else 1.dp, if (focused) Palette.highlight else Palette.border, RoundedCornerShape(2.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = Palette.muted, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.weight(1f)) {
                        if (edit.text.isEmpty()) Text("Channel name, number or program", fontSize = 24.sp, color = Palette.dim)
                        inner()
                    }
                }
            },
        )
        Spacer(Modifier.height(24.dp))
        val f = found
        when {
            query.isEmpty() -> Text("Type with the remote, then press Down to go to the results.", fontSize = 15.sp, color = Palette.muted)
            f == null -> {}
            f.channels.isEmpty() && f.shows.isEmpty() && f.titles.isEmpty() && (!hasTitles || index != null) ->
                Text("Nothing found for “$query”.", fontSize = 15.sp, color = Palette.muted)
            else -> Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(if (hasTitles) 0.75f else 1f)) {
                    Header("CHANNELS", f.channels.size)
                    if (f.channels.isEmpty()) None("No channel names match.")
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(f.channels, key = { it.id }) { ch ->
                            val on = programmes(ch).firstOrNull { it.startMs <= now && it.endMs > now }
                            TvRow({ onPlay(ch) }, Modifier.fillMaxWidth(), height = 52.dp) { focus ->
                                Text("${ch.number}", fontSize = 14.sp, color = onFocus(focus, Palette.dim), modifier = Modifier.width(44.dp), maxLines = 1)
                                ChannelLogo(ch, Modifier.size(width = 34.dp, height = 20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(ch.name, fontSize = 16.sp, color = onFocus(focus), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Spacer(Modifier.width(14.dp))
                                Text(on?.title.orEmpty(), fontSize = 14.sp, color = onFocus(focus, Palette.muted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.width(if (hasTitles) 24.dp else 32.dp))
                Column(Modifier.weight(if (hasTitles) 1.55f else 1.2f)) {
                    Header("IN THE GUIDE", f.shows.size)
                    if (f.shows.isEmpty()) None(if (query.length < 2) "Type two letters or more for programs." else "No programs coming up match.")
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(f.shows, key = { (ch, p) -> "${ch.id}-${p.startMs}" }) { (ch, p) ->
                            val airing = p.startMs <= now && p.endMs > now
                            val episode = p.subTitle.takeIf { it.isNotBlank() && it != p.title }
                            if (hasTitles) {
                                // Three columns: the channel goes under the title so the title keeps the room.
                                TvRow({ if (airing) onPlay(ch) else onGuide(ch) }, Modifier.fillMaxWidth(), height = 62.dp) { focus ->
                                    Text(
                                        if (airing) "Now" else whenText(p.startMs, now, timeFormat, stacked = true),
                                        fontSize = 14.sp, fontWeight = if (airing) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (focus) Palette.onHighlight else if (airing) Palette.accent else Palette.muted,
                                        modifier = Modifier.width(76.dp), maxLines = 2, lineHeight = 16.sp,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(p.title, fontSize = 16.sp, color = onFocus(focus), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            buildAnnotatedString {
                                                withStyle(SpanStyle(color = onFocus(focus, Palette.dim))) { append(ch.name) }
                                                if (episode != null) {
                                                    withStyle(SpanStyle(color = onFocus(focus, Palette.dim))) { append("  ·  ") }
                                                    withStyle(SpanStyle(color = if (focus) Palette.onHighlightMuted else SUBTITLE)) {
                                                        append(matchPicked(episode, query, if (focus) Palette.brand else Palette.accent))
                                                    }
                                                }
                                            },
                                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else TvRow({ if (airing) onPlay(ch) else onGuide(ch) }, Modifier.fillMaxWidth(), height = if (episode != null) 62.dp else 52.dp) { focus ->
                                Text(
                                    if (airing) "Now" else whenText(p.startMs, now, timeFormat),
                                    fontSize = 14.sp, fontWeight = if (airing) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (focus) Palette.onHighlight else if (airing) Palette.accent else Palette.muted,
                                    modifier = Modifier.width(116.dp), maxLines = 1,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(p.title, fontSize = 16.sp, color = onFocus(focus), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (episode != null) Text(
                                        matchPicked(episode, query, if (focus) Palette.brand else Palette.accent),
                                        fontSize = 13.sp, color = if (focus) Palette.onHighlightMuted else SUBTITLE, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(ch.name, fontSize = 14.sp, color = onFocus(focus, Palette.dim), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.dp))
                            }
                        }
                    }
                }
                if (hasTitles) {
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(0.9f)) {
                        Header("MOVIES & SERIES", f.titles.size)
                        when {
                            index == null -> None("Loading movies and series…")
                            f.titles.isEmpty() -> None(if (query.length < 2) "Type two letters or more for titles." else "No movies or series match.")
                        }
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(f.titles, key = { "${if (it.series) "s" else "m"}${it.film.id}" }) { hit ->
                                TvRow({ onOpenTitle(hit, query) }, Modifier.fillMaxWidth(), height = 52.dp) { focus ->
                                    Box(Modifier.size(width = 28.dp, height = 40.dp).background(Palette.panel2, RoundedCornerShape(2.dp))) {
                                        hit.film.poster?.let { coil.compose.AsyncImage(it, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(hit.film.name, fontSize = 16.sp, color = onFocus(focus), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOfNotNull(if (hit.series) "Series" else "Movie", hit.film.year, hit.film.note).joinToString("  ·  "),
                                            fontSize = 12.sp, color = onFocus(focus, Palette.dim), maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun None(text: String) {
    Text(text, fontSize = 14.sp, color = Palette.dim, modifier = Modifier.padding(start = 14.dp, top = 6.dp))
}

@Composable
private fun Header(label: String, count: Int) {
    Text(
        "$label · ${if (count >= MAX_RESULTS) "$MAX_RESULTS+" else count}",
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 14.dp, bottom = 8.dp),
    )
}

/** "7:30 PM" today, "Wed 7:30 PM" another day ([stacked]: the day on its own line). */
private fun whenText(ms: Long, now: Long, timeFormat: java.text.DateFormat, stacked: Boolean = false): String {
    val a = Calendar.getInstance().apply { timeInMillis = ms }
    val b = Calendar.getInstance().apply { timeInMillis = now }
    val sameDay = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val time = timeFormat.format(Date(ms))
    return if (sameDay) time else android.text.format.DateFormat.format("EEE", Date(ms)).toString() + (if (stacked) "\n" else " ") + time
}

/** Lower case without accents, so "cafe" finds "Café". */
private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/** [text] with the first place [query] appears in it (ignoring case) in [color]. */
private fun matchPicked(text: String, query: String, color: Color): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        val at = if (query.isBlank()) -1 else text.indexOf(query, ignoreCase = true)
        if (at < 0) { append(text); return@buildAnnotatedString }
        append(text.substring(0, at))
        pushStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = FontWeight.Medium))
        append(text.substring(at, at + query.length))
        pop()
        append(text.substring(at + query.length))
    }

private fun search(query: String, channels: List<Channel>, programmes: (Channel) -> List<Programme>, now: Long, index: List<VodHit>): Found {
    val q = plain(query)
    val number = query.toIntOrNull()
    // Channels: the number typed first, then names starting with the words, then names containing them.
    val byName = channels.filter { plain(it.name).contains(q) }
        .sortedBy { if (plain(it.name).startsWith(q)) 0 else 1 }
    val chans = (channels.filter { it.number == number } + byName).distinctBy { it.id }.take(MAX_RESULTS)
    // Programmes still to come or on now, soonest first. Two letters at least: one matches almost everything.
    val shows = if (q.length < 2) emptyList() else channels.asSequence()
        // The episode line too: a game's teams are often only there ("NBA Basketball" / "Lakers at Celtics").
        .flatMap { ch -> programmes(ch).asSequence().filter { it.endMs > now && (plain(it.title).contains(q) || plain(it.subTitle).contains(q)) }.distinctBy { it.startMs }.map { ch to it } }
        .sortedBy { it.second.startMs }
        .take(MAX_RESULTS)
        .toList()
    // Movies and series: titles starting with the words first, then titles containing them.
    val titles = if (q.length < 2) emptyList() else index.asSequence()
        .filter { it.key.contains(q) }
        .sortedBy { if (it.key.startsWith(q)) 0 else 1 }
        .take(MAX_RESULTS)
        .toList()
    return Found(query, chans, shows, titles)
}
