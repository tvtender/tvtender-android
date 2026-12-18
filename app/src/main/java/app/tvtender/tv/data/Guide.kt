package app.tvtender.tv.data

import android.content.Context
import android.text.format.DateFormat
import android.util.Base64
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Date

/** What's on now and next on one channel; either can be missing. */
data class NowNext(val now: Programme?, val next: Programme?, val fetchedAt: Long)

/**
 * Now and next per channel, asked for only when a channel shows on screen (get_short_epg, two
 * programmes), kept until the current programme ends. A few requests at a time, so scrolling a long
 * list doesn't flood the server.
 */
class GuideCache(private val context: Context, private val xtream: Xtream, private val scope: CoroutineScope) {
    private val entries = mutableStateMapOf<Int, NowNext>()
    private val pending = mutableSetOf<Int>()
    private val gate = Semaphore(4)
    private val timeFormat = DateFormat.getTimeFormat(context)

    operator fun get(channel: Channel): NowNext? = entries[channel.id]

    /** Fetches now/next for [channel] unless what we have is still current. */
    fun want(channel: Channel) {
        val have = entries[channel.id]
        val now = System.currentTimeMillis()
        val fresh = have != null && when (val end = have.now?.endMs) {
            null -> now - have.fetchedAt < 10 * 60_000 // no guide: ask again in 10 minutes
            else -> end > now
        }
        if (fresh || !pending.add(channel.id)) return
        scope.launch {
            try {
                val list = gate.withPermit { xtream.shortEpg(channel.id) }
                val t = System.currentTimeMillis()
                val current = list.firstOrNull { it.startMs <= t && it.endMs > t }
                val next = list.firstOrNull { it.startMs >= (current?.endMs ?: t) }
                entries[channel.id] = NowNext(current?.let(::programme), next?.let(::programme), t)
            } catch (_: Exception) {
                entries[channel.id] = NowNext(null, null, System.currentTimeMillis())
            } finally {
                pending.remove(channel.id)
            }
        }
    }

    private fun programme(l: Listing) =
        Programme(l.title, timeFormat.format(Date(l.startMs)), timeFormat.format(Date(l.endMs)), 0f, l.startMs, l.endMs, l.description)
}

/** One guide entry as player_api.php sends it (title and description base64). */
data class Listing(val title: String, val description: String, val startMs: Long, val endMs: Long)

internal fun b64(s: String?): String =
    if (s.isNullOrEmpty()) "" else runCatching { String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(s)

/** Favourites and the last channel watched, kept on the TV for the login it was set up with. */
class TvPrefs(context: Context, username: String) {
    private val prefs = context.getSharedPreferences("tv-$username", Context.MODE_PRIVATE)

    var favourites: Set<Int>
        get() = prefs.getStringSet("favourites", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
        set(v) = prefs.edit().putStringSet("favourites", v.map { it.toString() }.toSet()).apply()

    var lastChannel: Int?
        get() = prefs.getInt("last", -1).takeIf { it >= 0 }
        set(v) = prefs.edit().putInt("last", v ?: -1).apply()

    /** This TV's own favorite teams ("NHL|det"), in the order picked; null to use the household's. */
    var sportsTeams: List<String>?
        get() = prefs.getString("sports-teams", null)?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
        set(v) = prefs.edit().putString("sports-teams", v?.takeIf { it.isNotEmpty() }?.joinToString(",")).apply()
}
