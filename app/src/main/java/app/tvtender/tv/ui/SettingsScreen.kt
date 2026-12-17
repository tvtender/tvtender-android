package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import app.tvtender.tv.data.AppTheme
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

/** Settings' pages, in the order of the list on the left. */
private enum class Category(val label: String) { General("General"), Guide("Guide"), Appearance("Appearance"), About("About") }

/**
 * Settings: categories down the left, the chosen one's settings on the right (like the guide's groups). Up/Down in
 * the list shows each page as you go; Right or OK goes into it, Left or Back comes back to the list, Back again
 * closes Settings. An update waiting opens on About with its button ready, since that's usually why someone came.
 * [startCategory] ("general", "guide", "appearance", "about") is for screenshots.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class) // focusProperties.enter
@Composable
fun SettingsScreen(
    tvName: String,
    server: String,
    version: String,
    onSetUpAgain: () -> Unit = {},
    onBack: () -> Unit = {},
    confirming: Boolean = false,
    update: Updates.Available? = null,
    startCategory: String? = null,
) {
    val opensOnAbout = update != null || confirming
    var cat by remember {
        mutableStateOf(Category.entries.firstOrNull { it.name.equals(startCategory, ignoreCase = true) } ?: if (opensOnAbout) Category.About else Category.General)
    }
    var inPane by remember { mutableStateOf(opensOnAbout) }
    var confirm by remember { mutableStateOf(confirming) }
    val listFocus = remember { FocusRequester() }
    val paneFocus = remember { FocusRequester() } // the first button of the page showing
    val focusManager = LocalFocusManager.current
    LaunchedEffect(inPane, cat, confirm) { runCatching { if (inPane) paneFocus.requestFocus() else listFocus.requestFocus() } }
    BackHandler {
        when {
            confirm -> confirm = false
            inPane -> inPane = false
            else -> onBack()
        }
    }

    Row(Modifier.fillMaxSize().background(Palette.bg)) {
        Column(
            Modifier.width(300.dp).fillMaxHeight().padding(top = 48.dp, bottom = 24.dp)
                .focusRequester(listFocus)
                .focusProperties { canFocus = !inPane } // one side at a time: Android can't hand focus to the wrong one
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (it.key) {
                        Key.DirectionUp -> { cat = Category.entries[(cat.ordinal - 1).coerceAtLeast(0)]; true }
                        Key.DirectionDown -> { cat = Category.entries[(cat.ordinal + 1).coerceAtMost(Category.entries.lastIndex)]; true }
                        Key.DirectionRight, Key.DirectionCenter, Key.Enter -> { inPane = true; true }
                        else -> false
                    }
                }
                .focusable(),
        ) {
            Text("SETTINGS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 28.dp))
            Spacer(Modifier.height(14.dp))
            Category.entries.forEach { c ->
                val on = c == cat && !inPane
                Row(
                    Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The page showing, while you're in it: a small accent dot, like the guide's current group.
                    if (c == cat && inPane) Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.accent)) else Spacer(Modifier.width(5.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(c.label, fontSize = 17.sp, color = if (on) Palette.onHighlight else Palette.text, modifier = Modifier.weight(1f))
                    if (c == Category.About && update != null) Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.amber))
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.border))
        Column(
            Modifier.weight(1f).fillMaxHeight()
                // Not enterable while the list is in use, so Android's first focus can't land on a page's button.
                .focusProperties { enter = { if (inPane) FocusRequester.Default else FocusRequester.Cancel } }
                .focusGroup()
                // Left moves along a row of choices; from the leftmost one it goes back to the list.
                .onPreviewKeyEvent {
                    if (it.type != KeyEventType.KeyDown || it.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                    if (!focusManager.moveFocus(FocusDirection.Left)) inPane = false
                    true
                }
                .verticalScroll(rememberScrollState()).padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 40.dp),
        ) {
            Text(if (cat == Category.About) "This TV" else cat.label, fontSize = 28.sp, color = Palette.text)
            Spacer(Modifier.height(24.dp))
            when (cat) {
                Category.General -> StartOnBootSection(paneFocus)
                Category.Guide -> GuideNamesSection(paneFocus)
                Category.Appearance -> AppearanceSection(paneFocus)
                Category.About -> AboutSection(tvName, server, version, update, confirm, { confirm = it }, onSetUpAgain, paneFocus)
            }
        }
    }
}

/** About: what this TV is connected to, an update when there is one, and setting the TV up again (confirmed first). */
@Composable
private fun AboutSection(
    tvName: String,
    server: String,
    version: String,
    update: Updates.Available?,
    confirm: Boolean,
    setConfirm: (Boolean) -> Unit,
    onSetUpAgain: () -> Unit,
    focus: FocusRequester,
) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Row_("Name", tvName)
        Row_("Server", server)
        Row_("App version", version)
    }
    if (update != null && !confirm) {
        Spacer(Modifier.height(24.dp))
        UpdateSection(update, focus)
    }
    Spacer(Modifier.height(28.dp))
    if (!confirm) {
        TvButton("Set up this TV again", { setConfirm(true) }, if (update == null) Modifier.focusRequester(focus) else Modifier)
        Spacer(Modifier.height(10.dp))
        Text("For a new server, or a new setup code from the person who runs TV Tender for you.", fontSize = 14.sp, color = Palette.muted)
    } else {
        Text("Set up this TV again?", fontSize = 20.sp, color = Palette.text)
        Spacer(Modifier.height(6.dp))
        Text("This TV forgets its login. You'll need a new setup code to watch again.", fontSize = 15.sp, color = Palette.muted)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton("Cancel", { setConfirm(false) }, Modifier.focusRequester(focus))
            TvButton("Forget login and set up again", onSetUpAgain, warning = true)
        }
    }
}

/** Appearance: dark or black background, text size, logo background and the accent colour. Changes show at once, on every screen. */
@Composable
private fun AppearanceSection(focus: FocusRequester) {
    val context = LocalContext.current
    Text("Background", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("Black suits OLED TVs: the dark parts of the screen switch right off.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTheme.Background.entries.forEachIndexed { i, b ->
            ChoiceButton(b.label, b == AppTheme.background, null, { AppTheme.setBackground(context, b) }, if (i == 0) Modifier.focusRequester(focus) else Modifier)
        }
    }
    Spacer(Modifier.height(36.dp))
    Text("Text size", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("Large makes everything easier to read from across the room.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTheme.TextSize.entries.forEach { t ->
            ChoiceButton(t.label, t == AppTheme.textSize, null, { AppTheme.setTextSize(context, t) })
        }
    }
    Spacer(Modifier.height(36.dp))
    Text("Logo background", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("A light or dark tile behind channel logos, for logos that are hard to see.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTheme.LogoBackground.entries.forEach { b ->
            ChoiceButton(b.label, b == AppTheme.logoBackground, null, { AppTheme.setLogoBackground(context, b) })
        }
    }
    Spacer(Modifier.height(36.dp))
    Text("Accent color", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("Used for the channel playing now, the time line and progress bars.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTheme.Accent.entries.forEach { a ->
            ChoiceButton(a.label, a == AppTheme.accent, a.color, { AppTheme.setAccent(context, a) })
        }
    }
}

/** One option in a row of choices: the chosen one has an accent outline and a tick; [dot] shows a colour. */
@Composable
private fun ChoiceButton(label: String, selected: Boolean, dot: Color?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (focused) Palette.highlight else Palette.panel2)
            .border(if (selected && !focused) 2.dp else 1.dp, if (focused) Color.Transparent else if (selected) Palette.accent else Palette.border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(12.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(10.dp)) }
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (focused) Palette.onHighlight else Palette.text)
        if (selected) { Spacer(Modifier.width(10.dp)); Text("✓", fontSize = 15.sp, color = if (focused) Palette.onHighlight else Palette.accent) }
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
            UpdateStep.NeedsPermission -> "First, allow TV Tender Player to install apps: in the screen that opens, find TV Tender Player, switch it on, then press Back."
            is UpdateStep.Downloading -> "Downloading… ${(s.done * 100).toInt()}%"
            UpdateStep.Installing -> "Installing. Choose Update on the screen that opens. TV Tender Player closes while it updates; open it again afterward."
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
            asking -> "First, allow TV Tender Player to display over other apps: in the screen that opens, find TV Tender Player, switch it on, then press Back."
            on -> "When the box starts up, TV Tender Player opens by itself instead of the home screen."
            else -> "TV Tender Player can open by itself when the box starts up, instead of the home screen."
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

/** Settings → Guide: how channel names fit, whether numbers show, and the order of channels in each group. */
@Composable
private fun GuideNamesSection(focus: FocusRequester) {
    val context = LocalContext.current
    Text("Channel names", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("Two lines shows more of long names, in slightly smaller text.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ChoiceButton("Two lines", GuideLook.twoLineNames, null, { GuideLook.setTwoLineNames(context, true) }, Modifier.focusRequester(focus))
        ChoiceButton("One line", !GuideLook.twoLineNames, null, { GuideLook.setTwoLineNames(context, false) })
    }
    Spacer(Modifier.height(36.dp))
    Text("Channel numbers", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("Hidden numbers leave more room for names. The banner over the video still shows them.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ChoiceButton("Show", !GuideLook.hideNumbers, null, { GuideLook.setHideNumbers(context, false) })
        ChoiceButton("Hide", GuideLook.hideNumbers, null, { GuideLook.setHideNumbers(context, true) })
    }
    Spacer(Modifier.height(36.dp))
    Text("Sort channels", fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text("The order inside each group, in the guide and for Up/Down while watching.", fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ChoiceButton("By number", !GuideLook.sortByName, null, { GuideLook.setSortByName(context, false) })
        ChoiceButton("By name", GuideLook.sortByName, null, { GuideLook.setSortByName(context, true) })
    }
}
