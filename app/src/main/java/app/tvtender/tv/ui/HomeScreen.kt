package app.tvtender.tv.ui

import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.R
import app.tvtender.tv.data.Category
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.FAVOURITES
import app.tvtender.tv.data.Programme
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.Date

/** The "All channels" group. */
const val ALL = "all"

/** What's open over the guide. Back (or Left at the guide's left edge) opens the next one; Back on the menu leaves the app. */
enum class Panel { None, Groups, Menu }

enum class MenuEntry(val label: String, val icon: ImageVector) {
    Favourites("Favorites", Icons.Filled.Star),
    Continue("Continue watching", Icons.Filled.History),
    Search("Search", Icons.Filled.Search),
    LiveTv("Live TV", Icons.Filled.LiveTv),
    Sports("Sports", Icons.Filled.SportsFootball),
    Films("Movies", Icons.Filled.Movie),
    Series("Series", Icons.Filled.VideoLibrary),
    Settings("Settings", Icons.Filled.Settings),
}

private const val HALF_HOUR = 30 * 60_000L
private const val WINDOW = 4 * HALF_HOUR // two hours across the screen; no catch-up, so it starts at now
private val RAIL = 56.dp
private val GROUPS = 260.dp
private val MENU = 260.dp
private val RAIL_TOP = 100.dp // where the rail's first icon starts; the menu card's items line up with it
private val ROW = 44.dp
private val CHANNEL_COL = 208.dp
private const val PAGE = 7 // rows on screen
private const val ABOVE = 3 // the channel picked stays in the middle row, with this many above it
private const val SETTLE_MS = 150L // steps closer together than this are a held button
private val ELAPSED = Color(0xFF29313A)
private val SELECTED_IDLE = Color(0xFF323B46)
private val ELAPSED_ON_HIGHLIGHT = Color(0xFFC4D1DE)
private val LIVE_DOT = Color(0xFFFF5A5F)
private val LIVE_DOT_ON_HIGHLIGHT = Color(0xFFD93338)

/**
 * The app's home: the TV guide for one channel group, with the selected channel playing muted top left.
 *
 * Keys (all handled here, not by Android's focus search, so they always do the same thing):
 * - Guide: Up/Down channel, Right/Left programme, channel or page keys a page, hold OK favourite.
 *   The preview stays on its channel while you move (like TiviMate): OK on another channel shows that one in
 *   the preview, OK on the previewed channel (or holding Back) watches it full screen. OK on a programme that
 *   hasn't started opens its details: Remind me (or Cancel reminder) and Watch now.
 *   Back, or Left on the programme on now, opens the groups.
 * - Groups: Up/Down pick (the guide follows), OK or Right shows it. Back or Left opens the menu.
 * - Menu: Up/Down, OK. Right goes back to the groups. Back leaves the app.
 */
@Composable
fun HomeScreen(
    categories: List<Category>,
    channels: List<Channel>,
    programmes: (Channel) -> List<Programme>,
    onWant: (Channel) -> Unit = {},
    favourites: Set<Int> = emptySet(),
    playingId: Int? = null,
    startCategory: String? = null,
    startChannel: Int? = null,
    startPanel: Panel = Panel.None,
    /** The menu entry to start on: the screen just left. */
    startEntry: MenuEntry? = null,
    player: ExoPlayer? = null,
    previewUrl: ((Channel) -> String)? = null,
    onPlay: (channel: Channel, list: List<Channel>, category: String) -> Unit = { _, _, _ -> },
    /** OK on a channel showed it in the preview: it's the channel being watched now. */
    onPreview: (Channel) -> Unit = {},
    onToggleFavourite: (Channel) -> Unit = {},
    onSettings: () -> Unit = {},
    /** Search, from the menu. Gets the group and channel selected now, to come back to. */
    onSearch: (category: String, channel: Int?) -> Unit = { _, _ -> },
    /** A newer app is out: Settings gets an amber dot in the rail and menu. */
    updateAvailable: Boolean = false,
    /** This TV gets films: the menu has Films. */
    hasFilms: Boolean = false,
    onFilms: () -> Unit = {},
    /** This TV gets series: the menu has Series. */
    hasSeries: Boolean = false,
    onSeries: () -> Unit = {},
    /** The server has games for this TV: the menu has Sports, after Live TV. */
    hasSports: Boolean = false,
    onSports: () -> Unit = {},
    /** Movies and series part-way through: the menu has Continue watching, with this count. */
    continueCount: Int = 0,
    onContinue: () -> Unit = {},
    /** A reminder is set for this programme: a bell on it in the guide. */
    hasReminder: (Channel, Programme) -> Boolean = { _, _ -> false },
    /** Remind me / Cancel reminder on a programme's details. */
    onToggleReminder: (Channel, Programme) -> Unit = { _, _ -> },
) {
    // The menu's entries: Films only when this TV gets films.
    val menu = remember(hasFilms, hasSeries, hasSports, continueCount > 0) {
        MenuEntry.entries.filter { (it != MenuEntry.Films || hasFilms) && (it != MenuEntry.Series || hasSeries) && (it != MenuEntry.Sports || hasSports) && (it != MenuEntry.Continue || continueCount > 0) }
    }
    val context = LocalContext.current
    val timeFormat = remember { android.text.format.DateFormat.getTimeFormat(context) }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(15_000); value = System.currentTimeMillis() } }
    val isFav = { ch: Channel -> ch.favourite || ch.id in favourites }

    // Favourites and All channels come first, then the server's groups.
    val groups = remember(categories, channels, favourites) {
        listOf(Category(FAVOURITES, "Favorites", channels.count(isFav)), Category(ALL, "All channels", channels.size)) +
            categories.filter { it.id != FAVOURITES }
    }
    val inGroup = { g: String, ch: Channel -> when (g) { FAVOURITES -> isFav(ch); ALL -> true; else -> ch.categoryId == g } }
    var group by remember {
        mutableStateOf(
            startCategory?.takeIf { s -> groups.any { it.id == s } }
                ?: channels.firstOrNull { it.id == (startChannel ?: playingId) }?.categoryId?.takeIf { s -> groups.any { it.id == s } }
                ?: groups.getOrNull(2)?.id ?: ALL,
        )
    }
    // Settings → Guide → Sort channels: by number or by name. The player's Up/Down follows this order too.
    val sortByName = app.tvtender.tv.data.GuideLook.sortByName
    val shown = remember(group, channels, favourites, sortByName) { app.tvtender.tv.data.GuideLook.sorted(channels.filter { inGroup(group, it) }) }
    var row by remember { mutableIntStateOf(shown.indexOfFirst { it.id == (startChannel ?: playingId) }.coerceAtLeast(0)) }
    /** A group's channels in the order the guide shows them. */
    fun channelsIn(g: String) = app.tvtender.tv.data.GuideLook.sorted(channels.filter { inGroup(g, it) })
    // A fresh channel list came in, or a favorite was removed: stay on the same channel, wherever it is now.
    val before = remember { arrayOf(group to shown) }
    if (before[0].second !== shown) {
        val (g, old) = before[0]
        if (g == group) row = shown.indexOfFirst { it.id == old.getOrNull(row)?.id }.takeIf { it >= 0 } ?: row.coerceIn(0, shown.lastIndex.coerceAtLeast(0))
        before[0] = group to shown
    }
    // The server took this group away: show all channels.
    if (groups.none { it.id == group }) { group = ALL; row = 0 }
    // The time the selection follows: Up/Down picks the programme on at this time on the next channel.
    var at by remember { mutableLongStateOf(0L) }
    val atNow = maxOf(at, now)
    val windowStart = now / HALF_HOUR * HALF_HOUR
    var windowShift by remember { mutableIntStateOf(0) } // half hours the window has moved right
    val window = windowStart + windowShift * HALF_HOUR

    var panel by remember { mutableStateOf(startPanel) }
    // The groups list follows the group showing; the menu remembers its entry, not its place (entries come and go).
    var aim by remember { mutableStateOf<String?>(null) } // a held Up or Down in the groups: the guide follows when it stops
    fun groupPick() = groups.indexOfFirst { it.id == (aim ?: group) }.coerceAtLeast(0)
    var menuPick by remember { mutableStateOf(startEntry?.takeIf { it in menu } ?: if (group == FAVOURITES) MenuEntry.Favourites else MenuEntry.LiveTv) }
    fun menuMove(by: Int) { menuPick = menu[(menu.indexOf(menuPick).coerceAtLeast(0) + by).coerceIn(0, menu.lastIndex)] }
    // OK went down in the guide itself. The press that picked a group or a menu entry ends here too, and must do nothing more.
    var okDown by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) } // OK is being held: a favourite, not a play
    var backHeld by remember { mutableStateOf(false) } // Back is being held: full screen, not the groups
    // OK on a programme that hasn't started: its details, with Remind me and Watch now.
    var details by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }
    var detailsPick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<Pair<Channel, Programme>?>(null) } // "Reminder set", for a few seconds
    LaunchedEffect(note) { if (note != null) { delay(3_500); note = null } }

    // The channel in the preview: the one last watched until OK picks another. Moving through the guide leaves it.
    var previewId by remember { mutableStateOf(playingId ?: startChannel ?: shown.firstOrNull()?.id) }
    var previewGroup by remember { mutableStateOf(group) }
    val previewChannel = channels.firstOrNull { it.id == previewId }
    fun fullScreen() {
        val ch = previewChannel ?: return
        val g = if (inGroup(previewGroup, ch)) previewGroup else ALL
        onPlay(ch, channelsIn(g), g)
    }

    // Asked for when a key needs them, not read here: a step up or down then redraws two rows, not the whole screen.
    fun channel() = shown.getOrNull(row)
    fun rowProgs() = channel()?.let(programmes).orEmpty()
    fun selected() = rowProgs().firstOrNull { it.startMs <= atNow && it.endMs > atNow }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = remember { (row - ABOVE).coerceAtLeast(0) })
    GlideToPick(list, { row }, ROW, ABOVE, key = group)
    // The details at the top: at once for a single step, and when it stops for a held Up or Down.
    var topRow by remember { mutableIntStateOf(row) }
    LaunchedEffect(Unit) {
        var last = 0L
        snapshotFlow { row }.collectLatest {
            val quick = SystemClock.uptimeMillis() - last < SETTLE_MS
            last = SystemClock.uptimeMillis()
            if (quick) delay(SETTLE_MS)
            topRow = it
        }
    }

    fun showGroup(id: String) {
        if (id == group) return
        val keep = channel()?.id
        group = id
        row = channelsIn(id).indexOfFirst { it.id == keep }.coerceAtLeast(0)
        topRow = row
    }
    fun settleGroup() { aim?.let(::showGroup); aim = null }
    fun moveGroup(by: Int) { aim = groups[(groupPick() + by).coerceIn(0, groups.lastIndex)].id }
    val settle by rememberUpdatedState({ settleGroup() })
    LaunchedEffect(Unit) {
        var last = 0L
        snapshotFlow { aim }.collectLatest {
            if (it == null) return@collectLatest
            val quick = SystemClock.uptimeMillis() - last < SETTLE_MS
            last = SystemClock.uptimeMillis()
            if (quick) delay(SETTLE_MS)
            settle()
        }
    }
    fun keepVisible(start: Long, end: Long) {
        val w = windowStart + windowShift * HALF_HOUR
        if (start < w) windowShift = ((start - windowStart) / HALF_HOUR).toInt().coerceAtLeast(0)
        else if (minOf(end, start + 2 * HALF_HOUR) > w + WINDOW) windowShift = (((start - windowStart) / HALF_HOUR).toInt() - 1).coerceAtLeast(0)
    }
    // Right/Left through the row's programmes. Returns false at the programme on now (Left then opens the groups).
    fun step(dir: Int): Boolean {
        val cur = selected()
        val rowProgs = rowProgs()
        if (dir < 0 && (cur?.startMs ?: atNow) <= now) return false
        val target = if (dir > 0) rowProgs.firstOrNull { it.startMs >= (cur?.endMs ?: atNow) }
        else rowProgs.lastOrNull { it.endMs <= (cur?.startMs ?: atNow) && it.endMs > now }
        if (target != null) {
            at = maxOf(target.startMs, now)
            keepVisible(target.startMs, target.endMs)
        } else {
            at = maxOf(atNow + dir * HALF_HOUR, now)
            keepVisible(at, at + HALF_HOUR)
        }
        if (at <= now) { at = 0L; windowShift = 0 }
        return true
    }
    fun menuStart() = if (group == FAVOURITES) MenuEntry.Favourites else MenuEntry.LiveTv
    fun menuChoose(entry: MenuEntry) {
        when (entry) {
            MenuEntry.Search -> onSearch(group, channel()?.id)
            MenuEntry.LiveTv -> { showGroup(if (group == FAVOURITES) ALL else group); panel = Panel.None }
            MenuEntry.Favourites -> { showGroup(FAVOURITES); panel = Panel.None }
            MenuEntry.Continue -> onContinue()
            MenuEntry.Films -> onFilms()
            MenuEntry.Series -> onSeries()
            MenuEntry.Sports -> onSports()
            MenuEntry.Settings -> onSettings()
        }
    }

    // Number keys: go to that channel in this group, or in its own group if it isn't in this one.
    val numbers = rememberNumberEntry(channels) { ch ->
        val here = shown.indexOfFirst { it.id == ch.id }
        if (here >= 0) row = here
        else {
            val g = if (groups.any { it.id == ch.categoryId }) ch.categoryId else ALL
            group = g
            row = channelsIn(g).indexOfFirst { it.id == ch.id }.coerceAtLeast(0)
        }
        topRow = row
        at = 0L; windowShift = 0
    }

    // Back: guide → groups → menu → out of the app.
    BackHandler {
        when (panel) {
            Panel.None -> panel = Panel.Groups
            Panel.Groups -> { settleGroup(); menuPick = menuStart(); panel = Panel.Menu }
            Panel.Menu -> (context as? Activity)?.finish()
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.bg)
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                // The details card has every key while it's open. Back and OK act when let go.
                details?.let { (ch, p) ->
                    val down = e.type == KeyEventType.KeyDown
                    when (e.key) {
                        Key.DirectionLeft -> if (down) detailsPick = 0
                        Key.DirectionRight -> if (down) detailsPick = 1
                        Key.Back -> if (!down) details = null
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (!down && e.nativeKeyEvent.repeatCount == 0) {
                            details = null
                            if (detailsPick == 0) {
                                if (!hasReminder(ch, p)) note = ch to p
                                onToggleReminder(ch, p)
                            } else {
                                onPlay(ch, shown, group)
                            }
                        }
                        else -> {}
                    }
                    return@onPreviewKeyEvent true
                }
                if (panel == Panel.None && numbers.onKey(e)) return@onPreviewKeyEvent true
                // Held Back in the guide: full screen when it's let go. A short press is left to the BackHandler
                // (the first key-down must reach the activity, or it never treats the key-up as Back).
                if (e.key == Key.Back && panel == Panel.None) {
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0) { backHeld = true; return@onPreviewKeyEvent true }
                    if (e.type == KeyEventType.KeyUp && backHeld) { backHeld = false; fullScreen(); return@onPreviewKeyEvent true }
                }
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                // OK: a short press acts when it's let go; held, it adds or removes a favourite (guide only).
                if (ok && panel == Panel.None) {
                    if (e.type == KeyEventType.KeyDown) {
                        if (e.nativeKeyEvent.repeatCount == 0) okDown = true
                        else if (okDown && !held) { held = true; channel()?.let(onToggleFavourite) }
                    } else if (e.type == KeyEventType.KeyUp) {
                        val later = selected()?.takeIf { p -> p.startMs > now }
                        if (okDown && !held) channel()?.let {
                            if (later != null) { details = it to later; detailsPick = 0 }
                            else if (it.id == previewId) onPlay(it, shown, group)
                            else { previewId = it.id; previewGroup = group; onPreview(it) }
                        }
                        held = false
                        okDown = false
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent ok
                when (panel) {
                    Panel.None -> when (e.key) {
                        Key.DirectionUp -> { if (shown.isNotEmpty()) row = (row - 1).mod(shown.size); true }
                        Key.DirectionDown -> { if (shown.isNotEmpty()) row = (row + 1).mod(shown.size); true }
                        Key.ChannelUp, Key.PageUp, Key.MediaRewind -> { row = (row - PAGE).coerceAtLeast(0); true }
                        Key.ChannelDown, Key.PageDown, Key.MediaFastForward -> { row = (row + PAGE).coerceAtMost((shown.size - 1).coerceAtLeast(0)); true }
                        Key.DirectionRight -> { step(1); true }
                        Key.DirectionLeft -> {
                            if (!step(-1)) panel = Panel.Groups
                            true
                        }
                        Key.Menu -> { menuPick = menuStart(); panel = Panel.Menu; true }
                        else -> false
                    }
                    Panel.Groups -> when (e.key) {
                        Key.DirectionUp -> { moveGroup(-1); true }
                        Key.DirectionDown -> { moveGroup(1); true }
                        Key.ChannelUp, Key.PageUp -> { moveGroup(-8); true }
                        Key.ChannelDown, Key.PageDown -> { moveGroup(8); true }
                        Key.DirectionRight, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { settleGroup(); panel = Panel.None; true }
                        Key.DirectionLeft, Key.Menu -> { settleGroup(); menuPick = menuStart(); panel = Panel.Menu; true }
                        else -> false
                    }
                    Panel.Menu -> when (e.key) {
                        Key.DirectionUp -> { menuMove(-1); true }
                        Key.DirectionDown -> { menuMove(1); true }
                        Key.DirectionRight -> { panel = Panel.Groups; true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (menuPick in menu && e.nativeKeyEvent.repeatCount == 0) menuChoose(menuPick); true }
                        Key.DirectionLeft, Key.Menu -> true
                        else -> false
                    }
                }
            }
            .focusable(),
    ) {
        // Groups and menu slide the whole screen right (nothing covers the guide), like TiviMate: the guide
        // and preview stay live beside the groups, so moving through them shows each group's channels.
        val shift by animateDpAsState(if (panel != Panel.None) RAIL + GROUPS else 0.dp, tween(180), label = "shift")
        Column(Modifier.fillMaxSize().offset(x = shift).padding(start = 8.dp)) {
            val top = shown.getOrNull(topRow)
            val topProgs = top?.let(programmes).orEmpty()
            Top(top, previewChannel, topProgs.firstOrNull { it.startMs <= atNow && it.endMs > atNow }, topProgs, now, timeFormat, player, previewUrl, hasReminder)
            GuideGrid(
                groupName = groups.firstOrNull { it.id == group }?.name.orEmpty(),
                channels = shown, programmes = programmes, onWant = onWant, list = list,
                row = { row }, at = atNow, now = now, window = window, isFav = isFav, playingId = previewId, hasReminder = hasReminder,
                timeFormat = timeFormat, active = panel == Panel.None,
                empty = if (group == FAVOURITES) "No favorites yet. Hold OK on a channel to add it." else "No channels in this group.",
            )
        }
        val active = if (group == FAVOURITES) MenuEntry.Favourites else MenuEntry.LiveTv
        if (shift > 0.dp) Row(Modifier.fillMaxHeight().offset(x = shift - RAIL - GROUPS).background(Palette.bg)) {
            Rail(menu, active, updateAvailable)
            GroupsPanel(groups, groupPick(), aim ?: group, focused = panel == Panel.Groups)
        }
        // The menu: the icon rail widens into a card (its icons stay where they were), over everything dimmed.
        val menuOpen = panel == Panel.Menu
        val dim by animateFloatAsState(if (menuOpen) 0.6f else 0f, tween(180), label = "dim")
        val menuWidth by animateDpAsState(if (menuOpen) MENU else RAIL, tween(180), label = "menu")
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        if (menuOpen || menuWidth > RAIL) MenuCard(menu, menu.indexOf(menuPick), active, menuWidth, updateAvailable, continueCount)
        NumberBox(numbers, Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 28.dp))
        note?.let { (ch, p) -> ReminderNote(p.title, ch.name, p.startMs, timeFormat, Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 22.dp)) }
        details?.let { (ch, p) -> ProgramDetails(ch, p, now, hasReminder(ch, p), detailsPick, timeFormat) }
    }
}

// ---------- Top: preview and what's selected ----------

@Composable
private fun Top(
    channel: Channel?,
    preview: Channel?,
    selected: Programme?,
    rowProgs: List<Programme>,
    now: Long,
    timeFormat: java.text.DateFormat,
    player: ExoPlayer?,
    previewUrl: ((Channel) -> String)?,
    hasReminder: (Channel, Programme) -> Boolean,
) {
    Row(Modifier.fillMaxWidth().height(194.dp).padding(start = 20.dp, top = 18.dp, end = 28.dp, bottom = 14.dp)) {
        val shape = RoundedCornerShape(3.dp)
        Box(Modifier.size(width = 288.dp, height = 162.dp).clip(shape).background(Color.Black).border(1.dp, Palette.border, shape)) {
            // Only OK changes the channel here, so no pause before it starts.
            if (player != null && previewUrl != null) ChannelPreview(player, preview?.let(previewUrl), Modifier.fillMaxSize(), settleMs = 0)
        }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (channel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(channel, Modifier.size(width = 34.dp, height = 20.dp))
                    Spacer(Modifier.width(10.dp))
                    if (!app.tvtender.tv.data.GuideLook.hideNumbers) {
                        Text("${channel.number}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(channel.name, fontSize = 15.sp, color = if (channel.id == preview?.id) Palette.accent else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(6.dp))
            // The title with its New / Live / Rerun tags, then the episode line when the guide has one.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    selected?.title ?: channel?.name.orEmpty(),
                    fontSize = 24.sp, fontWeight = FontWeight.Normal, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected != null) ProgramTags(selected.flags, Modifier.padding(start = 12.dp))
            }
            val episode = selected?.subTitle?.takeIf { it.isNotBlank() && it != selected.title }
            if (episode != null) Text(episode, fontSize = 16.sp, color = SUBTITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            if (selected != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${timeFormat.format(Date(selected.startMs))} – ${timeFormat.format(Date(selected.endMs))}", fontSize = 14.sp, color = Palette.muted)
                    Spacer(Modifier.width(12.dp))
                    if (selected.startMs <= now) {
                        Box(Modifier.size(width = 96.dp, height = 2.dp).background(Palette.border)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(selected.progressAt(now)).background(Palette.accent))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("${minutes(selected.endMs - now)} left", fontSize = 14.sp, color = Palette.muted)
                    } else {
                        Text("Starts in ${minutes(selected.startMs - now)}", fontSize = 14.sp, color = Palette.muted)
                        if (channel != null && hasReminder(channel, selected)) Text("  ·  Reminder set", fontSize = 14.sp, color = Palette.amber)
                    }
                }
            } else {
                Text(when { channel == null -> ""; rowProgs.isEmpty() -> "No guide for this channel"; else -> "No guide for this time" }, fontSize = 14.sp, color = Palette.muted)
            }
            Spacer(Modifier.height(6.dp))
            Text(selected?.description.orEmpty(), fontSize = 14.sp, color = Palette.muted, maxLines = if (episode != null) 1 else 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
            Spacer(Modifier.weight(1f))
            val next = rowProgs.firstOrNull { it.startMs >= (selected?.endMs ?: Long.MAX_VALUE) }
            if (next != null) {
                Row {
                    Text("NEXT", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.dim, letterSpacing = 1.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("${timeFormat.format(Date(next.startMs))}  ${next.title}", fontSize = 14.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(20.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(timeFormat.format(Date(now)), fontSize = 20.sp, fontWeight = FontWeight.Light, color = Palette.text)
            Text(android.text.format.DateFormat.format("EEE, MMM d", Date(now)).toString().uppercase(), fontSize = 12.sp, color = Palette.muted, letterSpacing = 1.sp)
        }
    }
}

/** "25 min", "2 h" or "2 h 58 min". */
internal fun minutes(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(1)
    return when { m < 60 -> "$m min"; m % 60 == 0L -> "${m / 60} h"; else -> "${m / 60} h ${m % 60} min" }
}


// ---------- The guide grid ----------

@Composable
private fun GuideGrid(
    groupName: String,
    channels: List<Channel>,
    programmes: (Channel) -> List<Programme>,
    onWant: (Channel) -> Unit,
    list: LazyListState,
    row: () -> Int,
    at: Long,
    now: Long,
    window: Long,
    isFav: (Channel) -> Boolean,
    playingId: Int?,
    hasReminder: (Channel, Programme) -> Boolean,
    timeFormat: java.text.DateFormat,
    active: Boolean,
    empty: String,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 20.dp, end = 28.dp)) {
        val gridWidth = maxWidth - CHANNEL_COL
        val x = { t: Long -> gridWidth * ((t - window).toFloat() / WINDOW) }
        val showNow = now in window..(window + WINDOW)
        Column {
            Row(Modifier.height(30.dp).fillMaxWidth()) {
                Row(Modifier.width(CHANNEL_COL).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${groupName.uppercase()} · ${channels.size}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Text("◂ Groups", fontSize = 11.sp, color = Palette.dim, maxLines = 1)
                }
                Box(Modifier.width(gridWidth).fillMaxHeight()) {
                    for (i in 0 until WINDOW / HALF_HOUR) {
                        val t = window + i * HALF_HOUR
                        Box(Modifier.offset(x = x(t)).width(1.dp).height(8.dp).align(Alignment.BottomStart).background(Palette.border))
                        Text(timeFormat.format(Date(t)), fontSize = 12.sp, color = Palette.muted, modifier = Modifier.offset(x = x(t) + 6.dp).align(Alignment.CenterStart))
                    }
                    if (showNow) Box(Modifier.offset(x = x(now) - 4.dp, y = 4.dp).size(8.dp).align(Alignment.BottomStart).clip(CircleShape).background(Palette.accent))
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.border))
            if (channels.isEmpty()) {
                Text(empty, fontSize = 16.sp, color = Palette.muted, modifier = Modifier.padding(top = 24.dp))
            }
            // Exactly PAGE rows: no half row peeking in at the bottom.
            LazyColumn(Modifier.height(ROW * PAGE), state = list, userScrollEnabled = false) {
                itemsIndexed(channels, key = { _, c -> c.id }) { i, ch ->
                    LaunchedEffect(ch.id) { onWant(ch) }
                    val isRow by remember(i, row) { derivedStateOf { row() == i } }
                    GuideRow(ch, programmes(ch), isRow, at, now, window, gridWidth, x, isFav(ch), ch.id == playingId, active) { p -> hasReminder(ch, p) }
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
    window: Long,
    gridWidth: Dp,
    x: (Long) -> Dp,
    favourite: Boolean,
    playing: Boolean,
    active: Boolean,
    reminded: (Programme) -> Boolean,
) {
    Column {
        Row(Modifier.height(ROW - 1.dp)) {
            Row(
                Modifier.width(CHANNEL_COL).fillMaxHeight().background(if (isRow) Palette.panel else Color.Transparent).padding(start = 6.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!app.tvtender.tv.data.GuideLook.hideNumbers) Text("${ch.number}", fontSize = 14.sp, color = Palette.dim, maxLines = 1, modifier = Modifier.width(36.dp))
                ChannelLogo(ch, Modifier.size(width = 40.dp, height = 24.dp))
                Spacer(Modifier.width(10.dp))
                // Settings → Guide: long names can wrap onto a second, smaller line to stay readable.
                val twoLines = app.tvtender.tv.data.GuideLook.twoLineNames
                Text(
                    ch.name, fontSize = if (twoLines) 13.sp else 16.sp, lineHeight = if (twoLines) 15.sp else TextUnit.Unspecified,
                    color = if (playing) Palette.accent else Palette.text,
                    maxLines = if (twoLines) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (favourite) { Spacer(Modifier.width(6.dp)); Text("★", fontSize = 12.sp, color = Palette.amber) }
            }
            Box(Modifier.width(gridWidth).fillMaxHeight()) {
                val end = window + WINDOW
                // Programmes in the window, with any gap in the guide filled by a cell showing the channel's name.
                val shown = remember(ch, progs, window) { buildList {
                    var t = window
                    for (p in progs.filter { it.endMs > window && it.startMs < end }.sortedBy { it.startMs }) {
                        if (p.endMs <= t) continue
                        if (p.startMs > t) add(Programme(ch.name, "", "", 0f, t, p.startMs) to true)
                        add(p to false)
                        t = p.endMs
                    }
                    if (t < end) add(Programme(ch.name, "", "", 0f, t, end) to true)
                } }
                shown.forEach { (p, gap) ->
                    val left = x(maxOf(p.startMs, window))
                    val width = x(minOf(p.endMs, end)) - left
                    // The pale highlight only while the guide has the keys; with the groups open, a faint one.
                    val selected = isRow && p.startMs <= at && p.endMs > at
                    GuideCell(p, gap, selected, selected && active, left, width, now, window, if (p.startMs <= now && p.endMs > now) x(now) - left - 2.dp else 0.dp, !gap && reminded(p))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.border.copy(alpha = 0.6f)))
    }
}

/** One program in a row; [elapsed] is how much of it has been on already. */
@Composable
private fun GuideCell(p: Programme, gap: Boolean, selected: Boolean, focused: Boolean, left: Dp, width: Dp, now: Long, window: Long, elapsed: Dp, reminded: Boolean) {
    val shape = RoundedCornerShape(2.dp)
    val airing = p.startMs <= now && p.endMs > now
    // One of these for every program on screen: as few layers as it can be, so new rows are ready in time.
    Row(
        Modifier.offset(x = left).width(width).fillMaxHeight().padding(vertical = 3.dp, horizontal = 2.dp)
            .then(if (airing) Modifier.clip(shape) else Modifier)
            .background(when { focused -> Palette.highlight; selected -> SELECTED_IDLE; airing -> Palette.cellOn; else -> Palette.cell }, shape)
            .then(
                // The part already shown, filled in up to now: lines up down the rows as the time now.
                if (airing) Modifier.drawBehind {
                    val w = elapsed.toPx().coerceIn(0f, size.width)
                    drawRect(if (focused) ELAPSED_ON_HIGHLIGHT else ELAPSED, size = Size(w, size.height))
                } else Modifier,
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cont = if (p.startMs < window && !gap) "‹ " else ""
        // Markers for what's still to come: a red dot before a live program, a small NEW after a new one.
        val marks = !gap && p.endMs > now
        if (marks && p.flags and Programme.LIVE != 0) {
            Spacer(
                Modifier.padding(end = 7.dp).size(11.dp).drawBehind {
                    drawCircle(LIVE_DOT.copy(alpha = 0.18f))
                    drawCircle(if (focused) LIVE_DOT_ON_HIGHLIGHT else LIVE_DOT, radius = 3.5.dp.toPx())
                },
            )
        }
        Text(
            cont + p.title, fontSize = 15.sp, modifier = Modifier.weight(1f, fill = false),
            color = when {
                focused -> if (gap) Palette.onHighlightMuted else Palette.onHighlight
                gap || p.endMs <= now -> Palette.dim
                else -> Palette.text
            },
            fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (marks && p.flags and Programme.NEW != 0) {
            Text(
                "NEW", modifier = Modifier.padding(start = 8.dp), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.75.sp, maxLines = 1,
                color = if (focused) Palette.brand else Palette.accent,
            )
        }
        // A reminder is set: an amber bell after the title.
        if (reminded) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Filled.NotificationsActive, contentDescription = "Reminder set", tint = if (focused) Palette.onHighlight else Palette.amber, modifier = Modifier.size(15.dp))
        }
    }
}

// ---------- Rail, groups, menu ----------

@Composable
private fun Rail(menu: List<MenuEntry>, active: MenuEntry, updateAvailable: Boolean) {
    Column(
        Modifier.width(RAIL).fillMaxHeight().background(Palette.bg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(RAIL_TOP))
        menu.forEach { e ->
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                if (e == active) Box(Modifier.align(Alignment.CenterStart).width(2.dp).height(24.dp).background(Palette.accent))
                Icon(e.icon, contentDescription = e.label, tint = if (e == active) Palette.text else Palette.dim, modifier = Modifier.size(22.dp))
                if (e == MenuEntry.Settings && updateAvailable) UpdateDot(Modifier.align(Alignment.Center).offset(x = 10.dp, y = (-10).dp))
            }
        }
    }
}

@Composable
private fun GroupsPanel(groups: List<Category>, pick: Int, current: String, focused: Boolean) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (pick - 3).coerceAtLeast(0))
    GlideToPick(list, { pick }, 44.dp)
    Row(Modifier.fillMaxHeight()) {
        Column(Modifier.width(GROUPS - 1.dp).fillMaxHeight().padding(top = 28.dp, bottom = 16.dp)) {
            Text("GROUPS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(14.dp))
            LazyColumn(state = list, userScrollEnabled = false) {
                itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                    val on = i == pick && focused
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (g.id == current) Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) Palette.onHighlight else Palette.accent))
                        else Spacer(Modifier.width(5.dp))
                        Spacer(Modifier.width(10.dp))
                        if (g.id == FAVOURITES) { Text("★", fontSize = 13.sp, color = Palette.amber); Spacer(Modifier.width(8.dp)) }
                        Text(g.name, fontSize = 16.sp, color = if (on) Palette.onHighlight else Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${g.count}", fontSize = 13.sp, color = if (on) Palette.onHighlightMuted else Palette.dim)
                    }
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.border))
    }
}

@Composable
private fun MenuCard(menu: List<MenuEntry>, pick: Int, active: MenuEntry, width: Dp, updateAvailable: Boolean, continueCount: Int) {
    val shape = RoundedCornerShape(6.dp)
    // Icons sit at the rail's own positions: 4 + 6 + 7 = 17dp in (centred like the rail's), first item at RAIL_TOP.
    Column(
        Modifier.offset(x = 4.dp, y = RAIL_TOP - 58.dp).width(width - 8.dp).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape)
            .padding(vertical = 20.dp),
    ) {
        Image(painterResource(R.drawable.logo), contentDescription = "TV Tender", modifier = Modifier.padding(start = 14.dp).height(24.dp))
        Spacer(Modifier.height(14.dp))
        menu.forEachIndexed { i, e ->
            val on = i == pick
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    e.icon, contentDescription = null, modifier = Modifier.size(22.dp),
                    tint = when { on -> Palette.onHighlight; e == MenuEntry.Favourites -> Palette.amber; e == active -> Palette.text; else -> Palette.muted },
                )
                Spacer(Modifier.width(16.dp))
                Text(e.label, fontSize = 16.sp, maxLines = 1, softWrap = false, color = when { on -> Palette.onHighlight; e == active -> Palette.text; else -> Palette.muted })
                if (e == MenuEntry.Continue) {
                    Spacer(Modifier.weight(1f))
                    Text("$continueCount", fontSize = 13.sp, maxLines = 1, softWrap = false, color = if (on) Palette.onHighlightMuted else Palette.dim)
                }
                if (e == MenuEntry.Settings && updateAvailable) {
                    Spacer(Modifier.weight(1f))
                    Text("Update", fontSize = 13.sp, maxLines = 1, softWrap = false, color = if (on) Palette.onHighlightMuted else Palette.amber)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Back again to close the app", fontSize = 12.sp, maxLines = 1, softWrap = false, color = Palette.dim, modifier = Modifier.padding(horizontal = 14.dp))
    }
}

@Composable
private fun UpdateDot(modifier: Modifier) {
    Box(modifier.size(7.dp).clip(CircleShape).background(Palette.amber))
}
