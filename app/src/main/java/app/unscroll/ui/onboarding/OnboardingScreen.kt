package app.unscroll.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.unscroll.R
import app.unscroll.ui.components.PlaceholderScreen

@Composable
fun OnboardingScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(title = stringResource(R.string.onboarding_title), modifier = modifier)
}
