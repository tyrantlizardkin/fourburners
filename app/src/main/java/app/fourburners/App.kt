package app.fourburners

import android.app.Application
import android.content.Context
import app.fourburners.alarm.AlarmScheduler
import app.fourburners.alarm.Notifications
import app.fourburners.data.AlarmGateway
import app.fourburners.data.SessionController
import app.fourburners.data.SessionStore
import app.fourburners.data.Settings
import app.fourburners.data.SavedMeals

class App : Application() {
    val settings by lazy { Settings(filesDir) }
    val savedMeals by lazy { SavedMeals(filesDir) }
    val alarms by lazy { AlarmScheduler(this) }
    val notifications by lazy { Notifications(this) }
    val controller by lazy {
        SessionController(SessionStore(this), AlarmGateway { session, now ->
            alarms.sync(session, now)
            notifications.update(session, now)
        })
    }
    var visible = false
}

val Context.fourBurners: App get() = applicationContext as App
