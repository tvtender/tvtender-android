package app.tvtender.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text

// MOCK screens for films & series (screenshots only, nothing is wired up). Made-up titles; coloured tiles
// stand in for the posters the provider sends.
//   adb shell am start -S -n app.tvtender.tv/.MainActivity --es screen vod-menu | films | film | series | vod-player

private data class MockTitle(val title: String, val year: Int, val minutes: Int, val rating: String, val hue: Int, val progress: Float = 0f)

private val FILMS = listOf(
    MockTitle("The Long Voyage", 2021, 128, "7.4", 205, 0.38f),
    MockTitle("Summer Matinee", 2019, 104, "6.8", 30),
    MockTitle("Night Train", 2023, 97, "7.1", 260),
    MockTitle("The Big Country", 2018, 141, "7.9", 140),
    MockTitle("Harbour Lights", 2022, 112, "6.5", 350),
    MockTitle("Paper Moon Hotel", 2020, 99, "7.0", 50),
    MockTitle("Last Orders", 2024, 118, "7.6", 180),
    MockTitle("Northern Line", 2017, 93, "6.2", 300),
    MockTitle("A Quiet Field", 2021, 106, "7.3", 100),
    MockTitle("The Lighthouse Keeper", 2016, 121, "7.7", 220),
    MockTitle("Second Spring", 2023, 101, "6.9", 10),
    MockTitle("Kingfisher", 2019, 115, "7.2", 160),
)

private val FILM_GROUPS = listOf(
    "Continue watching" to 2, "Recently added" to 40, "Action" to 312, "Comedy" to 268, "Drama" to 540,
    "Family" to 122, "Documentary" to 87, "Classics" to 95, "Thriller" to 201,
)

/** The side menu with Films and Series added (only shown when this TV gets films & series). */
@Composable
fun MockVodMenu() {
    val entries: List<Pair<String, ImageVector>> = listOf(
        "Search" to Icons.Filled.Search, "Live TV" to Icons.Filled.LiveTv, "Favourites" to Icons.Filled.Star,
        "Films" to Icons.Filled.Movie, "Series" to Icons.Filled.VideoLibrary, "Settings" to Icons.Filled.Settings,
    )
    Box(Modifier.fillMaxSize().background(Palette.bg)) {
        MockFilmsBrowse(dimmed = true)
        val shape = RoundedCornerShape(6.dp)
        Column(
            Modifier.offset(x = 4.dp, y = 42.dp).width(252.dp).clip(shape).background(Palette.panel).border(1.dp, Palette.border, shape)
                .padding(vertical = 20.dp),
        ) {
            Text("TV Tender", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Palette.text, modifier = Modifier.padding(start = 14.dp))
            Spacer(Modifier.height(14.dp))
            entries.forEach { (label, icon) ->
                val on = label == "Films"
                Row(
                    Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, Modifier.size(22.dp), tint = when { on -> Palette.onHighlight; label == "Favourites" -> Palette.amber; else -> Palette.muted })
                    Spacer(Modifier.width(16.dp))
                    Text(label, fontSize = 16.sp, color = if (on) Palette.onHighlight else Palette.muted)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Back again to close TV Tender", fontSize = 12.sp, color = Palette.dim, modifier = Modifier.padding(horizontal = 14.dp))
        }
    }
}

/** Films: categories on the left, posters on the right, the focused title's details on top. */
@Composable
fun MockFilmsBrowse(dimmed: Boolean = false) {
    Box(Modifier.fillMaxSize().background(Palette.bg)) {
        Row(Modifier.fillMaxSize()) {
            // Categories, like the guide's groups.
            Column(Modifier.width(260.dp).fillMaxHeight().padding(top = 28.dp)) {
                Text("FILMS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(14.dp))
                FILM_GROUPS.forEachIndexed { i, (name, count) ->
                    val current = i == 2
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (current) Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.accent)) else Spacer(Modifier.width(5.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(name, fontSize = 16.sp, color = if (current) Palette.text else Palette.muted, maxLines = 1, modifier = Modifier.weight(1f))
                        Text("$count", fontSize = 13.sp, color = Palette.dim)
                    }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.border))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 28.dp, top = 24.dp, end = 28.dp)) {
                val f = FILMS[1]
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(f.title, fontSize = 26.sp, color = Palette.text, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Text("${f.year}  ·  ${f.minutes / 60} h ${f.minutes % 60} min  ·  ★ ${f.rating}  ·  Comedy", fontSize = 14.sp, color = Palette.muted)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "A travelling cinema arrives in a seaside town for one last summer, and the projectionist has to decide what to show on closing night.",
                            fontSize = 14.sp, color = Palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Action", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                    Spacer(Modifier.width(10.dp))
                    Text("312 films", fontSize = 13.sp, color = Palette.dim)
                }
                Spacer(Modifier.height(12.dp))
                for (r in 0..1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        for (c in 0..4) {
                            val i = r * 5 + c
                            Poster(FILMS[i], focused = i == 1, width = 116.dp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        if (dimmed) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
    }
}

@Composable
private fun Poster(t: MockTitle, focused: Boolean, width: Dp, caption: Boolean = true) {
    val shape = RoundedCornerShape(3.dp)
    Column(Modifier.width(width)) {
        Box(
            Modifier.width(width).height(width * 1.5f).clip(shape)
                .background(Brush.verticalGradient(listOf(Color.hsv(t.hue.toFloat(), 0.45f, 0.42f), Color.hsv(t.hue.toFloat(), 0.55f, 0.16f))))
                .border(if (focused) 3.dp else 1.dp, if (focused) Palette.highlight else Palette.border, shape),
        ) {
            Text(
                t.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.9f), lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
            if (t.progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.5f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(t.progress).background(Palette.accent))
            }
        }
        if (!caption) return@Column
        Spacer(Modifier.height(6.dp))
        Text(t.title, fontSize = 13.sp, color = if (focused) Palette.text else Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One film: backdrop, poster, details, Resume / Start over. */
@Composable
fun MockFilmDetails() {
    val f = FILMS[0]
    Box(Modifier.fillMaxSize().background(Palette.bg)) {
        Backdrop(f.hue)
        Row(Modifier.fillMaxSize().padding(start = 64.dp, top = 56.dp, end = 64.dp)) {
            Poster(f.copy(progress = 0f), focused = false, width = 220.dp, caption = false)
            Spacer(Modifier.width(40.dp))
            Column(Modifier.weight(1f)) {
                Text(f.title, fontSize = 34.sp, color = Palette.text)
                Spacer(Modifier.height(8.dp))
                Text("${f.year}  ·  2 h 8 min  ·  ★ ${f.rating}  ·  Drama, Adventure", fontSize = 16.sp, color = Palette.muted)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Two brothers who haven't spoken in ten years sail their late father's boat from Lisbon to Cape Town, " +
                        "and find out on the way why he never came home from his last voyage.",
                    fontSize = 16.sp, color = Palette.text.copy(alpha = 0.85f), lineHeight = 24.sp, maxLines = 4, modifier = Modifier.width(640.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text("Director  Ana Ribeiro", fontSize = 14.sp, color = Palette.muted)
                Text("Cast  Tom Hale, Marco Vidal, Ines Costa", fontSize = 14.sp, color = Palette.muted)
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MockButton("Resume from 48:40", Icons.Filled.PlayArrow, focused = true)
                    Spacer(Modifier.width(12.dp))
                    MockButton("Start over", null, focused = false)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(220.dp).height(3.dp).background(Palette.border)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f.progress).background(Palette.accent))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("1 h 19 min left", fontSize = 13.sp, color = Palette.muted)
                }
            }
        }
    }
}

/** The film's colours spread faintly behind the page, fading into the background. */
@Composable
private fun Backdrop(hue: Int) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(listOf(Palette.bg, Palette.bg.copy(alpha = 0.85f), Color.hsv(hue.toFloat(), 0.5f, 0.22f))),
        ),
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Palette.bg), startY = 500f)))
}

@Composable
private fun MockButton(label: String, icon: ImageVector?, focused: Boolean) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        Modifier.height(44.dp).clip(shape).background(if (focused) Palette.highlight else Palette.panel2)
            .border(1.dp, if (focused) Color.Transparent else Palette.border, shape).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(22.dp), tint = onFocus(focused)); Spacer(Modifier.width(8.dp)) }
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = onFocus(focused))
    }
}

private data class MockEpisode(val n: Int, val title: String, val minutes: Int, val watched: Float)

/** One series: details on top, seasons, then the season's episodes. */
@Composable
fun MockSeriesDetails() {
    val episodes = listOf(
        MockEpisode(1, "The Crossing", 52, 1f),
        MockEpisode(2, "Low Tide", 48, 1f),
        MockEpisode(3, "Harbour Master", 50, 0.4f),
        MockEpisode(4, "The Storm Wall", 55, 0f),
        MockEpisode(5, "Lights on the Water", 49, 0f),
        MockEpisode(6, "Homecoming", 58, 0f),
    )
    Box(Modifier.fillMaxSize().background(Palette.bg)) {
        Backdrop(220)
        Column(Modifier.fillMaxSize().padding(start = 64.dp, top = 40.dp, end = 64.dp)) {
            Row {
                Poster(MockTitle("Harbour Town", 2022, 0, "8.1", 220), focused = false, width = 120.dp, caption = false)
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text("Harbour Town", fontSize = 30.sp, color = Palette.text)
                    Spacer(Modifier.height(6.dp))
                    Text("2022  ·  3 seasons  ·  ★ 8.1  ·  Drama", fontSize = 15.sp, color = Palette.muted)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "A small fishing town on the north coast, its harbour master and the families who have run its boats for generations.",
                        fontSize = 15.sp, color = Palette.text.copy(alpha = 0.85f), lineHeight = 22.sp, maxLines = 2, modifier = Modifier.width(680.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    MockButton("Continue S1 E3", Icons.Filled.PlayArrow, focused = false)
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Season 1", "Season 2", "Season 3").forEachIndexed { i, s ->
                    val shape = RoundedCornerShape(2.dp)
                    Box(
                        Modifier.height(36.dp).clip(shape).background(if (i == 0) Palette.panel2 else Color.Transparent)
                            .border(1.dp, if (i == 0) Palette.border else Color.Transparent, shape).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(s, fontSize = 15.sp, color = if (i == 0) Palette.text else Palette.muted) }
                }
            }
            Spacer(Modifier.height(12.dp))
            episodes.forEach { e ->
                val on = e.n == 3
                Row(
                    Modifier.fillMaxWidth().height(if (on) 76.dp else 48.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${e.n}", fontSize = 16.sp, color = if (on) Palette.onHighlightMuted else Palette.dim, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, fontSize = 16.sp, color = onFocus(on))
                        if (on) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "The new harbour master wants the old boats gone by spring, and Jess finds the ledger her father hid.",
                                fontSize = 13.sp, color = Palette.onHighlightMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (e.watched in 0.01f..0.99f) {
                        Box(Modifier.width(80.dp).height(3.dp).background(if (on) Palette.onHighlightMuted.copy(alpha = 0.3f) else Palette.border)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(e.watched).background(Palette.accent))
                        }
                        Spacer(Modifier.width(14.dp))
                    }
                    if (e.watched >= 1f) { Icon(Icons.Filled.CheckCircle, "Watched", Modifier.size(18.dp), tint = Palette.ok); Spacer(Modifier.width(14.dp)) }
                    Text("${e.minutes} min", fontSize = 14.sp, color = if (on) Palette.onHighlightMuted else Palette.muted)
                }
            }
        }
    }
}

/** A film playing, paused: OK pauses, Left/Right seek; the bar shows where you are. */
@Composable
fun MockVodPlayer() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.hsv(205f, 0.5f, 0.45f), Color.hsv(30f, 0.4f, 0.3f)))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)), startY = 450f)))
        Box(Modifier.align(Alignment.Center).size(88.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Pause, "Paused", Modifier.size(48.dp), tint = Color.White)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 56.dp, end = 56.dp, bottom = 40.dp)) {
            Text("The Long Voyage", fontSize = 26.sp, color = Color.White)
            Text("2021  ·  Drama, Adventure", fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.42f).background(Color.White.copy(alpha = 0.4f)))
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.38f).background(Palette.accent))
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Text("48:40", fontSize = 15.sp, color = Color.White)
                Spacer(Modifier.weight(1f))
                Text("◀ ▶ skip 10 s · hold to go faster  ·  OK play  ·  ▼ audio and subtitles", fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.weight(1f))
                Text("−1:19:20", fontSize = 15.sp, color = Color.White)
            }
        }
    }
}
