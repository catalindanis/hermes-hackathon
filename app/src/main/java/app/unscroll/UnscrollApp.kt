package app.unscroll

import android.app.Application
import app.unscroll.overlay.SystemGrayscale

class UnscrollApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // A grayscale left on by a killed process is undone on the next start, whatever starts it.
        SystemGrayscale.create(this).restore()
        container = AppContainer(this)
        container.restoreDemo()
        container.startSession()
        container.startGoalSync()
    }
}
