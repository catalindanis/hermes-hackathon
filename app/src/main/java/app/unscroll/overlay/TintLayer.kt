package app.unscroll.overlay

import android.content.Context
import android.view.View
import app.unscroll.R

/**
 * A full-screen colour wash. The overlay window has a fixed alpha of [windowAlpha], so the view's own alpha is scaled
 * up to make the visible strength match [Tint.alpha].
 */
class TintLayer(context: Context, private val windowAlpha: Float) : View(context) {
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
    }

    fun update(tint: Tint?) {
        if (tint == null) {
            visibility = GONE
            return
        }
        val colour = when (tint.variant) {
            TintVariant.MUTED -> R.color.overlay_tint_muted
            TintVariant.WARM -> R.color.overlay_tint_warm
        }
        setBackgroundColor(context.getColor(colour))
        alpha = (tint.alpha / windowAlpha).coerceIn(0f, 1f)
        visibility = VISIBLE
    }
}
