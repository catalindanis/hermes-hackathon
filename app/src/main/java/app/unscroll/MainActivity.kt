package app.unscroll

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Registered here, not in Compose: a recreated activity gets the new intent before it composes.
        addOnNewIntentListener { intent -> intent.data?.let { newLink = it } }
        // The app theme is always light, so the system bars always get dark icons, even in system dark mode.
        val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
        val container = (application as UnscrollApp).container
        setContent {
            UnscrollTheme {
                AppRoot(container, newLink = newLink, onNewLinkHandled = { newLink = null })
            }
        }
    }
}
