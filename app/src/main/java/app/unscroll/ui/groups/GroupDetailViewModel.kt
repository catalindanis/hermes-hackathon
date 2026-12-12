package app.unscroll.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Goal
import app.unscroll.data.remote.model.GoalTemplate
import app.unscroll.data.remote.model.Group
import app.unscroll.data.remote.model.Member
import app.unscroll.data.remote.remoteCall
import app.unscroll.data.remote.toRemoteError
import app.unscroll.engine.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [titleKey] is a string key. [hasEnded] means the window has passed but the server hasn't closed the goal yet. */
data class GoalItem(
    val id: String,
    val titleKey: String,
    val threshold: GoalThreshold?,
    val daysDone: Int,
    val daysNeeded: Int,
    val dayNumber: Int,
    val durationDays: Int,
    val hasEnded: Boolean
)

data class TemplateItem(
    val id: String,
    val titleKey: String,
    val threshold: GoalThreshold?,
    val durationDays: Int,
    val requiredDays: Int
)

data class GroupDetailUiState(
    val isLoading: Boolean = true,
    val group: Group? = null,
    val members: List<Member> = emptyList(),
    val goals: List<GoalItem> = emptyList(),
    val templates: List<TemplateItem> = emptyList(),
    val maxActiveGoals: Int = 0,
    val picking: Boolean = false,
    val starting: Boolean = false,
    val loadError: RemoteError? = null,
    val startError: RemoteError? = null
) {
    val canStartGoal: Boolean
        get() = group != null && templates.isNotEmpty() && goals.count { !it.hasEnded } < maxActiveGoals
}

private data class GroupContent(
    val group: Group?,
    val members: List<Member>,
    val templates: List<GoalTemplate>,
    val goals: List<Goal>,
    val progress: Map<String, Int>
)

/** [clock] must be the real clock: goal dates come from the server, which demo mode doesn't speed up. */
class GroupDetailViewModel(
    private val groupId: String,
    private val data: GroupsData,
    maxActiveGoals: Int,
    private val clock: Clock
) : ViewModel() {
    private val state = MutableStateFlow(GroupDetailUiState(maxActiveGoals = maxActiveGoals))
    val uiState: StateFlow<GroupDetailUiState> = state.asStateFlow()
    private var loading: Job? = null

    /** Call when the screen comes to the front, and to retry. A failure keeps what is already shown. */
    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch { load() }
    }

    fun openPicker() = state.update { it.copy(picking = true, startError = null) }

    fun closePicker() = state.update { it.copy(picking = false, startError = null) }

    fun startGoal(templateId: String) {
        if (state.value.starting) return
        state.update { it.copy(starting = true, startError = null) }
        viewModelScope.launch {
            val error = data.startGoal(groupId, templateId).exceptionOrNull()?.toRemoteError()
            // Read again either way: another member may have started a goal in the meantime.
            refresh()
            loading?.join()
            state.update { it.copy(starting = false, picking = error != null, startError = error) }
        }
    }

    private suspend fun load() {
        remoteCall { read() }.fold(
            onSuccess = { show(it) },
            onFailure = { error -> state.update { it.copy(isLoading = false, loadError = error.toRemoteError()) } }
        )
    }

    private suspend fun read(): GroupContent = coroutineScope {
        val groups = async { data.myGroups().getOrThrow() }
        val members = async { data.members(groupId).getOrThrow() }
        val templates = async { data.templates().getOrThrow() }
        val goals = async { data.activeGoals(groupId).getOrThrow() }
        val progress = async { data.goalProgress(groupId).getOrThrow() }
        GroupContent(
            group = groups.await().firstOrNull { it.id == groupId },
            members = members.await(),
            templates = templates.await(),
            goals = goals.await(),
            progress = progress.await()
        )
    }

    private fun show(content: GroupContent) {
        val today = clock.now().atZone(clock.zone).toLocalDate()
        val titles = content.templates.associate { it.id to it.titleKey }
        state.update {
            it.copy(
                isLoading = false,
                group = content.group,
                members = content.members,
                goals = content.goals.map { goal ->
                    goalItem(goal, titles[goal.templateId], content.progress[goal.id], today)
                },
                templates = content.templates.map(::templateItem),
                // A group that is no longer in the list is one the person isn't a member of.
                loadError = if (content.group == null) RemoteError(RemoteError.Kind.NOT_MEMBER) else null
            )
        }
    }

    private fun goalItem(goal: Goal, titleKey: String?, daysDone: Int?, today: LocalDate): GoalItem {
        val day = ChronoUnit.DAYS.between(goal.startDate, today) + 1
        return GoalItem(
            id = goal.id,
            // A switched-off template isn't listed any more, but its key follows the same pattern.
            titleKey = titleKey ?: "goal_title_${goal.templateId}",
            threshold = goalThreshold(goal.metricType, goal.params),
            daysDone = minOf(daysDone ?: 0, goal.requiredDays),
            daysNeeded = goal.requiredDays,
            dayNumber = day.coerceIn(1L, goal.durationDays.toLong()).toInt(),
            durationDays = goal.durationDays,
            hasEnded = today.isAfter(goal.lastDay)
        )
    }

    private fun templateItem(template: GoalTemplate) = TemplateItem(
        id = template.id,
        titleKey = template.titleKey,
        threshold = goalThreshold(template.metricType, template.params),
        durationDays = template.defaultDurationDays,
        requiredDays = template.defaultRequiredDays
    )
}

fun groupDetailViewModelFactory(container: AppContainer, groupId: String): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            GroupDetailViewModel(
                groupId = groupId,
                data = groupsData(container),
                maxActiveGoals = container.config.goals.maxActivePerGroup,
                clock = container.wallClock
            )
        }
    }
