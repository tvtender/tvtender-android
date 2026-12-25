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
import androidx.compose.foundation.horizontalScroll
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
import app.tvtender.tv.data.Watching
import kotlinx.coroutines.launch

/** Settings' pages, in the order of the list on the left. */
private enum class Category(val label: String) { General("General"), Watching("Watching"), Guide("Guide"), Sports("Sports"), Appearance("Appearance"), About("About") }

/** Settings → Sports: the team list (loaded when the page opens), this TV's own picks and where to keep them. */
class SportsPicker(
    val load: suspend () -> app.tvtender.tv.data.TeamChoices?,
    val mine: List<String>?,
    /** This TV's picks, or null when none are left (the household's are used again). */
    val onChange: (List<String>?) -> Unit,
    /** Opens on this league's teams (from a team card's "Add or change teams"). */
    val startLeague: String? = null,
)

/**
 * Settings: categories down the left, the chosen one's settings on the right (like the guide's groups). Up/Down in
 * the list shows each page as you go; Right or OK goes into it, Left or Back comes back to the list, Back again
 * closes Settings. An update waiting opens on About with its button ready, since that's usually why someone came.
 * [startCategory] ("general", "watching", "guide", "sports", "appearance", "about") opens on that page; Sports shows only with [sports]
 * (a server that has it), and opens straight into its teams.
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
    sports: SportsPicker? = null,
    versions: app.tvtender.tv.data.ServerVersions? = null,
) {
    val cats = Category.entries.filter { it != Category.Sports || sports != null }
    val opensOnAbout = update != null || confirming
    val asked = cats.firstOrNull { it.name.equals(startCategory, ignoreCase = true) }
    var cat by remember { mutableStateOf(asked ?: if (opensOnAbout) Category.About else Category.General) }
    var inPane by remember { mutableStateOf(opensOnAbout || asked == Category.Sports) }
    var confirm by remember { mutableStateOf(confirming) }
    val listFocus = remember { FocusRequester() }
    val paneFocus = remember { FocusRequester() } // the first button of the page showing
    val focusManager = LocalFocusManager.current
    var pickList by remember { mutableStateOf<PickList?>(null) } // a list to choose from, over the page
    LaunchedEffect(inPane, cat, confirm) { runCatching { if (inPane) paneFocus.requestFocus() else listFocus.requestFocus() } }
    BackHandler {
        when {
            confirm -> confirm = false
            // Opened on a page from elsewhere (a team card's menu): Back goes straight back there.
            inPane && asked == null -> inPane = false
            else -> onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize().background(Palette.bg)) {
        Column(
            Modifier.width(300.dp).fillMaxHeight().padding(top = 48.dp, bottom = 24.dp)
                .focusRequester(listFocus)
                .focusProperties { canFocus = !inPane } // one side at a time: Android can't hand focus to the wrong one
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (it.key) {
                        Key.DirectionUp -> { cat = cats[(cats.indexOf(cat) - 1).coerceAtLeast(0)]; true }
                        Key.DirectionDown -> { cat = cats[(cats.indexOf(cat) + 1).coerceAtMost(cats.lastIndex)]; true }
                        Key.DirectionRight, Key.DirectionCenter, Key.Enter -> { inPane = true; true }
                        else -> false
                    }
                }
                .focusable(),
        ) {
            Text("SETTINGS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 28.dp))
            Spacer(Modifier.height(14.dp))
            cats.forEach { c ->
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
                .ignoreOpeningOk() // the OK that opened the page mustn't press its first button
                // Not enterable while the list is in use, so Android's first focus can't land on a page's button.
                .focusProperties { enter = { if (inPane) FocusRequester.Default else FocusRequester.Cancel } }
                .focusGroup()
                // Left moves along a row of choices; from the leftmost one it goes back to the list.
                .onPreviewKeyEvent {
                    if (it.type != KeyEventType.KeyDown || it.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                    if (cat == Category.Sports) return@onPreviewKeyEvent false // its team grid moves itself, and says when to leave
                    if (!focusManager.moveFocus(FocusDirection.Left)) inPane = false
                    true
                }
                .verticalScroll(rememberScrollState()).padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 40.dp),
        ) {
            Text(if (cat == Category.About) "This TV" else cat.label, fontSize = 28.sp, color = Palette.text)
            Spacer(Modifier.height(24.dp))
            when (cat) {
                Category.General -> StartOnBootSection(paneFocus)
                Category.Watching -> WatchingSection(paneFocus) { pickList = it }
                Category.Guide -> GuideNamesSection(paneFocus)
                Category.Sports -> sports?.let { SportsSection(it, paneFocus, inPane) { inPane = false } }
                Category.Appearance -> AppearanceSection(paneFocus)
                Category.About -> AboutSection(tvName, server, version, update, versions, confirm, { confirm = it }, onSetUpAgain, paneFocus)
            }
        }
    }
    pickList?.let { l -> PickListOverlay(l) { pickList = null; runCatching { l.from.requestFocus() } } }
    }
}

/** Something to choose from a list: [from] is the button that opened it, which gets focus back. */
private class PickList(val title: String, val options: List<String>, val selected: Int, val from: FocusRequester, val onPick: (Int) -> Unit)

/** The list over the page, on the right. It has every key itself, so focus can't wander off to the page behind. */
@Composable
private fun PickListOverlay(list: PickList, onClose: () -> Unit) {
    var pick by remember { mutableStateOf(list.selected.coerceAtLeast(0)) }
    var okDown by remember { mutableStateOf(false) } // the OK that opened the list doesn't choose from it
    val focus = remember { FocusRequester() }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState((pick - 4).coerceAtLeast(0))
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(pick) {
        val shown = scroll.layoutInfo.visibleItemsInfo
        val whole = shown.filter { it.offset >= 0 && it.offset + it.size <= scroll.layoutInfo.viewportEndOffset }.map { it.index }
        if (whole.isNotEmpty() && pick !in whole) scroll.scrollToItem(if (pick < whole.first()) pick else pick - whole.size + 1)
    }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier.width(360.dp).fillMaxHeight().background(Palette.panel)
                .onPreviewKeyEvent {
                    if (it.key == Key.DirectionCenter || it.key == Key.Enter || it.key == Key.NumPadEnter) {
                        if (it.type == KeyEventType.KeyDown) { if (it.nativeKeyEvent.repeatCount == 0) okDown = true }
                        else if (okDown) { list.onPick(pick); onClose() }
                        return@onPreviewKeyEvent true
                    }
                    if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (it.key) {
                        Key.DirectionUp -> pick = (pick - 1).coerceAtLeast(0)
                        Key.DirectionDown -> pick = (pick + 1).coerceAtMost(list.options.lastIndex)
                        Key.DirectionLeft -> onClose()
                        Key.DirectionRight -> {}
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .focusRequester(focus).focusable().padding(top = 40.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Text(list.title.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, letterSpacing = 1.sp, modifier = Modifier.padding(start = 14.dp, bottom = 14.dp))
            androidx.compose.foundation.lazy.LazyColumn(state = scroll) {
                items(list.options.size) { i ->
                    val on = i == pick
                    Row(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(2.dp)).background(if (on) Palette.highlight else Color.Transparent).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(list.options[i], fontSize = 16.sp, color = onFocus(on), modifier = Modifier.weight(1f))
                        if (i == list.selected) Text("✓", fontSize = 15.sp, color = if (on) Palette.onHighlight else Palette.accent)
                    }
                }
            }
        }
    }
}

/** A setting's name and what it does, above its buttons. */
@Composable
private fun SettingTitle(title: String, about: String) {
    Text(title, fontSize = 18.sp, color = Palette.text)
    Spacer(Modifier.height(4.dp))
    Text(about, fontSize = 14.sp, color = Palette.muted)
    Spacer(Modifier.height(14.dp))
}

/** Watching: languages, stopping by itself, and matching the TV to the video. */
@Composable
private fun WatchingSection(focus: FocusRequester, onPickList: (PickList) -> Unit) {
    val context = LocalContext.current
    val codes = remember { Watching.languages() }
    val names = remember { codes.map(Watching::languageName) }
    SettingTitle("Audio language", "Used when a channel or movie has it. You can still change it while watching.")
    LanguageButton("Audio language", "As the channel sends it", Watching.audio, codes, names, focus, onPickList) { Watching.setAudio(context, it) }
    Spacer(Modifier.height(36.dp))
    val subtitles = remember { FocusRequester() }
    SettingTitle("Always show subtitles", "On every channel and movie that has them. When off, turn them on while watching.")
    LanguageButton("Always show subtitles", "Off", Watching.subtitles, codes, names, subtitles, onPickList) { Watching.setSubtitles(context, it) }
    Spacer(Modifier.height(36.dp))
    // Read so the time left stays right while this page is open.
    app.tvtender.tv.data.Rest.tick
    val left = app.tvtender.tv.data.Rest.sleepLabel(android.os.SystemClock.elapsedRealtime())
    val timer = remember { FocusRequester() }
    SettingTitle("Sleep timer", "Stops the picture after a while, once. Set it again whenever you want it.")
    ChoiceButton(if (left == "Off") "Off" else "On · $left", false, null, {
        val choices = app.tvtender.tv.data.Rest.SLEEP_CHOICES
        onPickList(PickList("Sleep timer", choices.map(app.tvtender.tv.data.Rest::lengthLabel), if (left == "Off") 0 else -1, timer) {
            app.tvtender.tv.data.Rest.sleepIn(choices[it], android.os.SystemClock.elapsedRealtime())
        })
    }, Modifier.focusRequester(timer), opensList = true)
    Spacer(Modifier.height(36.dp))
    SettingTitle("Ask “Still watching?”", "When nobody has pressed a button for this long. Without an answer it stops, so the TV can go to sleep.")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Watching.ASK_CHOICES.forEach { h -> ChoiceButton(if (h == 0) "Never" else "$h hours", h == Watching.askHours, null, { Watching.setAskHours(context, h) }) }
    }
    Spacer(Modifier.height(36.dp))
    val rates = remember { (context as? android.app.Activity)?.let { screenRates(it).second.size } ?: 0 }
    SettingTitle(
        "Match the frame rate",
        if (rates > 1) "Smoother motion, most of all in movies. The screen goes black for a moment when the TV switches."
        else "Smoother motion on TVs that can switch. This one only has a single frame rate, so it makes no difference here.",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Watching.FrameRate.entries.forEach { r ->
            ChoiceButton(r.label, r == Watching.frameRate, null, {
                Watching.setFrameRate(context, r)
                if (r == Watching.FrameRate.Off) (context as? android.app.Activity)?.let { releaseFrameRate(it, always = true) }
            })
        }
    }
}

/** The chosen language on a button that opens the list; the first entry, [none], is no preference. */
@Composable
private fun LanguageButton(
    title: String, none: String, code: String?, codes: List<String>, names: List<String>, focus: FocusRequester,
    onPickList: (PickList) -> Unit, onPick: (String?) -> Unit,
) = ChoiceButton(code?.let(Watching::languageName) ?: none, false, null, {
    onPickList(PickList(title, listOf(none) + names, codes.indexOf(code) + 1, focus) { onPick(if (it == 0) null else codes[it - 1]) })
}, Modifier.focusRequester(focus), opensList = true)

/** About: what this TV is connected to, an update when there is one, and setting the TV up again (confirmed first). */
@Composable
private fun AboutSection(
    tvName: String,
    server: String,
    version: String,
    update: Updates.Available?,
    versions: app.tvtender.tv.data.ServerVersions?,
    confirm: Boolean,
    setConfirm: (Boolean) -> Unit,
    onSetUpAgain: () -> Unit,
    focus: FocusRequester,
) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Row_("Name", tvName)
        Row_("Server", server + versions?.let { "  ·  TV Tender ${it.version}" }.orEmpty())
        Row_("App version", version)
    }
    val tooOld = versions?.appTooOld(app.tvtender.tv.BuildConfig.VERSION_NAME) == true
    if (!confirm && tooOld) {
        Spacer(Modifier.height(24.dp))
        Text("This app is too old for your TV Tender", fontSize = 18.sp, color = Palette.amber)
        Spacer(Modifier.height(4.dp))
        Text(
            "Some things may not work until it's updated." + if (update == null) " The update shows up here once this TV can reach it." else "",
            fontSize = 14.sp, color = Palette.muted,
        )
    } else if (!confirm && versions?.serverTooOld() == true) {
        // Nothing the viewer can do, so only here, and quietly.
        Spacer(Modifier.height(24.dp))
        Text("Your TV Tender server is older than this app", fontSize = 18.sp, color = Palette.text)
        Spacer(Modifier.height(4.dp))
        Text(
            "TV works as usual, but some newer things in this app need TV Tender ${app.tvtender.tv.data.ServerVersions.SERVER_MIN} or later. The person who runs it can update it.",
            fontSize = 14.sp, color = Palette.muted, modifier = Modifier.widthIn(max = 640.dp),
        )
    }
    if (update != null && !confirm) {
        Spacer(Modifier.height(if (tooOld) 14.dp else 24.dp))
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

/** One option in a row of choices: the chosen one has an accent outline and a tick; [dot] shows a colour. [opensList]: a › instead of choices beside it. */
@Composable
private fun ChoiceButton(label: String, selected: Boolean, dot: Color?, onClick: () -> Unit, modifier: Modifier = Modifier, opensList: Boolean = false) {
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
        if (opensList) { Spacer(Modifier.width(10.dp)); Text("›", fontSize = 17.sp, color = if (focused) Palette.onHighlight else Palette.muted) }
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

private const val TEAM_COLS = 8
/** Your teams shown as chips; the rest as "+2 more". */
private const val CHIPS = 3

/**
 * Sports: this TV's favorite teams. League tabs over a grid of every team's logo; OK picks or unpicks. With no
 * picks of its own the TV uses the household's (Admin → Sports), shown picked here; the first change makes them
 * this TV's own. Keys are handled here (a grid, not Android focus search); Left from the first column leaves.
 */
@Composable
private fun SportsSection(picker: SportsPicker, focus: FocusRequester, active: Boolean, onLeave: () -> Unit) {
    var choices by remember { mutableStateOf<app.tvtender.tv.data.TeamChoices?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val r = runCatching { picker.load() }
        choices = r.getOrNull()
        if (choices == null) failed = if (r.isSuccess) "Picking teams on the TV needs TV Tender 0.9.6 or newer on the server." else "Couldn't load the teams. Try again later."
    }
    var mine by remember { mutableStateOf(picker.mine) }
    var tab by remember { mutableStateOf(0) }
    var started by remember { mutableStateOf(false) }
    var onTabs by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(0) }
    var okDown by remember { mutableStateOf(false) }
    val c = choices
    if (c != null && !started) {
        started = true
        tab = c.leagues.indexOfFirst { it.league == picker.startLeague }.coerceAtLeast(0)
    }
    val picked = mine ?: c?.household.orEmpty()
    val teams = c?.leagues?.getOrNull(tab)?.teams.orEmpty()
    if (pick > teams.lastIndex) pick = teams.lastIndex.coerceAtLeast(0)
    fun toggle(id: String) {
        val next = if (id in picked) picked - id else picked + id
        mine = next.ifEmpty { null }
        picker.onChange(mine)
    }

    Text("Teams get cards on this TV's Sports screen. OK picks or unpicks.", fontSize = 14.sp, color = Palette.muted, maxLines = 1)
    Spacer(Modifier.height(12.dp))
    Column(
        Modifier.fillMaxWidth().focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                if (ok) {
                    if (e.type == KeyEventType.KeyDown) okDown = true
                    else if (e.type == KeyEventType.KeyUp && okDown) {
                        okDown = false
                        if (onTabs) onTabs = false else teams.getOrNull(pick)?.let { toggle(it.id) }
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val tabs = c?.leagues?.size ?: 0
                if (onTabs || teams.isEmpty()) when (e.key) {
                    Key.DirectionLeft -> if (tab > 0) { tab--; pick = 0 } else onLeave()
                    Key.DirectionRight -> if (tab < tabs - 1) { tab++; pick = 0 }
                    Key.DirectionDown -> if (teams.isNotEmpty()) onTabs = false
                    Key.DirectionUp -> {}
                    else -> return@onPreviewKeyEvent false
                } else when (e.key) {
                    Key.DirectionLeft -> if (pick % TEAM_COLS == 0) onLeave() else pick--
                    Key.DirectionRight -> if (pick % TEAM_COLS < TEAM_COLS - 1 && pick < teams.lastIndex) pick++
                    Key.DirectionUp -> if (pick < TEAM_COLS) onTabs = true else pick -= TEAM_COLS
                    Key.DirectionDown -> if (pick / TEAM_COLS < teams.lastIndex / TEAM_COLS) pick = (pick + TEAM_COLS).coerceAtMost(teams.lastIndex)
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .focusable(),
    ) {
        if (c == null) {
            Text(failed ?: "Loading teams…", fontSize = 16.sp, color = Palette.muted)
            return@Column
        }
        // Your teams, in the order picked.
        Row(
            Modifier.fillMaxWidth().height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("YOUR TEAMS", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Palette.muted)
            Spacer(Modifier.width(4.dp))
            if (picked.isEmpty()) Text("None yet", fontSize = 15.sp, color = Palette.dim)
            val known = picked.mapNotNull { id -> c.team(id)?.let { id to it } }
            known.take(CHIPS).forEach { (id, t) ->
                val shape = RoundedCornerShape(17.dp)
                Row(
                    Modifier.height(32.dp).clip(shape).background(Palette.panel2).border(1.dp, Palette.border, shape).padding(start = 7.dp, end = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    coil.compose.AsyncImage(t.logo, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t.short.ifEmpty { t.name }, fontSize = 13.sp, color = Palette.text, maxLines = 1)
                    Spacer(Modifier.width(5.dp))
                    Text(id.substringBefore("|"), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = Palette.muted)
                }
            }
            if (known.size > CHIPS) Text("+${known.size - CHIPS} more", fontSize = 13.sp, color = Palette.muted)
        }
        Spacer(Modifier.height(18.dp))
        // League tabs, each with how many of its teams are picked.
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            c.leagues.forEachIndexed { i, l ->
                val lit = active && onTabs && i == tab
                val shape = RoundedCornerShape(16.dp)
                val count = picked.count { it.startsWith("${l.league}|") }
                Row(
                    Modifier.height(32.dp).clip(shape)
                        .background(if (lit) Palette.highlight else if (i == tab) Palette.panel2 else Color.Transparent)
                        .border(1.dp, if (lit) Color.Transparent else if (i == tab) Palette.muted else Palette.border, shape)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(l.league, fontSize = 14.sp, color = if (lit) Palette.onHighlight else Palette.text)
                    if (count > 0) {
                        Spacer(Modifier.width(7.dp))
                        Box(Modifier.size(15.dp).clip(CircleShape).background(Palette.accent), contentAlignment = Alignment.Center) {
                            Text("$count", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Palette.bg)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(15.dp))
        // The league's teams, 8 across.
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            teams.chunked(TEAM_COLS).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    for (k in 0 until TEAM_COLS) {
                        val i = r * TEAM_COLS + k
                        val t = row.getOrNull(k)
                        Box(Modifier.weight(1f).height(60.dp)) {
                            if (t != null) TeamTile(t, t.id in picked, active && !onTabs && i == pick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamTile(t: app.tvtender.tv.data.TeamChoice, picked: Boolean, focused: Boolean) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier.fillMaxSize().clip(shape)
            .background(if (focused) Palette.highlight else if (picked) Palette.accent.copy(alpha = 0.14f) else Palette.panel)
            .border(if (picked && !focused) 1.5.dp else 1.dp, if (focused) Color.Transparent else if (picked) Palette.accent else Palette.border, shape),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            coil.compose.AsyncImage(t.logo, null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                t.short.ifEmpty { t.name }, fontSize = 10.sp, letterSpacing = 0.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                color = if (focused) Palette.onHighlight else Palette.text, fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal,
            )
        }
        if (picked) Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (focused) Palette.onHighlight else Palette.accent, modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 5.dp))
    }
}
