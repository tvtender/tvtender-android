package app.tvtender.tv.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import coil.compose.AsyncImage

// The app's few controls, in one style: flat, small corners, and one pale highlight for whatever has focus.

/** Text colour on a row or button: dark on the highlight, otherwise [normal]. */
fun onFocus(focused: Boolean, normal: Color = Palette.text) = if (focused) Palette.onHighlight else normal

/**
 * For a panel that opens on an OK key-down: its rows act on the key-up, so letting go of the press that
 * opened it would pick a row straight away. Lets an OK key-up through only after an OK key-down inside (a
 * held OK repeating its key-down doesn't count).
 */
@Composable
fun Modifier.ignoreOpeningOk(): Modifier {
    var down by remember { mutableStateOf(false) }
    return onPreviewKeyEvent {
        val ok = it.key == Key.DirectionCenter || it.key == Key.Enter || it.key == Key.NumPadEnter
        when {
            !ok -> false
            it.type == KeyEventType.KeyDown -> { if (it.nativeKeyEvent.repeatCount == 0) down = true; !down }
            it.type == KeyEventType.KeyUp -> { val mine = down; down = false; !mine }
            else -> false
        }
    }
}

/** OK repeating because it's held down: screens that act on the key-down leave these alone. */
fun KeyEvent.isHeldOk(): Boolean =
    type == KeyEventType.KeyDown && nativeKeyEvent.repeatCount > 0 && (key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter)

/** A focusable row (a list item, a menu entry): pale when focused, OK runs [onClick]. */
@Composable
fun TvRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 48.dp,
    content: @Composable RowScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(2.dp))
            .background(if (focused) Palette.highlight else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content(focused) }
}

/**
 * A button. Unfocused it's a quiet panel; focused it takes the pale highlight, or amber with [warning] (for
 * something that can't be undone, like forgetting the login).
 */
@Composable
fun TvButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, warning: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (!focused) Palette.panel2 else if (warning) Palette.amber else Palette.highlight)
            .border(1.dp, if (focused) Color.Transparent else Palette.border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = onFocus(focused))
    }
}

/** A channel's logo in a thin frame, or the first letters of its name when it has none. */
@Composable
fun ChannelLogo(ch: Channel, modifier: Modifier) {
    val shape = RoundedCornerShape(2.dp)
    // Settings → Appearance → Logo background: a tile behind logos that are hard to see on the dark screen.
    val (tile, frame, letters) = when (app.tvtender.tv.data.AppTheme.logoBackground) {
        app.tvtender.tv.data.AppTheme.LogoBackground.Default -> Triple(Color.Transparent, Palette.border, Palette.muted)
        app.tvtender.tv.data.AppTheme.LogoBackground.Light -> Triple(LOGO_LIGHT, LOGO_LIGHT, Color(0xFF4C5C6D))
        app.tvtender.tv.data.AppTheme.LogoBackground.Dark -> Triple(Color.Black, Palette.border, Palette.muted)
    }
    Box(modifier.clip(shape).background(tile).border(1.dp, frame, shape).padding(2.dp), contentAlignment = Alignment.Center) {
        // A logo that won't load: the name's first letters, and it's left alone for a while.
        var broken by remember(ch.logo) { mutableStateOf(BrokenLogos.has(ch.logo)) }
        if (ch.logo != null && !broken) AsyncImage(ch.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(), onError = { BrokenLogos.add(ch.logo); broken = true })
        else Text(logoLetters(ch.name), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = letters, maxLines = 1)
    }
}

/** Logos that failed to load, and when: asked for again after a few minutes, not every time their row comes by. */
private object BrokenLogos {
    private const val AGAIN_MS = 5 * 60_000L
    private val at = HashMap<String, Long>()
    fun add(url: String) { at[url] = SystemClock.elapsedRealtime() }
    fun has(url: String?) = at[url]?.let { SystemClock.elapsedRealtime() - it < AGAIN_MS } == true
}

/** Up to three letters for a channel without a logo: "US: HBO Zone HD" is HBO, not "US:". */
internal fun logoLetters(name: String): String {
    val own = name.substringAfter(':', name).trim().ifEmpty { name.trim() }
    return own.filter { it.isLetterOrDigit() || it == '&' }.take(3).uppercase().ifEmpty { own.take(3).uppercase() }
}

/** Light logo tiles: a soft off-white rather than pure white, so a row of them doesn't glare. */
private val LOGO_LIGHT = Color(0xFFDDE3EA)
