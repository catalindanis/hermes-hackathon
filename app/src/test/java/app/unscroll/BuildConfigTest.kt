package app.unscroll

import kotlin.test.assertEquals
import org.junit.Test

class BuildConfigTest {
    @Test
    fun applicationIdIsTheBasePackage() {
        assertEquals("app.unscroll", BuildConfig.APPLICATION_ID)
    }
}
