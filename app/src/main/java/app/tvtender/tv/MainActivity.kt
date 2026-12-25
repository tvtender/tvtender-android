package app.tvtender.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.tvtender.tv.data.Category
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.Demo
import app.tvtender.tv.data.Discovery
import app.tvtender.tv.data.GuideCache
import app.tvtender.tv.data.Speed
import app.tvtender.tv.data.TvPrefs
import app.tvtender.tv.data.Updates
import app.tvtender.tv.data.Rest
import app.tvtender.tv.data.Watching
import app.tvtender.tv.data.FoundServer
import app.tvtender.tv.data.FullGuide
import app.tvtender.tv.data.LineupCache
import app.tvtender.tv.data.LoginRefused
import app.tvtender.tv.data.LoginStore
import app.tvtender.tv.data.SetupResult
import app.tvtender.tv.data.TvTenderServer
import app.tvtender.tv.data.Xtream
import app.tvtender.tv.data.waitCountingSleep
import app.tvtender.tv.ui.HomeScreen
import app.tvtender.tv.ui.FilmsScreen
import app.tvtender.tv.ui.FilmDetailsScreen
import app.tvtender.tv.ui.FilmPlayerScreen
import app.tvtender.tv.ui.Panel
import app.tvtender.tv.ui.Overlay
import app.tvtender.tv.ui.Palette
import app.tvtender.tv.ui.SearchScreen
import app.tvtender.tv.ui.SettingsScreen
import app.tvtender.tv.ui.PlayerScreen
import app.tvtender.tv.ui.SetupScreen
import app.tvtender.tv.ui.TvButton
import app.tvtender.tv.ui.TvTenderTheme
import app.tvtender.tv.ui.tvPlayer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** A Continue watching title chosen on the TV's home screen (Watch Next), to play once the channels are in. */
    private val resume = mutableStateOf<String?>(null)

    /** Every button counts as someone watching ("Still watching?"). */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        Rest.lastKeyAt = android.os.SystemClock.elapsedRealtime()
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(app.tvtender.tv.data.WatchNext.EXTRA)?.let { resume.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Speed.sinceStart("screen created")
        // Screenshots of single screens with made-up data:
        // `adb shell am start -n app.tvtender.tv/.MainActivity --es screen home` (or setup-found, setup-typed, setup-error).
        if (BuildConfig.TEST_LOGIN) takeTestLogin()
        app.tvtender.tv.data.GuideLook.load(this)
        app.tvtender.tv.data.AppTheme.load(this)
        Watching.load(this)
        Rest.lastKeyAt = android.os.SystemClock.elapsedRealtime()
        // Debug and test builds only: any app on the TV could send that command.
        val screen = if (BuildConfig.DEBUG || BuildConfig.TEST_LOGIN) intent.getStringExtra("screen") else null
        // Only when the TV's home screen has just asked for it: Android hands the same command over again when it
        // restarts the app or opens it from the recent apps.
        val again = savedInstanceState != null || intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        resume.value = if (again) null else intent.getStringExtra(app.tvtender.tv.data.WatchNext.EXTRA)
        setContent {
            TvTenderTheme {
                when (screen) {
                    // The version notices: `--es server 0.9.2` (an old server) or `--es playerMin 9.0.0` (this app is too old).
                    "settings-versions" -> SettingsScreen(
                        "Living room", "tv.example.com", appVersion(this), startCategory = "about",
                        update = intent.getStringExtra("playerMin")?.let { Updates.Available(it, "", "") },
                        versions = app.tvtender.tv.data.ServerVersions(intent.getStringExtra("server") ?: "1.0.0", intent.getStringExtra("playerMin")),
                    )
                    "settings", "settings-confirm", "settings-update" ->
                        SettingsScreen(
                            "Living room", "tv.example.com", appVersion(this), confirming = screen == "settings-confirm",
                            update = if (screen == "settings-update") Updates.Available("0.2.0", "", "") else null,
                            startCategory = intent.getStringExtra("cat"),
                        )
                    "home", "home-groups", "home-menu" -> DemoHome(
                        filesDir,
                        when (screen) { "home-groups" -> Panel.Groups; "home-menu" -> Panel.Menu; else -> Panel.None },
                    )
                    "search", "search-empty" -> SearchScreen(
                        Demo.channels.filter { it.categoryId != "fav" },
                        programmes = { app.tvtender.tv.data.DemoGuide.programmes(it) },
                        initialQuery = if (screen == "search") intent.getStringExtra("q") ?: "news" else "",
                    )
                    "player", "player-channels", "player-options" -> DemoPlayer(
                        filesDir,
                        when (screen) { "player-channels" -> Overlay.Channels; "player-options" -> Overlay.Options; else -> Overlay.None },
                    )
                    // A stream address that never answers: the player stays loading.
                    "player-loading" -> DemoPlayer(filesDir, Overlay.None, stuck = true)
                    // MOCK films & series screens (ui/VodMock.kt), for screenshots only.
                    "vod-menu" -> app.tvtender.tv.ui.MockVodMenu()
                    "films" -> app.tvtender.tv.ui.MockFilmsBrowse()
                    "film" -> app.tvtender.tv.ui.MockFilmDetails()
                    "series" -> app.tvtender.tv.ui.MockSeriesDetails()
                    "vod-player" -> app.tvtender.tv.ui.MockVodPlayer()
                    // Settings → Sports with a made-up team list (no picks of its own: the household's show picked).
                    "settings-sports" -> SettingsScreen(
                        "Living room", "tv.example.com", appVersion(this), startCategory = "sports",
                        sports = app.tvtender.tv.ui.SportsPicker({ app.tvtender.tv.data.SportsDemo.choices() }, null, {}, intent.getStringExtra("league") ?: "NHL"),
                    )
                    // Sports with made-up games on the demo channels; the preview plays files/preview.ts.
                    "sports", "sports-all" -> DemoSports(filesDir, screen == "sports-all")
                    "failed" -> Message(
                        "Couldn't load the channels from http://tv.example.com. Check the TV's internet connection.",
                        action = "Try again", second = "Set up this TV again",
                    )
                    "setup-found" -> SetupScreen(scanning = false, found = listOf(FoundServer("192.168.1.10:3100", "0.8.2")))
                    "setup-typed" -> SetupScreen(scanning = false, found = emptyList(), initialAddress = "tv.example.com", initialCode = "K7QF2M9", focusCode = true)
                    "setup-error" -> SetupScreen(
                        scanning = false, found = emptyList(), initialAddress = "tv.example.com", initialCode = "K7QF2M9Y", focusCode = true,
                        error = BAD_CODE,
                    )
                    else -> App(LoginStore(applicationContext), resume.value) { resume.value = null }
                }
            }
        }
    }
}

/**
 * Test builds only (BuildConfig.TEST_LOGIN): signs in with a player login from the start command, for a
 * server without setup codes:
 * `adb shell am start -S -n app.tvtender.tv/.MainActivity --es login_server https://… --es login_user … --es login_pass …`
 * Nothing about the login is logged.
 */
private fun ComponentActivity.takeTestLogin() {
    val server = intent.getStringExtra("login_server")?.trim()?.trimEnd('/') ?: return
    val user = intent.getStringExtra("login_user") ?: return
    val pass = intent.getStringExtra("login_pass") ?: return
    val name = intent.getStringExtra("login_name") ?: "Test box"
    LoginStore(applicationContext).save(app.tvtender.tv.data.SavedLogin(name, server, user, pass))
    intent.removeExtra("login_pass")
    android.util.Log.i("TvSpeed", "test login saved")
}

private const val BAD_CODE = "That code didn't work. Check it, or ask for a new one: codes work once and for 7 days."

private const val REFUSED =
    "TV Tender isn't accepting this TV's login right now. It keeps trying by itself.\nIf this doesn't go away, ask the person who runs TV Tender for you."

/** How often a running app asks for the channel list again, and how soon after a try that failed. */
private const val REFRESH_MS = 3 * 60 * 60_000L
private const val RETRY_MS = 60_000L
/** After a refused login: each try counts as a failed login, and older servers shut out the whole home after 20 in 15 minutes. */
private const val REFUSED_RETRY_MS = 10 * 60_000L
private const val UPDATE_CHECK_MS = 12 * 60 * 60_000L
/** Test builds ask "Still watching?" after seconds instead of hours (2 hours: 20 seconds). */
private val ASK_SPEED = if (BuildConfig.TEST_LOGIN) 360L else 1L

/** Everything this TV may watch, as the server sent it. */
private data class Lineup(val categories: List<Category>, val channels: List<Channel>)

private sealed interface Screen {
    data object Setup : Screen
    data object Loading : Screen
    /** The guide: the app's home. [panel] opens it with the groups (or menu) showing. */
    data class Home(val lineup: Lineup, val category: String? = null, val channel: Int? = null, val panel: Panel = Panel.None, val entry: app.tvtender.tv.ui.MenuEntry? = null) : Screen
    /** [list] is what Up/Down moves through: the group (or favourites) the channel was picked from. */
    data class Playing(val lineup: Lineup, val list: List<Channel>, val channel: Channel, val category: String, val back: Screen? = null) : Screen
    /** Settings, on [start] ("sports"; [league] for its teams), going back to [back] (else the menu). */
    data class Settings(val lineup: Lineup, val start: String? = null, val league: String? = null, val back: Screen? = null) : Screen
    /** Search from the menu; Back returns to the menu over [category] and [channel]. */
    data class Search(val lineup: Lineup, val category: String, val channel: Int?, val query: String = "") : Screen
    data class Failed(val message: String) : Screen
    /** Films, at [category] and [film] (coming back from a film's page). */
    data class Films(val lineup: Lineup, val category: String? = null, val film: Int? = null) : Screen
    data class FilmPage(val lineup: Lineup, val film: app.tvtender.tv.data.Film, val category: String) : Screen
    data class FilmPlaying(val lineup: Lineup, val film: app.tvtender.tv.data.Film, val category: String, val startMs: Long) : Screen
    /** Series, at [category] and [series] (coming back from a series' page). */
    data class Series(val lineup: Lineup, val category: String? = null, val series: Int? = null) : Screen
    data class SeriesPage(val lineup: Lineup, val series: app.tvtender.tv.data.Film, val category: String, val episode: Int? = null) : Screen
    /** Continue watching, from the menu, at [key] (coming back from a title). */
    data class Continue(val lineup: Lineup, val key: String? = null) : Screen
    data class EpisodePlaying(val lineup: Lineup, val series: app.tvtender.tv.data.Film, val category: String, val episode: app.tvtender.tv.data.Episode, val startMs: Long) : Screen
    /** Sports, from the menu: the favorite teams' cards, or All games when [all]. */
    data class Sports(val lineup: Lineup, val all: Boolean = false, val spot: app.tvtender.tv.ui.SportsSpot? = null) : Screen
}

@Composable
private fun App(store: LoginStore, resumeKey: String? = null, onResumed: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var login by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf<Screen>(if (login == null) Screen.Setup else Screen.Loading) }
    // Where Back from a movie's or series' page goes when Search opened it (otherwise: its category).
    var returnTo by remember { mutableStateOf<Screen?>(null) }
    // Where leaving the player goes when Continue watching started it (otherwise: the title's page).
    var playerReturn by remember { mutableStateOf<Screen?>(null) }
    var setupError by remember { mutableStateOf<String?>(null) }
    var addressError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf(emptyList<FoundServer>()) }
    var reload by remember { mutableStateOf(0) }
    val prefs = remember(login) { login?.let { TvPrefs(context, it.username) } }
    var favourites by remember(login) { mutableStateOf(prefs?.favourites ?: emptySet()) }
    val guide = remember(login) { login?.let { GuideCache(context, Xtream(it), scope) } }
    val reports = remember(login) {
        login?.let { l ->
            val x = Xtream(l)
            app.tvtender.tv.data.TroubleReports(android.os.SystemClock::elapsedRealtime) { id, event, reason, since ->
                Speed.log("report: $event ${reason.orEmpty()}")
                scope.launch { runCatching { x.report(id, event, reason, since) } }
            }
        }
    }
    val fullGuide = remember(login) { login?.let { FullGuide(context, it, scope) } }
    DisposableEffect(fullGuide) { onDispose { fullGuide?.stop() } }
    // Now/next from the full guide once it has loaded; until then a request per channel on screen.
    val nowNext = { ch: Channel -> fullGuide?.nowNext(ch) ?: guide?.get(ch) }
    val wantNowNext = { ch: Channel -> if (fullGuide?.byGuideId == null) guide?.want(ch) }
    // The one video player: the guide's preview and the full screen player share it, so this TV never
    // opens more than one stream (providers often allow only one or two at once).
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player, Watching.audio, Watching.subtitles) { Watching.applyTo(player) }
    // A newer app, checked at start and twice a day: offered in Settings, flagged in the home menu.
    var update by remember { mutableStateOf<Updates.Available?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            Updates.check()?.let { update = it }
            waitCountingSleep(UPDATE_CHECK_MS)
        }
    }
    // Whether the server and this app are too old for each other (Settings → About); asked again with the channels.
    var serverVersions by remember(login) { mutableStateOf<app.tvtender.tv.data.ServerVersions?>(null) }
    // Bumped each time a fresh channel list came in later on: movies, series and sports are asked for again too.
    var refreshed by remember(login) { mutableStateOf(0) }
    LaunchedEffect(screen) { if (screen !is Screen.Playing && screen !is Screen.Home && screen !is Screen.FilmPlaying && screen !is Screen.EpisodePlaying) player.stop() }
    LaunchedEffect(login, refreshed) { login?.let { l -> TvTenderServer.versions(l.server)?.let { serverVersions = it } } }
    // Films: the menu offers them when the server sends this TV any film categories.
    val films = remember(login) { login?.let { app.tvtender.tv.data.FilmLibrary(it, dir = context.filesDir) } }
    val filmProgress = remember(login) { login?.let { app.tvtender.tv.data.FilmProgressStore(context, it.username) } }
    var hasFilms by remember(login) { mutableStateOf(false) }
    var filmsKnown by remember(login) { mutableStateOf(false) }
    // Asked again until the server answers: one failed request at start-up (Wi-Fi not up yet, a slow server)
    // would otherwise hide Movies until the app is restarted.
    LaunchedEffect(films, refreshed) {
        retryUntilAnswered {
            val r = runCatching { films?.loadCategories(again = refreshed > 0) }
            // A failed refresh leaves the menu as it was.
            r.onSuccess { hasFilms = it?.isNotEmpty() == true; filmsKnown = true }
            r.isSuccess
        }
    }
    val shows = remember(login) { login?.let { app.tvtender.tv.data.FilmLibrary(it, app.tvtender.tv.data.VodKind.Series, context.filesDir) } }
    val showProgress = remember(login) { login?.let { app.tvtender.tv.data.SeriesProgressStore(context, it.username) } }
    var hasSeries by remember(login) { mutableStateOf(false) }
    var seriesKnown by remember(login) { mutableStateOf(false) }
    LaunchedEffect(shows, refreshed) {
        retryUntilAnswered {
            val r = runCatching { shows?.loadCategories(again = refreshed > 0) }
            r.onSuccess { hasSeries = it?.isNotEmpty() == true; seriesKnown = true }
            r.isSuccess
        }
    }
    // Sports: the menu offers it when the server answers get_sports (0.9.4 and later). The answer is kept,
    // so the screen opens with it while a fresh one loads.
    var sports by remember(login) { mutableStateOf<app.tvtender.tv.data.Sports?>(null) }
    LaunchedEffect(login, refreshed) {
        val l = login ?: return@LaunchedEffect
        retryUntilAnswered {
            val r = runCatching { Xtream(l).sports(prefs?.sportsTeams) }
            r.getOrNull()?.let { sports = it }
            r.isSuccess
        }
    }
    // This TV's own favorite teams changed (Settings → Sports, or a team card's menu): read the cards again.
    var teamsChanged by remember(login) { mutableStateOf(0) }
    LaunchedEffect(teamsChanged) {
        val l = login ?: return@LaunchedEffect
        if (teamsChanged == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(600)
        runCatching { Xtream(l).sports(prefs?.sportsTeams) }.getOrNull()?.let { sports = it }
    }
    // Search's movies and series: loaded once the TV has settled on a channel, at most once an hour, so the
    // first search doesn't wait for thousands of titles.
    LaunchedEffect(hasFilms, hasSeries) {
        if (!hasFilms && !hasSeries) return@LaunchedEffect
        kotlinx.coroutines.delay(10_000)
        if (hasFilms) runCatching { films?.fresh(60 * 60_000L) }
        if (hasSeries) runCatching { shows?.fresh(60 * 60_000L) }
    }
    // Continue watching: movies and series part-way through, newest first (only those this TV still gets).
    fun continueItems(): List<app.tvtender.tv.ui.ContinueItem> {
        val m = if (hasFilms) filmProgress?.continueWatching().orEmpty().map { app.tvtender.tv.ui.ContinueItem(it, false) } else emptyList()
        val t = if (hasSeries) showProgress?.records().orEmpty().map { app.tvtender.tv.ui.ContinueItem(it, true) } else emptyList()
        return (m + t).sortedByDescending { it.progress.at }
    }
    // A series' episode as saved, or (better) as its series lists it now, with the next one.
    suspend fun episodes(c: app.tvtender.tv.ui.ContinueItem): Pair<app.tvtender.tv.data.Episode, app.tvtender.tv.data.Episode?> {
        val p = c.progress
        val saved = app.tvtender.tv.data.Episode(p.film.id, p.season, p.episode, p.film.name, p.film.ext)
        val info = runCatching { shows?.series(c.title) }.getOrNull()
        val ep = info?.episodes?.firstOrNull { it.id == p.film.id } ?: saved
        return ep to info?.next(ep)
    }
    // Plays a Continue watching title; leaving the player comes back to Continue watching.
    fun playContinue(lineup: Lineup, c: app.tvtender.tv.ui.ContinueItem, fromStart: Boolean) {
        val back = Screen.Continue(lineup, c.key)
        if (!c.isSeries) {
            playerReturn = back
            screen = Screen.FilmPlaying(lineup, c.title, c.title.categoryId, if (fromStart) 0 else c.progress.positionMs)
            return
        }
        // The series' episodes load first, so the player knows which comes next.
        scope.launch {
            val (ep, next) = episodes(c)
            playerReturn = back
            screen = when {
                c.upNext && next != null -> Screen.EpisodePlaying(lineup, c.title, c.title.categoryId, next, 0)
                c.upNext -> Screen.SeriesPage(lineup, c.title, c.title.categoryId, ep.id).also { returnTo = back }
                else -> Screen.EpisodePlaying(lineup, c.title, c.title.categoryId, ep, if (fromStart) 0 else c.progress.positionMs)
            }
        }
    }
    // The TV's own Continue watching row (Google TV home), kept the same as the app's. Updated when the player
    // closes, when the app goes to the background, and when a title is removed.
    fun syncWatchNext() {
        if (!filmsKnown || !seriesKnown) return
        scope.launch {
            kotlinx.coroutines.delay(800) // the player saves its position as it closes
            val entries = continueItems().map { c ->
                val p = c.progress
                val next = if (c.upNext) runCatching { episodes(c).second }.getOrNull() else null
                app.tvtender.tv.data.WatchNext.Entry(
                    key = c.key, series = c.isSeries, title = c.title.name, poster = c.title.poster,
                    episodeTitle = if (c.upNext) next?.title else p.film.name,
                    season = if (c.upNext) next?.season ?: 0 else p.season,
                    episode = if (c.upNext) next?.number ?: 0 else p.episode,
                    next = c.upNext, positionMs = p.positionMs, durationMs = if (c.upNext) (next?.durationSecs ?: 0) * 1000L else p.durationMs,
                    at = p.at,
                )
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.tvtender.tv.data.WatchNext.sync(context, entries) }
        }
    }
    val inPlayer = screen is Screen.FilmPlaying || screen is Screen.EpisodePlaying
    LaunchedEffect(inPlayer, filmsKnown, seriesKnown) { if (!inPlayer) syncWatchNext() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { syncWatchNext() }
    // A title chosen on the TV's home screen: played once the channels are in (straight away if they are).
    LaunchedEffect(resumeKey, screen.lineupOrNull() != null) {
        val key = resumeKey ?: return@LaunchedEffect
        val lineup = screen.lineupOrNull() ?: return@LaunchedEffect
        onResumed()
        val m = filmProgress?.continueWatching().orEmpty().map { app.tvtender.tv.ui.ContinueItem(it, false) }
        val t = showProgress?.records().orEmpty().map { app.tvtender.tv.ui.ContinueItem(it, true) }
        val c = (m + t).firstOrNull { it.key == key }
        if (c != null) playContinue(lineup, c, false) else screen = Screen.Continue(lineup)
    }
    // The sleep timer and "Still watching?": a card first, then the picture stops until a button is pressed.
    var ask by remember { mutableStateOf<Rest.Step.Ask?>(null) }
    var resting by remember { mutableStateOf<Rest.Step.Stop?>(null) }
    var due by remember { mutableStateOf<app.tvtender.tv.data.Reminder?>(null) } // a reminder's card, see below
    var eaten by remember { mutableStateOf<Key?>(null) } // the button that answered the card: its key-up is taken too
    fun keepWatching() {
        if (ask?.sleepTimer == true) Rest.sleepAt = null
        ask = null
    }
    fun rest(why: Rest.Step.Stop) {
        // Back to this spot afterward: the channel on now, or this far into the movie.
        val at = player.currentPosition
        screen = when (val s = screen) {
            is Screen.Playing -> s.lineup.channels.firstOrNull { it.id == prefs?.lastChannel }?.let { s.copy(channel = it) } ?: s
            is Screen.FilmPlaying -> s.copy(startMs = at)
            is Screen.EpisodePlaying -> s.copy(startMs = at)
            else -> s
        }
        ask = null
        due = null
        Rest.sleepAt = null
        resting = why
        player.stop()
    }
    // Programme reminders: a minute before one starts, a card asks to switch to it. Only while the app is
    // open and in front; nothing pops up over other apps.
    val reminders = remember(login) { login?.let { app.tvtender.tv.data.Reminders(context, it.username) } }
    var duePick by remember { mutableStateOf(0) }
    var dueKeyDown by remember { mutableStateOf(false) } // a key went down while the card showed (so its key-up is meant for it)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifeState by lifecycle.currentStateFlow.collectAsState()
    val inFront = lifeState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val hasLineup = screen.lineupOrNull() != null
    LaunchedEffect(inFront) {
        if (!inFront) { ask = null; return@LaunchedEffect }
        while (true) {
            val now = android.os.SystemClock.elapsedRealtime()
            Rest.tick = now
            if (resting == null) {
                val s = screen
                // The guide's and Sports' preview is watching too; a paused movie isn't.
                val watching = (s is Screen.Playing || s is Screen.Home || s is Screen.Sports || s is Screen.FilmPlaying || s is Screen.EpisodePlaying) && player.playWhenReady
                when (val step = Rest.step(now, Rest.lastKeyAt, Rest.sleepAt, Watching.askHours * 60 * 60_000L / ASK_SPEED, watching)) {
                    Rest.Step.Carry -> ask = null
                    is Rest.Step.Ask -> ask = step
                    is Rest.Step.Stop -> rest(step)
                }
            }
            kotlinx.coroutines.delay(if (ask != null) 500 else 2_000)
        }
    }
    // Home and back, or the TV was turned off and on: straight back to what was playing.
    var wasAway by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { wasAway = true }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) {
        if (wasAway) {
            val now = android.os.SystemClock.elapsedRealtime()
            wasAway = false
            resting = null
            Rest.lastKeyAt = now
            Rest.sleepAt?.let { if (it <= now) Rest.sleepAt = null } // last night's timer
        }
    }
    // Out of the video: menus don't stay at a movie's 24 pictures a second.
    val inVideo = resting == null && (inPlayer || screen is Screen.Playing)
    LaunchedEffect(inVideo) { if (!inVideo) (context as? android.app.Activity)?.let { app.tvtender.tv.ui.releaseFrameRate(it) } }
    LaunchedEffect(reminders, inFront, hasLineup, due, resting, reminders?.all?.size) {
        val r = reminders ?: return@LaunchedEffect
        if (!inFront || !hasLineup || due != null || resting != null) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            r.dropEnded(now)
            val d = r.due(now)
            if (d != null) {
                r.remove(d.channelId, d.startMs)
                val lineup = screen.lineupOrNull()
                val watchingIt = (screen as? Screen.Playing)?.let { prefs?.lastChannel == d.channelId } == true
                if (lineup?.channels?.any { it.id == d.channelId } == true && !watchingIt) {
                    duePick = 0; dueKeyDown = false; due = d
                    return@LaunchedEffect
                }
                continue
            }
            kotlinx.coroutines.delay(((r.nextDueAt() ?: (now + 60_000)) - now).coerceIn(1_000L, 60_000L))
        }
    }
    // Unanswered, the card goes when the programme ends.
    LaunchedEffect(due) { due?.let { kotlinx.coroutines.delay((it.endMs - System.currentTimeMillis()).coerceAtLeast(0)); due = null } }
    fun answerReminder(watch: Boolean) {
        val d = due ?: return
        due = null
        val lineup = screen.lineupOrNull() ?: return
        if (watch) lineup.channels.firstOrNull { it.id == d.channelId }?.let { screen = playOwnGroup(lineup, it) }
    }

    val toggleFavourite = { ch: Channel ->
        favourites = if (ch.id in favourites) favourites - ch.id else favourites + ch.id
        prefs?.favourites = favourites
    }

    // Home-network search while setting up.
    LaunchedEffect(screen is Screen.Setup) {
        if (screen is Screen.Setup) {
            scanning = true
            found = runCatching { Discovery.scan(context) }.getOrDefault(emptyList())
            scanning = false
        }
    }

    // Channel list for the saved login. The copy saved last time shows at once; a fresh one loads behind it
    // and replaces it if anything changed (without one, the screen waits for it). Then again every few hours, so a
    // TV that only ever sleeps still gets the changes made on the server. The login is kept whatever happens: only
    // the viewer can clear it, with "Set up this TV again".
    LaunchedEffect(login, reload) {
        val l = login ?: return@LaunchedEffect
        val cache = LineupCache(context, l.username)
        // Turning the TV on goes straight back to the channel last watched.
        fun first(lineup: Lineup): Screen {
            val last = lineup.channels.firstOrNull { it.id == prefs?.lastChannel }
            return if (last != null && reload == 0 && resumeKey == null) playOwnGroup(lineup, last) else Screen.Home(lineup)
        }
        var loadedOnce = false
        val saved = cache.read()?.let { (c, ch) -> Lineup(c, ch) }
        if (saved != null) {
            Speed.sinceStart("saved channels shown (${saved.channels.size})")
            fullGuide?.start(saved.channels.mapNotNull { it.epgId }.toSet())
            screen = first(saved)
        } else {
            screen = Screen.Loading
        }
        while (true) {
            val wait = try {
                Speed.sinceStart("loading channels")
                val (cats, chans) = Xtream(l).load()
                Speed.sinceStart("channels loaded (${chans.size})")
                val fresh = Lineup(cats, chans)
                cache.write(cats, chans)
                fullGuide?.start(chans.mapNotNull { it.epgId }.toSet())
                val shown = screen.lineupOrNull()
                if (shown == null) screen = first(fresh)
                else if (fresh != shown) {
                    screen = screen.withLineup(fresh)
                    returnTo = returnTo?.withLineup(fresh)
                    playerReturn = playerReturn?.withLineup(fresh)
                }
                if (loadedOnce) {
                    // Not under someone browsing them.
                    if (screen !is Screen.Films) films?.forgetLists()
                    if (screen !is Screen.Series) shows?.forgetLists()
                    refreshed++
                }
                loadedOnce = true
                REFRESH_MS
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: LoginRefused) {
                // At start-up nothing would play, so say so. Later on, leave the viewer be: the channel on screen
                // may well carry on, and if not the player says so.
                Speed.log("login refused")
                if (!loadedOnce) screen = Screen.Failed(REFUSED)
                REFUSED_RETRY_MS
            } catch (e: Exception) {
                // With a list the TV carries on with it (the guide and channels still work if only the server is down).
                if (screen.lineupOrNull() == null) screen = Screen.Failed("Couldn't load the channels from ${l.server}. Check the TV's internet connection. It keeps trying by itself.")
                else Speed.log("fresh channel list failed: ${e.javaClass.simpleName}; using the last one")
                RETRY_MS
            }
            waitCountingSleep(wait)
            // Not while another app is in front: straight after coming back instead.
            lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
        }
    }

    // The reminder card has every key while it shows; the screen behind keeps its focus.
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
            if (eaten != null && e.key == eaten) { if (!down) eaten = null; return@onPreviewKeyEvent true }
            if (ask != null) {
                if (down) { eaten = e.key; keepWatching() }
                return@onPreviewKeyEvent true
            }
            if (due == null) return@onPreviewKeyEvent false
            if (down) dueKeyDown = true
            when (e.key) {
                Key.DirectionLeft -> if (down) duePick = 0
                Key.DirectionRight -> if (down) duePick = 1
                Key.Back -> if (!down && dueKeyDown) answerReminder(false)
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (!down && dueKeyDown) answerReminder(duePick == 0)
                else -> {}
            }
            true
        },
    ) {
    val stopped = resting
    if (stopped != null) app.tvtender.tv.ui.RestScreen(stopped.sleepTimer) { resting = null }
    else when (val s = screen) {
        Screen.Setup -> SetupScreen(
            scanning = scanning,
            found = found,
            error = if (busy) null else setupError,
            warnAddress = addressError,
            busy = busy,
            onConnect = { address, code ->
                if (address.isBlank() || code.isBlank()) {
                    setupError = "Type the server address and the setup code."
                    addressError = address.isBlank()
                    return@SetupScreen
                }
                busy = true
                scope.launch {
                    val r = TvTenderServer.setup(address, code)
                    busy = false
                    addressError = r is SetupResult.NotFound
                    setupError = when (r) {
                        is SetupResult.Ok -> {
                            // Start the screen afresh with the saved login: the TV keyboard otherwise keeps coming back.
                            keyboard?.hide(); focusManager.clearFocus(); store.save(r.login)
                            (context as? android.app.Activity)?.recreate() ?: run { login = r.login }
                            null
                        }
                        SetupResult.BadCode -> BAD_CODE
                        SetupResult.AppsOff -> "TV Tender apps are turned off on that server. Ask the person who runs it to turn them on in Settings."
                        SetupResult.TooManyTries -> "Too many tries. Wait 15 minutes, then try again."
                        SetupResult.NotFound -> "Couldn't reach TV Tender at that address. Check the address and the TV's internet connection."
                    }
                }
            },
        )
        Screen.Loading -> Message("Loading channels…")
        // The saved server may be gone for good (moved, renamed): setting up again is offered next to trying again.
        is Screen.Failed -> Message(s.message, action = "Try again", onAction = { reload++ }, second = "Set up this TV again") {
            store.clear()
            login = null
            setupError = null
            screen = Screen.Setup
        }
        // Keyed without the lineup, so a fresh channel list arriving keeps the selection where it is.
        is Screen.Home -> key(s.category, s.channel, s.panel, s.entry) {
            val l = login ?: return
            val x = remember(l) { Xtream(l) }
            HomeScreen(
                categories = s.lineup.categories,
                channels = s.lineup.channels,
                // The full guide once it's loaded; until then what's on now and next.
                programmes = { ch -> fullGuide?.programmes(ch)?.takeIf { it.isNotEmpty() } ?: nowNext(ch)?.let { listOfNotNull(it.now, it.next) }.orEmpty() },
                onWant = wantNowNext,
                favourites = favourites,
                playingId = prefs?.lastChannel,
                startCategory = s.category,
                startChannel = s.channel,
                startPanel = s.panel,
                startEntry = s.entry,
                player = player,
                previewUrl = x::streamUrl,
                onPlay = { ch, list, category -> screen = Screen.Playing(s.lineup, list, ch, category) },
                onPreview = { prefs?.lastChannel = it.id },
                onToggleFavourite = toggleFavourite,
                onSettings = { screen = Screen.Settings(s.lineup) },
                onSearch = { cat, ch -> screen = Screen.Search(s.lineup, cat, ch) },
                hasReminder = { ch, p -> reminders?.all?.any { it.channelId == ch.id && it.startMs == p.startMs } == true },
                onToggleReminder = { ch, p ->
                    val r = reminders
                    if (r != null) {
                        if (r.has(ch.id, p.startMs)) r.remove(ch.id, p.startMs)
                        else r.add(app.tvtender.tv.data.Reminder(ch.id, p.title, p.startMs, p.endMs, p.subTitle, p.flags))
                    }
                },
                updateAvailable = update != null || serverVersions?.appTooOld(app.tvtender.tv.BuildConfig.VERSION_NAME) == true,
                hasFilms = hasFilms,
                onFilms = { screen = Screen.Films(s.lineup) },
                hasSeries = hasSeries,
                onSeries = { screen = Screen.Series(s.lineup) },
                hasSports = sports != null,
                onSports = { screen = Screen.Sports(s.lineup) },
                continueCount = remember(s, hasFilms, hasSeries) { continueItems().size },
                onContinue = { screen = Screen.Continue(s.lineup) },
            )
        }
        is Screen.Films -> {
            val lib = films ?: return
            val store = filmProgress ?: return
            FilmsScreen(
                lib, store, s.category, s.film,
                onOpen = { f, cat -> returnTo = null; screen = Screen.FilmPage(s.lineup, f, cat) },
                onBack = { screen = Screen.Home(s.lineup, panel = Panel.Menu, entry = app.tvtender.tv.ui.MenuEntry.Films) },
            )
        }
        is Screen.FilmPage -> key(s.film.id) {
            val lib = films ?: return
            val store = filmProgress ?: return
            FilmDetailsScreen(
                lib, store, s.film,
                onPlay = { from -> playerReturn = null; screen = Screen.FilmPlaying(s.lineup, s.film, s.category, from) },
                onBack = { screen = returnTo ?: Screen.Films(s.lineup, s.category, s.film.id); returnTo = null },
            )
        }
        is Screen.FilmPlaying -> key(s.film.id) {
            val lib = films ?: return
            val store = filmProgress ?: return
            FilmPlayerScreen(
                player, lib.url(s.film), s.film, s.startMs,
                onSave = { p, d -> store.save(s.film, p, d) },
                onExit = { screen = playerReturn ?: Screen.FilmPage(s.lineup, s.film, s.category) },
                details = {
                    val i = lib.info(s.film)
                    app.tvtender.tv.ui.PlayerDetails(app.tvtender.tv.ui.metaLine(s.film, i), i?.plot, i?.backdrop)
                },
            )
        }
        is Screen.Series -> {
            val lib = shows ?: return
            val store = showProgress ?: return
            FilmsScreen(
                lib, store, s.category, s.series,
                onOpen = { f, cat -> returnTo = null; screen = Screen.SeriesPage(s.lineup, f, cat) },
                onBack = { screen = Screen.Home(s.lineup, panel = Panel.Menu, entry = app.tvtender.tv.ui.MenuEntry.Series) },
            )
        }
        is Screen.SeriesPage -> key(s.series.id) {
            val lib = shows ?: return
            val store = showProgress ?: return
            app.tvtender.tv.ui.SeriesScreen(
                lib, store, s.series, s.episode,
                onPlay = { ep, from -> playerReturn = null; screen = Screen.EpisodePlaying(s.lineup, s.series, s.category, ep, from) },
                onBack = { screen = returnTo ?: Screen.Series(s.lineup, s.category, s.series.id); returnTo = null },
            )
        }
        is Screen.EpisodePlaying -> key(s.episode.id) {
            val lib = shows ?: return
            val store = showProgress ?: return
            val next = lib.cachedSeries(s.series.id)?.next(s.episode)
            val ep = s.episode
            FilmPlayerScreen(
                player, lib.url(ep),
                app.tvtender.tv.data.Film(ep.id, s.series.name, s.series.poster, ext = ep.ext),
                s.startMs,
                onSave = { p, d -> store.save(s.series, ep, p, d, isLast = next == null) },
                onExit = { screen = playerReturn ?: Screen.SeriesPage(s.lineup, s.series, s.category, ep.id) },
                // The next episode plays straight on; after the last, back to the series.
                upNext = next?.let { n -> "S${n.season} E${n.number}  ·  ${n.title}" },
                subtitle = "S${ep.season} E${ep.number}" + if (ep.title.isNotBlank()) "  ·  ${ep.title}" else "",
                details = {
                    val i = lib.cachedSeries(s.series.id)?.info
                    app.tvtender.tv.ui.PlayerDetails(
                        listOfNotNull(
                            i?.year ?: s.series.year,
                            ep.durationSecs.takeIf { it > 0 }?.let { app.tvtender.tv.ui.lengthText(it) },
                            i?.genre?.takeIf { it.isNotBlank() },
                        ).joinToString("  ·  "),
                        ep.plot.takeIf { it.isNotBlank() } ?: i?.plot,
                        i?.backdrop ?: ep.image,
                    )
                },
                onEnded = { screen = next?.let { n -> Screen.EpisodePlaying(s.lineup, s.series, s.category, n, 0) } ?: playerReturn ?: Screen.SeriesPage(s.lineup, s.series, s.category, ep.id) },
            )
        }
        is Screen.Continue -> {
            app.tvtender.tv.ui.ContinueScreen(
                items = remember { continueItems() },
                startKey = s.key,
                info = { c -> (if (c.isSeries) shows else films)?.info(c.title) },
                nextEpisode = { c -> episodes(c).second },
                onResume = { c -> playContinue(s.lineup, c, false) },
                onStartOver = { c -> playContinue(s.lineup, c, true) },
                onDetails = { c ->
                    returnTo = Screen.Continue(s.lineup, c.key)
                    screen = if (c.isSeries) Screen.SeriesPage(s.lineup, c.title, c.title.categoryId, c.progress.film.id)
                    else Screen.FilmPage(s.lineup, c.title, c.title.categoryId)
                },
                onRemove = { c -> if (c.isSeries) showProgress?.remove(c.title.id) else filmProgress?.clear(c.title.id); syncWatchNext() },
                onBack = { screen = Screen.Home(s.lineup, panel = Panel.Menu, entry = app.tvtender.tv.ui.MenuEntry.Continue) },
            )
        }
        is Screen.Sports -> {
            val l = login ?: return
            val x = remember(l) { Xtream(l) }
            app.tvtender.tv.ui.SportsScreen(
                load = { x.sports(prefs?.sportsTeams)?.also { sports = it } },
                initial = sports,
                channels = s.lineup.channels,
                favourites = favourites,
                player = player,
                previewUrl = x::streamUrl,
                startAll = s.all,
                spot = s.spot,
                onPlay = { ch, spot -> screen = (playOwnGroup(s.lineup, ch) as Screen.Playing).copy(back = s.copy(spot = spot)) },
                onRemoveTeam = { t ->
                    val base = prefs?.sportsTeams ?: sports?.teams?.map { it.id }.orEmpty()
                    prefs?.sportsTeams = base - t.id
                    sports = sports?.let { it.copy(teams = it.teams.filter { x -> x.id != t.id }) }
                    teamsChanged++
                },
                onChangeTeams = { league -> screen = Screen.Settings(s.lineup, "sports", league, back = s.copy(spot = null)) },
                onBack = { screen = Screen.Home(s.lineup, panel = Panel.Menu, entry = app.tvtender.tv.ui.MenuEntry.Sports) },
            )
        }
        is Screen.Settings -> {
            val l = login ?: return
            run {
                SettingsScreen(
                    tvName = l.name,
                    server = l.server.substringAfter("://").trimEnd('/'),
                    version = appVersion(context),
                    onSetUpAgain = {
                        store.clear()
                        login = null
                        setupError = null
                        screen = Screen.Setup
                    },
                    onBack = { screen = s.back?.withLineup(s.lineup) ?: Screen.Home(s.lineup, panel = Panel.Menu, entry = app.tvtender.tv.ui.MenuEntry.Settings) },
                    update = update,
                    versions = serverVersions,
                    startCategory = s.start,
                    sports = if (sports == null) null else app.tvtender.tv.ui.SportsPicker(
                        load = { Xtream(l).sportsTeams() },
                        mine = prefs?.sportsTeams,
                        onChange = { prefs?.sportsTeams = it; teamsChanged++ },
                        startLeague = s.league,
                    ),
                )
            }
        }
        is Screen.Search -> SearchScreen(
            channels = s.lineup.channels,
            programmes = { ch -> fullGuide?.programmes(ch).orEmpty() },
            onPlay = { ch -> screen = playOwnGroup(s.lineup, ch) },
            onGuide = { ch -> screen = Screen.Home(s.lineup, ch.categoryId, ch.id) },
            onBack = { screen = Screen.Home(s.lineup, s.category, s.channel, Panel.Menu, app.tvtender.tv.ui.MenuEntry.Search) },
            initialQuery = s.query,
            titles = if (hasFilms || hasSeries) {
                {
                    val m = if (hasFilms) films?.all().orEmpty().map { app.tvtender.tv.ui.VodHit(it, false) } else emptyList()
                    val t = if (hasSeries) shows?.all().orEmpty().map { app.tvtender.tv.ui.VodHit(it, true) } else emptyList()
                    m + t
                }
            } else null,
            onOpenTitle = { hit, q ->
                returnTo = s.copy(query = q)
                screen = if (hit.series) Screen.SeriesPage(s.lineup, hit.film, hit.film.categoryId)
                else Screen.FilmPage(s.lineup, hit.film, hit.film.categoryId)
            },
        )
        is Screen.Playing -> key(s.channel.id, s.category) {
            val l = login ?: return
            val x = remember(l) { Xtream(l) }
            PlayerScreen(
                s.list, s.channel,
                player = player,
                streamUrl = x::streamUrl,
                guide = nowNext,
                onWantGuide = wantNowNext,
                onWatching = { prefs?.lastChannel = it.id },
                onGuide = { ch -> screen = Screen.Home(s.lineup, s.category, ch.id) },
                isFavourite = { it.id in favourites },
                onToggleFavourite = toggleFavourite,
                onChannels = { ch -> screen = Screen.Home(s.lineup, s.category, ch.id, Panel.Groups) },
                onSettings = { screen = Screen.Settings(s.lineup) },
                allChannels = s.lineup.channels,
                onOtherChannel = { ch -> screen = playOwnGroup(s.lineup, ch).let { p -> if (s.back != null) (p as Screen.Playing).copy(back = s.back) else p } },
                onBack = s.back?.let { b -> { _ -> screen = b.withLineup(s.lineup) } },
                reports = reports,
            )
        }
    }
    ask?.let { app.tvtender.tv.ui.RestCard(it, Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 75.dp)) }
    due?.takeIf { ask == null }?.let { d ->
        val lineup = screen.lineupOrNull()
        val ch = lineup?.channels?.firstOrNull { it.id == d.channelId }
        if (ch != null) {
            val watching = (screen as? Screen.Playing)?.let { lineup.channels.firstOrNull { c -> c.id == prefs?.lastChannel } }
            val stay = watching?.name?.let { n -> "Stay on " + if (n.length > 22) n.take(21) + "…" else n } ?: "Not now"
            app.tvtender.tv.ui.ReminderPopup(
                ch, d.title, d.subTitle, d.flags, d.startMs, System.currentTimeMillis(), stay, duePick,
                Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 75.dp),
            )
        }
    }
    }
}

/** The channel list a screen carries; null before the channels are in. */
private fun Screen.lineupOrNull(): Lineup? = when (this) {
    is Screen.Home -> lineup
    is Screen.Playing -> lineup
    is Screen.Settings -> lineup
    is Screen.Search -> lineup
    is Screen.Films -> lineup
    is Screen.FilmPage -> lineup
    is Screen.FilmPlaying -> lineup
    is Screen.Series -> lineup
    is Screen.SeriesPage -> lineup
    is Screen.Continue -> lineup
    is Screen.EpisodePlaying -> lineup
    is Screen.Sports -> lineup
    Screen.Setup, Screen.Loading, is Screen.Failed -> null
}

/** The same screen with a fresh channel list. The player keeps its Up/Down list until the next change. */
private fun Screen.withLineup(l: Lineup): Screen = when (this) {
    is Screen.Home -> copy(lineup = l)
    is Screen.Playing -> copy(lineup = l)
    is Screen.Settings -> copy(lineup = l)
    is Screen.Search -> copy(lineup = l)
    is Screen.Continue -> copy(lineup = l)
    is Screen.Sports -> copy(lineup = l)
    is Screen.Films -> copy(lineup = l)
    is Screen.FilmPage -> copy(lineup = l)
    is Screen.FilmPlaying -> copy(lineup = l)
    is Screen.Series -> copy(lineup = l)
    is Screen.SeriesPage -> copy(lineup = l)
    is Screen.EpisodePlaying -> copy(lineup = l)
    Screen.Setup, Screen.Loading, is Screen.Failed -> this
}

/** Plays [ch] with Up/Down moving through its own group. */
private fun playOwnGroup(lineup: Lineup, ch: Channel): Screen =
    Screen.Playing(lineup, app.tvtender.tv.data.GuideLook.sorted(lineup.channels.filter { it.categoryId == ch.categoryId }), ch, ch.categoryId)

/** Runs [attempt] until it returns true: again after 2 s, then 4, 8… up to once a minute. */
private suspend fun retryUntilAnswered(attempt: suspend () -> Boolean) {
    var wait = 2_000L
    while (!attempt()) {
        kotlinx.coroutines.delay(wait)
        wait = (wait * 2).coerceAtMost(60_000L)
    }
}

private fun appVersion(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

/** The home guide with made-up programmes, for screenshots; the preview plays files/preview.ts if it's there. */
@Composable
private fun DemoHome(filesDir: java.io.File, panel: Panel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    HomeScreen(
        Demo.categories, Demo.channels,
        programmes = { app.tvtender.tv.data.DemoGuide.programmes(it) },
        playingId = 3, startCategory = "all", startChannel = 3, startPanel = panel,
        // Demo preview: adb push some.ts /data/local/tmp/ then `adb shell run-as app.tvtender.tv cp /data/local/tmp/some.ts files/preview.ts`
        player = player, previewUrl = { "file://$filesDir/preview.ts" },
    )
}

/** Sports with made-up games (SportsDemo) on the demo channels. */
@Composable
private fun DemoSports(filesDir: java.io.File, all: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    val data = remember { app.tvtender.tv.data.SportsDemo.data() }
    app.tvtender.tv.ui.SportsScreen(
        load = { data }, initial = data,
        channels = Demo.channels, favourites = Demo.channels.filter { it.favourite }.map { it.id }.toSet(),
        player = player, previewUrl = { "file://$filesDir/preview.ts?${it.id}" }, startAll = all, onChangeTeams = {},
    )
}

/** The player with made-up channels, all showing files/preview.ts (see DemoGuide). */
@Composable
private fun DemoPlayer(filesDir: java.io.File, overlay: Overlay, stuck: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player) { Watching.applyTo(player) }
    val channels = Demo.channels.filter { it.categoryId != "fav" }
    PlayerScreen(
        channels, channels[2], player,
        // `--es url <stream>` plays that instead, e.g. a public test stream with several audio and subtitle tracks.
        streamUrl = { (context as? android.app.Activity)?.intent?.getStringExtra("url") ?: if (stuck) "http://10.255.255.1/live/${it.id}.ts" else "file://$filesDir/preview.ts?${it.id}" },
        // The demo guide's now and next (with its episode lines and tags), or the channel's own.
        guide = { ch ->
            val t = System.currentTimeMillis()
            val list = app.tvtender.tv.data.DemoGuide.programmes(ch)
            val now = list.firstOrNull { it.startMs <= t && it.endMs > t }
            if (now == null) app.tvtender.tv.data.NowNext(ch.now, ch.next, t)
            else app.tvtender.tv.data.NowNext(now, list.firstOrNull { it.startMs >= now.endMs }, t)
        },
        isFavourite = { it.favourite },
        startOverlay = overlay,
    )
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}, second: String? = null, onSecond: () -> Unit = {}) {
    val first = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(action) { if (action != null) runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Palette.bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(text, fontSize = 20.sp, color = Palette.text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 640.dp))
            if (action != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(action, onAction, androidx.compose.ui.Modifier.focusRequester(first))
                if (second != null) TvButton(second, onSecond)
            }
        }
    }
}

