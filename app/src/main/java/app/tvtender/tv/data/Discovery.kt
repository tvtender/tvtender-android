package app.tvtender.tv.data

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.util.concurrent.TimeUnit

/** A TV Tender server found on the home network (only servers with Settings → TV Tender apps on answer). */
data class FoundServer(val address: String, val version: String)

/**
 * Looks for TV Tender on the TV's own network: asks every address of its /24 for /api/health on TV Tender's
 * port. Only the home network is asked, and only that one URL; nothing else is sent.
 */
object Discovery {
    const val PORT = 3100

    suspend fun scan(context: Context): List<FoundServer> = withContext(Dispatchers.IO) {
        val prefix = localPrefix(context) ?: return@withContext emptyList()
        val quick = http.newBuilder()
            .connectTimeout(700, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .build()
        val gate = Semaphore(48)
        coroutineScope {
            (1..254).map { n ->
                async {
                    gate.withPermit {
                        val address = "$prefix.$n:$PORT"
                        TvTenderServer.health("http://$address", quick)?.let { FoundServer(address, it) }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    /** "192.168.1" for a TV at 192.168.1.23, from the network it is on now. */
    private fun localPrefix(context: Context): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        val ip = props.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress } ?: return null
        return ip.hostAddress?.substringBeforeLast('.')
    }
}
