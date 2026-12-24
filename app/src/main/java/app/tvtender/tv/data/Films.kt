package app.tvtender.tv.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** A film as the category list gives it. [ext] is the file type the play address ends with (mkv, mp4…). */
@Serializable
data class Film(
    val id: Int,
    val name: String,
    val poster: String? = null,
    val rating: String? = null,
    val year: String? = null,
    val ext: String = "mp4",
    val categoryId: String = "",
    /** When the provider added it (seconds since 1970), for "Recently added"; 0 when it doesn't say. */
    val added: Long = 0,
    /** What its name said besides: the country and 4K, for the details line ("US  ·  4K"). */
    val note: String? = null,
)

/** A film saved by an earlier version, with its name tidied the way it is now. */
private fun Film.tidied(): Film = Titles.parts(name).let { copy(name = it.name, year = year ?: it.year, note = note ?: it.note) }

/** The orders a category's posters can be shown in. Default is the provider's own order. */
enum class FilmSort(val label: String) {
    Default("Default order"), AZ("A–Z"), Added("Recently added"), Rating("Top rated");

    fun apply(list: List<Film>): List<Film> = when (this) {
        Default -> list
        // Each title's sort name is worked out once: thousands of titles, many comparisons each.
        AZ -> list.map { it to sortName(it.name) }.sortedBy { it.second }.map { it.first }
        Added -> list.sortedByDescending { it.added }
        Rating -> list.sortedByDescending { it.rating?.toDoubleOrNull() ?: -1.0 }
    }

    val next: FilmSort get() = entries[(ordinal + 1) % entries.size]
}

private val ARTICLE = Regex("^(the|a|an)\\s+")

/** "The Holdovers" files under H; leading quotes and dashes don't count. */
private fun sortName(name: String): String = name.trimStart { !it.isLetterOrDigit() }.lowercase().replaceFirst(ARTICLE, "").trimStart { !it.isLetterOrDigit() }

/** What get_vod_info (or get_series_info) adds: the plot and the rest of the details page. */
data class FilmInfo(
    val plot: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val durationSecs: Int = 0,
    val backdrop: String? = null,
    val poster: String? = null,
    val year: String? = null,
    val rating: String? = null,
    /** Series only: how many seasons. */
    val seasons: Int = 0,
)

/** Movies or series: the same screens, different player_api requests and words. */
enum class VodKind(
    val categoriesAction: String,
    val listAction: String,
    val idKey: String,
    val title: String,
    private val noun: String,
    val plural: String,
) {
    Movies("get_vod_categories", "get_vod_streams", "stream_id", "Movies", "movie", "movies"),
    Series("get_series_categories", "get_series", "series_id", "Series", "series", "series");

    fun count(n: Int) = "$n ${if (n == 1) noun else plural}"
}

/** One episode of a series, as get_series_info lists it. */
@Serializable
data class Episode(
    val id: Int,
    val season: Int,
    val number: Int,
    val title: String,
    val ext: String = "mp4",
    val plot: String = "",
    val durationSecs: Int = 0,
    /** A still from the episode, when the provider has one. */
    val image: String? = null,
    /** The day it first aired, "2026-11-14", when the provider says. */
    val aired: String? = null,
)

private val AIRED = Regex("""[12]\d{3}-\d{2}-\d{2}""")

/** A series' details and all its episodes, in order. */
data class SeriesInfo(val info: FilmInfo, val episodes: List<Episode>) {
    val seasons: List<Int> get() = episodes.map { it.season }.distinct()
    fun next(ep: Episode): Episode? {
        val i = episodes.indexOfFirst { it.id == ep.id }
        return if (i < 0) null else episodes.getOrNull(i + 1)
    }
}

/**
 * Films or series from TV Tender's player_api (the same requests TiviMate and Smarters make). TV Tender only
 * answers with the categories the admin shows for this TV, and nothing at all when they're off for it.
 * Lists are kept for the app's run, so going back to a category doesn't load it again.
 */
class FilmLibrary(private val login: SavedLogin, val kind: VodKind = VodKind.Movies, dir: File? = null) {
    private val lists = ConcurrentHashMap<String, List<Film>>()
    private val infos = ConcurrentHashMap<Int, FilmInfo>()
    private val shows = ConcurrentHashMap<Int, SeriesInfo>()
    @Volatile var categories: List<Category>? = null
        private set

    private fun url(action: String, extra: Map<String, String> = emptyMap()) =
        "${login.server}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", login.username)
            .addQueryParameter("password", login.password)
            .addQueryParameter("action", action)
            .apply { extra.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()

    private fun get(action: String, extra: Map<String, String> = emptyMap()): JsonElement =
        http.newCall(Request.Builder().url(url(action, extra)).build()).execute().use { res ->
            if (res.code == 401 || res.code == 403) throw LoginRefused()
            if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
            json.parseToJsonElement(res.body?.string().orEmpty())
        }

    /** The categories this TV may see; empty when films (or series) are off for it. */
    suspend fun loadCategories(again: Boolean = false): List<Category> = withContext(Dispatchers.IO) {
        if (!again) categories?.let { return@withContext it }
        val list = (get(kind.categoriesAction) as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["category_id"].str() ?: return@mapNotNull null
            Category(id, Titles.category(o["category_name"].str().orEmpty()), 0)
        }
        categories = list
        list
    }

    fun cached(categoryId: String): List<Film>? = lists[categoryId]

    /** Categories opened before are asked for again the next time (the server may show others now). */
    fun forgetLists() = lists.clear()

    /**
     * One category's films. Read as a stream, keeping only what the screens need: a provider's category can
     * hold tens of thousands of films, and the whole answer never has to sit in memory.
     */
    suspend fun films(categoryId: String): List<Film> = withContext(Dispatchers.IO) {
        lists[categoryId]?.let { return@withContext it }
        val out = stream(mapOf("category_id" to categoryId), categoryId)
        lists[categoryId] = out
        out
    }

    /** The order the posters are in, kept while the app runs. */
    @Volatile var sort: FilmSort = FilmSort.Default

    @Volatile private var everything: List<Film>? = null
    private val allLock = Mutex()
    /** The whole list as last downloaded, kept on the TV so Search has it at once on the next start. */
    private val allFile = dir?.let { File(it, "titles-${kind.name.lowercase()}-${login.username}.json") }

    /**
     * Every title this TV may see, for Search: the copy kept on the TV when there is one (fresh() replaces it
     * in the background), otherwise one request for the whole list. TV Tender answers it from the categories
     * the admin shows.
     */
    suspend fun all(): List<Film> = withContext(Dispatchers.IO) {
        everything?.let { return@withContext it }
        allLock.withLock {
            everything?.let { return@withLock it }
            val saved = allFile?.takeIf { it.exists() }?.let { f -> runCatching { json.decodeFromString<List<Film>>(f.readText()).map { it.tidied() } }.getOrNull() }
            saved?.also { everything = it } ?: download()
        }
    }

    /**
     * Downloads the whole list again, unless the copy on the TV is under [maxAgeMs] old. Called a little after
     * the app opens, so Search is ready (and up to date) before anyone gets to it.
     */
    suspend fun fresh(maxAgeMs: Long) = withContext(Dispatchers.IO) {
        allLock.withLock {
            val f = allFile
            if (f != null && f.exists() && System.currentTimeMillis() - f.lastModified() < maxAgeMs) {
                if (everything == null) everything = runCatching { json.decodeFromString<List<Film>>(f.readText()).map { it.tidied() } }.getOrNull()
                if (everything != null) return@withLock
            }
            download()
        }
    }

    private fun download(): List<Film> {
        val out = stream(emptyMap(), null)
        everything = out
        allFile?.let { f ->
            runCatching {
                val tmp = File(f.path + ".tmp")
                tmp.writeText(json.encodeToString(out))
                tmp.renameTo(f)
            }
        }
        return out
    }

    private fun stream(extra: Map<String, String>, categoryId: String?): List<Film> {
        val out = ArrayList<Film>()
        val seen = HashSet<Int>() // some providers list a title twice; the posters need each one once
        listHttp.newCall(Request.Builder().url(url(kind.listAction, extra)).build()).execute().use { res ->
            if (res.code == 401 || res.code == 403) throw LoginRefused()
            if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
            val body = res.body ?: return@use
            JsonReader(body.charStream()).use { r ->
                if (r.peek() != JsonToken.BEGIN_ARRAY) return@use // {} or an error: no films
                r.beginArray()
                while (r.hasNext()) {
                    if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                    readFilm(r, categoryId)?.let { if (seen.add(it.id)) out.add(it) }
                }
                r.endArray()
            }
        }
        return out
    }

    private fun readFilm(r: JsonReader, categoryId: String?): Film? {
        var id: Int? = null
        var name = ""
        var poster: String? = null
        var rating: String? = null
        var year: String? = null
        var ext = "mp4"
        var category = categoryId
        var added = 0L
        r.beginObject()
        while (r.hasNext()) {
            val key = r.nextName()
            val v = r.scalar()
            when (key) {
                kind.idKey -> id = v?.toDoubleOrNull()?.toInt()
                "name" -> name = v.orEmpty()
                "stream_icon", "cover" -> if (poster == null) poster = v?.takeIf { it.startsWith("http") }
                "rating" -> rating = v
                "year" -> if (!v.isNullOrBlank()) year = v
                "releaseDate", "release_date" -> if (year == null) year = v?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
                "container_extension" -> if (!v.isNullOrBlank()) ext = v
                "category_id" -> if (category == null) category = v
                "added", "last_modified" -> if (added == 0L) added = v?.toDoubleOrNull()?.toLong() ?: 0L
            }
        }
        r.endObject()
        val t = Titles.parts(name)
        return id?.let { Film(it, t.name, poster, rating.cleanRating(), year?.takeIf { it.isNotBlank() } ?: t.year, ext, category.orEmpty(), added, t.note) }
    }

    /** The details page's information, or null when the server has none (a hidden or removed film). */
    suspend fun info(film: Film): FilmInfo? = withContext(Dispatchers.IO) {
        if (kind == VodKind.Series) return@withContext series(film)?.info
        infos[film.id]?.let { return@withContext it }
        val o = get("get_vod_info", mapOf("vod_id" to film.id.toString())) as? JsonObject ?: return@withContext null
        val i = o["info"] as? JsonObject ?: return@withContext null
        val info = infoOf(i)
        infos[film.id] = info
        info
    }

    fun cachedSeries(id: Int): SeriesInfo? = shows[id]

    /** A series' details and episodes (get_series_info), or null when the server has none. */
    suspend fun series(show: Film): SeriesInfo? = withContext(Dispatchers.IO) {
        shows[show.id]?.let { return@withContext it }
        val o = get("get_series_info", mapOf("series_id" to show.id.toString())) as? JsonObject ?: return@withContext null
        val eps = ArrayList<Episode>()
        fun add(seasonKey: String?, e: JsonElement) {
            val x = e as? JsonObject ?: return
            val id = x["id"].str()?.toDoubleOrNull()?.toInt() ?: return
            val number = x["episode_num"].str()?.toDoubleOrNull()?.toInt() ?: 0
            val ei = x["info"] as? JsonObject
            eps += Episode(
                id = id,
                season = x["season"].str()?.toDoubleOrNull()?.toInt() ?: seasonKey?.toIntOrNull() ?: 1,
                number = number,
                title = episodeTitle(x["title"].str().orEmpty(), number),
                ext = x["container_extension"].str() ?: "mp4",
                plot = (ei?.get("plot").str() ?: ei?.get("overview").str()).orEmpty().trim(),
                durationSecs = ei?.get("duration_secs").str()?.toDoubleOrNull()?.toInt() ?: durationOf(ei?.get("duration").str()),
                image = (ei?.get("movie_image").str() ?: ei?.get("cover_big").str() ?: ei?.get("still_path").str())?.takeIf { it.startsWith("http") },
                aired = listOf("releasedate", "release_date", "air_date").firstNotNullOfOrNull { k -> ei?.get(k).str()?.take(10)?.takeIf { AIRED.matches(it) } },
            )
        }
        // Providers send {"1": [...], "2": [...]} or, now and then, [[...], [...]].
        when (val e = o["episodes"]) {
            is JsonObject -> e.forEach { (k, v) -> (v as? JsonArray)?.forEach { add(k, it) } }
            is JsonArray -> e.forEach { v -> if (v is JsonArray) v.forEach { add(null, it) } else add(null, v) }
            else -> {}
        }
        eps.sortWith(compareBy({ it.season }, { it.number }))
        val info = infoOf(o["info"] as? JsonObject ?: JsonObject(emptyMap())).copy(seasons = eps.map { it.season }.distinct().size)
        SeriesInfo(info, eps.distinctBy { it.id }).also { shows[show.id] = it }
    }

    private fun infoOf(i: JsonObject): FilmInfo {
        val backdrop = when (val b = i["backdrop_path"]) {
            is JsonArray -> b.firstOrNull().str()
            else -> b.str()
        }?.takeIf { it.startsWith("http") }
        return FilmInfo(
            plot = (i["plot"].str() ?: i["description"].str()).orEmpty().trim(),
            genre = i["genre"].str().orEmpty(),
            director = i["director"].str().orEmpty(),
            cast = (i["cast"].str() ?: i["actors"].str()).orEmpty(),
            durationSecs = i["duration_secs"].str()?.toDoubleOrNull()?.toInt() ?: durationOf(i["duration"].str()),
            backdrop = backdrop,
            poster = (i["movie_image"].str() ?: i["cover_big"].str() ?: i["cover"].str())?.takeIf { it.startsWith("http") },
            year = (i["releasedate"].str() ?: i["release_date"].str() ?: i["releaseDate"].str())?.take(4)?.takeIf { it.all(Char::isDigit) && it.length == 4 },
            rating = i["rating"].str().cleanRating(),
        )
    }

    /** Where the player opens a film; TV Tender redirects it to the provider. */
    fun url(film: Film): String = "${login.server}/movie/${login.username}/${login.password}/${film.id}.${film.ext}"

    /** Where the player opens an episode. */
    fun url(ep: Episode): String = "${login.server}/series/${login.username}/${login.password}/${ep.id}.${ep.ext}"
}

private val EPISODE_TAG = Regex("""^.*?\bS\d{1,3}\s*E\d{1,4}\b\s*[-–:|]?\s*""", RegexOption.IGNORE_CASE)

/** "Show - S01E03 - The Storm" → "The Storm"; nothing left → "Episode 3". */
private fun episodeTitle(raw: String, number: Int): String {
    val t = raw.replace(EPISODE_TAG, "").trim()
    return t.ifBlank { "Episode $number" }
}

/** The next value as text (numbers too), or null for null, objects and arrays (skipped). */
private fun JsonReader.scalar(): String? = when (peek()) {
    JsonToken.STRING, JsonToken.NUMBER -> nextString()
    JsonToken.BOOLEAN -> nextBoolean().toString()
    JsonToken.NULL -> { nextNull(); null }
    else -> { skipValue(); null }
}

private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }

/** "7.4", "7", "0" → shown only when there's a real rating. */
private fun String?.cleanRating(): String? {
    val d = this?.toDoubleOrNull() ?: return null
    if (d <= 0.0) return null
    return if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(java.util.Locale.US, d)
}


/** "01:52:30" or "112 min" → seconds. */
private fun durationOf(s: String?): Int {
    if (s == null) return 0
    val parts = s.split(":").mapNotNull { it.trim().toIntOrNull() }
    if (parts.size == 3) return parts[0] * 3600 + parts[1] * 60 + parts[2]
    return Regex("""(\d+)\s*min""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.times(60) ?: 0
}

/**
 * How far into a film this TV got. For a series, [film] is the episode, [series] the series, and a finished
 * episode stays as the series' record (position = length) so its page offers the next one.
 */
@Serializable
data class FilmProgress(
    val film: Film,
    val positionMs: Long,
    val durationMs: Long,
    val at: Long,
    val series: Film? = null,
    val season: Int = 0,
    val episode: Int = 0,
) {
    val finished: Boolean get() = durationMs > 0 && positionMs >= durationMs
}

/** What the posters screen needs from a progress store. */
interface VodShelf {
    /** Continue watching, newest first; for series each entry's [FilmProgress.film] is the series. */
    fun continueWatching(): List<FilmProgress>
    /** Posters that get a tick. */
    val ticked: Set<Int>
}

/**
 * Resume points and watched films, on this TV, per login. A film counts as watched near its end; then its
 * resume point goes, and it leaves Continue watching.
 */
class FilmProgressStore(context: Context, username: String) : VodShelf {
    override val ticked: Set<Int> get() = watched
    private val prefs = context.getSharedPreferences("films-$username", Context.MODE_PRIVATE)

    private fun all(): Map<Int, FilmProgress> =
        prefs.getString("progress", null)?.let { s ->
            runCatching { json.decodeFromString<List<FilmProgress>>(s) }.getOrNull()?.associateBy { it.film.id }
        } ?: emptyMap()

    fun get(id: Int): FilmProgress? = all()[id]

    val watched: Set<Int> get() = prefs.getStringSet("watched", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()

    /** Newest first. */
    // Names saved before titles were tidied are tidied here too.
    override fun continueWatching(): List<FilmProgress> =
        all().values.sortedByDescending { it.at }.map { it.copy(film = it.film.tidied()) }

    fun save(film: Film, positionMs: Long, durationMs: Long) {
        val map = all().toMutableMap()
        val done = durationMs > 0 && positionMs >= durationMs * 0.95
        if (done) {
            map.remove(film.id)
            prefs.edit().putStringSet("watched", (watched + film.id).map { it.toString() }.toSet()).apply()
        } else if (positionMs >= 30_000) {
            map[film.id] = FilmProgress(film, positionMs, durationMs, System.currentTimeMillis())
        }
        // Keep the newest 50: Continue watching is a short list, not a history.
        val keep = map.values.sortedByDescending { it.at }.take(50)
        prefs.edit().putString("progress", json.encodeToString(kotlinx.serialization.builtins.ListSerializer(FilmProgress.serializer()), keep)).apply()
    }

    /** Start over: the resume point goes. */
    fun clear(id: Int) {
        val keep = all().values.filter { it.film.id != id }
        prefs.edit().putString("progress", json.encodeToString(kotlinx.serialization.builtins.ListSerializer(FilmProgress.serializer()), keep)).apply()
    }
}

/**
 * Where this TV got to in each series: one record per series, the last episode played. Plus the episodes
 * watched to the end, for their ticks.
 */
class SeriesProgressStore(context: Context, username: String) : VodShelf {
    private val prefs = context.getSharedPreferences("series-$username", Context.MODE_PRIVATE)
    private val serializer = kotlinx.serialization.builtins.ListSerializer(FilmProgress.serializer())

    private fun all(): List<FilmProgress> =
        prefs.getString("shows", null)?.let { s -> runCatching { json.decodeFromString(serializer, s) }.getOrNull() }.orEmpty()

    fun last(seriesId: Int): FilmProgress? = all().firstOrNull { it.series?.id == seriesId }

    val watched: Set<Int> get() = prefs.getStringSet("watched", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()

    override val ticked: Set<Int> get() = emptySet()

    /** The series, newest first; a part-watched episode's progress shows on the series' poster. */
    override fun continueWatching(): List<FilmProgress> = all().sortedByDescending { it.at }.mapNotNull { p ->
        p.series?.let { s -> p.copy(film = s.tidied(), positionMs = if (p.finished) 0 else p.positionMs) }
    }

    /** Each series' record as saved, newest first: [FilmProgress.film] is the episode, [FilmProgress.series] the series. */
    fun records(): List<FilmProgress> = all().sortedByDescending { it.at }.mapNotNull { p ->
        p.series?.let { s -> p.copy(series = s.tidied()) }
    }

    /** Remove from Continue watching: the series' record goes (its watched episodes keep their ticks). */
    fun remove(seriesId: Int) {
        prefs.edit().putString("shows", json.encodeToString(serializer, all().filter { it.series?.id != seriesId })).apply()
    }

    fun save(show: Film, ep: Episode, positionMs: Long, durationMs: Long, isLast: Boolean) {
        val done = durationMs > 0 && positionMs >= durationMs * 0.95
        if (done) prefs.edit().putStringSet("watched", (watched + ep.id).map { it.toString() }.toSet()).apply()
        val asFilm = Film(ep.id, ep.title, show.poster, null, null, ep.ext, show.id.toString())
        val now = System.currentTimeMillis()
        val mine = when {
            done && isLast -> null // the whole series is watched: it leaves Continue watching
            done -> FilmProgress(asFilm, durationMs, durationMs, now, show, ep.season, ep.number)
            positionMs >= 30_000 -> FilmProgress(asFilm, positionMs, durationMs, now, show, ep.season, ep.number)
            else -> return // a quick look: keep where the series was
        }
        val keep = (listOfNotNull(mine) + all().filter { it.series?.id != show.id }).take(50)
        prefs.edit().putString("shows", json.encodeToString(serializer, keep)).apply()
    }
}
