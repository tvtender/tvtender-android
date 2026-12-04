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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.tvtender.tv.R

/**
 * First start: the TV shows a short code and waits. Whoever runs TV Tender types the code on the People page and
 * picks the person and TV; this screen then moves on by itself. Nothing is typed with the remote.
 */
@Composable
fun PairingScreen(code: String, waitingText: String = "Waiting for approval…") {
    Box(Modifier.fillMaxSize().background(Palette.bg), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(64.dp)) {
            Column(Modifier.width(420.dp)) {
                Image(painterResource(R.drawable.ic_launcher_fg), contentDescription = null, modifier = Modifier.size(96.dp))
                Text("Set up this TV", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                Spacer(Modifier.height(16.dp))
                Step(1, "Ask the person who looks after your TV, or open TV Tender yourself.")
                Step(2, "On the People page, choose + Pair a TV and type the code shown here.")
                Step(3, "That's it. Channels appear on this TV in a few seconds.")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Pairing code", fontSize = 16.sp, color = Palette.muted)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .background(Palette.panel, RoundedCornerShape(16.dp))
                        .border(2.dp, Palette.accent, RoundedCornerShape(16.dp))
                        .padding(horizontal = 40.dp, vertical = 24.dp),
                ) {
                    Text(code, fontSize = 72.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 12.sp, color = Palette.text)
                }
                Spacer(Modifier.height(16.dp))
                Text(waitingText, fontSize = 16.sp, color = Palette.muted)
            }
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).background(Palette.brand, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { Text("$n", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Palette.text) }
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 18.sp, color = Palette.muted, lineHeight = 26.sp)
    }
}
