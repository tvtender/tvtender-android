package app.tvtender.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException

/**
 * The server doesn't accept the login. Not always for good: servers before 0.9.7 also say this while a playlist is
 * paused or after too many wrong passwords from the same home, so the saved login is never thrown away for it.
 */
class LoginRefused : IOException("login refused")

/**
 * TV Tender's player endpoints, the same ones TiviMate and Smarters use: the channel list from
 * player_api.php, and /live/... for video, which TV Tender answers with a redirect to the provider.
 */
class Xtream(private val login: SavedLogin) {
    private fun api(action: String?, extra: Map<String, String> = emptyMap()): JsonElement {
        val url = "${login.server}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", login.username)
            .addQueryParameter("password", login.password)
            .apply { if (action != null) addQueryParameter("action", action) }
            .apply { extra.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()
        http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (res.code == 401 || res.code == 403) throw LoginRefused()
            if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
            return json.parseToJsonElement(res.body?.string().orEmpty())
        }
    }

    /** Categories with their channels, in the order the server gives them. */
    suspend fun load(): Pair<List<Category>, List<Channel>> = withContext(Dispatchers.IO) {
        // The three requests at once rather than one after another: over the internet each one waits on the network.
        val authReq = async { Speed.timed("login check") { api(null) } }
        val catsReq = async { Speed.timed("groups") { api("get_live_categories") } }
        val streamsReq = async { Speed.timed("channels") { api("get_live_streams") } }
        val auth = authReq.await() as? JsonObject
        val ok = (auth?.get("user_info") as? JsonObject)?.get("auth")?.str() == "1"
        if (!ok) throw LoginRefused()
        val cats = (catsReq.await() as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val streams = (streamsReq.await() as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val channels = streams.mapIndexedNotNull { i, s ->
            val id = s["stream_id"]?.str()?.toIntOrNull() ?: return@mapIndexedNotNull null
            Channel(
                id = id,
                number = s["num"]?.str()?.toIntOrNull() ?: (i + 1),
                name = s["name"]?.str().orEmpty(),
                categoryId = s["category_id"]?.str().orEmpty(),
                logo = s["stream_icon"]?.str()?.takeIf { it.startsWith("http") },
                epgId = s["epg_channel_id"]?.str()?.takeIf { it.isNotBlank() },
            )
        }.distinctBy { it.id }
        val counts = channels.groupingBy { it.categoryId }.eachCount()
        val categories = cats.mapNotNull { c ->
            val id = c["category_id"]?.str() ?: return@mapNotNull null
            counts[id]?.let { n -> Category(id, c["category_name"]?.str().orEmpty(), n) }
        }
        categories to channels
    }

    /** The next few programmes on a channel (get_short_epg). */
    suspend fun shortEpg(streamId: Int, limit: Int = 3): List<Listing> = withContext(Dispatchers.IO) {
        val obj = api("get_short_epg", mapOf("stream_id" to streamId.toString(), "limit" to limit.toString())) as? JsonObject
        (obj?.get("epg_listings") as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val start = o["start_timestamp"]?.str()?.toLongOrNull() ?: return@mapNotNull null
            val stop = o["stop_timestamp"]?.str()?.toLongOrNull() ?: return@mapNotNull null
            Listing(b64(o["title"]?.str()), b64(o["description"]?.str()), start * 1000, stop * 1000)
        }
    }

    /** Games and favorite teams for the Sports screen; null when the server is too old to have them. */
    suspend fun sports(teams: List<String>? = null): Sports? = withContext(Dispatchers.IO) {
        Sports.parse(api("get_sports", if (teams.isNullOrEmpty()) emptyMap() else mapOf("teams" to teams.joinToString(","))))
    }

    /** Every team this TV can pick as a favorite, and the household's picks; null when the server is too old. */
    suspend fun sportsTeams(): TeamChoices? = withContext(Dispatchers.IO) { Sports.parseChoices(api("get_sports_teams")) }

    /** Tells TV Tender that a channel won't play, or that things play again (see TroubleReports); servers before 0.9.11 ignore it. */
    suspend fun report(streamId: Int, event: String, reason: String?, sinceSecs: Long) = withContext(Dispatchers.IO) {
        api("report", buildMap {
            put("stream_id", streamId.toString())
            put("event", event)
            if (reason != null) put("reason", reason)
            if (sinceSecs > 0) put("since", sinceSecs.toString())
        })
        Unit
    }

    /** Where the player opens a channel; TV Tender redirects it to the provider. */
    fun streamUrl(channel: Channel): String = "${login.server}/live/${login.username}/${login.password}/${channel.id}.ts"

    private fun JsonElement.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.content
}
