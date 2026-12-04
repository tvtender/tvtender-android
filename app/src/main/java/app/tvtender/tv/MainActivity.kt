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
import app.tvtender.tv.data.FoundServer
import app.tvtender.tv.data.LoginRefused
import app.tvtender.tv.data.LoginStore
import app.tvtender.tv.data.SetupResult
import app.tvtender.tv.data.TvTenderServer
import app.tvtender.tv.data.Xtream
import app.tvtender.tv.ui.ChannelsScreen
import app.tvtender.tv.ui.Palette
import app.tvtender.tv.ui.PlayerScreen
import app.tvtender.tv.ui.SetupScreen
import app.tvtender.tv.ui.TvTenderTheme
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
                    "setup-found" -> SetupScreen(scanning = false, found = listOf(FoundServer("192.168.1.10:3100", "0.8.2")))
                    "setup-typed" -> SetupScreen(scanning = false, found = emptyList(), initialAddress = "tv.example.com", initialCode = "K7QF-2M9", focusCode = true)
                    "setup-error" -> SetupScreen(
                        scanning = false, found = emptyList(), initialAddress = "tv.example.com", initialCode = "K7QF-2M9Y", focusCode = true,
                        error = BAD_CODE,
                    )
                    else -> App(LoginStore(applicationContext))
                }
            }
        }
    }
}

private const val BAD_CODE = "That code didn't work. Check it, or ask for a new one: codes work once and for 7 days."

private sealed interface Screen {
    data object Setup : Screen
    data object Loading : Screen
    data class Channels(val categories: List<Category>, val channels: List<Channel>) : Screen
    data class Playing(val categories: List<Category>, val channels: List<Channel>, val list: List<Channel>, val channel: Channel) : Screen
    data class Failed(val message: String) : Screen
}

@Composable
private fun App(store: LoginStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var login by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf<Screen>(if (login == null) Screen.Setup else Screen.Loading) }
    var setupError by remember { mutableStateOf<String?>(null) }
    var addressError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf(emptyList<FoundServer>()) }
    var reload by remember { mutableStateOf(0) }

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
            Screen.Channels(cats, chans)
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
                        is SetupResult.Ok -> { store.save(r.login); login = r.login; null }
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
        is Screen.Channels -> ChannelsScreen(s.categories, s.channels, onPlay = { ch ->
            val list = s.channels.filter { it.categoryId == ch.categoryId }
            screen = Screen.Playing(s.categories, s.channels, list, ch)
        })
        is Screen.Playing -> {
            val l = login ?: return
            val x = remember(l) { Xtream(l) }
            PlayerScreen(s.list, s.channel, streamUrl = x::streamUrl, onBack = { screen = Screen.Channels(s.categories, s.channels) })
        }
    }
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

