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
import androidx.compose.ui.focus.onFocusChanged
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
 * First start. What to do at the top, TV Tender servers found on this network (if any), then two fields:
 * server address and setup code, as the admin's message gives them. Everything stays in the top half
 * because the TV keyboard covers the bottom half while typing.
 */
@Composable
fun SetupScreen(
    scanning: Boolean,
    found: List<FoundServer>,
    initialAddress: String = "",
    initialCode: String = "",
    error: String? = null,
    focusCode: Boolean = false,
    onConnect: (address: String, code: String) -> Unit = { _, _ -> },
) {
    var address by remember { mutableStateOf(initialAddress) }
    var code by remember { mutableStateOf(initialCode) }
    val addressFocus = remember { FocusRequester() }
    val codeFocus = remember { FocusRequester() }
    LaunchedEffect(focusCode) { if (focusCode) codeFocus.requestFocus() }

    Column(Modifier.fillMaxSize().background(Palette.bg).padding(horizontal = 96.dp, vertical = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_launcher_fg), contentDescription = null, modifier = Modifier.size(64.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Set up this TV", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                Text(
                    "Type the server address and setup code from the person who runs TV Tender for you.",
                    fontSize = 16.sp, color = Palette.muted,
                )
            }
        }
        Spacer(Modifier.height(20.dp))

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
                selected = address == s.address,
                onClick = { address = s.address; codeFocus.requestFocus() },
                leadingContent = { Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(22.dp)) },
                headlineContent = { Text("TV Tender at ${s.address}", fontSize = 17.sp) },
                supportingContent = { Text("version ${s.version} · use this server", fontSize = 13.sp) },
                colors = ListItemDefaults.colors(
                    containerColor = Palette.panel,
                    focusedContainerColor = Palette.accent,
                    focusedContentColor = Palette.text,
                    selectedContainerColor = Palette.panel2,
                ),
                modifier = Modifier.padding(bottom = 6.dp).width(560.dp),
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Field(
                label = "Server address", value = address, onChange = { address = it.trim() },
                placeholder = "tv.example.com", warn = false,
                modifier = Modifier.weight(1f).focusRequester(addressFocus),
            )
            Field(
                label = "Setup code", value = code, onChange = { code = formatCode(it) },
                placeholder = "K7QF-2M9X", warn = error != null,
                modifier = Modifier.width(240.dp).focusRequester(codeFocus),
            )
            Button(
                onClick = { onConnect(address, code) },
                colors = ButtonDefaults.colors(containerColor = Palette.brand, contentColor = Palette.text, focusedContainerColor = Palette.accent),
            ) { Text("Connect", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error, fontSize = 15.sp, color = Palette.amber)
        }
    }
}

/** Upper case, letters and digits only, dash after the fourth: "k7qf2m9x" becomes "K7QF-2M9X". */
private fun formatCode(raw: String): String {
    val chars = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
    return if (chars.length > 4) chars.substring(0, 4) + "-" + chars.substring(4) else chars
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    warn: Boolean,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, fontSize = 15.sp, color = Palette.muted)
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 22.sp, fontFamily = FontFamily.Monospace, color = Palette.text),
            cursorBrush = SolidColor(Palette.accent),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Palette.panel, RoundedCornerShape(10.dp))
                        .border(2.dp, when { warn -> Palette.amber; focused -> Palette.accent; else -> Palette.border }, RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (value.isEmpty()) Text(placeholder, fontSize = 22.sp, fontFamily = FontFamily.Monospace, color = Palette.border)
                    inner()
                }
            },
        )
    }
}
