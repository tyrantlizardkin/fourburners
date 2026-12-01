package app.fourburners.data

import android.content.Context
import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.model.StepState
import app.fourburners.parse.PlanValidator
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val SessionJson = Json { ignoreUnknownKeys = false; isLenient = true }

class SessionStore(dir: File) : SessionRepository {
    constructor(context: Context) : this(context.applicationContext.filesDir)
    private val file = AtomicJsonFile(File(dir, "session.json"))

    override fun save(session: Session) {
        file.write(SessionJson.encodeToString(session))
    }

    override fun load(): Session? = try {
        file.read()?.let { text -> SessionJson.decodeFromString<Session>(text).also { session ->
            // A valid JSON object can still have missing states after an incompatible save.
            require(session.plan.steps.isNotEmpty())
            require(PlanValidator.validate(session.plan).isEmpty())
            require(session.steps.keys == session.plan.steps.map { it.id }.toSet())
            require(session.steps.values.all { validState(it, session.startedAtMs) })
            session.undo?.let { undo ->
                require(undo.stepId in session.steps)
                require(undo.prevSteps.keys == session.steps.keys)
                require(undo.doneAtMs >= session.startedAtMs)
                require(undo.prevSteps.values.all { validState(it, session.startedAtMs) })
            }
        } }
    } catch (_: Exception) {
        file.delete()
        null
    }

    override fun clear() = file.delete()

    private fun validState(state: StepState, sessionStart: Long): Boolean {
        val start = state.startedAtMs
        val end = state.endedAtMs
        if (start != null && start < sessionStart) return false
        if (state.acknowledgedAtMs != null && (end == null || state.acknowledgedAtMs < end)) return false
        return when (state.status) {
            Status.PENDING -> start == null && end == null && state.acknowledgedAtMs == null
            Status.RUNNING -> start != null && end == null && state.acknowledgedAtMs == null
            Status.DONE -> start != null && end != null && end >= start
        }
    }
}
