package app.unscroll.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.assertTrue
import org.junit.Test

class ThemeColorsTest {
    private val schemes = mapOf("light" to LightColors, "dark" to DarkColors)

    @Test
    fun errorColorsAreAmberNotRed() {
        schemes.forEach { (name, scheme) ->
            listOf(scheme.error, scheme.errorContainer).forEach { color ->
                val hue = hue(color)
                assertTrue(hue in 30f..50f, "$name error hue $hue is not amber")
            }
        }
    }

    @Test
    fun textIsReadableOnItsBackground() {
        schemes.forEach { (name, scheme) ->
            textPairs(scheme).forEachIndexed { index, (text, background) ->
                val ratio = contrast(text, background)
                assertTrue(ratio >= MIN_CONTRAST, "$name pair $index has contrast $ratio")
            }
        }
    }

    private fun textPairs(c: ColorScheme) = listOf(
        c.onPrimary to c.primary,
        c.onPrimaryContainer to c.primaryContainer,
        c.onSecondary to c.secondary,
        c.onSecondaryContainer to c.secondaryContainer,
        c.onTertiary to c.tertiary,
        c.onTertiaryContainer to c.tertiaryContainer,
        c.onBackground to c.background,
        c.onSurface to c.surface,
        c.onSurfaceVariant to c.surfaceVariant,
        c.onSurfaceVariant to c.surfaceContainer,
        c.onError to c.error,
        c.onErrorContainer to c.errorContainer,
        c.error to c.background,
        c.primary to c.background
    )

    /** WCAG contrast ratio. */
    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    /** Hue in degrees, for colors where red is the strongest channel (reds, oranges, ambers). */
    private fun hue(color: Color): Float {
        val min = minOf(color.red, color.green, color.blue)
        return 60f * (color.green - color.blue) / (color.red - min)
    }

    private companion object {
        const val MIN_CONTRAST = 4.5f
    }
}
