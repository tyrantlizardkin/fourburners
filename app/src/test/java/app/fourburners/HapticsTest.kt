package app.fourburners

import app.fourburners.ui.HapticEvent
import app.fourburners.ui.Haptics
import org.junit.Assert.*
import org.junit.Test

class HapticsTest {
    @Test fun `old devices get only feedback supported before api thirty`() {
        val supported = setOf(0, 1, 3, 4, 6, 7, 8, 9)
        for (sdk in 26..29) for (event in HapticEvent.entries) {
            assertTrue("$event on API $sdk", Haptics.constant(event, sdk) in supported)
        }
    }

    @Test fun `modern semantic feedback distinguishes rejection and toggle direction`() {
        assertNotEquals(Haptics.constant(HapticEvent.CONFIRM, 34), Haptics.constant(HapticEvent.REJECT, 34))
        assertNotEquals(Haptics.constant(HapticEvent.TOGGLE_ON, 34), Haptics.constant(HapticEvent.TOGGLE_OFF, 34))
    }
}
