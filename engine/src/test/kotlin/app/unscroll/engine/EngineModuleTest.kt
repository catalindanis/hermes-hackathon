package app.unscroll.engine

import kotlin.test.assertEquals
import org.junit.Test

class EngineModuleTest {
    @Test
    fun moduleIsOnTheTestClasspath() {
        assertEquals("engine", EngineModule.NAME)
    }
}
