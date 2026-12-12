package app.unscroll.demo

import app.unscroll.data.remote.model.GoalStatus
import app.unscroll.data.remote.model.Group
import app.unscroll.engine.time.Clock
import app.unscroll.ui.groups.GroupsData
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Makes sure the demo's group exists on the server: "Night Owls" with a running curfew goal. Calling it again reuses
 * both. The past good days can't come from a phone (a result is only accepted inside the goal's window, and a goal
 * starts today), so `supabase/demo_reset.sql` adds them afterwards. [wallClock] is the real clock: goals start and
 * end by the server's date.
 */
class DemoGroupSeeder(private val data: GroupsData, private val wallClock: Clock) {
    /** The group, ready for the demo. A failure carries a `RemoteError`; what was already made stays. */
    suspend fun seed(): Result<Group> {
        val name = data.displayName().getOrElse { return Result.failure(it) }
        // Saved first, so the group never shows a member without a name.
        if (name.isNullOrBlank()) data.setDisplayName(DEFAULT_NAME).onFailure { return Result.failure(it) }

        val groups = data.myGroups().getOrElse { return Result.failure(it) }
        val group = groups.firstOrNull { it.name.equals(GROUP_NAME, ignoreCase = true) }
            ?: data.createGroup(GROUP_NAME, GROUP_EMOJI).getOrElse { return Result.failure(it) }

        val goals = data.goals(group.id).getOrElse { return Result.failure(it) }
        val today = LocalDate.ofInstant(wallClock.now(), ZoneOffset.UTC)
        val running = goals.any {
            it.templateId == CURFEW_TEMPLATE && it.status != GoalStatus.ENDED && !today.isAfter(it.lastDay)
        }
        if (!running) data.startGoal(group.id, CURFEW_TEMPLATE).onFailure { return Result.failure(it) }
        return Result.success(group)
    }

    private companion object {
        const val GROUP_NAME = "Night Owls"
        const val GROUP_EMOJI = "🦉"
        const val CURFEW_TEMPLATE = "no_phone_after_11pm"
        const val DEFAULT_NAME = "🦊 Ana"
    }
}
