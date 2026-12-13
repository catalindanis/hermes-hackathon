package app.unscroll.ui.invite

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.R
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.ReferralSummary
import app.unscroll.ui.components.BackBar
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.PrimaryButton
import app.unscroll.ui.components.SecondaryButton
import app.unscroll.ui.components.SectionLabel
import app.unscroll.ui.components.StatusText
import app.unscroll.ui.components.UnscrollCard
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.nav.Routes
import app.unscroll.ui.theme.UnscrollColors

/**
 * The person's referral code with Share, and how many friends joined and qualified. Open from day 1 (ADR 0007).
 * [openedFromLink] is true when an invite link opened it after onboarding, where a code can no longer be used, so it
 * says so.
 */
@Composable
fun InviteScreen(
    uiState: InviteUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    openedFromLink: Boolean = false
) {
    Column(modifier.fillMaxSize()) {
        BackBar(onBack, title = stringResource(R.string.invite_title))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (openedFromLink) StatusText(stringResource(R.string.invite_link_after_onboarding))
            Text(
                stringResource(R.string.invite_body),
                style = MaterialTheme.typography.bodyLarge,
                color = UnscrollColors.Body
            )
            val code = uiState.code
            when {
                code != null -> {
                    CodeCard(code)
                    CountsCard(uiState.referrals, loading = uiState.isLoading)
                }
                uiState.isLoading -> LoadingScreen(Modifier.height(160.dp))
                else -> uiState.error?.let { LoadFailed(it, onRetry) }
            }
        }
    }
}

@Composable
private fun CodeCard(code: String) {
    val context = LocalContext.current
    // TalkBack reads the letters one by one instead of trying to pronounce the code.
    val spoken = stringResource(R.string.invite_code_description, code.toList().joinToString(" "))
    UnscrollCard(spacing = 12.dp) {
        SectionLabel(stringResource(R.string.invite_code_label))
        Text(
            code,
            style = MaterialTheme.typography.headlineLarge.copy(letterSpacing = 4.sp, fontWeight = FontWeight.Bold),
            color = UnscrollColors.Ink,
            modifier = Modifier.semantics { contentDescription = spoken }
        )
        PrimaryButton(
            stringResource(R.string.invite_share),
            onClick = { shareInvite(context, code) },
            modifier = Modifier.fillMaxWidth(),
            icon = UnscrollIcons.Share
        )
    }
}

/** Counts only, never who joined. Without a read yet, a quiet line instead. */
@Composable
private fun CountsCard(referrals: ReferralSummary?, loading: Boolean) {
    UnscrollCard(outlined = true, spacing = 6.dp) {
        SectionLabel(stringResource(R.string.invite_counts_title))
        if (referrals == null) {
            if (!loading) StatusText(stringResource(R.string.invite_counts_unavailable))
            return@UnscrollCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CountLine(pluralStringResource(R.plurals.invite_joined, referrals.invited, referrals.invited))
            CountLine(pluralStringResource(R.plurals.invite_qualified, referrals.qualified, referrals.qualified))
            CountLine(pluralStringResource(R.plurals.invite_days_earned, referrals.bonusDays, referrals.bonusDays))
        }
        Text(
            stringResource(R.string.invite_counts_note),
            style = MaterialTheme.typography.bodySmall,
            color = UnscrollColors.Label
        )
    }
}

@Composable
private fun CountLine(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = UnscrollColors.Ink)
}

@Composable
private fun LoadFailed(error: RemoteError, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusText(stringResource(error.inviteMessageRes))
        // A build without a server stays without one: nothing to retry.
        if (error.kind != RemoteError.Kind.OFFLINE) SecondaryButton(stringResource(R.string.invite_retry), onRetry)
    }
}

/** Opens the share sheet with the referral link and the code itself. */
internal fun shareInvite(context: Context, code: String) {
    // The name of the onboarding card, so the share text always says what the person will see.
    val field = context.getString(R.string.onboarding_invite_title)
    val message = context.getString(R.string.invite_share_text, Routes.inviteLink(code), code, field)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.invite_share)))
}
