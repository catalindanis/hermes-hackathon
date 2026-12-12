package app.unscroll.ui.nav

import kotlin.test.assertEquals
import org.junit.Test

class RoutesTest {
    @Test
    fun buildersFillInTheArguments() {
        assertEquals("group/42", Routes.group("42"))
        assertEquals("join/ABC123", Routes.join("ABC123"))
    }

    @Test
    fun joinDeepLinkUsesTheAppScheme() {
        assertEquals("unscroll://join/{code}", Routes.JOIN_DEEP_LINK)
    }

    @Test
    fun bottomBarHasTheFourTabsInOrder() {
        assertEquals(
            listOf(Routes.TODAY, Routes.QUESTS, Routes.GROUPS, Routes.SETTINGS),
            TopLevelDestination.entries.map { it.route }
        )
    }
}
