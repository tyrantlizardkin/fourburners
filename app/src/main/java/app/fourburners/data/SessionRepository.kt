package app.fourburners.data

import app.fourburners.model.Session

interface SessionRepository {
    fun load(): Session?
    fun save(session: Session)
    fun clear()
}
