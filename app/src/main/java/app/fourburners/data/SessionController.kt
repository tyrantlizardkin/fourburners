package app.fourburners.data

import app.fourburners.engine.SessionEngine
import app.fourburners.model.Plan
import app.fourburners.model.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

fun interface AlarmGateway { fun sync(session: Session?, nowMs: Long) }

class SessionController(
    private val store: SessionRepository,
    private val alarms: AlarmGateway = AlarmGateway { _, _ -> },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutable = MutableStateFlow(store.load())
    val session = mutable.asStateFlow()
    val stale: Boolean get() = session.value?.let {
        clock() < it.startedAtMs || clock() - it.startedAtMs > 12 * 3600_000L
    } ?: false
    init {
        val now = clock()
        val old = mutable.value
        val advanced = old?.let { SessionEngine.advance(it, now) }
        if (advanced != old) { store.save(requireNotNull(advanced)); mutable.value = advanced }
        alarms.sync(advanced, now)
    }
    @Synchronized fun start(plan: Plan) {
        val now = clock()
        accept(SessionEngine.start(plan, now), now, forceSync = true)
    }
    @Synchronized fun end() {
        store.clear(); mutable.value = null; alarms.sync(null, clock())
    }
    @Synchronized fun act(action: (Session, Long) -> Session) {
        val old = mutable.value ?: return
        val now = clock()
        accept(SessionEngine.advance(action(old, now), now), now)
    }
    @Synchronized fun refresh(forceSync: Boolean = false) {
        val now = clock()
        accept(mutable.value?.let { SessionEngine.advance(it, now) }, now, forceSync)
    }
    private fun accept(next: Session?, now: Long, forceSync: Boolean = false) {
        val changed = next != mutable.value
        if (changed && next != null) store.save(next)
        if (changed) mutable.value = next
        if (changed || forceSync) alarms.sync(next, now)
    }
}
