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
        assertEquals("gift/ABC123", Routes.gift("ABC123"))
    }

    @Test
    fun plusAndGiftRoutesHaveTheirPaths() {
        assertEquals("plus", Routes.PLUS)
        assertEquals("gifts", Routes.GIFTS)
        assertEquals("gift/{code}", Routes.GIFT)
    }

    @Test
    fun deepLinksUseTheClemioScheme() {
        assertEquals("clemio://join/{code}", Routes.JOIN_DEEP_LINK)
        assertEquals("clemio://group/{id}", Routes.GROUP_DEEP_LINK)
        assertEquals("clemio://join/ABC234", Routes.joinLink("ABC234"))
        assertEquals("clemio://group/42", Routes.groupDeepLink("42"))
    }

    @Test
    fun giftLinksUseTheClemioScheme() {
        assertEquals("clemio://gift/{code}", Routes.GIFT_DEEP_LINK)
        assertEquals("clemio://gift/ABC234", Routes.giftLink("ABC234"))
    }

    @Test
    fun bottomBarHasTheFourTabsInOrder() {
        assertEquals(
            listOf(Routes.TODAY, Routes.QUESTS, Routes.REFLECTION, Routes.GROUPS),
            TopLevelDestination.entries.map { it.route }
        )
    }
}
