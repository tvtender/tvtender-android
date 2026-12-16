package app.tvtender.tv.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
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
)

/** What get_vod_info adds: the plot and the rest of the details page. */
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
)

/**
 * Films from TV Tender's player_api (the same requests TiviMate and Smarters make). TV Tender only answers
 * with the categories the admin shows for this TV, and nothing at all when films are off for it.
 * Lists are kept for the app's run, so going back to a category doesn't load it again.
 */
class FilmLibrary(private val login: SavedLogin) {
    private val lists = ConcurrentHashMap<String, List<Film>>()
    private val infos = ConcurrentHashMap<Int, FilmInfo>()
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

    /** The film categories this TV may see; empty when films are off for it. */
    suspend fun loadCategories(): List<Category> = withContext(Dispatchers.IO) {
        categories?.let { return@withContext it }
        val list = (get("get_vod_categories") as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["category_id"].str() ?: return@mapNotNull null
            Category(id, o["category_name"].str().orEmpty(), 0)
        }
        categories = list
        list
    }

    fun cached(categoryId: String): List<Film>? = lists[categoryId]

    /**
     * One category's films. Read as a stream, keeping only what the screens need: a provider's category can
     * hold tens of thousands of films, and the whole answer never has to sit in memory.
     */
    suspend fun films(categoryId: String): List<Film> = withContext(Dispatchers.IO) {
        lists[categoryId]?.let { return@withContext it }
        val out = ArrayList<Film>()
        http.newCall(Request.Builder().url(url("get_vod_streams", mapOf("category_id" to categoryId))).build()).execute().use { res ->
            if (res.code == 401 || res.code == 403) throw LoginRefused()
            if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
            val body = res.body ?: return@use
            JsonReader(body.charStream()).use { r ->
                if (r.peek() != JsonToken.BEGIN_ARRAY) return@use // {} or an error: no films
                r.beginArray()
                while (r.hasNext()) {
                    if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                    readFilm(r, categoryId)?.let(out::add)
                }
                r.endArray()
            }
        }
        lists[categoryId] = out
        out
    }

    private fun readFilm(r: JsonReader, categoryId: String): Film? {
        var id: Int? = null
        var name = ""
        var poster: String? = null
        var rating: String? = null
        var year: String? = null
        var ext = "mp4"
        r.beginObject()
        while (r.hasNext()) {
            val key = r.nextName()
            val v = r.scalar()
            when (key) {
                "stream_id" -> id = v?.toDoubleOrNull()?.toInt()
                "name" -> name = v.orEmpty()
                "stream_icon" -> poster = v?.takeIf { it.startsWith("http") }
                "rating" -> rating = v
                "year" -> year = v
                "container_extension" -> if (!v.isNullOrBlank()) ext = v
            }
        }
        r.endObject()
        return id?.let { Film(it, name.trim(), poster, rating.cleanRating(), year?.takeIf { it.isNotBlank() } ?: yearIn(name), ext, categoryId) }
    }

    /** The details page's information, or null when the server has none (a hidden or removed film). */
    suspend fun info(film: Film): FilmInfo? = withContext(Dispatchers.IO) {
        infos[film.id]?.let { return@withContext it }
        val o = get("get_vod_info", mapOf("vod_id" to film.id.toString())) as? JsonObject ?: return@withContext null
        val i = o["info"] as? JsonObject ?: return@withContext null
        val backdrop = when (val b = i["backdrop_path"]) {
            is JsonArray -> b.firstOrNull().str()
            else -> b.str()
        }?.takeIf { it.startsWith("http") }
        val info = FilmInfo(
            plot = (i["plot"].str() ?: i["description"].str()).orEmpty().trim(),
            genre = i["genre"].str().orEmpty(),
            director = i["director"].str().orEmpty(),
            cast = (i["cast"].str() ?: i["actors"].str()).orEmpty(),
            durationSecs = i["duration_secs"].str()?.toDoubleOrNull()?.toInt() ?: durationOf(i["duration"].str()),
            backdrop = backdrop,
            poster = (i["movie_image"].str() ?: i["cover_big"].str())?.takeIf { it.startsWith("http") },
            year = (i["releasedate"].str() ?: i["release_date"].str())?.take(4)?.takeIf { it.all(Char::isDigit) && it.length == 4 },
            rating = i["rating"].str().cleanRating(),
        )
        infos[film.id] = info
        info
    }

    /** Where the player opens a film; TV Tender redirects it to the provider. */
    fun url(film: Film): String = "${login.server}/movie/${login.username}/${login.password}/${film.id}.${film.ext}"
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

private val YEAR = Regex("""\((\d{4})\)\s*$""")
private fun yearIn(name: String): String? = YEAR.find(name)?.groupValues?.get(1)

/** "01:52:30" or "112 min" → seconds. */
private fun durationOf(s: String?): Int {
    if (s == null) return 0
    val parts = s.split(":").mapNotNull { it.trim().toIntOrNull() }
    if (parts.size == 3) return parts[0] * 3600 + parts[1] * 60 + parts[2]
    return Regex("""(\d+)\s*min""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.times(60) ?: 0
}

/** How far into a film this TV got. */
@Serializable
data class FilmProgress(val film: Film, val positionMs: Long, val durationMs: Long, val at: Long)

/**
 * Resume points and watched films, on this TV, per login. A film counts as watched near its end; then its
 * resume point goes, and it leaves Continue watching.
 */
class FilmProgressStore(context: Context, username: String) {
    private val prefs = context.getSharedPreferences("films-$username", Context.MODE_PRIVATE)

    private fun all(): Map<Int, FilmProgress> =
        prefs.getString("progress", null)?.let { s ->
            runCatching { json.decodeFromString<List<FilmProgress>>(s) }.getOrNull()?.associateBy { it.film.id }
        } ?: emptyMap()

    fun get(id: Int): FilmProgress? = all()[id]

    val watched: Set<Int> get() = prefs.getStringSet("watched", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()

    /** Newest first. */
    fun continueWatching(): List<FilmProgress> = all().values.sortedByDescending { it.at }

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
