package app.tvtender.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.tvtender.tv.R

/** A TV Tender server found on the home network. */
data class FoundServer(val address: String, val version: String)

/**
 * First start. Left: what to do. Right: TV Tender servers found on this network (if any) and one field for
 * "address code" exactly as the admin's text message has it, e.g. "tv.example.com K7QF-2M9X".
 */
@Composable
fun SetupScreen(
    scanning: Boolean,
    found: List<FoundServer>,
    initialInput: String = "",
    error: String? = null,
    focusInput: Boolean = false,
    onConnect: (String) -> Unit = {},
) {
    var input by remember { mutableStateOf(initialInput) }
    val inputFocus = remember { FocusRequester() }
    LaunchedEffect(focusInput) { if (focusInput) inputFocus.requestFocus() }

    // Everything sits in the top half: the TV keyboard covers the bottom half while typing.
    Column(Modifier.fillMaxSize().background(Palette.bg).padding(horizontal = 96.dp, vertical = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_launcher_fg), contentDescription = null, modifier = Modifier.size(64.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Set up this TV", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                Text(
                    "Type the server address and setup code from the person who runs TV Tender for you, e.g. tv.example.com K7QF-2M9X",
                    fontSize = 16.sp, color = Palette.muted,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Column(Modifier.weight(1f)) {
                // Servers on this network
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = Palette.muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            scanning -> "Looking for TV Tender on your network…"
                            found.isEmpty() -> "No TV Tender server found on this network"
                            else -> "Found on your network"
                        },
                        fontSize = 15.sp, color = Palette.muted,
                    )
                }
                Spacer(Modifier.height(10.dp))
                found.forEach { s ->
                    ListItem(
                        selected = input.startsWith(s.address),
                        onClick = { input = "${s.address} " ; inputFocus.requestFocus() },
                        leadingContent = { Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(22.dp)) },
                        headlineContent = { Text("TV Tender at ${s.address}", fontSize = 17.sp) },
                        supportingContent = { Text("version ${s.version} · use this server", fontSize = 13.sp) },
                        colors = ListItemDefaults.colors(
                            containerColor = Palette.panel,
                            focusedContainerColor = Palette.accent,
                            focusedContentColor = Palette.text,
                            selectedContainerColor = Palette.panel2,
                        ),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                Spacer(Modifier.height(20.dp))
                Text("Server address and setup code", fontSize = 15.sp, color = Palette.muted)
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 22.sp, fontFamily = FontFamily.Monospace, color = Palette.text),
                    cursorBrush = SolidColor(Palette.accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(inputFocus),
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(Palette.panel, RoundedCornerShape(10.dp))
                                .border(2.dp, if (error != null) Palette.amber else Palette.accent, RoundedCornerShape(10.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            if (input.isEmpty()) Text("tv.example.com K7QF-2M9X", fontSize = 22.sp, fontFamily = FontFamily.Monospace, color = Palette.border)
                            inner()
                        }
                    },
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, fontSize = 15.sp, color = Palette.amber)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onConnect(input) },
                    colors = ButtonDefaults.colors(containerColor = Palette.brand, contentColor = Palette.text, focusedContainerColor = Palette.accent),
                ) { Text("Connect", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
