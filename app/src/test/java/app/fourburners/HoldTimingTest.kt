package app.fourburners

import app.fourburners.ui.gestures.HoldTiming
import org.junit.Assert.*
import org.junit.Test

class HoldTimingTest {
    @Test fun `release decides from actual elapsed time even between animation frames`() {
        assertFalse(HoldTiming.completeOnRelease(true, false, 1199))
        assertTrue(HoldTiming.completeOnRelease(true, false, 1200))
        assertFalse(HoldTiming.completeOnRelease(false, false, 1200))
        assertFalse(HoldTiming.completeOnRelease(true, true, 1200))
    }

    @Test fun `recognition waits four hundred milliseconds`() {
        assertFalse(HoldTiming.recognized(399))
        assertTrue(HoldTiming.recognized(400))
    }

    @Test fun `repeat accelerates only after five completed ticks`() {
        assertEquals(300L, HoldTiming.repeatDelay(1))
        assertEquals(300L, HoldTiming.repeatDelay(4))
        assertEquals(120L, HoldTiming.repeatDelay(5))
        assertEquals(120L, HoldTiming.repeatDelay(20))
    }

    @Test fun `end requires twelve hundred milliseconds and bounded progress`() {
        assertEquals(0f, HoldTiming.endProgress(-100), 0f)
        assertEquals(.5f, HoldTiming.endProgress(600), .0001f)
        assertFalse(HoldTiming.endComplete(1199))
        assertTrue(HoldTiming.endComplete(1200))
        assertEquals(1f, HoldTiming.endProgress(9000), 0f)
    }
}
