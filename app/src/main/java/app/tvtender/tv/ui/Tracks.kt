package app.tvtender.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import java.util.Locale

/**
 * Audio and subtitle choices for the channel playing: one per track the box can play. [group] is null for
 * "Off" (subtitles only).
 */
data class TrackChoice(val label: String, val group: Tracks.Group?, val index: Int, val selected: Boolean)

/** The player's tracks, updated when a channel's tracks become known or change. */
@Composable
fun rememberTracks(player: Player): Tracks {
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val l = object : Player.Listener { override fun onTracksChanged(t: Tracks) { tracks = t } }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    return tracks
}

fun audioChoices(tracks: Tracks): List<TrackChoice> = choices(tracks, C.TRACK_TYPE_AUDIO)

/** "Off" first, then each subtitle track. Off is chosen when no subtitle track is showing. */
fun subtitleChoices(tracks: Tracks): List<TrackChoice> {
    val subs = choices(tracks, C.TRACK_TYPE_TEXT)
    if (subs.isEmpty()) return emptyList()
    return listOf(TrackChoice("Off", null, -1, subs.none { it.selected })) + subs
}

private fun choices(tracks: Tracks, type: Int): List<TrackChoice> {
    val out = mutableListOf<TrackChoice>()
    for (g in tracks.groups) {
        if (g.type != type) continue
        for (i in 0 until g.length) {
            if (!g.isTrackSupported(i)) continue
            out += TrackChoice(name(g.getTrackFormat(i), type), g, i, g.isTrackSelected(i))
        }
    }
    // Two tracks with the same name (say "English" in stereo and in 5.1): add what tells them apart.
    return out.mapIndexed { n, c ->
        if (out.count { it.label == c.label } < 2) c
        else c.copy(label = c.label + (extra(c.group!!.getTrackFormat(c.index), type) ?: " ${n + 1}"))
    }
}

private fun name(f: Format, type: Int): String {
    f.label?.takeIf { it.isNotBlank() }?.let { return it }
    val lang = f.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
        ?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()).replaceFirstChar(Char::titlecase) }
    return lang ?: if (type == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitles"
}

private fun extra(f: Format, type: Int): String? = when {
    type == C.TRACK_TYPE_AUDIO && f.channelCount == 2 -> " (stereo)"
    type == C.TRACK_TYPE_AUDIO && f.channelCount == 6 -> " (5.1)"
    type == C.TRACK_TYPE_AUDIO && f.channelCount > 0 -> " (${f.channelCount} channels)"
    else -> null
}

/**
 * Plays [choice]. The language is kept as the preference too, so the next channel picks the same language when it
 * has it; subtitles Off stays off from channel to channel.
 */
fun choose(player: Player, type: Int, choice: TrackChoice) {
    val p = player.trackSelectionParameters.buildUpon()
    val g = choice.group
    if (g == null) {
        p.clearOverridesOfType(type).setTrackTypeDisabled(type, true)
    } else {
        val lang = g.getTrackFormat(choice.index).language
        p.setTrackTypeDisabled(type, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, choice.index))
        if (type == C.TRACK_TYPE_AUDIO) p.setPreferredAudioLanguage(lang) else p.setPreferredTextLanguage(lang)
    }
    player.trackSelectionParameters = p.build()
}
