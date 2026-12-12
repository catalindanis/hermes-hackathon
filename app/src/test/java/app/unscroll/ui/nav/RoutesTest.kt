package app.unscroll.ui.nav

import kotlin.test.assertEquals
import org.junit.Test

class RoutesTest {
    @Test
    fun buildersFillInTheArguments() {
        assertEquals("group/42", Routes.group("42"))
        assertEquals("join/ABC123", Routes.join("ABC123"))
        assertEquals("group/42/goal", Routes.groupGoal("42"))
        assertEquals("groups/start", Routes.GROUP_START)
    }

    @Test
    fun joinDeepLinkUsesTheAppScheme() {
        assertEquals("unscroll://join/{code}", Routes.JOIN_DEEP_LINK)
    }

    @Test
    fun bottomBarHasTheFourTabsInOrder() {
        assertEquals(
            listOf(Routes.TODAY, Routes.QUESTS, Routes.REFLECTION, Routes.GROUPS),
            TopLevelDestination.entries.map { it.route }
        )
    }
}
