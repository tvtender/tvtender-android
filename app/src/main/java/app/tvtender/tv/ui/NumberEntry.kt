package app.tvtender.tv.ui

import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import kotlinx.coroutines.delay

private const val WAIT_MS = 1500L // after the last digit, then it jumps
private const val MISS_MS = 1500L // how long "No channel 123" stays
private const val MAX_DIGITS = 5

/**
 * Typing a channel number on the remote's number keys, as on any TV: the digits show in a box with the
 * channel's name, and 1.5 s after the last one (or on OK) it goes there. Back cancels.
 */
@Stable
class NumberEntry internal constructor(private val find: (Int) -> Channel?, private val go: (Channel) -> Unit) {
    var digits by mutableStateOf("")
        private set
    /** The number was finished but no channel has it. */
    var missed by mutableStateOf(false)
        private set
    internal var typed by mutableIntStateOf(0)
    val active get() = digits.isNotEmpty()
    val match: Channel? get() = digits.toIntOrNull()?.let(find)

    /** Call first from the screen's key handler; true when the key was a digit or belongs to the entry. */
    fun onKey(e: KeyEvent): Boolean {
        val d = digit(e.nativeKeyEvent.keyCode)
        if (d != null) {
            if (e.type == KeyEventType.KeyDown) {
                if (missed) { digits = ""; missed = false }
                if (digits.length < MAX_DIGITS) digits += d
                typed++
            }
            return true
        }
        if (!active) return false
        return when (e.key) {
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (e.type == KeyEventType.KeyUp) finish(); true }
            Key.Back -> { if (e.type == KeyEventType.KeyUp) cancel(); true }
            else -> { cancel(); false } // any other key: drop the number and let the key do its usual thing
        }
    }

    internal fun finish() {
        if (missed || !active) return
        val ch = match
        if (ch != null) { digits = ""; go(ch) } else { missed = true; typed++ }
    }

    internal fun cancel() { digits = ""; missed = false }

    private fun digit(code: Int): Char? = when (code) {
        in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9 -> '0' + (code - AndroidKey.KEYCODE_0)
        in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9 -> '0' + (code - AndroidKey.KEYCODE_NUMPAD_0)
        else -> null
    }
}

/** [channels] are all the channels a number can reach; [onGo] gets the one typed. */
@Composable
fun rememberNumberEntry(channels: List<Channel>, onGo: (Channel) -> Unit): NumberEntry {
    val all by rememberUpdatedState(channels)
    val go by rememberUpdatedState(onGo)
    val entry = remember { NumberEntry({ n -> all.firstOrNull { it.number == n } }, { go(it) }) }
    LaunchedEffect(entry.typed) {
        if (!entry.active) return@LaunchedEffect
        if (entry.missed) { delay(MISS_MS); entry.cancel() } else { delay(WAIT_MS); entry.finish() }
    }
    return entry
}

/** A slim tag at the top right while a number is typed: "7  World News 24". */
@Composable
fun NumberBox(entry: NumberEntry, modifier: Modifier = Modifier) {
    if (!entry.active) return
    val shape = RoundedCornerShape(4.dp)
    val ch = entry.match
    Row(
        modifier.widthIn(max = 360.dp).background(Palette.panel, shape).border(1.dp, Palette.border, shape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(entry.digits, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = if (entry.missed) Palette.amber else Palette.text)
        Spacer(Modifier.width(12.dp))
        Text(
            when { ch != null -> ch.name; entry.missed -> "No channel"; else -> "…" },
            fontSize = 15.sp, color = if (entry.missed) Palette.amber else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
