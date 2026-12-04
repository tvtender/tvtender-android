package app.tvtender.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.tvtender.tv.data.Demo
import app.tvtender.tv.ui.ChannelsScreen
import app.tvtender.tv.ui.FoundServer
import app.tvtender.tv.ui.SetupScreen
import app.tvtender.tv.ui.TvTenderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Until pairing talks to a server: `adb shell am start -n app.tvtender.tv/.MainActivity --es screen channels`
        // shows the channel screen with demo data, anything else the pairing screen.
        val screen = intent.getStringExtra("screen")
        setContent {
            TvTenderTheme {
                when (screen) {
                    "channels" -> ChannelsScreen(Demo.categories, Demo.channels)
                    "setup-found" -> SetupScreen(scanning = false, found = listOf(FoundServer("192.168.1.10:3100", "0.8.2")))
                    "setup-typed" -> SetupScreen(scanning = false, found = emptyList(), initialInput = "tv.example.com K7QF-2M9", focusInput = true)
                    "setup-error" -> SetupScreen(
                        scanning = false, found = emptyList(), initialInput = "tv.example.com K7QF-2M9Y",
                        error = "That code didn't work. Check it, or ask for a new one: codes work once and for 7 days.",
                    )
                    else -> SetupScreen(scanning = true, found = emptyList())
                }
            }
        }
    }
}
