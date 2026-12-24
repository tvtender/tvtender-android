package app.tvtender.tv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** The player login a setup code was swapped for. Kept on the TV; it is an ordinary TV Tender player login. */
@Serializable
data class SavedLogin(
    val name: String,
    val server: String,
    val username: String,
    val password: String,
)

/** Where the login lives: app-private storage, gone if the app is uninstalled or its data cleared. */
class LoginStore(context: Context) {
    private val prefs = context.getSharedPreferences("login", Context.MODE_PRIVATE)

    fun load(): SavedLogin? = prefs.getString("login", null)?.let { runCatching { json.decodeFromString<SavedLogin>(it) }.getOrNull() }

    fun save(login: SavedLogin) = prefs.edit().putString("login", json.encodeToString(SavedLogin.serializer(), login)).apply()

    fun clear() = prefs.edit().remove("login").apply()
}

internal val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** Sent with every request, so TV Tender's People page shows the app on this TV. */
val USER_AGENT = "TVTender-TV/${app.tvtender.tv.BuildConfig.VERSION_NAME} (Linux; Android ${android.os.Build.VERSION.RELEASE}; ${android.os.Build.MODEL})"

internal val http: OkHttpClient = OkHttpClient.Builder()
    .addInterceptor { it.proceed(it.request().newBuilder().header("User-Agent", USER_AGENT).build()) }
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()

/**
 * For movie and series lists: TV Tender downloads the provider's whole list before it sends the first title,
 * which can take a while on a slow provider. The server gives up after a minute without data from the provider.
 */
internal val listHttp: OkHttpClient = http.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()

sealed interface SetupResult {
    data class Ok(val login: SavedLogin) : SetupResult
    /** Wrong, used, cancelled or expired code. */
    data object BadCode : SetupResult
    /** The server has Settings → TV Tender apps turned off. */
    data object AppsOff : SetupResult
    data object TooManyTries : SetupResult
    /** No TV Tender answered at that address. */
    data object NotFound : SetupResult
}

/** The server's version, and the oldest version of this app it works well with ([playerMin], from 0.9.12 on). */
data class ServerVersions(val version: String, val playerMin: String?) {
    /** This app misses things the server counts on. */
    fun appTooOld(app: String): Boolean = playerMin != null && Updates.versionCode(playerMin) >= 0 && Updates.versionCode(app) < Updates.versionCode(playerMin)

    /** The server misses things this app offers. */
    fun serverTooOld(): Boolean = Updates.versionCode(version) >= 0 && Updates.versionCode(version) < Updates.versionCode(SERVER_MIN)

    companion object {
        /** The oldest server with everything this app uses. Raise it with the app's use of something new. */
        const val SERVER_MIN = "0.9.11"
    }
}

object TvTenderServer {
    /**
     * What the person typed, as addresses to try. A name on the internet ("tv.example.com") is only tried over
     * https, so a hiccup never sends the setup code and login across the internet unprotected. A home address
     * ("192.168.1.10:3100", "mediabox", "nas.local") tries http first, and one with a port ("example.com:3100")
     * https first, then http. A typed http:// or https:// is kept.
     */
    fun candidates(typed: String): List<String> {
        val a = typed.trim().trimEnd('/')
        if (a.isEmpty()) return emptyList()
        if (a.startsWith("http://", true) || a.startsWith("https://", true)) return listOf(a)
        val authority = a.substringBefore('/')
        val host = authority.substringBefore(':').lowercase()
        val home = Regex("""^(\d{1,3}\.){3}\d{1,3}$""").matches(host) || '.' !in host ||
            listOf(".local", ".lan", ".home", ".internal", ".home.arpa").any(host::endsWith)
        return when {
            home -> listOf("http://$a", "https://$a")
            ':' in authority -> listOf("https://$a", "http://$a")
            else -> listOf("https://$a")
        }
    }

    /** Swaps a setup code for this TV's player login. */
    suspend fun setup(typedAddress: String, code: String): SetupResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("code", code) }.toString().toRequestBody("application/json".toMediaType())
        for (base in candidates(typedAddress)) {
            val res = runCatching { http.newCall(Request.Builder().url("$base/api/tv/setup").post(body).build()).execute() }.getOrNull() ?: continue
            res.use {
                val text = it.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return@use
                when {
                    it.code == 200 -> {
                        val s = { k: String -> obj[k]?.jsonPrimitive?.content.orEmpty() }
                        if (s("username").isNotEmpty()) {
                            return@withContext SetupResult.Ok(SavedLogin(s("name"), s("server").ifEmpty { base }.trimEnd('/'), s("username"), s("password")))
                        }
                    }
                    obj["error"]?.jsonPrimitive?.content == "code" -> return@withContext SetupResult.BadCode
                    obj["error"]?.jsonPrimitive?.content == "off" -> return@withContext SetupResult.AppsOff
                    obj["error"]?.jsonPrimitive?.content == "rate" -> return@withContext SetupResult.TooManyTries
                }
            }
        }
        SetupResult.NotFound
    }

    /** What the server says about itself, to tell whether it and this app are too old for each other; null when it doesn't. */
    suspend fun versions(server: String): ServerVersions? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url("$server/api/health").build()).execute().use { res ->
                val obj = json.parseToJsonElement(res.body?.string().orEmpty()) as? JsonObject ?: return@use null
                if (obj["app"]?.jsonPrimitive?.content != "tvtender") return@use null
                ServerVersions(obj["version"]?.jsonPrimitive?.content ?: return@use null, obj["playerMin"]?.jsonPrimitive?.content)
            }
        }.getOrNull()
    }

    /** "TV Tender, version x" if a TV Tender server with TV Tender apps on answers at [base], else null. */
    fun health(base: String, client: OkHttpClient = http): String? = runCatching {
        client.newCall(Request.Builder().url("$base/api/health").build()).execute().use { res ->
            if (!res.isSuccessful) return null
            val obj = json.parseToJsonElement(res.body?.string().orEmpty()) as? JsonObject ?: return null
            if (obj["app"]?.jsonPrimitive?.content != "tvtender") return null
            obj["version"]?.jsonPrimitive?.content ?: "?"
        }
    }.getOrNull()
}

