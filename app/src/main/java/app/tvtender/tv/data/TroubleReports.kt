package app.tvtender.tv.data

/**
 * Tells TV Tender when a channel won't play, and when things play again, so the person who runs it knows before
 * anyone has to call them. Only what the server can't see for itself: which channel, why, and since when.
 *
 * Nothing is sent for a hiccup the first retry fixes, or when the TV itself is offline (that report couldn't be
 * sent, and it isn't the channel's fault). [send] gets the channel's id, the event, the reason and the seconds
 * since the trouble began; it never blocks and a report that doesn't get through is simply lost.
 */
class TroubleReports(
    private val clock: () -> Long,
    private val send: (channelId: Int, event: String, reason: String?, sinceSecs: Long) -> Unit,
) {
    private var channel: Int? = null
    private var troubleAt = 0L
    private var sentAt = 0L
    private var reported = false // this channel's trouble
    private var playingAt = 0L
    /** Something was reported and nothing has played since: the next thing that plays is news. */
    private var owed = false

    /** The player's state, about once a second. [reason]: refused, no_answer, stopped or cant_play; null when nothing's wrong. */
    fun update(channelId: Int, reason: String?, failures: Int, playing: Boolean) {
        val now = clock()
        if (channel != channelId) {
            leave()
            channel = channelId
        }
        if (reason != null) {
            playingAt = 0
            if (troubleAt == 0L) troubleAt = now
            val due = if (reported) now - sentAt >= REPEAT_MS else failures >= 2
            if (due) {
                send(channelId, "trouble", reason, (now - troubleAt) / 1000)
                sentAt = now
                reported = true
                owed = true
            }
        } else if (playing) {
            if (playingAt == 0L) playingAt = now
            // A stream that starts and dies again straight away isn't playing.
            if (now - playingAt >= STEADY_MS) {
                if (owed) send(channelId, "ok", null, 0)
                owed = false
                reported = false
                troubleAt = 0
            }
        } else {
            playingAt = 0
        }
    }

    /** The viewer went to another channel, closed the player or left the app. */
    fun leave() {
        channel?.let { if (reported) send(it, "left", null, 0) }
        channel = null
        troubleAt = 0
        reported = false
        playingAt = 0
    }

    companion object {
        /** While it lasts, the server is told again, so it can see the trouble isn't over. */
        const val REPEAT_MS = 2 * 60_000L
        const val STEADY_MS = 5_000L
    }
}
