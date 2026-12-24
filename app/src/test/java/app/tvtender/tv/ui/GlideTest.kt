package app.tvtender.tv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideTest {
    @Test fun `one step settles quickly and never overshoots`() {
        var gap = -88f; var speed = 0f; var time = 0f
        while (gap < -0.5f) {
            val before = gap
            glideStep(gap, speed, 1 / 60f).let { gap = it.first; speed = it.second }
            time += 1 / 60f
            assertTrue(gap > before && gap <= 0f)
        }
        assertTrue("took $time s", time < 0.4f)
    }

    @Test fun `a held button keeps the picked row on screen`() {
        // 20 rows a second, 88 px each: the list may trail by at most the three rows below the middle.
        var gap = 0f; var speed = 0f; var worst = 0f; var fastest = 0f; var slowest = Float.MAX_VALUE
        repeat(180) { frame ->
            if (frame % 3 == 0) gap -= 88f
            glideStep(gap, speed, 1 / 60f).let { gap = it.first; speed = it.second }
            worst = maxOf(worst, -gap)
            if (frame > 60) { fastest = maxOf(fastest, speed); slowest = minOf(slowest, speed) }
        }
        assertTrue("trailed $worst px", worst < 3 * 88f)
        assertTrue("speed $slowest to $fastest", fastest / slowest < 2f)
    }

    @Test fun `the list stops at both ends`() {
        assertEquals(0f, glideGoal(1, 3, 100, 88f, 616), 0f)
        assertEquals(7 * 88f, glideGoal(10, 3, 100, 88f, 616), 0f)
        assertEquals(93 * 88f, glideGoal(99, 3, 100, 88f, 616), 0f)
        assertEquals(0f, glideGoal(2, 3, 4, 88f, 616), 0f)
    }
}
