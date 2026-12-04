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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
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
import app.tvtender.tv.data.FAVOURITES
import app.tvtender.tv.data.NowNext
import app.tvtender.tv.data.Programme
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/**
 * Categories on the left, channels in the middle, what's on for the focused channel on the right.
 * OK plays, holding OK adds or removes a favourite. Opens on [startChannel] when given.
 */
@Composable
fun ChannelsScreen(
    categories: List<Category>,
    channels: List<Channel>,
    favourites: Set<Int> = emptySet(),
    guide: (Channel) -> NowNext? = { null },
    onWantGuide: (Channel) -> Unit = {},
    startCategory: String? = null,
    startChannel: Int? = null,
    onToggleFavourite: (Channel) -> Unit = {},
    onPlay: (channel: Channel, list: List<Channel>, category: String) -> Unit = { _, _, _ -> },
    onGuide: (Channel?) -> Unit = {},
) {
    val isFav = { ch: Channel -> ch.favourite || ch.id in favourites }
    val inCategory = { cat: String?, ch: Channel -> if (cat == FAVOURITES) isFav(ch) else ch.categoryId == cat }
    var category by remember {
        mutableStateOf(startCategory?.takeIf { s -> categories.any { it.id == s } } ?: categories.firstOrNull()?.id)
    }
    val shown = channels.filter { inCategory(category, it) }
    var focused by remember { mutableStateOf(shown.firstOrNull { it.id == startChannel } ?: shown.firstOrNull()) }
    val startIndex = remember { shown.indexOfFirst { it.id == startChannel }.coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex - 2).coerceAtLeast(0))
    val startFocus = remember { FocusRequester() }
    val startId = remember { shown.getOrNull(startIndex)?.id }
    LaunchedEffect(Unit) { runCatching { startFocus.requestFocus() } }
    // Progress bars follow the clock.
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }
    val nowNext = { ch: Channel -> guide(ch) ?: if (ch.now != null || ch.next != null) NowNext(ch.now, ch.next, 0) else null }

    Row(
        Modifier.fillMaxSize()
            .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown && (it.key == Key.Guide || it.key == Key.Menu)) { onGuide(focused); true } else false }
            .background(Palette.bg).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // Categories
        Column(Modifier.width(220.dp).fillMaxHeight()) {
            Text("TV Tender", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.text, modifier = Modifier.padding(start = 12.dp, bottom = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(categories, key = { it.id }) { c ->
                    ListItem(
                        selected = c.id == category,
                        onClick = { category = c.id },
                        modifier = Modifier.onFocusChanged { if (it.isFocused) category = c.id },
                        leadingContent = if (c.id == FAVOURITES) {
                            { Icon(Icons.Filled.Star, contentDescription = null, tint = Palette.amber, modifier = Modifier.size(16.dp)) }
                        } else null,
                        headlineContent = { Text(c.name, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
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
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { it.id }) { ch ->
                LaunchedEffect(ch.id) { onWantGuide(ch) }
                val g = nowNext(ch)
                ListItem(
                    selected = false,
                    onClick = { onPlay(ch, shown, category ?: "") },
                    onLongClick = { onToggleFavourite(ch) },
                    modifier = Modifier
                        .then(if (ch.id == startId) Modifier.focusRequester(startFocus) else Modifier)
                        .onFocusChanged { if (it.isFocused) focused = ch },
                    leadingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${ch.number}", fontSize = 16.sp, color = Palette.muted, modifier = Modifier.width(40.dp))
                            Logo(ch, Modifier.size(width = 56.dp, height = 36.dp))
                        }
                    },
                    headlineContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ch.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (isFav(ch)) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Filled.Star, contentDescription = "Favourite", tint = Palette.amber, modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    supportingContent = {
                        g?.now?.let { p ->
                            Column {
                                Text(p.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Progress(p.progressAt(now))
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
            if (shown.isEmpty() && category == FAVOURITES) {
                item { Text("No favourites yet. Hold OK on a channel to add it.", fontSize = 16.sp, color = Palette.muted, modifier = Modifier.padding(16.dp)) }
            }
        }

        // What's on
        Column(
            Modifier.width(360.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Palette.panel).padding(20.dp),
        ) {
            val ch = focused
            if (ch != null) {
                Logo(ch, Modifier.fillMaxWidth().height(120.dp), big = true)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${ch.number}  ${ch.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (isFav(ch)) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.Star, contentDescription = "Favourite", tint = Palette.amber, modifier = Modifier.size(18.dp))
                    }
                }
                val g = nowNext(ch)
                if (g?.now == null && g?.next == null) {
                    Spacer(Modifier.height(14.dp))
                    Text(if (g == null) "Loading the guide…" else "No guide for this channel", fontSize = 15.sp, color = Palette.muted)
                }
                g?.now?.let { p ->
                    Spacer(Modifier.height(14.dp))
                    ProgrammeBlock("NOW", p, Palette.accent, Palette.text)
                    Spacer(Modifier.height(6.dp))
                    Progress(p.progressAt(now))
                    if (p.description.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(p.description, fontSize = 13.sp, color = Palette.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
                g?.next?.let { p ->
                    Spacer(Modifier.height(14.dp))
                    ProgrammeBlock("NEXT", p, Palette.muted, Palette.muted)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (isFav(ch)) "OK to watch  ·  Hold OK to remove from favourites" else "OK to watch  ·  Hold OK to add to favourites",
                    fontSize = 13.sp, color = Palette.muted,
                )
            }
        }
    }
}

@Composable
private fun ProgrammeBlock(label: String, p: Programme, labelColor: Color, titleColor: Color) {
    Text("$label  ${p.start}–${p.end}", fontSize = 12.sp, color = labelColor, fontWeight = FontWeight.Bold)
    Text(p.title, fontSize = 17.sp, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Logo(ch: Channel, modifier: Modifier, big: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(if (big) 8.dp else 6.dp)).background(if (big) Palette.bg else Palette.panel2), contentAlignment = Alignment.Center) {
        if (ch.logo != null) {
            AsyncImage(ch.logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(if (big) 16.dp else 3.dp))
        } else {
            Text(ch.name.take(3).uppercase(), fontSize = if (big) 28.sp else 12.sp, fontWeight = FontWeight.Bold, color = Palette.muted)
        }
    }
}

@Composable
private fun Progress(value: Float) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.border)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().background(Palette.amber))
    }
}
