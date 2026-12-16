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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Text
import app.tvtender.tv.data.GuideLook
import app.tvtender.tv.data.StartOnBoot
import app.tvtender.tv.data.Updates
import kotlinx.coroutines.launch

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
    update: Updates.Available? = null,
) {
    var confirm by remember { mutableStateOf(confirming) }
    val first = remember { FocusRequester() }
    val updateFocus = remember { FocusRequester() }
    val bootFocus = remember { FocusRequester() }
    // An update waiting gets focus first: it's usually why someone opened Settings. Otherwise the top button.
    LaunchedEffect(confirm) {
        runCatching {
            when {
                confirm -> first.requestFocus()
                update != null -> updateFocus.requestFocus()
                else -> bootFocus.requestFocus()
            }
        }
    }
    BackHandler { if (confirm) confirm = false else onBack() }

    // Scrolls: with an update offered it's taller than the screen. Focus moving down brings each button into view.
    Column(Modifier.fillMaxSize().background(Palette.bg).verticalScroll(rememberScrollState()).padding(horizontal = 56.dp, vertical = 40.dp)) {
        Text("SETTINGS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(6.dp))
        Text("This TV", fontSize = 28.sp, color = Palette.text)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Row_("Name", tvName)
            Row_("Server", server)
            Row_("App version", version)
        }
        if (update != null) {
            Spacer(Modifier.height(24.dp))
            UpdateSection(update, updateFocus)
        }
        if (!confirm) {
            Spacer(Modifier.height(24.dp))
            StartOnBootSection(bootFocus)
            Spacer(Modifier.height(36.dp))
            Text("GUIDE", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp)
            Spacer(Modifier.height(12.dp))
            GuideNamesSection()
        }
        Spacer(Modifier.height(28.dp))
        if (!confirm) {
            TvButton("Set up this TV again", { confirm = true }, Modifier.focusRequester(first))
            Spacer(Modifier.height(10.dp))
            Text("For a new server, or a new setup code from the person who runs TV Tender for you.", fontSize = 14.sp, color = Palette.muted)
        } else {
            Text("Set up this TV again?", fontSize = 20.sp, color = Palette.text)
            Spacer(Modifier.height(6.dp))
            Text("This TV forgets its login. You'll need a new setup code to watch again.", fontSize = 15.sp, color = Palette.muted)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton("Cancel", { confirm = false }, Modifier.focusRequester(first))
                TvButton("Forget login and set up again", onSetUpAgain, warning = true)
            }
        }
    }
}

@Composable
private fun Row_(label: String, value: String) {
    Column {
        Row(Modifier.height(48.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(label, fontSize = 16.sp, color = Palette.muted, modifier = Modifier.width(160.dp))
            Text(value, fontSize = 16.sp, color = Palette.text)
        }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.border))
    }
}

/** What happens to an update offered in Settings, step by step. */
private sealed interface UpdateStep {
    data object Offered : UpdateStep
    data object NeedsPermission : UpdateStep
    data class Downloading(val done: Float) : UpdateStep
    data object Installing : UpdateStep
    data class Problem(val message: String) : UpdateStep
}

/**
 * "Version X is available": downloads it and hands it to Android, which asks to confirm. The first time, Android
 * also wants TV Tender allowed to install apps: the button then opens that setting, and coming back carries on.
 */
@Composable
private fun UpdateSection(update: Updates.Available, focus: FocusRequester) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<UpdateStep>(UpdateStep.Offered) }
    val problem by Updates.installProblem.collectAsState()
    LaunchedEffect(problem) { problem?.let { step = UpdateStep.Problem(it); Updates.installProblem.value = null } }
    fun start() {
        if (!Updates.mayInstall(context)) { step = UpdateStep.NeedsPermission; return }
        scope.launch {
            step = UpdateStep.Downloading(0f)
            step = try {
                val apk = Updates.download(context, update.apkUrl) { step = UpdateStep.Downloading(it) }
                Updates.install(context, apk)
                UpdateStep.Installing
            } catch (e: Exception) {
                UpdateStep.Problem("The update couldn't be downloaded. Check the TV's internet connection and try again.")
            }
        }
    }
    // Back from Android's "install apps" setting: carry on if it was allowed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (step == UpdateStep.NeedsPermission && Updates.mayInstall(context)) start() }

    Text("Version ${update.version} is available", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text(
        when (val s = step) {
            UpdateStep.Offered -> "You're on ${app.tvtender.tv.BuildConfig.VERSION_NAME}. Installing takes a minute; the TV asks you to confirm."
            UpdateStep.NeedsPermission -> "First, allow TV Tender to install apps: in the screen that opens, find TV Tender, switch it on, then press Back."
            is UpdateStep.Downloading -> "Downloading… ${(s.done * 100).toInt()}%"
            UpdateStep.Installing -> "Installing. Choose Update on the screen that opens. TV Tender closes while it updates; open it again afterwards."
            is UpdateStep.Problem -> s.message
        },
        fontSize = 14.sp, color = if (step is UpdateStep.Problem) Palette.amber else Palette.muted,
    )
    Spacer(Modifier.height(14.dp))
    // One button that changes its label, so focus never jumps to "Set up this TV again" below.
    val button: Pair<String, () -> Unit> = when (step) {
        UpdateStep.NeedsPermission -> "Open the setting" to { Updates.openInstallSetting(context) }
        is UpdateStep.Downloading -> "Downloading…" to {}
        UpdateStep.Installing -> "Installing…" to {}
        is UpdateStep.Problem -> "Try again" to ::start
        UpdateStep.Offered -> "Install update" to ::start
    }
    TvButton(button.first, button.second, Modifier.focusRequester(focus))
}

/**
 * "Open when the box turns on", off by default. Switching it on the first time also needs Android's "display over
 * other apps" allowed for TV Tender (Android won't let an app open itself at start-up otherwise): the button then
 * opens that setting, and coming back with it allowed switches this on.
 */
@Composable
private fun StartOnBootSection(focus: FocusRequester) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(StartOnBoot.isOn(context) && StartOnBoot.mayOpen(context)) }
    var asking by remember { mutableStateOf(false) }
    fun turnOn() {
        if (!StartOnBoot.mayOpen(context)) { asking = true; return }
        StartOnBoot.set(context, true); on = true; asking = false
    }
    fun turnOff() { StartOnBoot.set(context, false); on = false; asking = false }
    // Back from Android's setting: switch on if it was allowed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (asking && StartOnBoot.mayOpen(context)) turnOn() }

    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text("Open when the TV turns on", fontSize = 18.sp, color = Palette.text)
        Spacer(Modifier.width(12.dp))
        Text(if (on) "ON" else "OFF", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = if (on) Palette.accent else Palette.dim)
    }
    Spacer(Modifier.height(4.dp))
    Text(
        when {
            asking -> "First, allow TV Tender to display over other apps: in the screen that opens, find TV Tender, switch it on, then press Back."
            on -> "When the box starts up, TV Tender opens by itself instead of the home screen."
            else -> "TV Tender can open by itself when the box starts up, instead of the home screen."
        },
        fontSize = 14.sp, color = Palette.muted,
    )
    Spacer(Modifier.height(14.dp))
    val button: Pair<String, () -> Unit> = when {
        asking -> "Open the setting" to { StartOnBoot.openPermissionSetting(context) }
        on -> "Turn off" to ::turnOff
        else -> "Turn on" to ::turnOn
    }
    TvButton(button.first, button.second, Modifier.focusRequester(focus))
}

/** Settings → Guide: channel names on one line (cut short when long) or two smaller lines. */
@Composable
private fun GuideNamesSection() {
    val context = LocalContext.current
    val two = GuideLook.twoLineNames
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text("Channel names", fontSize = 18.sp, color = Palette.text)
        Spacer(Modifier.width(12.dp))
        Text(if (two) "TWO LINES" else "ONE LINE", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Palette.accent)
    }
    Spacer(Modifier.height(4.dp))
    Text(
        if (two) "Long channel names wrap onto a second line, in slightly smaller text."
        else "Long channel names are cut short to fit one line. Two lines shows more of each name.",
        fontSize = 14.sp, color = Palette.muted,
    )
    Spacer(Modifier.height(14.dp))
    TvButton(if (two) "Use one line" else "Use two lines", { GuideLook.setTwoLineNames(context, !two) })
}
