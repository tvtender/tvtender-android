package app.tvtender.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.tvtender.tv.data.Channel
import app.tvtender.tv.data.Programme
import java.util.Date

/** A button on the cards below. Not focusable: the screen behind keeps the keys and says which is [on]. */
@Composable
private fun CardButton(label: String, icon: ImageVector?, on: Boolean, small: Boolean = false) {
    Row(
        Modifier.height(if (small) 38.dp else 44.dp).clip(RoundedCornerShape(3.dp))
            .background(if (on) Palette.highlight else Palette.panel2).padding(horizontal = if (small) 16.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (on) Palette.onHighlight else Palette.text, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = if (small) 14.sp else 16.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, color = if (on) Palette.onHighlight else Palette.text, maxLines = 1)
    }
}

@Composable
private fun ChannelLine(ch: Channel, size: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(ch, Modifier.size(width = (size * 2.6f).dp, height = (size * 1.55f).dp))
        Spacer(Modifier.width(10.dp))
        if (!app.tvtender.tv.data.GuideLook.hideNumbers) {
            Text("${ch.number}", fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
            Spacer(Modifier.width(8.dp))
        }
        Text(ch.name, fontSize = size.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A programme that hasn't started yet, over the dimmed guide: [pick] 0 is Remind me (or Cancel reminder
 * when [reminded]), 1 is Watch the channel now.
 */
@Composable
fun ProgramDetails(ch: Channel, p: Programme, now: Long, reminded: Boolean, pick: Int, timeFormat: java.text.DateFormat) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(6.dp)
        Column(Modifier.width(560.dp).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape).padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 24.dp)) {
            ChannelLine(ch, 15)
            Spacer(Modifier.height(14.dp))
            Text(p.title, fontSize = 28.sp, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 32.sp)
            Spacer(Modifier.height(8.dp))
            val day = if (android.text.format.DateUtils.isToday(p.startMs)) "Today" else android.text.format.DateFormat.format("EEE, MMM d", Date(p.startMs)).toString()
            Text(
                buildAnnotatedString {
                    append("$day · ${timeFormat.format(Date(p.startMs))} – ${timeFormat.format(Date(p.endMs))} · starts in ${minutesText(p.startMs - now)}")
                    if (reminded) withStyle(SpanStyle(color = Palette.amber)) { append(" · reminder set") }
                },
                fontSize = 15.sp, color = Palette.muted,
            )
            if (p.description.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(p.description, fontSize = 15.sp, lineHeight = 22.sp, color = Palette.muted, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (reminded) CardButton("Cancel reminder", Icons.Outlined.NotificationsOff, pick == 0)
                else CardButton("Remind me", Icons.Outlined.Notifications, pick == 0)
                CardButton("Watch ${ch.name} now", Icons.Filled.LiveTv, pick == 1)
            }
            Spacer(Modifier.height(18.dp))
            Text("Back to close", fontSize = 12.sp, color = Palette.dim)
        }
    }
}

/** "Reminder set for 3:00 PM", bottom right for a few seconds. */
@Composable
fun ReminderNote(title: String, channelName: String, startMs: Long, timeFormat: java.text.DateFormat, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier.widthIn(max = 380.dp).clip(shape).background(Palette.panel2).border(1.dp, Palette.border, shape).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = Palette.amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text("Reminder set for ${timeFormat.format(Date(startMs))}", fontSize = 14.sp, color = Palette.text, maxLines = 1)
            Text("$title · $channelName", fontSize = 12.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A reminded programme is about to start: switch to it? [pick] 0 is Watch now, 1 is stay ([stayLabel]).
 * It only asks; nothing changes until OK.
 */
@Composable
fun ReminderPopup(ch: Channel, title: String, startMs: Long, now: Long, stayLabel: String, pick: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.width(380.dp).shadow(16.dp, shape).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape)
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = Palette.amber, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(9.dp))
            val label = when {
                now < startMs -> "Starts in ${minutesText(startMs - now)}"
                now < startMs + 2 * 60_000 -> "Starting now"
                else -> "On now"
            }
            Text(label, fontSize = 14.sp, color = Palette.amber)
        }
        Spacer(Modifier.height(9.dp))
        Text(title, fontSize = 21.sp, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 25.sp)
        Spacer(Modifier.height(7.dp))
        ChannelLine(ch, 14)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardButton("Watch now", null, pick == 0, small = true)
            CardButton(stayLabel, null, pick == 1, small = true)
        }
    }
}

internal fun minutesText(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(1) // the same as the guide's "Starts in"
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}
