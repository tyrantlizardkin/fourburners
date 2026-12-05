package app.fourburners.ui.live

import app.fourburners.engine.Alerts
import app.fourburners.engine.Ring
import app.fourburners.engine.LiveState
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Session

/** A single clock snapshot supplies both visible IDs and their recorded step states. */
data class LiveRenderState(val session: Session, val view: LiveState, val rings: List<Ring>)

fun liveRenderState(session: Session, nowMs: Long): LiveRenderState {
    val current = SessionEngine.advance(session, nowMs)
    return LiveRenderState(current, SessionEngine.view(current, nowMs),
        (Alerts.ringing(current, nowMs) + Alerts.holdWarnings(current, nowMs)).distinctBy { it.stepId })
}
