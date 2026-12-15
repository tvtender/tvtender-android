package app.tvtender.tv.ui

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
    Box(modifier.clip(shape).border(1.dp, Palette.border, shape).padding(2.dp), contentAlignment = Alignment.Center) {
        if (ch.logo != null) AsyncImage(ch.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        else Text(ch.name.take(3).uppercase(), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Palette.muted, maxLines = 1)
    }
}
