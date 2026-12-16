package app.tvtender.tv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Settings → Appearance: the background, text size, logo background and accent colour. Compose state, read by the Palette, so a change shows
 * on every screen at once. [load] runs when the app starts.
 */
object AppTheme {
    enum class Background(val label: String) { Dark("Dark"), Black("Black") }

    /** Accent colours, all bright enough to read on the dark backgrounds. Amber stays for warnings and favourites. */
    enum class Accent(val label: String, val color: Color) {
        Blue("Blue", Color(0xFF479EF5)),
        Green("Green", Color(0xFF3FC48C)),
        Purple("Purple", Color(0xFFA78BFA)),
        Pink("Pink", Color(0xFFF472B6)),
    }

    /** Text size across the app. Large is for viewing from further away; layouts are sized to fit it. */
    enum class TextSize(val label: String, val scale: Float) { Normal("Normal", 1f), Large("Large", 1.15f) }

    /** Behind channel logos: none (Default), a pale tile for dark logos, or a black tile for pale ones. */
    enum class LogoBackground(val label: String) { Default("Default"), Light("Light"), Dark("Dark") }

    private const val BACKGROUND = "theme_background"
    private const val LOGO_BACKGROUND = "theme_logo_background"
    private const val TEXT_SIZE = "theme_text_size"
    private const val ACCENT = "theme_accent"
    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var background by mutableStateOf(Background.Dark)
        private set
    var accent by mutableStateOf(Accent.Blue)
        private set
    var textSize by mutableStateOf(TextSize.Normal)
        private set
    var logoBackground by mutableStateOf(LogoBackground.Default)
        private set

    fun load(context: Context) {
        val p = prefs(context)
        background = Background.entries.firstOrNull { it.name == p.getString(BACKGROUND, null) } ?: Background.Dark
        accent = Accent.entries.firstOrNull { it.name == p.getString(ACCENT, null) } ?: Accent.Blue
        textSize = TextSize.entries.firstOrNull { it.name == p.getString(TEXT_SIZE, null) } ?: TextSize.Normal
        logoBackground = LogoBackground.entries.firstOrNull { it.name == p.getString(LOGO_BACKGROUND, null) } ?: LogoBackground.Default
    }

    fun setBackground(context: Context, b: Background) {
        prefs(context).edit().putString(BACKGROUND, b.name).apply()
        background = b
    }

    fun setAccent(context: Context, a: Accent) {
        prefs(context).edit().putString(ACCENT, a.name).apply()
        accent = a
    }

    fun setTextSize(context: Context, t: TextSize) {
        prefs(context).edit().putString(TEXT_SIZE, t.name).apply()
        textSize = t
    }

    fun setLogoBackground(context: Context, b: LogoBackground) {
        prefs(context).edit().putString(LOGO_BACKGROUND, b.name).apply()
        logoBackground = b
    }
}
