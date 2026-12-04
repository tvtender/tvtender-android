package app.tvtender.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.tvtender.tv.data.Demo
import app.tvtender.tv.ui.ChannelsScreen
import app.tvtender.tv.ui.PairingScreen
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
                    else -> PairingScreen(code = "K7QF")
                }
            }
        }
    }
}
