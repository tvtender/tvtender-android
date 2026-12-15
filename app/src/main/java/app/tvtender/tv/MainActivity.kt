package app.tvtender.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import app.tvtender.tv.data.Category
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.Demo
import app.tvtender.tv.data.Discovery
import app.tvtender.tv.data.FAVOURITES
import app.tvtender.tv.data.GuideCache
import app.tvtender.tv.data.TvPrefs
import app.tvtender.tv.data.FoundServer
import app.tvtender.tv.data.FullGuide
import app.tvtender.tv.data.LoginRefused
import app.tvtender.tv.data.LoginStore
import app.tvtender.tv.data.SetupResult
import app.tvtender.tv.data.TvTenderServer
import app.tvtender.tv.data.Xtream
import app.tvtender.tv.ui.ChannelsScreen
import app.tvtender.tv.ui.GuideScreen
import app.tvtender.tv.ui.MenuItem
import app.tvtender.tv.ui.Overlay
import app.tvtender.tv.ui.Palette
import app.tvtender.tv.ui.SettingsScreen
import app.tvtender.tv.ui.TvMenu
import app.tvtender.tv.ui.PlayerScreen
import app.tvtender.tv.ui.SetupScreen
import app.tvtender.tv.ui.TvTenderTheme
import app.tvtender.tv.ui.tvPlayer
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Screenshots of single screens with made-up data:
        // `adb shell am start -n app.tvtender.tv/.MainActivity --es screen channels` (or setup-found, setup-typed, setup-error).
        val screen = intent.getStringExtra("screen")
        setContent {
            TvTenderTheme {
                when (screen) {
                    "channels" -> TvMenu(MenuItem.LiveTv, {}) { ChannelsScreen(Demo.categories, Demo.channels) }
                    "settings", "settings-confirm" -> TvMenu(MenuItem.Settings, {}) {
                        SettingsScreen("Living room", "tv.example.com", appVersion(this), confirming = screen == "settings-confirm")
                    }
                    "guide" -> DemoGuide(filesDir)
                    "player", "player-channels", "player-options" -> DemoPlayer(
                        filesDir,
                        when (screen) { "player-channels" -> Overlay.Channels; "player-options" -> Overlay.Options; else -> Overlay.None },
                    )
                    // A stream address that never answers: the player stays loading.
                    "player-loading" -> DemoPlayer(filesDir, Overlay.None, stuck = true)
                    "setup-found" -> SetupScreen(scanning = false, found = listOf(FoundServer("192.168.1.10:3100", "0.8.2")))
                    "setup-typed" -> SetupScreen(scanning = false, found = emptyList(), initialAddress = "tv.example.com", initialCode = "K7QF2M9", focusCode = true)
                    "setup-error" -> SetupScreen(
                        scanning = false, found = emptyList(), initialAddress = "tv.example.com", initialCode = "K7QF2M9Y", focusCode = true,
                        error = BAD_CODE,
                    )
                    else -> App(LoginStore(applicationContext))
                }
            }
        }
    }
}

private const val BAD_CODE = "That code didn't work. Check it, or ask for a new one: codes work once and for 7 days."

/** Everything this TV may watch, as the server sent it. */
private data class Lineup(val categories: List<Category>, val channels: List<Channel>)

private sealed interface Screen {
    data object Setup : Screen
    data object Loading : Screen
    data class Channels(val lineup: Lineup, val category: String? = null, val channel: Int? = null) : Screen
    /** [list] is what Up/Down moves through: the category (or favourites) the channel was picked from. */
    data class Playing(val lineup: Lineup, val list: List<Channel>, val channel: Channel, val category: String) : Screen
    /** Back goes to the channel groups, at the channel selected (the player carries on meanwhile). */
    data class Guide(val lineup: Lineup, val channel: Int?) : Screen
    data class Settings(val lineup: Lineup) : Screen
    data class Failed(val message: String) : Screen
}

@Composable
private fun App(store: LoginStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var login by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf<Screen>(if (login == null) Screen.Setup else Screen.Loading) }
    var setupError by remember { mutableStateOf<String?>(null) }
    var addressError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf(emptyList<FoundServer>()) }
    var reload by remember { mutableStateOf(0) }
    val prefs = remember(login) { login?.let { TvPrefs(context, it.username) } }
    var favourites by remember(login) { mutableStateOf(prefs?.favourites ?: emptySet()) }
    val guide = remember(login) { login?.let { GuideCache(context, Xtream(it), scope) } }
    val fullGuide = remember(login) { login?.let { FullGuide(context, it, scope) } }
    DisposableEffect(fullGuide) { onDispose { fullGuide?.stop() } }
    // Now/next from the full guide once it has loaded; until then a request per channel on screen.
    val nowNext = { ch: Channel -> fullGuide?.nowNext(ch) ?: guide?.get(ch) }
    val wantNowNext = { ch: Channel -> if (fullGuide?.byGuideId == null) guide?.want(ch) }
    // The one video player: the guide's preview and the full screen player share it, so this TV never
    // opens more than one stream (providers often allow only one or two at once).
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(screen) { if (screen !is Screen.Playing && screen !is Screen.Guide) player.stop() }
    val withFavourites = { lineup: Lineup ->
        val n = lineup.channels.count { it.id in favourites }
        if (n == 0) lineup.categories else listOf(Category(FAVOURITES, "Favourites", n)) + lineup.categories
    }
    val toggleFavourite = { ch: Channel ->
        favourites = if (ch.id in favourites) favourites - ch.id else favourites + ch.id
        prefs?.favourites = favourites
    }

    // Side menu: where each entry goes.
    val menu = { lineup: Lineup ->
        { item: MenuItem ->
            screen = when (item) {
                MenuItem.LiveTv -> Screen.Channels(lineup)
                MenuItem.Favourites -> Screen.Channels(lineup, if (lineup.channels.any { it.id in favourites }) FAVOURITES else null)
                MenuItem.Guide -> Screen.Guide(lineup, null)
                MenuItem.Settings -> Screen.Settings(lineup)
            }
        }
    }

    // Home-network search while setting up.
    LaunchedEffect(screen is Screen.Setup) {
        if (screen is Screen.Setup) {
            scanning = true
            found = runCatching { Discovery.scan(context) }.getOrDefault(emptyList())
            scanning = false
        }
    }

    // Channel list for the saved login.
    LaunchedEffect(login, reload) {
        val l = login ?: return@LaunchedEffect
        screen = Screen.Loading
        screen = try {
            val (cats, chans) = Xtream(l).load()
            val lineup = Lineup(cats, chans)
            fullGuide?.start(chans.mapNotNull { it.epgId }.toSet())
            // Turning the TV on goes straight back to the channel last watched.
            val last = chans.firstOrNull { it.id == prefs?.lastChannel }
            if (last != null && reload == 0) Screen.Playing(lineup, chans.filter { it.categoryId == last.categoryId }, last, last.categoryId)
            else Screen.Channels(lineup)
        } catch (e: LoginRefused) {
            store.clear()
            login = null
            setupError = "This TV's login no longer works. Ask the person who runs TV Tender for you for a new setup code."
            Screen.Setup
        } catch (e: Exception) {
            Screen.Failed("Couldn't load the channels from ${l.server}. Check the TV's internet connection.")
        }
    }

    when (val s = screen) {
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
        is Screen.Failed -> Message(s.message, action = "Try again") { reload++ }
        is Screen.Channels -> key(s) {
            // Back on the home screen goes back to the channel last watched, and never leaves the app (the Home
            // button does that), so nobody ends up outside TV Tender by accident. The side menu's own Back,
            // registered inside TvMenu, still closes the menu first.
            BackHandler {
                val last = s.lineup.channels.firstOrNull { it.id == prefs?.lastChannel } ?: return@BackHandler
                screen = Screen.Playing(s.lineup, s.lineup.channels.filter { it.categoryId == last.categoryId }, last, last.categoryId)
            }
            TvMenu(if (s.category == FAVOURITES) MenuItem.Favourites else MenuItem.LiveTv, menu(s.lineup)) {
                ChannelsScreen(
                    categories = withFavourites(s.lineup),
                    channels = s.lineup.channels,
                    favourites = favourites,
                    guide = nowNext,
                    onWantGuide = wantNowNext,
                    startCategory = s.category,
                    startChannel = s.channel,
                    onToggleFavourite = toggleFavourite,
                    onPlay = { ch, list, category -> screen = Screen.Playing(s.lineup, list, ch, category) },
                    onGuide = { ch -> screen = Screen.Guide(s.lineup, ch?.id ?: s.channel) },
                )
            }
        }
        is Screen.Settings -> {
            val l = login ?: return
            TvMenu(MenuItem.Settings, menu(s.lineup)) {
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
                    onBack = { screen = Screen.Channels(s.lineup) },
                )
            }
        }
        is Screen.Playing -> {
            val l = login ?: return
            val x = remember(l) { Xtream(l) }
            PlayerScreen(
                s.list, s.channel,
                player = player,
                streamUrl = x::streamUrl,
                guide = nowNext,
                onWantGuide = wantNowNext,
                onWatching = { prefs?.lastChannel = it.id },
                onGuide = { ch -> screen = Screen.Guide(s.lineup, ch.id) },
                isFavourite = { it.id in favourites },
                onToggleFavourite = toggleFavourite,
                onChannels = { ch -> screen = Screen.Channels(s.lineup, s.category, ch.id) },
                onSettings = { screen = Screen.Settings(s.lineup) },
            )
        }
        is Screen.Guide -> {
            val l = login ?: return
            val x = remember(l) { Xtream(l) }
            GuideScreen(
                title = "TV guide",
                channels = s.lineup.channels,
                programmes = { fullGuide?.programmes(it).orEmpty() },
                startChannel = s.channel,
                player = player,
                previewUrl = x::streamUrl,
                loading = fullGuide?.byGuideId == null,
                onPlay = { ch ->
                    // Up/Down in the player then moves through the channel's own category.
                    screen = Screen.Playing(s.lineup, s.lineup.channels.filter { it.categoryId == ch.categoryId }, ch, ch.categoryId)
                },
                onBack = { ch -> screen = if (ch == null) Screen.Channels(s.lineup) else Screen.Channels(s.lineup, ch.categoryId, ch.id) },
            )
        }
    }
}

private fun appVersion(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

/** The guide with made-up programmes, for screenshots; the preview plays files/preview.ts if it's there. */
@Composable
private fun DemoGuide(filesDir: java.io.File) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    GuideScreen(
        "TV guide · Local", Demo.channels.filter { it.categoryId != "fav" },
        programmes = { app.tvtender.tv.data.DemoGuide.programmes(it) }, startChannel = 2,
        // Demo preview: adb push some.ts /data/local/tmp/ then `adb shell run-as app.tvtender.tv cp /data/local/tmp/some.ts files/preview.ts`
        player = player, previewUrl = { "file://$filesDir/preview.ts" },
    )
}

/** The player with made-up channels, all showing files/preview.ts (see DemoGuide). */
@Composable
private fun DemoPlayer(filesDir: java.io.File, overlay: Overlay, stuck: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { tvPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    val channels = Demo.channels.filter { it.categoryId != "fav" }
    PlayerScreen(
        channels, channels[2], player,
        streamUrl = { if (stuck) "http://10.255.255.1/live/${it.id}.ts" else "file://$filesDir/preview.ts?${it.id}" },
        guide = { app.tvtender.tv.data.NowNext(it.now, it.next, System.currentTimeMillis()) },
        isFavourite = { it.favourite },
        startOverlay = overlay,
    )
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().background(Palette.bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text, fontSize = 20.sp, color = Palette.text)
            if (action != null) Row { Button(onClick = onAction) { Text(action) } }
        }
    }
}

