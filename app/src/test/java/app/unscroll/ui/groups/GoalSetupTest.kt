package app.unscroll.ui.groups

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class GoalSetupTest {
    private fun template(duration: Int, required: Int) = TemplateItem("t", "goal_title_t", null, duration, required)

    @Test
    fun startsFromTheTemplateHeldToOneOrTwoWeeks() {
        assertEquals(GoalSetup(7, 5), GoalSetup.of(template(7, 5)))
        assertEquals(GoalSetup(14, 10), GoalSetup.of(template(10, 10)))
        assertEquals(GoalSetup(7, 1), GoalSetup.of(template(3, 0)))
    }

    @Test
    fun theDaysNeededStayBetweenOneAndTheLength() {
        val setup = GoalSetup(7, 7)
        assertFalse(setup.canMore)
        assertEquals(setup, setup.more())

        val one = GoalSetup(7, 1)
        assertFalse(one.canFewer)
        assertEquals(one, one.fewer())
        assertTrue(one.canMore)
    }

    @Test
    fun aShorterGoalLowersTheDaysNeeded() {
        assertEquals(GoalSetup(7, 7), GoalSetup(14, 12).withDuration(7))
        assertEquals(GoalSetup(14, 5), GoalSetup(7, 5).withDuration(14))
    }
}
