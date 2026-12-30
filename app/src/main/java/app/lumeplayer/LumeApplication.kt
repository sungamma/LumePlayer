package app.lumeplayer

import android.app.Application

class LumeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
