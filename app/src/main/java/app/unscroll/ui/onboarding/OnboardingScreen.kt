package app.unscroll.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.components.CircleIconButton
import app.unscroll.ui.components.Clemi
import app.unscroll.ui.components.ClemiMood
import app.unscroll.ui.components.IconBadge
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.ScreenTitle
import app.unscroll.ui.components.SegmentBar
import app.unscroll.ui.components.SelectableTile
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.components.UnscrollTextField
import app.unscroll.ui.components.dotTexture
import app.unscroll.ui.invite.inviteMessageRes
import app.unscroll.ui.theme.UnscrollColors

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    planWeeks: Int,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onAllowUsageAccess: () -> Unit,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onTargetChange: (String, Boolean) -> Unit,
    onHobbyClick: (Hobby) -> Unit,
    onInviteCodeChange: (String) -> Unit,
    onApplyInvite: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background = if (uiState.step == OnboardingStep.PROMISE) Modifier.dotTexture() else Modifier
    Box(modifier.fillMaxSize().background(UnscrollColors.Cream).then(background)) {
        // Keyed, so that each step starts scrolled to the top.
        key(uiState.step) {
            Column(
                Modifier
                    .safeDrawingPadding()
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (uiState.step != OnboardingStep.PROMISE) StepHeader(uiState.step, onBack)
                when (uiState.step) {
                    OnboardingStep.PROMISE -> WelcomeStep(onNext)
                    OnboardingStep.PERMISSIONS -> PermissionsStep(
                        uiState.permissions,
                        onAllowUsageAccess,
                        onAllowOverlay,
                        onAllowNotifications,
                        onNext
                    )
                    OnboardingStep.APPS -> AppsStep(uiState, onTargetChange, onNext)
                    OnboardingStep.HOBBY -> HobbyStep(uiState.hobby, onHobbyClick, onNext)
                    OnboardingStep.DONE -> DoneStep(uiState, planWeeks, onInviteCodeChange, onApplyInvite, onDone)
                }
            }
        }
    }
}

/** The back arrow and the four-segment progress of the steps after the welcome. */
@Composable
private fun StepHeader(step: OnboardingStep, onBack: () -> Unit) {
    val total = OnboardingStep.entries.size - 1
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircleIconButton(
            UnscrollIcons.Back,
            stringResource(R.string.action_back),
            onBack,
            modifier = Modifier.offset(x = (-8).dp),
            containerColor = Color.Transparent
        )
        SegmentBar(
            filled = step.ordinal,
            total = total,
            description = stringResource(R.string.onboarding_progress, step.ordinal, total),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ColumnScope.WelcomeStep(onNext: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Image(
        painterResource(R.drawable.ic_logo_horizontal),
        contentDescription = stringResource(R.string.app_name),
        modifier = Modifier.semantics { heading() }
    )
    Text(
        buildAnnotatedString {
            append(stringResource(R.string.welcome_tagline_start))
            append(" ")
            withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = UnscrollColors.Ochre)) {
                append(stringResource(R.string.welcome_tagline_emphasis))
            }
        },
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
        color = UnscrollColors.Body
    )
    Spacer(Modifier.weight(1f))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .padding(top = 40.dp)
                .width(300.dp)
                .background(
                    Color.White,
                    RoundedCornerShape(topStart = 64.dp, topEnd = 40.dp, bottomEnd = 72.dp, bottomStart = 48.dp)
                )
                .padding(horizontal = 28.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WishLine(R.string.welcome_card_want, UnscrollColors.Label)
            WishLine(R.string.welcome_card_less, UnscrollColors.Ink, big = true)
            WishLine(R.string.welcome_card_so, UnscrollColors.Label)
            WishLine(R.string.welcome_card_people, UnscrollColors.Teal, big = true)
        }
        Clemi(ClemiMood.SMILE, Modifier.align(Alignment.TopCenter), size = 76.dp)
    }
    Spacer(Modifier.weight(1f))
    Text(
        stringResource(R.string.welcome_promise),
        style = MaterialTheme.typography.bodyMedium,
        color = UnscrollColors.Body,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    PrimaryButton(stringResource(R.string.welcome_start), onNext)
}

@Composable
private fun WishLine(@StringRes text: Int, color: Color, big: Boolean = false) {
    Text(
        stringResource(text),
        style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
        color = color
    )
}

@Composable
private fun StepTitle(@StringRes title: Int, body: String? = null) = StepTitle(stringResource(title), body)

@Composable
private fun StepTitle(title: String, body: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle(title)
        if (body != null) Text(body, style = MaterialTheme.typography.bodyLarge, color = UnscrollColors.Body)
    }
}

@Composable
private fun ColumnScope.PermissionsStep(
    permissions: PermissionState,
    onAllowUsageAccess: () -> Unit,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onNext: () -> Unit
) {
    StepTitle(R.string.onboarding_permissions_title)
    PermissionCard(
        icon = UnscrollIcons.BarChart,
        title = R.string.onboarding_usage_title,
        body = R.string.onboarding_usage_body,
        granted = permissions.usageAccess,
        onAllow = onAllowUsageAccess
    )
    PermissionCard(
        icon = UnscrollIcons.Layers,
        title = R.string.onboarding_overlay_title,
        body = R.string.onboarding_overlay_body,
        granted = permissions.overlay,
        onAllow = onAllowOverlay
    )
    UnscrollCard(outlined = true, padding = PaddingValues(horizontal = 16.dp)) {
        SwitchRow(
            title = stringResource(R.string.onboarding_notifications_title),
            subtitle = stringResource(R.string.onboarding_optional) + " · " +
                stringResource(R.string.onboarding_notifications_body),
            checked = permissions.notifications,
            icon = UnscrollIcons.Bell,
            // Turning it off happens in Android settings, like the others.
            onCheckedChange = { if (!permissions.notifications) onAllowNotifications() }
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconBadge(UnscrollIcons.Lock, Color.Transparent, size = 28.dp, tint = UnscrollColors.Teal)
        StatusText(stringResource(R.string.onboarding_no_blocking), color = UnscrollColors.TealText)
    }
    Spacer(Modifier.weight(1f))
    StepButtons(
        main = if (permissions.needed) R.string.onboarding_continue else R.string.onboarding_turn_on_both,
        enabled = permissions.needed,
        onMain = onNext,
        // The cues need both, but nothing here is required: the person can allow them later.
        onSkip = onNext.takeUnless { permissions.needed }
    )
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    @StringRes title: Int,
    @StringRes body: Int,
    granted: Boolean,
    onAllow: () -> Unit
) {
    UnscrollCard(outlined = true, spacing = 4.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(icon, UnscrollColors.AmberSoft)
            Column(Modifier.weight(1f)) {
                // The switch row is the control; a granted permission is changed in Android settings.
                SwitchRow(
                    title = stringResource(title),
                    subtitle = stringResource(R.string.onboarding_needed),
                    checked = granted,
                    onCheckedChange = { if (!granted) onAllow() }
                )
            }
        }
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = UnscrollColors.Body)
    }
}

@Composable
private fun ColumnScope.AppsStep(
    uiState: OnboardingUiState,
    onTargetChange: (String, Boolean) -> Unit,
    onNext: () -> Unit
) {
    StepTitle(R.string.onboarding_apps_title, stringResource(R.string.onboarding_apps_body))
    TileGrid(uiState.targets) { target, modifier ->
        SelectableTile(
            selected = target.selected,
            onClick = { onTargetChange(target.packageName, !target.selected) },
            modifier = modifier.heightIn(min = 84.dp)
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconBadge(appIcon(target.packageName), UnscrollColors.Cream, size = 40.dp, corner = 12.dp)
                Column {
                    Text(appName(target.packageName), style = MaterialTheme.typography.titleSmall)
                    appDetail(target.packageName)?.let {
                        Text(
                            stringResource(it),
                            style = MaterialTheme.typography.bodySmall,
                            color = UnscrollColors.Label
                        )
                    }
                }
            }
        }
    }
    StatusText(
        pluralStringResource(R.plurals.onboarding_apps_selected, uiState.selectedApps, uiState.selectedApps),
        color = UnscrollColors.Teal
    )
    Spacer(Modifier.weight(1f))
    val any = uiState.selectedApps > 0
    StepButtons(
        main = if (any) R.string.onboarding_apps_looks_good else R.string.onboarding_apps_pick_one,
        enabled = any,
        onMain = onNext
    )
}

@Composable
private fun ColumnScope.HobbyStep(hobby: Hobby?, onHobbyClick: (Hobby) -> Unit, onNext: () -> Unit) {
    StepTitle(R.string.onboarding_hobby_title, stringResource(R.string.onboarding_hobby_body))
    TileGrid(Hobby.entries, Modifier.selectableGroup()) { item, modifier ->
        val look = item.look()
        SelectableTile(
            selected = hobby == item,
            onClick = { onHobbyClick(item) },
            role = Role.RadioButton,
            modifier = modifier.heightIn(min = 132.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IconBadge(look.icon, look.color, size = 48.dp)
                Text(stringResource(item.label), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(look.detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = UnscrollColors.Label
                )
            }
        }
    }
    Spacer(Modifier.weight(1f))
    StepButtons(
        main = if (hobby != null) R.string.onboarding_continue else R.string.onboarding_hobby_pick_one,
        enabled = hobby != null,
        onMain = onNext,
        // A hobby is optional: quests still work without one.
        onSkip = onNext.takeIf { hobby == null }
    )
}

@Composable
private fun ColumnScope.DoneStep(
    uiState: OnboardingUiState,
    planWeeks: Int,
    onInviteCodeChange: (String) -> Unit,
    onApplyInvite: () -> Unit,
    onDone: () -> Unit
) {
    Clemi(ClemiMood.CALM, size = 112.dp)
    StepTitle(stringResource(R.string.onboarding_done_title, planWeeks), stringResource(R.string.onboarding_done_body))
    UnscrollCard(spacing = 14.dp) {
        TimelineRow(
            UnscrollColors.Ink,
            stringResource(R.string.onboarding_done_week1),
            R.string.onboarding_done_week1_body
        )
        TimelineRow(
            UnscrollColors.Teal,
            stringResource(R.string.onboarding_done_later, planWeeks),
            R.string.onboarding_done_later_body
        )
        TimelineRow(
            UnscrollColors.Amber,
            stringResource(R.string.onboarding_done_any_time),
            R.string.onboarding_done_any_time_body
        )
    }
    InviteCodeCard(uiState.invite, onInviteCodeChange, onApplyInvite)
    if (uiState.saveFailed) StatusText(stringResource(R.string.onboarding_save_failed))
    Spacer(Modifier.weight(1f))
    PrimaryButton(stringResource(R.string.onboarding_done_go), onDone, busy = uiState.isSaving)
}

/** The optional invite code. A refusal is only a message here: the person can always go on. */
@Composable
private fun InviteCodeCard(invite: InviteCodeState, onCodeChange: (String) -> Unit, onApply: () -> Unit) {
    UnscrollCard(outlined = true, spacing = 12.dp) {
        Text(stringResource(R.string.onboarding_invite_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.onboarding_invite_body),
            style = MaterialTheme.typography.bodyMedium,
            color = UnscrollColors.Body
        )
        // Once the server has an inviter there is nothing left to type.
        if (!invite.applied) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UnscrollTextField(
                    value = invite.code,
                    onValueChange = onCodeChange,
                    label = stringResource(R.string.onboarding_invite_label),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false
                    ),
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    stringResource(R.string.onboarding_invite_apply),
                    onApply,
                    enabled = invite.canApply,
                    busy = invite.applying,
                    height = 52.dp,
                    modifier = Modifier.width(96.dp).padding(top = 6.dp)
                )
            }
        }
        val error = invite.error
        when {
            error != null -> StatusText(stringResource(error.inviteMessageRes))
            invite.applied -> StatusText(
                stringResource(R.string.onboarding_invite_done),
                color = UnscrollColors.TealText
            )
        }
    }
}

@Composable
private fun TimelineRow(dot: Color, title: String, @StringRes body: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 5.dp).size(12.dp).background(dot, CircleShape))
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = UnscrollColors.Ink)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = UnscrollColors.Body)
        }
    }
}

/** The main button of a step, and a quiet skip link when [onSkip] is given. */
@Composable
private fun StepButtons(@StringRes main: Int, enabled: Boolean, onMain: () -> Unit, onSkip: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PrimaryButton(stringResource(main), onMain, enabled = enabled)
        if (onSkip != null) {
            TextButton(onSkip, Modifier.heightIn(min = 44.dp)) {
                Text(
                    stringResource(R.string.onboarding_skip),
                    style = MaterialTheme.typography.titleSmall,
                    color = UnscrollColors.Label
                )
            }
        }
    }
}

/** Two tiles per row. */
@Composable
private fun <T> TileGrid(items: List<T>, modifier: Modifier = Modifier, tile: @Composable (T, Modifier) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal class HobbyLook(val icon: ImageVector, val color: Color, @StringRes val detail: Int)

internal fun Hobby.look(): HobbyLook = when (this) {
    Hobby.READING -> HobbyLook(UnscrollIcons.Book, UnscrollColors.BlueSoft, R.string.hobby_reading_detail)
    Hobby.DRAWING -> HobbyLook(UnscrollIcons.Pencil, UnscrollColors.AmberSoft, R.string.hobby_drawing_detail)
    Hobby.MUSIC -> HobbyLook(UnscrollIcons.Guitar, Color(0xFFFFE4DB), R.string.hobby_music_detail)
    Hobby.WALKING -> HobbyLook(UnscrollIcons.Walk, UnscrollColors.TealSoft, R.string.hobby_walking_detail)
    Hobby.COOKING -> HobbyLook(UnscrollIcons.Flame, UnscrollColors.AmberPale, R.string.hobby_cooking_detail)
}

private fun appIcon(packageName: String): ImageVector = when (packageName) {
    INSTAGRAM -> UnscrollIcons.Instagram
    TIKTOK -> UnscrollIcons.TikTok
    else -> UnscrollIcons.Layers
}

@StringRes
private fun appDetail(packageName: String): Int? = when (packageName) {
    INSTAGRAM -> R.string.onboarding_app_instagram_detail
    TIKTOK -> R.string.onboarding_app_tiktok_detail
    else -> null
}

private const val INSTAGRAM = "com.instagram.android"
private const val TIKTOK = "com.zhiliaoapp.musically"

/** A readable name for the default apps. Other packages are shown as they are. */
@Composable
internal fun appName(packageName: String): String = when (packageName) {
    INSTAGRAM -> stringResource(R.string.app_instagram)
    TIKTOK -> stringResource(R.string.app_tiktok)
    else -> packageName
}
