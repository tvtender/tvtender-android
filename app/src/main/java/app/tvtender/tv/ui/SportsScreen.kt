package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.Sports
import app.tvtender.tv.data.SportsGame
import app.tvtender.tv.data.TeamCard
import app.tvtender.tv.data.TeamGame
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.util.Date

private val LIVE = Color(0xFFFF5A5F)
private val WIN = Color(0xFF5CC97B)
private const val COLS = 3
private const val REFRESH_MS = 30_000L
private val LEAGUE_ORDER = listOf("NFL", "NBA", "NHL", "MLB", "NCAAF", "NCAAB", "F1", "NASCAR")

private enum class SportsPage { Teams, All }
private enum class SportsFocus { Cards, Ticker, Tabs, Grid }

/**
 * Sports, from the menu: the favorite teams as cards over a ticker of the games on now, and All games by
 * league. OK on a game that's on plays it (with a choice when several channels show it).
 *
 * Keys: arrows move; Down from the cards goes to the ticker, Up from the games to the league tabs.
 * Back closes the channel choice, then All games (when the cards opened it), then the screen.
 */
/** Where the Sports screen was (view, focus, picks), so coming back from a game lands there again. */
data class SportsSpot(val all: Boolean, val area: Int, val card: Int, val ticker: Int, val league: String?, val row: Int, val col: Int)

@Composable
fun SportsScreen(
    load: suspend () -> Sports?,
    initial: Sports?,
    channels: List<Channel>,
    favourites: Set<Int> = emptySet(),
    player: ExoPlayer? = null,
    previewUrl: ((Channel) -> String)? = null,
    startAll: Boolean = false,
    spot: SportsSpot? = null,
    /** Hold OK on a team card → Remove from my teams. */
    onRemoveTeam: (TeamCard) -> Unit = {},
    /** Hold OK on a team card → Add or change teams, on that team's league. */
    onChangeTeams: ((String) -> Unit)? = null,
    onPlay: (Channel, SportsSpot) -> Unit = { _, _ -> },
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val timeFormat = remember { android.text.format.DateFormat.getTimeFormat(context) }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(15_000); value = System.currentTimeMillis() } }
    var data by remember { mutableStateOf(initial) }
    var loadFailed by remember { mutableStateOf(false) }
    // Scores move: read again every 30 seconds while the screen is open.
    LaunchedEffect(Unit) {
        if (initial != null) delay(REFRESH_MS)
        while (true) {
            val r = runCatching { load() }
            r.getOrNull()?.let { data = it }
            loadFailed = data == null && r.isFailure
            delay(REFRESH_MS)
        }
    }
    val byId = remember(channels) { channels.associateBy { it.id } }
    val isFav = { ch: Channel -> ch.favourite || ch.id in favourites }
    /** The channels on this TV that show [g]: favorites first, then as the server listed them. */
    fun channelsOf(g: SportsGame): List<Channel> =
        g.channels.mapNotNull { byId[it.streamId] }.distinctBy { it.id }.sortedBy { if (isFav(it)) 0 else 1 }

    val d = data
    val teams = remember(d) {
        d?.teams.orEmpty().sortedWith(compareBy({ d?.gameOf(it)?.live != true }, { it.next?.startMs ?: Long.MAX_VALUE }))
    }
    val favGame = { g: SportsGame -> d?.teams?.any { g.has(it.league, it.abbr) } == true }
    val liveGames = remember(d) { d?.games.orEmpty().filter { it.live }.sortedBy { if (favGame(it)) 0 else 1 } }
    val leagues = remember(d) { LEAGUE_ORDER.filter { l -> d?.games.orEmpty().any { it.league == l } } }

    var view by remember { mutableStateOf(if (spot?.all ?: startAll) SportsPage.All else SportsPage.Teams) }
    var area by remember { mutableStateOf(spot?.let { SportsFocus.entries.getOrNull(it.area) } ?: if (startAll) SportsFocus.Grid else SportsFocus.Cards) }
    var cardPick by remember { mutableIntStateOf(spot?.card ?: 0) }
    var tickerPick by remember { mutableIntStateOf(spot?.ticker ?: 0) }
    var league by remember { mutableStateOf(spot?.league) }
    val shownLeague = league?.takeIf { it in leagues }
        ?: leagues.firstOrNull { l -> liveGames.any { it.league == l } } ?: leagues.firstOrNull()
    val rows = remember(d, shownLeague, now / 60_000) { gameRows(d?.games.orEmpty().filter { it.league == shownLeague }, now) }
    var row by remember { mutableIntStateOf(spot?.row ?: 0) }
    var col by remember { mutableIntStateOf(spot?.col ?: 0) }
    if (row > rows.lastIndex) row = rows.lastIndex.coerceAtLeast(0)
    val focusedGame = rows.getOrNull(row)?.games?.let { it.getOrNull(col) ?: it.lastOrNull() }
    val cardCount = teams.size + 1 // + All games
    if (cardPick >= cardCount) cardPick = cardCount - 1
    if (tickerPick > liveGames.lastIndex) tickerPick = liveGames.lastIndex.coerceAtLeast(0)
    if (area == SportsFocus.Ticker && liveGames.isEmpty()) area = SportsFocus.Cards

    // A game shown on several of this TV's channels: which one.
    var picker by remember { mutableStateOf<SportsGame?>(null) }
    var pickerPick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { delay(3000); note = null } }
    fun here() = SportsSpot(view == SportsPage.All, area.ordinal, cardPick, tickerPick, shownLeague, row, col)
    fun watch(g: SportsGame) {
        val cs = channelsOf(g)
        when {
            cs.size == 1 -> onPlay(cs[0], here())
            cs.size > 1 -> { picker = g; pickerPick = 0 }
            g.live || g.startMs - now < 30 * 60_000 -> note = "Not on this TV's channels" + if (g.tv.isNotEmpty()) " (on ${g.tv.joinToString(", ")})" else ""
            else -> note = "Starts ${whenText(g.startMs, now, timeFormat)}" + (channelsOf(g).firstOrNull()?.let { " on ${it.number} ${it.name}" } ?: "")
        }
    }
    fun openAll(l: String?) { league = l; view = SportsPage.All; area = SportsFocus.Grid; row = 0; col = 0 }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos { }; if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect } }
    // Hold OK on a team card: its menu (remove it, or change teams).
    var hold by remember { mutableStateOf<TeamCard?>(null) }
    var holdPick by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val holdItems = if (onChangeTeams != null) 2 else 1
    BackHandler {
        when {
            hold != null -> hold = null
            picker != null -> picker = null
            view == SportsPage.All && !startAll -> { view = SportsPage.Teams; area = SportsFocus.Cards }
            else -> onBack()
        }
    }
    var okDown by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().background(Palette.bg).focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                if (ok) {
                    if (e.type == KeyEventType.KeyDown) {
                        if (e.nativeKeyEvent.repeatCount == 0) okDown = true
                        else if (!held && hold == null && picker == null && view == SportsPage.Teams && area == SportsFocus.Cards) {
                            teams.getOrNull(cardPick)?.let { held = true; hold = it; holdPick = 0 }
                        }
                    } else if (e.type == KeyEventType.KeyUp && held) {
                        held = false
                        okDown = false
                    } else if (e.type == KeyEventType.KeyUp && okDown) {
                        okDown = false
                        val p = picker
                        val h = hold
                        when {
                            h != null -> {
                                hold = null
                                if (holdPick == 0) {
                                    data = data?.let { x -> x.copy(teams = x.teams.filter { it.id != h.id }) }
                                    onRemoveTeam(h)
                                } else onChangeTeams?.invoke(h.league)
                            }
                            p != null -> channelsOf(p).getOrNull(pickerPick)?.let { picker = null; onPlay(it, here()) }
                            view == SportsPage.Teams && area == SportsFocus.Ticker -> liveGames.getOrNull(tickerPick)?.let(::watch)
                            view == SportsPage.Teams -> {
                                val t = teams.getOrNull(cardPick)
                                val g = t?.let { d?.gameOf(it) }
                                when {
                                    t == null -> openAll(null)
                                    g != null && (g.live || channelsOf(g).isNotEmpty()) -> watch(g)
                                    else -> openAll(t.league)
                                }
                            }
                            area == SportsFocus.Tabs -> area = SportsFocus.Grid
                            else -> focusedGame?.let(::watch)
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (hold != null) {
                    when (e.key) {
                        Key.DirectionUp -> holdPick = (holdPick - 1).coerceAtLeast(0)
                        Key.DirectionDown -> holdPick = (holdPick + 1).coerceAtMost(holdItems - 1)
                    }
                    return@onPreviewKeyEvent e.key != Key.Back
                }
                val p = picker
                if (p != null) {
                    val n = channelsOf(p).size
                    when (e.key) {
                        Key.DirectionUp -> pickerPick = (pickerPick - 1).coerceAtLeast(0)
                        Key.DirectionDown -> pickerPick = (pickerPick + 1).coerceAtMost(n - 1)
                    }
                    return@onPreviewKeyEvent e.key != Key.Back
                }
                when (view) {
                    SportsPage.Teams -> when (area) {
                        SportsFocus.Ticker -> when (e.key) {
                            Key.DirectionLeft -> { tickerPick = (tickerPick - 1).coerceAtLeast(0); true }
                            Key.DirectionRight -> { tickerPick = (tickerPick + 1).coerceAtMost(liveGames.lastIndex); true }
                            Key.DirectionUp -> { area = SportsFocus.Cards; true }
                            else -> false
                        }
                        else -> when (e.key) {
                            Key.DirectionLeft -> { if (cardPick % COLS > 0) cardPick--; true }
                            Key.DirectionRight -> { if (cardPick % COLS < COLS - 1 && cardPick < cardCount - 1) cardPick++; true }
                            Key.DirectionUp -> { if (cardPick >= COLS) cardPick -= COLS; true }
                            Key.DirectionDown -> {
                                if (cardPick / COLS < (cardCount - 1) / COLS) cardPick = (cardPick + COLS).coerceAtMost(cardCount - 1)
                                else if (liveGames.isNotEmpty()) area = SportsFocus.Ticker
                                true
                            }
                            else -> false
                        }
                    }
                    SportsPage.All -> when (area) {
                        SportsFocus.Tabs -> when (e.key) {
                            Key.DirectionLeft -> { val i = leagues.indexOf(shownLeague); if (i > 0) { league = leagues[i - 1]; row = 0; col = 0 }; true }
                            Key.DirectionRight -> { val i = leagues.indexOf(shownLeague); if (i < leagues.lastIndex) { league = leagues[i + 1]; row = 0; col = 0 }; true }
                            Key.DirectionDown -> { if (rows.isNotEmpty()) area = SportsFocus.Grid; true }
                            else -> false
                        }
                        else -> when (e.key) {
                            Key.DirectionLeft -> { if (col > 0) col--; true }
                            Key.DirectionRight -> { if (col < (rows.getOrNull(row)?.games?.size ?: 1) - 1) col++; true }
                            Key.DirectionUp -> { if (row > 0) row-- else area = SportsFocus.Tabs; true }
                            Key.DirectionDown -> { if (row < rows.lastIndex) row++; true }
                            else -> false
                        }
                    }
                }
            }
            .focusable(),
    ) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (view == SportsPage.Teams) "MY TEAMS" else "ALL GAMES", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp, color = Palette.muted,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    when {
                        view == SportsPage.All && !startAll -> "Back: my teams"
                        view == SportsPage.All -> "Live now, then by day"
                        teams.isEmpty() -> "Games on now and coming up"
                        else -> "Playing now first, then soonest"
                    },
                    fontSize = 15.sp, color = Palette.text,
                )
                Spacer(Modifier.weight(1f))
                d?.failed?.takeIf { it.isNotEmpty() }?.let {
                    Text("No scores from ESPN for ${it.joinToString(", ")}", fontSize = 12.sp, color = Palette.amber, modifier = Modifier.padding(end = 18.dp))
                }
                Text(timeFormat.format(Date(now)), fontSize = 20.sp, color = Palette.text)
            }
            Spacer(Modifier.height(8.dp))
            when {
                d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (loadFailed) "Couldn't load the games. Trying again…" else "Loading games…", fontSize = 18.sp, color = Palette.muted)
                }
                view == SportsPage.Teams -> TeamsView(
                    d, teams, liveGames, cardPick.takeIf { area == SportsFocus.Cards && picker == null }, tickerPick.takeIf { area == SportsFocus.Ticker && picker == null },
                    now, timeFormat, ::channelsOf, favGame,
                )
                else -> AllView(
                    leagues, shownLeague, d, rows, row, col, area, now, timeFormat, ::channelsOf, favGame,
                    preview = { g ->
                        val ch = channelsOf(g).firstOrNull()
                        if (player != null && previewUrl != null && ch != null && g.live && picker == null && area == SportsFocus.Grid)
                            ChannelPreview(player, previewUrl(ch), Modifier.fillMaxSize(), settleMs = 1200, muted = true)
                    },
                )
            }
        }
        note?.let {
            Text(
                it, fontSize = 15.sp, color = Palette.text,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).clip(RoundedCornerShape(6.dp))
                    .background(Palette.panel2).border(1.dp, Palette.border, RoundedCornerShape(6.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        picker?.let { g ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            ChannelPicker(g, channelsOf(g), pickerPick, isFav, Modifier.align(Alignment.Center))
        }
        val h = hold
        if (h != null && d != null && view == SportsPage.Teams) {
            // The card stays bright over the dimmed screen, with its menu in the next column.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val cardW = (maxWidth - 56.dp - 24.dp) / COLS
                val r = cardPick / COLS
                val onScreenRow = r - (r - 1).coerceAtLeast(0)
                val c = cardPick % COLS
                val top = 58.dp + (206.dp + 12.dp) * onScreenRow
                fun left(col: Int) = 28.dp + (cardW + 12.dp) * col
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
                Box(Modifier.padding(start = left(c), top = top).size(cardW, 206.dp)) {
                    TeamCardView(h, d.gameOf(h), true, now, timeFormat, ::channelsOf)
                }
                TeamMenu(h, holdPick, onChangeTeams != null, Modifier.padding(start = left(if (c < COLS - 1) c + 1 else c - 1), top = top).width(cardW))
            }
        }
    }
}

// ---- My teams ----

@Composable
private fun TeamsView(
    d: Sports,
    teams: List<TeamCard>,
    live: List<SportsGame>,
    cardPick: Int?,
    tickerPick: Int?,
    now: Long,
    timeFormat: java.text.DateFormat,
    channelsOf: (SportsGame) -> List<Channel>,
    favGame: (SportsGame) -> Boolean,
) {
    Column(Modifier.fillMaxSize()) {
        // Two rows of cards on screen; further rows scroll up as the pick moves down.
        val cards = teams.size + 1
        val firstRow = ((cardPick ?: 0) / COLS - 1).coerceAtLeast(0)
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (r in firstRow until minOf(firstRow + 2, (cards + COLS - 1) / COLS)) {
                Row(Modifier.fillMaxWidth().height(206.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in 0 until COLS) {
                        val i = r * COLS + c
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            when {
                                i < teams.size -> TeamCardView(teams[i], d.gameOf(teams[i]), cardPick == i, now, timeFormat, channelsOf)
                                i == teams.size -> AllGamesCard(cardPick == i, d, hint = teams.isEmpty())
                            }
                        }
                    }
                }
            }
        }
        Ticker(live, tickerPick, favGame)
    }
}

private fun hexColor(hex: String?, fallback: Color): Color =
    hex?.let { runCatching { Color(android.graphics.Color.parseColor("#$it")) }.getOrNull() } ?: fallback

@Composable
private fun TeamCardView(
    t: TeamCard,
    g: SportsGame?,
    focused: Boolean,
    now: Long,
    timeFormat: java.text.DateFormat,
    channelsOf: (SportsGame) -> List<Channel>,
) {
    val shape = RoundedCornerShape(10.dp)
    val color = hexColor(t.color, Palette.brand)
    Column(
        Modifier.fillMaxSize().clip(shape).background(Palette.panel)
            .border(if (focused) 3.dp else 1.dp, if (focused) Palette.highlight else Palette.border, shape),
    ) {
        // Header in the team's color.
        Row(
            Modifier.fillMaxWidth().height(54.dp).background(Brush.horizontalGradient(listOf(color, lerp(color, Color.Black, 0.25f))))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(t.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.size(38.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.short, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(t.record, t.standing).joinToString("  ·  "), fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
            }
            Text(t.league, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Top).padding(top = 9.dp))
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            CardBody(t, g, now, timeFormat, channelsOf)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.border))
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            FooterLine("LAST", t.last?.let { lastText(it, now) } ?: "—", t.last?.won)
            FooterLine("NEXT", t.next?.let { "${whenText(it.startMs, now, timeFormat)} ${if (it.home) "vs" else "at"} ${it.opponentName}" } ?: "—", null)
        }
    }
}

private fun lerp(a: Color, b: Color, f: Float) = Color(a.red + (b.red - a.red) * f, a.green + (b.green - a.green) * f, a.blue + (b.blue - a.blue) * f)

/** What the card is about: the game on now, else a result from the last day, else the next game. */
@Composable
private fun CardBody(t: TeamCard, g: SportsGame?, now: Long, timeFormat: java.text.DateFormat, channelsOf: (SportsGame) -> List<Channel>) {
    val recent = t.last?.takeIf { now - it.startMs < 30 * 3_600_000L && (t.next == null || t.next.startMs - now > 20 * 3_600_000L) }
    when {
        g != null && g.live -> {
            val us = g.teams.firstOrNull { it.abbr.equals(t.abbr, true) }
            val them = g.teams.firstOrNull { it !== us }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(LIVE, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("PLAYING NOW  ·  ${g.status.uppercase()}", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = LIVE, maxLines = 1)
            }
            Matchup(if (g.home === us) "vs" else "at", them?.logo, them?.short ?: "", us?.score, them?.score, null)
            Text(situationText(g) ?: marginText(us?.short, us?.score, them?.short, them?.score), fontSize = 13.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Chip(true, channelsOf(g).firstOrNull()?.let { "Watch on  ${it.number}  ${it.name}" } ?: "Not on this TV's channels")
        }
        recent != null -> {
            Text(if (recent.won == true) "WON ${dayWord(recent.startMs, now)}" else if (recent.won == false) "LOST ${dayWord(recent.startMs, now)}" else "FINAL", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Palette.muted)
            Matchup(if (recent.home) "vs" else "at", recent.opponentLogo, recent.opponentName, recent.score, recent.opponentScore, recent.won)
            t.next?.let { Text("Next game ${inDays(it.startMs, now)}", fontSize = 13.sp, color = Palette.muted, maxLines = 1) }
        }
        t.next != null -> {
            val n = t.next
            val game = g?.takeIf { !it.live && kotlin.math.abs(it.startMs - n.startMs) < 6 * 3_600_000L }
            Text(whenText(n.startMs, now, timeFormat).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Palette.muted)
            Matchup(if (n.home) "vs" else "at", n.opponentLogo, n.opponentName, null, null, null)
            (game?.note ?: game?.venue)?.let { Text(it, fontSize = 13.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.height(3.dp))
            val ch = game?.let { channelsOf(it).firstOrNull() }
            val tv = (game?.tv ?: n.tv).takeIf { it.isNotEmpty() }?.joinToString(", ")
            if (ch != null) Chip(false, "On  ${ch.number}  ${ch.name}")
            else if (tv != null) Chip(false, "On $tv")
        }
        else -> Text("No games coming up", fontSize = 14.sp, color = Palette.muted, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Matchup(word: String, logo: String?, name: String, ours: String?, theirs: String?, won: Boolean?) {
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(word, fontSize = 16.sp, color = Palette.dim)
        Spacer(Modifier.width(8.dp))
        if (logo != null) { AsyncImage(logo, null, contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
        Text(name, fontSize = 17.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (ours != null && theirs != null) {
            val c = when (won) { true -> WIN; false -> LIVE; null -> Palette.text }
            Text("$ours", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = c)
            Text(" – ", fontSize = 22.sp, color = Palette.dim)
            Text("$theirs", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = c)
        }
    }
}

@Composable
private fun Chip(watch: Boolean, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(5.dp)).background(Palette.panel2).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (watch) Icons.Filled.PlayArrow else Icons.Filled.Notifications, null, tint = if (watch) Palette.text else Palette.amber, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 13.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FooterLine(label: String, text: String, won: Boolean?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 10.sp, letterSpacing = 1.sp, color = Palette.dim, modifier = Modifier.width(42.dp))
        if (won != null) Text(if (won) "W " else "L ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (won) WIN else LIVE)
        Text(text, fontSize = 12.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AllGamesCard(focused: Boolean, d: Sports, hint: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.fillMaxSize().clip(shape).background(if (focused) Palette.panel2 else Color.Transparent)
            .border(if (focused) 3.dp else 1.dp, if (focused) Palette.highlight else Palette.border, shape).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("All games", fontSize = 22.sp, color = Palette.text)
        Spacer(Modifier.height(6.dp))
        val live = d.games.count { it.live }
        Text(if (live > 0) "$live on now  ·  ${d.games.size - live} coming up" else "${d.games.size} coming up", fontSize = 13.sp, color = Palette.muted)
        if (hint) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Favorite teams show here as cards. Pick them in TV Tender: Admin → Sports.",
                fontSize = 12.sp, color = Palette.dim, lineHeight = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** The games on now, scrolling slowly on its own; Down from the cards stops it to pick one. */
@Composable
private fun Ticker(live: List<SportsGame>, pick: Int?, favGame: (SportsGame) -> Boolean) {
    val state = rememberLazyListState()
    LaunchedEffect(pick, live.size) {
        if (pick != null) { state.animateScrollToItem((pick - 1).coerceAtLeast(0)); return@LaunchedEffect }
        while (live.isNotEmpty()) {
            delay(30)
            if (!state.canScrollForward) { delay(2500); state.scrollToItem(0); delay(2500) }
            else state.scrollBy(0.6f)
        }
    }
    Row(Modifier.fillMaxWidth().height(44.dp).padding(bottom = 6.dp).clip(RoundedCornerShape(6.dp)).background(Palette.panel), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.fillMaxHeight().background(if (live.isEmpty()) Palette.panel2 else LIVE).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (live.isNotEmpty()) { Box(Modifier.size(7.dp).background(Color.White, CircleShape)); Spacer(Modifier.width(7.dp)) }
            Text(if (live.isEmpty()) "NOTHING ON NOW" else "LIVE  ·  ${live.size}", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White)
        }
        LazyRow(state = state, userScrollEnabled = false, modifier = Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(live, key = { _, g -> g.id }) { i, g -> TickerItem(g, i == pick, favGame(g)) }
        }
    }
}

@Composable
private fun TickerItem(g: SportsGame, on: Boolean, fav: Boolean) {
    val fg = if (on) Palette.onHighlight else Palette.text
    Row(
        Modifier.fillMaxHeight().padding(horizontal = 3.dp, vertical = 4.dp).clip(RoundedCornerShape(4.dp))
            .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (fav) { Icon(Icons.Filled.Star, null, tint = Palette.amber, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(5.dp)) }
        Text(g.league, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) Palette.onHighlightMuted else Palette.dim)
        Spacer(Modifier.width(8.dp))
        if (g.teams.isEmpty()) Text(g.name, fontSize = 14.sp, color = fg, maxLines = 1)
        for (t in g.teams) {
            if (t.logo != null) { AsyncImage(t.logo, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
            Text(t.abbr, fontSize = 14.sp, color = fg)
            Spacer(Modifier.width(5.dp))
            Text(t.score ?: "", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = fg)
            Spacer(Modifier.width(10.dp))
        }
        Text(g.status, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFFD93338) else LIVE, maxLines = 1)
    }
}

// ---- All games ----

/** A row of up to three games; [title] starts a section ("LIVE NOW · 12", "TOMORROW · SAT"). */
private class SportsRow(val title: String?, val live: Boolean, val games: List<SportsGame>)

private fun gameRows(games: List<SportsGame>, now: Long): List<SportsRow> {
    val out = mutableListOf<SportsRow>()
    fun section(title: String, live: Boolean, list: List<SportsGame>) =
        list.chunked(COLS).forEachIndexed { i, c -> out += SportsRow(if (i == 0) title else null, live, c) }
    val live = games.filter { it.live }
    if (live.isNotEmpty()) section("LIVE NOW  ·  ${live.size}", true, live)
    games.filter { !it.live }.sortedBy { it.startMs }.groupBy { dayLabel(it.startMs, now) }.forEach { (day, list) -> section(day, false, list) }
    return out
}

@Composable
private fun AllView(
    leagues: List<String>,
    league: String?,
    d: Sports,
    rows: List<SportsRow>,
    row: Int,
    col: Int,
    area: SportsFocus,
    now: Long,
    timeFormat: java.text.DateFormat,
    channelsOf: (SportsGame) -> List<Channel>,
    favGame: (SportsGame) -> Boolean,
    preview: @Composable (SportsGame) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (l in leagues) {
                val on = l == league
                val lit = on && area == SportsFocus.Tabs
                val games = d.games.filter { it.league == l }
                val live = games.count { it.live }
                val shape = RoundedCornerShape(50)
                Row(
                    Modifier.height(32.dp).clip(shape).background(if (lit) Palette.highlight else if (on) Palette.panel2 else Color.Transparent)
                        .border(1.dp, if (on) Palette.muted else Palette.border, shape).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(l, fontSize = 15.sp, color = if (lit) Palette.onHighlight else Palette.text)
                    Spacer(Modifier.width(7.dp))
                    if (live > 0) Text("• $live live", fontSize = 12.sp, color = if (lit) Color(0xFFD93338) else LIVE)
                    else Text(dayLabel(games.minOf { it.startMs }, now).substringBefore(" ").lowercase().replaceFirstChar { it.uppercase() }, fontSize = 12.sp, color = if (lit) Palette.onHighlightMuted else Palette.dim)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No games right now", fontSize = 18.sp, color = Palette.muted) }
            return
        }
        val state = rememberLazyListState()
        LaunchedEffect(row) {
            val vis = state.layoutInfo.visibleItemsInfo
            val first = vis.firstOrNull()?.index ?: 0
            val last = (vis.lastOrNull { it.offset + it.size <= state.layoutInfo.viewportEndOffset }?.index ?: 0)
            if (row < first || row > last) state.animateScrollToItem((row - 1).coerceAtLeast(0))
        }
        LazyColumn(state = state, userScrollEnabled = false, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(rows) { r, gr ->
                Column {
                    gr.title?.let { title ->
                        Row(Modifier.padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (gr.live) { Box(Modifier.size(7.dp).background(LIVE, CircleShape)); Spacer(Modifier.width(7.dp)) }
                            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = if (gr.live) LIVE else Palette.muted)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (c in 0 until COLS) Box(Modifier.weight(1f)) {
                            gr.games.getOrNull(c)?.let { g -> GameTile(g, r == row && c == col && area == SportsFocus.Grid, now, timeFormat, channelsOf(g).firstOrNull(), favGame(g)) }
                        }
                    }
                }
            }
        }
        rows.getOrNull(row)?.games?.let { it.getOrNull(col) ?: it.lastOrNull() }?.let { GameInfo(it, preview) }
    }
}

@Composable
private fun GameTile(g: SportsGame, on: Boolean, now: Long, timeFormat: java.text.DateFormat, ch: Channel?, fav: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    val fg = if (on) Palette.onHighlight else Palette.text
    val dim = if (on) Palette.onHighlightMuted else Palette.dim
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(shape).background(if (on) Palette.highlight else Palette.panel).border(1.dp, if (on) Palette.highlight else Palette.border, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (g.teams.isEmpty()) {
                Text(g.name.substringBefore(" · "), fontSize = 14.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(g.note ?: g.leagueName, fontSize = 12.sp, color = dim, maxLines = 1)
            }
            // Away team first; while on, the leading score is brighter.
            val scores = g.teams.mapNotNull { it.score?.toIntOrNull() }
            val top = if (scores.size == 2) scores.max() else null
            for (t in g.teams) Row(verticalAlignment = Alignment.CenterVertically) {
                if (t.logo != null) AsyncImage(t.logo, null, modifier = Modifier.size(17.dp)) else Spacer(Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                t.rank?.let { Text("$it ", fontSize = 11.sp, color = dim) }
                Text(t.short.ifBlank { t.name }, fontSize = 14.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (fav && t === g.teams.first()) Icon(Icons.Filled.Star, null, tint = Palette.amber, modifier = Modifier.size(11.dp))
                t.score?.let { Text(it, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (top == null || it.toIntOrNull() == top) fg else dim, modifier = Modifier.padding(start = 6.dp)) }
            }
        }
        Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(38.dp).background(if (on) Palette.onHighlightMuted.copy(alpha = 0.3f) else Palette.border))
        Column(Modifier.width(86.dp), horizontalAlignment = Alignment.End) {
            if (g.live) Text("• ${g.status}", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFFD93338) else LIVE, maxLines = 1)
            else Text(timeFormat.format(Date(g.startMs)), fontSize = 13.sp, color = fg, maxLines = 1)
            if (ch != null) {
                Text("${ch.number}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
                Text(ch.name, fontSize = 9.sp, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Text(g.tv.firstOrNull() ?: "", fontSize = 10.sp, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Under the games: the focused game playing muted (while it's on), where it is, the situation and its top players. */
@Composable
private fun GameInfo(g: SportsGame, preview: @Composable (SportsGame) -> Unit) {
    Row(Modifier.fillMaxWidth().height(112.dp).padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (g.live && g.channels.isNotEmpty()) {
            Box(Modifier.width(170.dp).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(Color.Black)) { preview(g) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(g.name, fontSize = 15.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(g.leagueName, g.note, g.venue).distinct().joinToString("  ·  "), fontSize = 12.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            situationText(g)?.let { Text(it, fontSize = 13.sp, color = Palette.amber, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            g.situation?.lastPlay?.let { Text(it, fontSize = 12.sp, color = Palette.dim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            g.situation?.bases?.let { Bases(it, g.situation.outs ?: 0) }
        }
        if (g.leaders.isNotEmpty()) {
            Text(if (g.live) "TOP PLAYERS" else "SEASON LEADERS", fontSize = 10.sp, letterSpacing = 1.sp, color = Palette.dim, modifier = Modifier.padding(end = 10.dp))
            for (l in g.leaders.take(3)) {
                Row(Modifier.padding(start = 10.dp).width(150.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Palette.panel2)) {
                        if (l.headshot != null) AsyncImage(l.headshot, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(l.name, fontSize = 13.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${l.value}${if (l.value.any { it.isLetter() }) "" else " ${l.stat}"}", fontSize = 11.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        l.team?.let { Text(it, fontSize = 10.sp, color = Palette.dim) }
                    }
                }
            }
        }
    }
}

/** Baseball: the three bases as small diamonds, filled when a runner is on, and the outs. */
@Composable
private fun Bases(bases: List<Boolean>, outs: Int) {
    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((i, on) in listOf(bases.getOrElse(2) { false }, bases.getOrElse(1) { false }, bases.getOrElse(0) { false }).withIndex()) {
            Box(
                Modifier.padding(bottom = if (i == 1) 8.dp else 0.dp, end = 3.dp).size(10.dp).rotate(45f)
                    .background(if (on) Palette.amber else Color.Transparent).border(1.dp, Palette.amber),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("$outs out" + if (outs == 1) "" else "s", fontSize = 12.sp, color = Palette.muted)
    }
}

/** Channel rows the "Watch on" picker shows at once; more scroll. */
private const val PICKER_ROWS = 7

@Composable
private fun ChannelPicker(g: SportsGame, channels: List<Channel>, pick: Int, isFav: (Channel) -> Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Column(modifier.width(380.dp).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape).padding(vertical = 12.dp, horizontal = 8.dp)) {
        Text("WATCH ON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Palette.muted, modifier = Modifier.padding(horizontal = 12.dp))
        Text(g.name, fontSize = 15.sp, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp))
        // A game can be on more channels than fit on screen: scroll so the highlighted one stays in view.
        val list = rememberLazyListState()
        LaunchedEffect(pick) {
            val first = list.firstVisibleItemIndex
            if (pick < first) list.scrollToItem(pick)
            else if (pick > first + PICKER_ROWS - 1) list.scrollToItem(pick - PICKER_ROWS + 1)
        }
        Box {
        LazyColumn(state = list, userScrollEnabled = false, modifier = Modifier.heightIn(max = 44.dp * PICKER_ROWS)) {
            itemsIndexed(channels) { i, ch ->
                val on = i == pick
                val fg = if (on) Palette.onHighlight else Palette.text
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(4.dp)).background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${ch.number}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = fg, modifier = Modifier.width(52.dp))
                    ChannelLogo(ch, Modifier.size(width = 40.dp, height = 26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(ch.name, fontSize = 15.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (isFav(ch)) Icon(Icons.Filled.Star, null, tint = Palette.amber, modifier = Modifier.size(15.dp))
                }
            }
        }
        // More than fit: a thin scrollbar in the right margin shows there's more and where you are.
        val n = channels.size
        if (n > PICKER_ROWS) {
            val track = 44.dp * PICKER_ROWS
            val thumb = track * PICKER_ROWS / n
            val top = (track - thumb) * (list.firstVisibleItemIndex.toFloat() / (n - PICKER_ROWS)).coerceIn(0f, 1f)
            val bar = Modifier.align(Alignment.TopEnd).offset(x = 6.dp).width(3.dp)
            Box(bar.height(track).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.12f)))
            Box(bar.offset(y = top).height(thumb).clip(RoundedCornerShape(2.dp)).background(Palette.muted))
        }
        }
    }
}

/** What holding OK on a team card offers. */
@Composable
private fun TeamMenu(t: TeamCard, pick: Int, canChange: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(t.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(9.dp))
            Column {
                Text(t.short, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Palette.text, maxLines = 1)
                Text(t.league, fontSize = 10.sp, color = Palette.muted, maxLines = 1)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.border))
        val items = listOfNotNull("✕" to "Remove from my teams", ("＋" to "Add or change teams…").takeIf { canChange })
        Column(Modifier.padding(6.dp)) {
            items.forEachIndexed { i, (icon, label) ->
                val on = i == pick
                Row(
                    Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(icon, fontSize = 15.sp, color = if (on) Palette.onHighlight else Palette.muted, modifier = Modifier.width(26.dp))
                    Text(label, fontSize = 15.sp, color = if (on) Palette.onHighlight else Palette.text, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                }
            }
        }
        Text("Back closes", fontSize = 10.sp, color = Palette.dim, modifier = Modifier.padding(start = 15.dp, bottom = 10.dp))
    }
}

// ---- Words ----

/** Football: "3rd & 4 at FAU 18 · CONN ball · Red zone". Baseball: "2-1 count, 2 outs". */
private fun situationText(g: SportsGame): String? {
    val s = g.situation ?: return null
    s.down?.let { d -> return listOfNotNull(d, s.possession?.let { "$it ball" }, "Red zone".takeIf { s.redZone }).joinToString("  ·  ") }
    if (s.outs != null) return "${s.balls ?: 0}-${s.strikes ?: 0} count, ${s.outs} out" + if (s.outs == 1) "" else "s"
    return null
}

private fun marginText(us: String?, ours: String?, them: String?, theirs: String?): String {
    val a = ours?.toIntOrNull() ?: return ""
    val b = theirs?.toIntOrNull() ?: return ""
    return when { a == b -> "Tied"; a > b -> "$us up by ${a - b}"; else -> "$them up by ${b - a}" }
}

/** "W 114–113 at Pelicans · Wed" (the W or L is drawn separately). */
private fun lastText(t: TeamGame, now: Long): String =
    "${t.score ?: ""}–${t.opponentScore ?: ""} ${if (t.home) "vs" else "at"} ${t.opponentName}  ·  ${shortDay(t.startMs, now)}"

private const val DAY = 24 * 3_600_000L

private fun startOfDay(ms: Long): Long = java.util.Calendar.getInstance().apply {
    timeInMillis = ms; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

private fun daysFrom(now: Long, ms: Long): Int = Math.round((startOfDay(ms) - startOfDay(now)).toDouble() / DAY).toInt()

/** "TODAY", "TOMORROW · SAT", "MON · DEC 22". */
private fun dayLabel(ms: Long, now: Long): String = when (daysFrom(now, ms)) {
    0 -> "TODAY"
    1 -> "TOMORROW  ·  " + android.text.format.DateFormat.format("EEE", Date(ms)).toString().uppercase()
    else -> android.text.format.DateFormat.format("EEE  ·  MMM d", Date(ms)).toString().uppercase()
}

/** "Today", "Yesterday", "Wed", "Dec 12". */
private fun shortDay(ms: Long, now: Long): String = when (val n = daysFrom(now, ms)) {
    0 -> "Today"
    -1 -> "Yesterday"
    else -> if (n > -7) android.text.format.DateFormat.format("EEE", Date(ms)).toString() else android.text.format.DateFormat.format("MMM d", Date(ms)).toString()
}

/** "TONIGHT", "LAST NIGHT", "YESTERDAY", "WED". */
private fun dayWord(ms: Long, now: Long): String = when (daysFrom(now, ms)) {
    0 -> "TODAY"
    -1 -> if (java.util.Calendar.getInstance().apply { timeInMillis = ms }.get(java.util.Calendar.HOUR_OF_DAY) >= 17) "LAST NIGHT" else "YESTERDAY"
    else -> android.text.format.DateFormat.format("EEE", Date(ms)).toString().uppercase()
}

/** "today", "tomorrow", "in 9 days". */
private fun inDays(ms: Long, now: Long): String = when (val n = daysFrom(now, ms)) {
    0 -> "today"
    1 -> "tomorrow"
    else -> "in $n days"
}

/** "Today 7:00 PM", "Tomorrow 2:30 PM", "Mon 7:00 PM", "Sat 12/27 4:25 PM". */
private fun whenText(ms: Long, now: Long, timeFormat: java.text.DateFormat): String {
    val time = timeFormat.format(Date(ms))
    return when (val n = daysFrom(now, ms)) {
        0 -> "Today $time"
        1 -> "Tomorrow $time"
        in 2..6 -> android.text.format.DateFormat.format("EEE", Date(ms)).toString() + " $time"
        else -> android.text.format.DateFormat.format("EEE M/d", Date(ms)).toString() + " $time"
    }
}
