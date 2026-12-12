package app.unscroll

import android.app.Application

class UnscrollApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.restoreDemo()
        container.startSession()
        container.startGoalSync()
    }
}
