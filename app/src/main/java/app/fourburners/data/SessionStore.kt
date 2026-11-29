package app.fourburners.data

import android.content.Context
import android.util.AtomicFile
import app.fourburners.model.Session
import app.fourburners.model.Status
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val SessionJson = Json { ignoreUnknownKeys = false; isLenient = true }

class SessionStore(context: Context) : SessionRepository {
    private val file = AtomicFile(context.applicationContext.getFileStreamPath("session.json"))

    override fun save(session: Session) {
        val bytes = SessionJson.encodeToString(session).toByteArray(Charsets.UTF_8)
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (error: Exception) {
            file.failWrite(out)
            throw error
        }
    }

    override fun load(): Session? = try {
        val text = file.openRead().bufferedReader().use { it.readText() }
        SessionJson.decodeFromString<Session>(text).also { session ->
            // A valid JSON object can still have missing states after an incompatible save.
            require(session.plan.steps.isNotEmpty())
            require(session.steps.keys == session.plan.steps.map { it.id }.toSet())
            require(session.steps.values.all {
                (it.status == Status.PENDING || it.startedAtMs != null) &&
                    (it.status != Status.DONE || it.endedAtMs != null)
            })
        }
    } catch (_: Exception) {
        file.delete()
        null
    }

    override fun clear() = file.delete()
}
