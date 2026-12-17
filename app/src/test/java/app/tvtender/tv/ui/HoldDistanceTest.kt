package app.tvtender.tv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldDistanceTest {
    @Test fun startsSmallAndSpeedsUp() {
        assertEquals(10_000L, holdDistance(0))
        assertEquals(20_000L, holdDistance(400)) // the first repeat, about 0.4 s in
        assertEquals(60_000L, holdDistance(2_000)) // about a minute after 2 s
        assertEquals(420_000L, holdDistance(5_000)) // 7 minutes after 5 s
        assertEquals(720_000L, holdDistance(6_000)) // then 5 minutes a second
    }

    @Test fun roundedToTenSecondsAndNeverBackwards() {
        var last = 0L
        for (t in 0L..20_000L step 50) {
            val d = holdDistance(t)
            assertEquals(0L, d % 10_000)
            assertTrue("$t", d >= last)
            last = d
        }
    }
}
