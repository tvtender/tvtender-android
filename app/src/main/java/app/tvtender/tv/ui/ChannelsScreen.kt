package app.tvtender.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.tvtender.tv.data.Category
import app.tvtender.tv.data.Channel

/** Categories on the left, channels in the middle, what's on for the focused channel on the right. */
@Composable
fun ChannelsScreen(
    categories: List<Category>,
    channels: List<Channel>,
    onPlay: (Channel) -> Unit = {},
) {
    var category by remember { mutableStateOf(categories.firstOrNull()?.id) }
    var focused by remember { mutableStateOf(channels.firstOrNull()) }
    val shown = channels.filter { if (category == "fav") it.favourite else it.categoryId == category }
    val firstChannel = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstChannel.requestFocus() } }

    Row(Modifier.fillMaxSize().background(Palette.bg).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // Categories
        Column(Modifier.width(200.dp).fillMaxHeight()) {
            Text("TV Tender", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.text, modifier = Modifier.padding(start = 12.dp, bottom = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(categories, key = { it.id }) { c ->
                    ListItem(
                        selected = c.id == category,
                        onClick = { category = c.id },
                        modifier = Modifier.onFocusChanged { if (it.isFocused) category = c.id },
                        headlineContent = { Text(c.name, fontSize = 16.sp) },
                        trailingContent = { Text("${c.count}", fontSize = 13.sp, color = Palette.muted) },
                        colors = ListItemDefaults.colors(
                            selectedContainerColor = Palette.panel2,
                            focusedContainerColor = Palette.accent,
                            focusedContentColor = Palette.text,
                        ),
                    )
                }
            }
        }

        // Channels
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { it.id }) { ch ->
                ListItem(
                    selected = false,
                    onClick = { onPlay(ch) },
                    modifier = Modifier
                        .then(if (ch == shown.first()) Modifier.focusRequester(firstChannel) else Modifier)
                        .onFocusChanged { if (it.isFocused) focused = ch },
                    leadingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${ch.number}", fontSize = 16.sp, color = Palette.muted, modifier = Modifier.width(32.dp))
                            Box(
                                Modifier.size(width = 56.dp, height = 36.dp).clip(RoundedCornerShape(6.dp)).background(Palette.panel2),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (ch.logo != null) {
                                    AsyncImage(ch.logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(3.dp))
                                } else {
                                    Text(ch.name.take(3).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.muted)
                                }
                            }
                        }
                    },
                    headlineContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ch.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (ch.favourite) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Filled.Star, contentDescription = "Favourite", tint = Palette.amber, modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    supportingContent = {
                        ch.now?.let { now ->
                            Column {
                                Text(now.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Progress(now.progress)
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = Palette.panel,
                        focusedContainerColor = Palette.panel2,
                        focusedContentColor = Palette.text,
                    ),
                    scale = ListItemDefaults.scale(focusedScale = 1.02f),
                )
            }
        }

        // What's on
        Column(
            Modifier.width(340.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Palette.panel).padding(20.dp),
        ) {
            val ch = focused
            if (ch != null) {
                Box(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(8.dp)).background(Palette.bg),
                    contentAlignment = Alignment.Center,
                ) { Text("Preview", color = Palette.muted, fontSize = 14.sp) }
                Spacer(Modifier.height(16.dp))
                Text("${ch.number}  ${ch.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                ch.now?.let { now ->
                    Spacer(Modifier.height(14.dp))
                    Text("NOW  ${now.start}–${now.end}", fontSize = 12.sp, color = Palette.accent, fontWeight = FontWeight.Bold)
                    Text(now.title, fontSize = 17.sp, color = Palette.text)
                    Spacer(Modifier.height(6.dp))
                    Progress(now.progress)
                }
                ch.next?.let { next ->
                    Spacer(Modifier.height(14.dp))
                    Text("NEXT  ${next.start}–${next.end}", fontSize = 12.sp, color = Palette.muted, fontWeight = FontWeight.Bold)
                    Text(next.title, fontSize = 17.sp, color = Palette.muted)
                }
                Spacer(Modifier.weight(1f))
                Text("OK to watch  ·  Up and Down change channel while watching", fontSize = 13.sp, color = Palette.muted)
            }
        }
    }
}

@Composable
private fun Progress(value: Float) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.border)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().background(Palette.amber))
    }
}
