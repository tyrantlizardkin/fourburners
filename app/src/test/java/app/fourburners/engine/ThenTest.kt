package app.fourburners.engine

import app.fourburners.*
import org.junit.Assert.*
import org.junit.Test

class ThenTest {
    @Test fun `during chicken prep next active work is onion then oven`() {
        val s = drive(SessionEngine.start(reference(), T0), 300)
        assertEquals(listOf("r1", "c_in"), Then.items(s, at(300)).take(2).map { it.stepId })
    }

    @Test fun `after beans prep show meaningful free gap before next work`() {
        val s = drive(SessionEngine.start(reference(), T0), 1300)
        val items = Then.items(s, at(1300))
        assertNull(items.first().stepId)
        assertEquals(255, items.first().freeSec)
        assertEquals("b_pot", items[1].stepId)
    }

    @Test fun `finished cook has no upcoming work`() {
        val s = drive(SessionEngine.start(reference(), T0), 4000)
        assertTrue(Then.items(s, at(4000)).isEmpty())
    }
}
