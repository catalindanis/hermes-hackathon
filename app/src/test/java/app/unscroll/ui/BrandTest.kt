package app.unscroll.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.unscroll.R
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BrandTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theAppIsCalledClemioAndHasItsOwnIcon() {
        val info = context.applicationInfo

        assertEquals("Clemio", context.getString(info.labelRes))
        assertEquals(R.mipmap.ic_launcher, info.icon)
    }

    @Test
    fun noUserFacingStringKeepsTheOldName() {
        val withOldName = R.string::class.java.fields
            .filter { context.getString(it.getInt(null)).contains("Unscroll") }
            .map { it.name }

        assertEquals(emptyList(), withOldName)
    }
}
