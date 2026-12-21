package app.tvtender.tv.data

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class WaitingTest {
    @Test fun returnsAtOnceWhenTheTimePassedWhileAsleep() = runBlocking {
        // The clock jumps 5 hours between two looks at it, as it does over a sleep: a 3-hour wait is over.
        val times = ArrayDeque(listOf(0L, 5 * 60 * 60_000L))
        withTimeout(1_000) { waitCountingSleep(3 * 60 * 60_000L) { times.removeFirst() } }
        assertEquals(0, times.size)
    }

    @Test fun waitsTheTimeOtherwise() = runBlocking {
        val start = System.nanoTime() / 1_000_000
        waitCountingSleep(120) { System.nanoTime() / 1_000_000 }
        assertEquals(true, System.nanoTime() / 1_000_000 - start >= 120)
    }
}
