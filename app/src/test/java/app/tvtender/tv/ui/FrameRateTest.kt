package app.tvtender.tv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateTest {
    private val r24 = ScreenRate(1, 23.976f); private val r24k = ScreenRate(2, 24f); private val r25 = ScreenRate(3, 25f)
    private val r50 = ScreenRate(4, 50f); private val r60 = ScreenRate(5, 59.94f); private val r60k = ScreenRate(6, 60f)
    private val all = listOf(r24, r24k, r25, r50, r60, r60k)
    private fun frames(fps: Double, n: Int = 60, roundUs: Long = 1) = List(n) { (it * 1_000_000 / fps).toLong() / roundUs * roundUs }

    @Test fun rateFromFrameTimes() {
        assertEquals(50f, frameRateOf(frames(50.0)))
        assertEquals(24000f / 1001, frameRateOf(frames(24000.0 / 1001)))
        assertEquals(25f, frameRateOf(frames(25.0, roundUs = 1000))) // MKV keeps whole milliseconds
        assertEquals(30000f / 1001, frameRateOf(frames(30000.0 / 1001).filterIndexed { i, _ -> i % 9 != 4 })) // some skipped
        assertNull(frameRateOf(frames(50.0, n = 10)))
        assertNull(frameRateOf(frames(12.5)))
    }

    @Test fun staysWhenTheScreenAlreadyFits() {
        assertNull(rateFor(30f, r60k, all))
        assertNull(rateFor(60000f / 1001, r60k, all)) // a tenth of a percent off isn't worth a black screen
        assertNull(rateFor(25f, r50, all))
        assertNull(rateFor(25f, r60, listOf(r60, r60k))) // nothing fits
    }

    @Test fun switchesToTheBestFit() {
        assertEquals(r50, rateFor(25f, r60, all)) // 50 rather than 25: smoother menus
        assertEquals(r50, rateFor(50f, r60k, all))
        assertEquals(r24, rateFor(24000f / 1001, r60, all))
        assertEquals(r24k, rateFor(24f, r60, all))
        assertEquals(ScreenRate(9, 120f), rateFor(24f, r60k, all + ScreenRate(9, 120f)))
    }
}
