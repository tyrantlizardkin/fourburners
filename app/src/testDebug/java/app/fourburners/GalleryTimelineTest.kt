package app.fourburners

import app.fourburners.engine.SessionEngine
import app.fourburners.ui.CookingTimes
import app.fourburners.ui.motion.GalleryEffect
import app.fourburners.ui.motion.GalleryTimeline
import org.junit.Assert.*
import org.junit.Test

/** Debug demos are not compiled or referenced by release unit tests. */
class GalleryTimelineTest {
    @Test fun `all replay frames have recorded start times for every rendered step`() {
        GalleryEffect.entries.forEach { effect ->
            val before = GalleryTimeline.initial(effect)
            val after = GalleryTimeline.replay(effect, before)
            listOf(before, after).forEach { frame ->
                val view = SessionEngine.view(frame.session, frame.nowMs)
                (view.timerIds + view.interruptIds + listOfNotNull(view.nowStepId)).forEach { id ->
                    assertNotNull("$effect at ${frame.nowMs}: $id", frame.session.steps.getValue(id).startedAtMs)
                    CookingTimes.remainingSec(frame.session, id, frame.nowMs)
                }
                assertEquals("$effect has not caught up", frame.session, SessionEngine.advance(frame.session, frame.nowMs))
            }
        }
    }

    @Test fun `timer-end replay atomically records its interrupt and clock`() {
        val before = GalleryTimeline.initial(GalleryEffect.TIMER_END)
        val after = GalleryTimeline.replay(GalleryEffect.TIMER_END, before)
        assertEquals("finish", SessionEngine.view(after.session, after.nowMs).nowStepId)
        assertEquals(after.nowMs, after.session.steps.getValue("finish").startedAtMs)
        assertTrue(after.nowMs >= before.nowMs)
    }
}
