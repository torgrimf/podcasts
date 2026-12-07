package app.earshot

import android.app.Application
import app.earshot.data.LibraryRepo
import app.earshot.data.Prefs
import app.earshot.data.ProgressStore

class EarshotApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        ProgressStore.init(this)
        LibraryRepo.init(this)
    }
}
