package app.unscroll.data.local

import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSettingsStore(initial: UserSettings = UserSettings()) : SettingsStore {
    override val settings = MutableStateFlow(initial)
    var saves = 0
    var failWrites = false

    override suspend fun saveOnboarding(installDate: LocalDate, targetPackages: Set<String>, hobbyId: String?) {
        if (failWrites) throw IOException("disk full")
        saves++
        settings.value = UserSettings(installDate, targetPackages, hobbyId)
    }
}
