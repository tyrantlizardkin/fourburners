package app.fourburners

import app.fourburners.ui.theme.MotionPolicy
import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    @Test fun `either system or app can reduce motion`() {
        assertFalse(MotionPolicy.reduced(false, 1f))
        assertTrue(MotionPolicy.reduced(true, 1f))
        assertTrue(MotionPolicy.reduced(false, 0f))
        assertTrue(MotionPolicy.reduced(true, 0f))
    }

    @Test fun `stagger is bounded for long ingredient lists`() {
        assertEquals(0, MotionPolicy.amountDelay(0))
        assertEquals(105, MotionPolicy.amountDelay(7))
        assertEquals(105, MotionPolicy.amountDelay(100))
        assertEquals(0, MotionPolicy.amountDelay(-1))
    }

    @Test fun `animation specifications have one source of truth`() {
        val root = File("src/main/java/app/fourburners/ui")
        assertTrue(root.isDirectory)
        val pattern = Regex("\\b(?:tween|spring)\\s*\\(")
        val roots = listOf(root, File("src/debug/java/app/fourburners/ui"), File("src/release/java/app/fourburners/ui"))
        val violations = roots.flatMap { it.walkTopDown().filter { f -> f.extension == "kt" && f.name != "Motion.kt" }.toList() }
            .filter { pattern.containsMatchIn(it.readText()) }.map { it.path }.toList()
        assertEquals(emptyList<String>(), violations)
    }

    @Test fun `only newly ended passive timers retain a pulse before transfer`() {
        val plan = Plan(1, recipes = listOf(Recipe("r", "Recipe")), steps = listOf(
            Step("t", "r", Kind.PASSIVE, "Timer", durationSec = 1, plannedStartSec = 0)))
        val running = SessionEngine.start(plan, 1000)
        val ended = SessionEngine.advance(running, 2000)
        assertEquals(setOf("t"), MotionPolicy.endedTimerIds(running, ended))
        assertTrue(MotionPolicy.endedTimerIds(ended, ended).isEmpty())
        assertTrue(MotionPolicy.endedTimerIds(running, SessionEngine.start(plan, 3000)).isEmpty())
    }
}
