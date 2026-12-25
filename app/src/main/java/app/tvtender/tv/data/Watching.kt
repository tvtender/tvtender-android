package app.tvtender.tv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import java.util.Locale

/**
 * Settings → Watching. Read as Compose state, so a change counts at once. Everything starts as the app was before
 * these existed: nothing switches, asks or stops unless the viewer chose it. [load] runs when the app starts.
 */
object Watching {
    enum class FrameRate(val label: String) { Off("Off"), Films("Movies and series"), Everything("Everything") }

    private const val FRAME_RATE = "match_frame_rate"
    private const val AUDIO = "audio_language"
    private const val SUBTITLES = "subtitle_language"
    private const val ASK_HOURS = "still_watching_hours"
    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Switches the TV to the video's own number of pictures a second. */
    var frameRate by mutableStateOf(FrameRate.Off)
        private set

    /** Language code ("es") of the sound to play when a channel or title has it; null leaves it to the channel. */
    var audio by mutableStateOf<String?>(null)
        private set

    /** Language code of the subtitles to always show when there are any; null: only when switched on while watching. */
    var subtitles by mutableStateOf<String?>(null)
        private set

    /** Hours without a button press before "Still watching?"; 0 never asks. */
    var askHours by mutableStateOf(0)
        private set

    val ASK_CHOICES = listOf(0, 2, 4, 6)

    fun load(context: Context) {
        val p = prefs(context)
        frameRate = FrameRate.entries.firstOrNull { it.name == p.getString(FRAME_RATE, null) } ?: FrameRate.Off
        audio = p.getString(AUDIO, null)
        subtitles = p.getString(SUBTITLES, null)
        askHours = p.getInt(ASK_HOURS, 0)
    }

    fun setFrameRate(context: Context, v: FrameRate) { prefs(context).edit().putString(FRAME_RATE, v.name).apply(); frameRate = v }
    fun setAudio(context: Context, v: String?) { prefs(context).edit().putString(AUDIO, v).apply(); audio = v }
    fun setSubtitles(context: Context, v: String?) { prefs(context).edit().putString(SUBTITLES, v).apply(); subtitles = v }
    fun setAskHours(context: Context, v: Int) { prefs(context).edit().putInt(ASK_HOURS, v).apply(); askHours = v }

    private val CODES = listOf(
        "ar", "bn", "bg", "zh", "hr", "cs", "da", "nl", "en", "fi", "fr", "de", "el", "he", "hi", "hu", "id", "it", "ja", "ko",
        "no", "fa", "pl", "pt", "pa", "ro", "ru", "sr", "es", "sv", "ta", "te", "th", "tr", "uk", "ur", "vi",
    )

    fun languageName(code: String): String =
        Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar(Char::titlecase)

    /** Codes to choose from: the TV's own language first, the rest by name. */
    fun languages(own: String = Locale.getDefault().language): List<String> {
        val byName = CODES.sortedBy { languageName(it) }
        return if (own in byName) listOf(own) + (byName - own) else byName
    }

    /**
     * Makes [player] prefer the chosen languages. A choice made while watching (see choose in Tracks.kt) counts from
     * then on, until the app starts again or the setting changes.
     */
    fun applyTo(player: Player) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguage(audio)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(subtitles)
            // US channels' closed captions don't say which language they are.
            .setSelectUndeterminedTextLanguage(subtitles != null)
            .build()
    }
}
