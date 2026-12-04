package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

/**
 * What this TV is connected to, and a way to start setup again (with a confirmation step, since it
 * forgets the login). Back closes the confirmation first, then the screen.
 */
@Composable
fun SettingsScreen(
    tvName: String,
    server: String,
    version: String,
    onSetUpAgain: () -> Unit = {},
    onBack: () -> Unit = {},
    confirming: Boolean = false,
) {
    var confirm by remember { mutableStateOf(confirming) }
    val first = remember { FocusRequester() }
    LaunchedEffect(confirm) { runCatching { first.requestFocus() } }
    BackHandler { if (confirm) confirm = false else onBack() }

    Column(Modifier.fillMaxSize().background(Palette.bg).padding(horizontal = 48.dp, vertical = 40.dp)) {
        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Palette.text)
        Spacer(Modifier.height(28.dp))
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.panel).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row_("This TV", tvName)
            Row_("Server", server)
            Row_("App version", version)
        }
        Spacer(Modifier.height(28.dp))
        if (!confirm) {
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.focusRequester(first)) { Text("Set up this TV again") }
            Spacer(Modifier.height(10.dp))
            Text("For a new server, or a new setup code from the person who runs TV Tender for you.", fontSize = 14.sp, color = Palette.muted)
        } else {
            Text("Set up this TV again?", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
            Spacer(Modifier.height(6.dp))
            Text("This TV forgets its login. You'll need a new setup code to watch again.", fontSize = 15.sp, color = Palette.muted)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedButton(onClick = { confirm = false }, modifier = Modifier.focusRequester(first)) { Text("Cancel") }
                Button(
                    onClick = onSetUpAgain,
                    colors = ButtonDefaults.colors(containerColor = Palette.panel2, contentColor = Palette.text, focusedContainerColor = Palette.amber, focusedContentColor = Palette.bg),
                ) { Text("Forget login and set up again") }
            }
        }
    }
}

@Composable
private fun Row_(label: String, value: String) {
    Row {
        Text(label, fontSize = 16.sp, color = Palette.muted, modifier = Modifier.width(160.dp))
        Text(value, fontSize = 16.sp, color = Palette.text)
    }
}
