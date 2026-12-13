package app.unscroll

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.unscroll.ui.AppRoot
import app.unscroll.ui.theme.UnscrollTheme

class MainActivity : ComponentActivity() {
    private var newLink by mutableStateOf<Uri?>(null)

    // The link that started this activity. The navigation graph reads it by itself; onboarding needs it too.
    private var launchLink by mutableStateOf<Uri?>(null)

    // Survives recreation: Android hands back the original launching intent, which still holds the link.
    private var launchLinkConsumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Registered here, not in Compose: a recreated activity gets the new intent before it composes.
        addOnNewIntentListener { intent -> intent.data?.let { newLink = it } }
        launchLinkConsumed = savedInstanceState?.getBoolean(STATE_LINK_CONSUMED) == true
        if (launchLinkConsumed) intent = Intent(intent).setData(null)
        launchLink = intent.data
        // The app theme is always light, so the system bars always get dark icons, even in system dark mode.
        val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
        val container = (application as UnscrollApp).container
        setContent {
            UnscrollTheme {
                AppRoot(
                    container,
                    newLink = newLink,
                    onNewLinkHandled = { newLink = null },
                    launchLink = launchLink,
                    onLaunchLinkHandled = ::onLaunchLinkHandled
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LINK_CONSUMED, launchLinkConsumed)
    }

    /**
     * Onboarding took the code of the launching link. Without this the navigation graph, created once onboarding is
     * done, would read the same link and open the "codes are entered when you start" notice.
     */
    private fun onLaunchLinkHandled() {
        launchLinkConsumed = true
        launchLink = null
        intent = Intent(intent).setData(null)
    }

    private companion object {
        const val STATE_LINK_CONSUMED = "launchLinkConsumed"
    }
}
