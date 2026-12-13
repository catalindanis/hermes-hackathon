package app.unscroll.ui.mandarin

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class RipeCardTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun theCardSaysTheMandarinIsRipe() {
        assertEquals(RipeCardText(title = "My clementine is ripe", brand = "Clemio"), ripeCardText(app))
    }

    @Test
    fun theCardNeverShowsNumbersAppsOrMinutes() {
        val text = ripeCardText(app)
        val words = "${text.title} ${text.brand}".lowercase()
        assertTrue(words.none { it.isDigit() }, "no numbers on the card: $words")
        listOf("minute", "hour", "app ", "apps", "open", "day", "week", "good").forEach {
            assertFalse(words.contains(it), "the card must not mention '$it': $words")
        }
    }

    // Drawing needs the native bitmap code, which Robolectric doesn't run, so the picture is checked on a device.
    @Test
    fun theCardIsOneFileInTheCache() {
        assertEquals(File(app.cacheDir, "share" + File.separator + "clemi-ripe.png"), ripeCardFile(app))
    }

    // FileProvider can't map a Windows path to an address on the test JVM, so only its declaration is checked.
    @Test
    fun theProviderIsDeclaredPrivateAndGrantsOnlyWhatIsShared() {
        val provider = app.packageManager.resolveContentProvider(ripeCardAuthority(app), 0)!!

        assertEquals("app.unscroll.fileprovider", ripeCardAuthority(app))
        assertEquals("androidx.core.content.FileProvider", provider.name)
        assertFalse(provider.exported)
        assertTrue(provider.grantUriPermissions)
    }

    @Test
    fun sharingOpensTheChooserWithAPngAndReadAccessToThatFileOnly() {
        val uri = Uri.parse("content://app.unscroll.fileprovider/share/clemi-ripe.png")

        // The card is shared from the Today screen, so from an activity.
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

        shareRipeCard(activity, uri)

        val chooser = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/png", send.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertFalse(send.hasExtra(Intent.EXTRA_TEXT), "the card goes alone: no code, no link")
    }
}
