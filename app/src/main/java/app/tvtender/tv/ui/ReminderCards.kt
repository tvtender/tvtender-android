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
            // New / Live / Rerun, only when the guide says so.
            if (programTags(p.flags).isNotEmpty()) {
                Spacer(Modifier.height(15.dp))
                ProgramTags(p.flags)
                Spacer(Modifier.height(9.dp))
            } else {
                Spacer(Modifier.height(14.dp))
            }
            Text(p.title, fontSize = 28.sp, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 32.sp)
            if (p.subTitle.isNotBlank() && p.subTitle != p.title) {
                Spacer(Modifier.height(5.dp))
                Text(p.subTitle, fontSize = 18.sp, color = SUBTITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(9.dp))
            Text(
                buildAnnotatedString {
                    val parts = listOf(
                        dayText(p.startMs),
                        "${timeFormat.format(Date(p.startMs))} – ${timeFormat.format(Date(p.endMs))}",
                        lengthText(p.endMs - p.startMs),
                    ) + listOfNotNull(if (p.startMs > now) "starts in ${minutesText(p.startMs - now)}" else null)
                    parts.forEachIndexed { i, part ->
                        if (i > 0) withStyle(SpanStyle(color = SEPARATOR)) { append("  ·  ") }
                        append(part)
                    }
                    if (reminded) {
                        withStyle(SpanStyle(color = SEPARATOR)) { append("  ·  ") }
                        withStyle(SpanStyle(color = Palette.amber)) { append("reminder set") }
                    }
                },
                fontSize = 15.sp, color = Palette.muted,
            )
            if (p.categories.isNotEmpty()) {
                Spacer(Modifier.height(13.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    p.categories.take(4).forEach { g ->
                        Text(
                            g, fontSize = 13.sp, color = SUBTITLE, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.panel2).border(1.dp, Palette.border, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (p.description.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(p.description, fontSize = 15.sp, lineHeight = 22.sp, color = Palette.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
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

/** Episode lines: a step lighter than muted text. */
internal val SUBTITLE = Color(0xFFC9D1DA)
private val SEPARATOR = Color(0xFF3A434D)
private val LIVE_RED = Color(0xFFFF7A7E)

enum class Tag(val label: String) { New("NEW"), Live("LIVE"), Rerun("RERUN") }

/** The tags a programme's flags call for: New, Live, and Rerun (unless it's also new). */
internal fun programTags(flags: Int): List<Tag> = buildList {
    if (flags and Programme.NEW != 0) add(Tag.New)
    if (flags and Programme.LIVE != 0) add(Tag.Live)
    if (flags and Programme.RERUN != 0 && flags and Programme.NEW == 0) add(Tag.Rerun)
}

/** NEW / LIVE / RERUN chips in a row; nothing when the guide marks none. [only] limits which show. */
@Composable
fun ProgramTags(flags: Int, modifier: Modifier = Modifier, only: Set<Tag>? = null) {
    val tags = programTags(flags).filter { only == null || it in only }
    if (tags.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { tags.forEach { TagChip(it) } }
}

@Composable
private fun TagChip(t: Tag) {
    val shape = RoundedCornerShape(3.dp)
    val base = Modifier.clip(shape)
    val m = when (t) {
        Tag.New -> base.background(Palette.accent.copy(alpha = 0.16f))
        Tag.Live -> base.background(Color(0x2EE5484D))
        Tag.Rerun -> base.border(1.dp, Color(0xFF2C343D), shape)
    }
    Row(m.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (t == Tag.Live) {
            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFF5A5F)))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            t.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
            color = when (t) { Tag.New -> Palette.accent; Tag.Live -> LIVE_RED; Tag.Rerun -> Palette.muted },
        )
    }
}

private fun dayText(ms: Long): String = when {
    android.text.format.DateUtils.isToday(ms) -> "Today"
    android.text.format.DateUtils.isToday(ms - 24 * 60 * 60_000L) -> "Tomorrow"
    else -> android.text.format.DateFormat.format("EEE, MMM d", Date(ms)).toString()
}

/** A programme's length: "30 min", "1 h 2 min", "2 h". */
private fun lengthText(ms: Long): String {
    val m = ((ms + 30_000) / 60_000).coerceAtLeast(1)
    return when { m < 60 -> "$m min"; m % 60 == 0L -> "${m / 60} h"; else -> "${m / 60} h ${m % 60} min" }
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
fun ReminderPopup(ch: Channel, title: String, subTitle: String, flags: Int, startMs: Long, now: Long, stayLabel: String, pick: Int, modifier: Modifier) {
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
        if (subTitle.isNotBlank() && subTitle != title) {
            Spacer(Modifier.height(3.dp))
            Text(subTitle, fontSize = 15.sp, color = SUBTITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, fill = false)) { ChannelLine(ch, 14) }
            ProgramTags(flags, Modifier.padding(start = 12.dp), only = setOf(Tag.Live))
        }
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
