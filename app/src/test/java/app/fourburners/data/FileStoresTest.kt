package app.fourburners.data

import app.fourburners.*
import app.fourburners.engine.SessionEngine
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileStoresTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun `session survives roundtrip and interrupted atomic replacement`() {
        val store = SessionStore(folder.root)
        val session = drive(SessionEngine.start(reference(), T0), 800)
        store.save(session)
        assertEquals(session, store.load())
        File(folder.root, "session.json").renameTo(File(folder.root, "session.json.bak"))
        File(folder.root, "session.json").writeText("{broken")
        assertEquals(session, store.load())
    }
    @Test fun `corrupt session is discarded without crash loop`() {
        File(folder.root, "session.json").writeText("{\"plan\":")
        val store = SessionStore(folder.root)
        assertNull(store.load())
        assertNull(store.load())
        assertFalse(File(folder.root, "session.json").exists())
    }
    @Test fun `settings persist independently from session`() {
        val settings = Settings(folder.root)
        settings.update { it.copy(showClockTimes = true, gramsMode = true, scales = mapOf("r" to 1.5)) }
        assertTrue(Settings(folder.root).data.value.showClockTimes)
        settings.clearScales()
        assertTrue(settings.data.value.gramsMode)
        assertTrue(Settings(folder.root).data.value.scales.isEmpty())
    }
}
