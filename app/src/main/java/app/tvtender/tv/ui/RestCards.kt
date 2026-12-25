package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.tvtender.tv.data.Rest

/** "Still watching?", or the sleep timer about to end. Any button keeps playing; without one the picture stops. */
@Composable
fun RestCard(ask: Rest.Step.Ask, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.width(380.dp).shadow(16.dp, shape).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape).padding(20.dp),
    ) {
        Text(if (ask.sleepTimer) "Sleep timer" else "Still watching?", fontSize = 21.sp, color = Palette.text)
        Spacer(Modifier.height(6.dp))
        Text("Press any button to keep watching.", fontSize = 16.sp, color = Palette.text)
        Spacer(Modifier.height(6.dp))
        val s = ask.secondsLeft
        Text(if (s >= 60) "Stops in ${s / 60}:${"%02d".format(s % 60)}" else "Stops in $s s", fontSize = 14.sp, color = Palette.muted)
    }
}

/** Nothing plays: after the sleep timer or an unanswered "Still watching?". The TV may now go to sleep by itself. */
@Composable
fun RestScreen(sleepTimer: Boolean, onWatch: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler(onBack = onWatch)
    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus)
            .onKeyEvent {
                val mine = it.key != Key.Back && it.key != Key.VolumeUp && it.key != Key.VolumeDown && it.key != Key.VolumeMute
                if (mine && it.type == KeyEventType.KeyUp) onWatch() // on the key-up, so the player doesn't get half a press
                mine
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (sleepTimer) "The sleep timer stopped the TV" else "Stopped, because nobody pressed a button for a while", fontSize = 20.sp, color = Palette.muted)
            Text("Press OK to keep watching", fontSize = 16.sp, color = Palette.dim)
        }
    }
}
