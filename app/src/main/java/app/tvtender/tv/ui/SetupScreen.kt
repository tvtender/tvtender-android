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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import app.tvtender.tv.data.FoundServer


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
    warnAddress: Boolean = false,
    busy: Boolean = false,
    focusCode: Boolean = false,
    onConnect: (address: String, code: String) -> Unit = { _, _ -> },
) {
    var address by remember { mutableStateOf(initialAddress) }
    var code by remember { mutableStateOf(initialCode) }
    val addressFocus = remember { FocusRequester() }
    val codeFocus = remember { FocusRequester() }
    val foundFocus = remember { FocusRequester() }
    // A server found on the network gets focus first: OK on it, then only the code is typed.
    LaunchedEffect(found.isNotEmpty()) { if (found.isNotEmpty() && !focusCode) runCatching { foundFocus.requestFocus() } }
    LaunchedEffect(focusCode) { if (focusCode) codeFocus.requestFocus() }

    Column(Modifier.fillMaxSize().background(Palette.bg).padding(horizontal = 96.dp, vertical = 20.dp)) {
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
        Spacer(Modifier.height(12.dp))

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
                modifier = Modifier.padding(bottom = 6.dp).width(560.dp).then(if (s == found.first()) Modifier.focusRequester(foundFocus) else Modifier),
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Field(
                label = "Server address", value = address, onChange = { address = it.trim() },
                placeholder = "tv.example.com", warn = error != null && warnAddress,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f).focusRequester(addressFocus),
            )
            Field(
                label = "Setup code", value = code, onChange = { code = it.filter(Char::isLetterOrDigit).take(8) }, display = CodeDisplay,
                placeholder = "K7QF-2M9X", warn = error != null && !warnAddress,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onDone = { if (!busy) onConnect(address, code) },
                modifier = Modifier.width(240.dp).focusRequester(codeFocus),
            )
            Button(
                onClick = { if (!busy) onConnect(address, code) },
                colors = ButtonDefaults.colors(containerColor = Palette.brand, contentColor = Palette.text, focusedContainerColor = Palette.accent),
            ) { Text(if (busy) "Connecting…" else "Connect", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error, fontSize = 15.sp, color = Palette.amber)
        }
    }
}

/**
 * Shows a code as typed in capitals with a dash after the fourth character ("k7qf2m9x" shows "K7QF-2M9X").
 * Only the display changes: rewriting the text itself while the TV keyboard is typing mixes up the letters.
 */
private object CodeDisplay : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text.uppercase()
        val shown = if (s.length > 4) s.substring(0, 4) + "-" + s.substring(4) else s
        return TransformedText(AnnotatedString(shown), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset > 4) offset + 1 else offset
            override fun transformedToOriginal(offset: Int) = (if (offset > 4) offset - 1 else offset).coerceAtMost(text.length)
        })
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    warn: Boolean,
    modifier: Modifier,
    keyboard: KeyboardOptions,
    display: VisualTransformation = VisualTransformation.None,
    onDone: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Keeps the cursor where it was, except when the text changes from outside (picked server, dash added): then at the end.
    var edit by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (edit.text == value) edit else TextFieldValue(value, TextRange(value.length))
    Column(modifier) {
        Text(label, fontSize = 15.sp, color = Palette.muted)
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = shown,
            onValueChange = { edit = it; onChange(it.text) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 22.sp, fontFamily = FontFamily.Monospace, color = Palette.text),
            cursorBrush = SolidColor(Palette.accent),
            keyboardOptions = keyboard,
            visualTransformation = display,
            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide(); onDone() }, onNext = { focusManager.moveFocus(FocusDirection.Right) }),
            // On a remote, the arrows move between fields and buttons rather than the text cursor.
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val dir = when (it.key) {
                    Key.DirectionRight -> FocusDirection.Right
                    Key.DirectionLeft -> FocusDirection.Left
                    Key.DirectionUp -> FocusDirection.Up
                    Key.DirectionDown -> FocusDirection.Down
                    else -> null
                } ?: return@onPreviewKeyEvent false
                focusManager.moveFocus(dir)
            },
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
