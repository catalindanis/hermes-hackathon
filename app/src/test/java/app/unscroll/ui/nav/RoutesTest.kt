package app.unscroll.ui.nav

import kotlin.test.assertEquals
import org.junit.Test

class RoutesTest {
    @Test
    fun buildersFillInTheArguments() {
        assertEquals("group/42", Routes.group("42"))
        assertEquals("join/ABC123", Routes.join("ABC123"))
        assertEquals("groups/create", Routes.CREATE_GROUP)
        assertEquals("groups/join", Routes.JOIN_BY_CODE)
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
