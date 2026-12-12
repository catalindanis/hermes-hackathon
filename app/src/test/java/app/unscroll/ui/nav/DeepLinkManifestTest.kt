package app.unscroll.ui.nav

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.unscroll.MainActivity
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeepLinkManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun anInviteLinkOpensTheApp() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Routes.joinLink("ABC234")))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(context.packageName)

        val activities = context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name }

        assertEquals(listOf(MainActivity::class.java.name), activities)
    }
}
