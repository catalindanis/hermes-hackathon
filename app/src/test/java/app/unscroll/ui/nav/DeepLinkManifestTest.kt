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

/** The links the app shares must open it: each needs an intent filter in AndroidManifest.xml. */
@RunWith(RobolectricTestRunner::class)
class DeepLinkManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun groupJoinLinksOpenTheApp() {
        assertEquals(MainActivity::class.java.name, activityFor(Routes.joinLink("ABC234")))
    }

    @Test
    fun referralLinksOpenTheApp() {
        assertEquals(MainActivity::class.java.name, activityFor(Routes.inviteLink("ABC234")))
    }

    @Test
    fun giftLinksNoLongerOpenTheApp() {
        assertEquals(null, activityFor("clemio://gift/ABC234"))
    }

    private fun activityFor(link: String): String? {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(context.packageName)
        return context.packageManager.queryIntentActivities(intent, 0).singleOrNull()?.activityInfo?.name
    }
}
