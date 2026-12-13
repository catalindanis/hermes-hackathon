package app.unscroll.ui.nav

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class RoutesTest {
    @Test
    fun buildersFillInTheArguments() {
        assertEquals("group/42", Routes.group("42"))
        assertEquals("join/ABC123", Routes.join("ABC123"))
        assertEquals("group/42/goal", Routes.groupGoal("42"))
        assertEquals("groups/start", Routes.GROUP_START)
        assertEquals("invite/ABC123", Routes.invite("ABC123"))
    }

    @Test
    fun plusAndInviteRoutesHaveTheirPaths() {
        assertEquals("plus", Routes.PLUS)
        assertEquals("invite", Routes.INVITE)
        assertEquals("invite/{code}", Routes.INVITE_CODE)
    }

    @Test
    fun deepLinksUseTheClemioScheme() {
        assertEquals("clemio://join/{code}", Routes.JOIN_DEEP_LINK)
        assertEquals("clemio://group/{id}", Routes.GROUP_DEEP_LINK)
        assertEquals("clemio://join/ABC234", Routes.joinLink("ABC234"))
        assertEquals("clemio://group/42", Routes.groupDeepLink("42"))
    }

    @Test
    fun referralLinksUseTheClemioScheme() {
        assertEquals("clemio://invite/{code}", Routes.INVITE_DEEP_LINK)
        assertEquals("clemio://invite/ABC234", Routes.inviteLink("ABC234"))
    }

    @Test
    fun theCodeOfAReferralLinkIsReadBack() {
        assertEquals("ABC234", Routes.inviteCodeOf(Routes.inviteLink("ABC234")))
        assertEquals("abc234", Routes.inviteCodeOf("CLEMIO://invite/abc234/?utm=x#top"))
    }

    @Test
    fun otherLinksAndEmptyCodesAreNotReferralCodes() {
        assertNull(Routes.inviteCodeOf(Routes.joinLink("ABC234")))
        assertNull(Routes.inviteCodeOf("clemio://invite/"))
        assertNull(Routes.inviteCodeOf("clemio://invite"))
        assertNull(Routes.inviteCodeOf("https://example.com/invite/ABC234"))
        assertNull(Routes.inviteCodeOf("unscroll://invite/ABC234"))
    }

    @Test
    fun bottomBarHasTheFourTabsInOrder() {
        assertEquals(
            listOf(Routes.TODAY, Routes.QUESTS, Routes.REFLECTION, Routes.GROUPS),
            TopLevelDestination.entries.map { it.route }
        )
    }
}
