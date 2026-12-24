package app.tvtender.tv.data

import android.content.Context
import android.text.format.DateFormat
import android.util.Xml
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The whole guide for this TV's channels, from one download of TV Tender's xmltv.php instead of a
 * request per channel. Kept from 3 hours ago to 36 hours ahead, saved on the TV so it shows at once
 * after a restart, and downloaded again every few hours.
 *
 * Before TV Tender has stored a guide, xmltv.php redirects to the provider's own, which can be very
 * big: it is read as a stream and everything for other channels is skipped.
 */
class FullGuide(private val context: Context, private val login: SavedLogin, private val scope: CoroutineScope) {
    /** Programmes per guide id (a channel's epg_channel_id), in time order. Null until loaded. */
    var byGuideId by mutableStateOf<Map<String, List<Programme>>?>(null)
        private set

    private val file = File(context.filesDir, "guide-${login.username}.json")
    private val timeFormat = DateFormat.getTimeFormat(context)
    private var job: Job? = null
    /** The guide ids the running job reads (this TV's channels). */
    private var ids: Set<String> = emptySet()

    /** All of a channel's programmes; empty while loading or when the channel has no guide. */
    fun programmes(channel: Channel): List<Programme> = channel.epgId?.let { byGuideId?.get(it) }.orEmpty()

    /** Now and next from the full guide, or null until it has loaded. */
    fun nowNext(channel: Channel, nowMs: Long = System.currentTimeMillis()): NowNext? {
        if (byGuideId == null) return null
        val list = programmes(channel)
        val now = list.firstOrNull { it.startMs <= nowMs && it.endMs > nowMs }
        val next = list.firstOrNull { it.startMs >= (now?.endMs ?: nowMs) }
        return NowNext(now, next, nowMs)
    }

    /**
     * Loads the saved guide, then keeps it current while the app runs. [guideIds]: this TV's channels. Called again
     * with a fresh channel list: channels that weren't in the last one get their guide straight away.
     */
    fun start(guideIds: Set<String>) {
        val running = job?.isActive == true
        if (running && ids.containsAll(guideIds)) return
        ids = guideIds
        if (running) job?.cancel()
        job = scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { read() }.getOrNull() }
            if (saved != null) byGuideId = saved.toProgrammes()
            // A guide saved by an older version lacks what this one reads (episode lines, genres): download now.
            var age = saved?.takeIf { it.v >= FORMAT }?.let { System.currentTimeMillis() - it.savedAt } ?: Long.MAX_VALUE
            if (running) age = Long.MAX_VALUE // new channels: the saved guide doesn't have them
            while (isActive) {
                if (age >= REFRESH_MS) {
                    val ok = try { download(guideIds); true } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
                    if (!ok && byGuideId == null) byGuideId = emptyMap() // show the grid without a guide
                    waitCountingSleep(if (ok) REFRESH_MS else RETRY_MS)
                } else {
                    waitCountingSleep(REFRESH_MS - age)
                }
                age = REFRESH_MS
            }
        }
    }

    fun stop() { job?.cancel() }

    private suspend fun download(guideIds: Set<String>) = withContext(Dispatchers.IO) {
        val url = "${login.server}/xmltv.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", login.username)
            .addQueryParameter("password", login.password)
            // TV Tender 0.9.3+: episode lines split out of titles and Live / New marks as flags (others ignore it).
            .addQueryParameter("tidy", "1")
            .build()
        val stored = http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (res.code == 401 || res.code == 403) throw LoginRefused()
            if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
            parse(res.body!!.byteStream(), guideIds) { ensureActive() }
        }
        ensureActive() // replaced by a download for a newer channel list: leave the file to that one
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(stored))
        tmp.renameTo(file)
        byGuideId = stored.toProgrammes()
    }

    /** [check] runs at each programme, to stop a download nobody waits for any more. */
    private fun parse(input: InputStream, guideIds: Set<String>, check: () -> Unit): StoredGuide {
        val now = System.currentTimeMillis()
        val from = now - KEEP_BEHIND_MS
        val to = now + KEEP_AHEAD_MS
        val out = HashMap<String, MutableList<StoredProgramme>>()
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && p.name == "programme") {
                check()
                // The channel first: in a provider's whole guide most aren't this TV's, and reading times is slow.
                val channel = p.getAttributeValue(null, "channel")?.takeIf { it in guideIds }
                val start = channel?.let { xmltvTime(p.getAttributeValue(null, "start")) }
                val stop = channel?.let { xmltvTime(p.getAttributeValue(null, "stop")) }
                if (channel == null || start == null || stop == null || stop <= from || start >= to) {
                    skip(p)
                } else {
                    var title = ""
                    var desc = ""
                    var sub = ""
                    val cats = ArrayList<String>()
                    var flags = 0
                    val depth = p.depth
                    while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
                        if (p.eventType != XmlPullParser.START_TAG) continue
                        when (p.name) {
                            "title" -> if (title.isEmpty()) title = p.nextText().trim() else skip(p)
                            "desc" -> if (desc.isEmpty()) desc = p.nextText().trim() else skip(p)
                            "sub-title" -> if (sub.isEmpty()) sub = p.nextText().trim() else skip(p)
                            "category" -> p.nextText().trim().let { c -> if (c.isNotEmpty() && cats.size < 4 && c !in cats) cats.add(c) }
                            "previously-shown" -> { flags = flags or Programme.RERUN; skip(p) }
                            "new", "premiere" -> { flags = flags or Programme.NEW; skip(p) }
                            "live" -> { flags = flags or Programme.LIVE; skip(p) }
                            else -> skip(p)
                        }
                    }
                    out.getOrPut(channel) { ArrayList() }.add(StoredProgramme(title, desc, start, stop, sub, cats, flags))
                }
            }
            event = p.next()
        }
        return StoredGuide(now, out.mapValues { (_, v) -> v.sortedBy { it.s }.distinctBy { it.s } }, FORMAT)
    }

    /** Skips the element the parser is on, children included. */
    private fun skip(p: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    private fun read(): StoredGuide? = if (file.exists()) json.decodeFromString<StoredGuide>(file.readText()) else null

    private fun StoredGuide.toProgrammes(): Map<String, List<Programme>> = channels.mapValues { (_, list) ->
        list.map { Programme(it.t, timeFormat.format(Date(it.s)), timeFormat.format(Date(it.e)), 0f, it.s, it.e, it.d, it.u, it.c, it.f) }
    }

    companion object {
        /** What the saved guide holds; raise it when parse() reads more. 2: episode lines, genres, flags. 3: tidied guide (tidy=1). */
        private const val FORMAT = 3
        private const val REFRESH_MS = 4 * 60 * 60_000L
        private const val RETRY_MS = 15 * 60_000L
        private const val KEEP_BEHIND_MS = 3 * 60 * 60_000L
        private const val KEEP_AHEAD_MS = 36 * 60 * 60_000L

        /** "20261204190000 +0000"; the offset may be missing (then UTC). */
        internal fun xmltvTime(s: String?): Long? {
            if (s == null || s.length < 14) return null
            val parts = s.trim().split(Regex("\\s+"))
            val fmt = SimpleDateFormat(if (parts.size > 1) "yyyyMMddHHmmss Z" else "yyyyMMddHHmmss", Locale.US)
            if (parts.size == 1) fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
            return runCatching { fmt.parse(if (parts.size > 1) "${parts[0].take(14)} ${parts[1]}" else parts[0].take(14))?.time }.getOrNull()
        }
    }
}

@Serializable
private data class StoredGuide(val savedAt: Long, val channels: Map<String, List<StoredProgramme>>, val v: Int = 1)

@Serializable
private data class StoredProgramme(
    val t: String, val d: String, val s: Long, val e: Long,
    /** Episode title, genres, new/rerun/live flags (missing in guides saved by older versions). */
    val u: String = "", val c: List<String> = emptyList(), val f: Int = 0,
)
