package app.tvtender.tv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * The last channel list this TV got, kept on the TV so the app opens on it at once while a fresh copy
 * loads in the background. One file per login; nothing in it carries the password.
 */
class LineupCache(context: Context, username: String) {
    private val file = File(context.filesDir, "lineup-$username.json")

    suspend fun read(): Pair<List<Category>, List<Channel>>? = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) return@runCatching null
            val s = json.decodeFromString<Stored>(file.readText())
            s.categories.map { Category(it.id, it.name, it.count) } to
                s.channels.map { Channel(it.id, it.number, it.name, it.category, logo = it.logo, epgId = it.epg) }
        }.getOrNull()
    }

    suspend fun write(categories: List<Category>, channels: List<Channel>) = withContext(Dispatchers.IO) {
        runCatching {
            val s = Stored(
                categories.map { StoredCategory(it.id, it.name, it.count) },
                channels.map { StoredChannel(it.id, it.number, it.name, it.categoryId, it.logo, it.epgId) },
            )
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(s))
            tmp.renameTo(file)
        }
    }

    @Serializable private data class Stored(val categories: List<StoredCategory>, val channels: List<StoredChannel>)
    @Serializable private data class StoredCategory(val id: String, val name: String, val count: Int)
    @Serializable private data class StoredChannel(val id: Int, val number: Int, val name: String, val category: String, val logo: String?, val epg: String?)
}
