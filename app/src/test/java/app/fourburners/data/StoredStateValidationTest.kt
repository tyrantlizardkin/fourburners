package app.fourburners.data

import app.fourburners.*
import app.fourburners.engine.SessionEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoredStateValidationTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun `malformed undo snapshot is discarded before engine can crash`() {
        val started = SessionEngine.start(reference(), T0)
        val done = SessionEngine.done(started, "c_on", at(20))
        val corrupt = done.copy(undo = done.undo!!.copy(prevSteps = emptyMap()))
        File(folder.root, "session.json").writeText(Json.encodeToString(corrupt))
        assertNull(SessionStore(folder.root).load())
    }
    @Test fun `end before start is discarded`() {
        val done = SessionEngine.done(SessionEngine.start(reference(), T0), "c_on", at(20))
        val corrupt = done.copy(steps = done.steps + ("c_on" to done.steps.getValue("c_on").copy(endedAtMs = T0 - 1)))
        File(folder.root, "session.json").writeText(Json.encodeToString(corrupt))
        assertNull(SessionStore(folder.root).load())
    }
}
