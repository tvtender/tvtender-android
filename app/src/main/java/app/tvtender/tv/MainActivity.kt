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
import app.tvtender.tv.ui.Palette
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
                    "channels" -> ChannelsScreen(Demo.categories, Demo.channels)
                    "guide" -> DemoGuide(filesDir)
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
    /** [from]: where Back goes (the player carries on with the channel it was showing). */
    data class Guide(val lineup: Lineup, val channel: Int?, val from: Screen) : Screen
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
        is Screen.Channels -> ChannelsScreen(
            categories = withFavourites(s.lineup),
            channels = s.lineup.channels,
            favourites = favourites,
            guide = nowNext,
            onWantGuide = wantNowNext,
            startCategory = s.category,
            startChannel = s.channel,
            onToggleFavourite = toggleFavourite,
            onPlay = { ch, list, category -> screen = Screen.Playing(s.lineup, list, ch, category) },
            onGuide = { ch -> screen = Screen.Guide(s.lineup, ch?.id, s.copy(channel = ch?.id ?: s.channel)) },
        )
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
                onBack = { ch -> screen = Screen.Channels(s.lineup, s.category, ch.id) },
                onGuide = { ch -> screen = Screen.Guide(s.lineup, ch.id, s.copy(channel = ch)) },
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
                onBack = { screen = s.from },
            )
        }
    }
}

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

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().background(Palette.bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text, fontSize = 20.sp, color = Palette.text)
            if (action != null) Row { Button(onClick = onAction) { Text(action) } }
        }
    }
}

