package app.tvtender.tv.ui

import app.tvtender.tv.data.Episode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeTextTest {
    @Test fun `an episode without a name of its own isn't numbered twice`() {
        assertEquals("Episode 3", episodeName(Episode(1, 1, 3, "Episode 3")))
        assertEquals("Episode 3", episodeName(Episode(1, 1, 3, "")))
        assertEquals("3. The Hunt", episodeName(Episode(1, 1, 3, "The Hunt")))
    }

    @Test fun `air dates`() {
        assertEquals("Nov 14, 2026", airedText("2026-11-14"))
        assertNull(airedText("0000-00-00"))
        assertNull(airedText(null))
    }
}
