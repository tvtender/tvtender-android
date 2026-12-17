package app.tvtender.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram

/**
 * Continue watching on the TV's own home screen (Google TV's "Continue watching" row, Android TV's "Play next"):
 * Android's Watch Next list, kept the same as the app's Continue watching. Choosing a title there opens the app
 * straight into the player, with [EXTRA] set to the title's key.
 */
object WatchNext {
    const val EXTRA = "resume"

    /** One title for the row. [next] is a series' next episode, to start from the beginning. */
    data class Entry(
        val key: String,
        val series: Boolean,
        val title: String,
        val poster: String?,
        val episodeTitle: String?,
        val season: Int,
        val episode: Int,
        val next: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val at: Long,
    )

    /** The row holds this many at most, newest first. */
    private const val MAX = 20

    /**
     * Makes the row match [entries]: adds and updates titles, removes the ones that left Continue watching.
     * A title the viewer took off the row stays off until it's watched again. Never throws: boxes without the
     * TV provider (phones, some cheap boxes) just have no row.
     */
    fun sync(context: Context, entries: List<Entry>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val cr = context.contentResolver
            val existing = HashMap<String, WatchNextProgram>()
            cr.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, WatchNextProgram.PROJECTION, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val p = WatchNextProgram.fromCursor(c)
                    val key = p.internalProviderId
                    if (key == null) cr.delete(TvContractCompat.buildWatchNextProgramUri(p.id), null, null)
                    else existing[key] = p
                }
            }
            val want = entries.sortedByDescending { it.at }.take(MAX).associateBy { it.key }
            existing.forEach { (key, p) ->
                if (key !in want) cr.delete(TvContractCompat.buildWatchNextProgramUri(p.id), null, null)
            }
            want.values.forEach { e ->
                val old = existing[e.key]
                // Taken off the row by the viewer, and not watched since: leave it off.
                if (old != null && !old.isBrowsable && old.lastEngagementTimeUtcMillis >= e.at) return@forEach
                val values = program(context, e).toContentValues()
                when {
                    old == null -> cr.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                    !old.isBrowsable -> {
                        cr.delete(TvContractCompat.buildWatchNextProgramUri(old.id), null, null)
                        cr.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                    }
                    else -> cr.update(TvContractCompat.buildWatchNextProgramUri(old.id), values, null, null)
                }
            }
            Speed.log("watch next: ${want.keys.joinToString()} (had ${existing.size})")
        }.onFailure { Speed.log("watch next: ${it.javaClass.simpleName}") }
    }

    private fun program(context: Context, e: Entry): WatchNextProgram {
        val open = Intent(context, app.tvtender.tv.MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("tvtender://continue/${e.key}"))
            .putExtra(EXTRA, e.key)
        return WatchNextProgram.Builder().apply {
            setType(if (e.series) TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE else TvContractCompat.PreviewPrograms.TYPE_MOVIE)
            setWatchNextType(if (e.next) TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEXT else TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            setLastEngagementTimeUtcMillis(e.at)
            setTitle(e.title)
            if (e.series) {
                e.episodeTitle?.takeIf { it.isNotBlank() }?.let { setEpisodeTitle(it) }
                if (e.season > 0) setSeasonNumber(e.season)
                if (e.episode > 0) setEpisodeNumber(e.episode)
            }
            e.poster?.let {
                setPosterArtUri(Uri.parse(it))
                setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
            }
            if (e.durationMs > 0) setDurationMillis(e.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            if (!e.next && e.positionMs > 0) setLastPlaybackPositionMillis(e.positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            setIntent(open)
            setInternalProviderId(e.key)
        }.build()
    }
}
