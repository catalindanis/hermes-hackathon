package app.unscroll.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.animation.DecelerateInterpolator
import app.unscroll.R

/**
 * A slim bar across the top of the screen that fills toward the stopping point. The fill glides to each new value,
 * unless the system's "remove animations" setting is on: then it jumps.
 */
class TimeBarLayer(context: Context) : View(context) {
    private val trackPaint = Paint().apply { color = context.getColor(R.color.overlay_time_bar_track) }
    private val fillPaint = Paint().apply { color = context.getColor(R.color.overlay_time_bar_fill) }
    private var progress = 0f
    private var target: Float? = null
    private var animator: ValueAnimator? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
    }

    /** [target] is the fill fraction, 0..1, or null to hide the bar. */
    fun update(target: Float?) {
        if (target == this.target && visibility == VISIBLE) return
        this.target = target
        if (target == null) {
            animator?.cancel()
            progress = 0f
            visibility = GONE
            return
        }
        val wasHidden = visibility != VISIBLE
        visibility = VISIBLE
        animator?.cancel()
        if (wasHidden || !ValueAnimator.areAnimatorsEnabled()) {
            progress = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = resources.getInteger(R.integer.overlay_time_bar_glide_ms).toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, trackPaint)
        val fill = if (layoutDirection == LAYOUT_DIRECTION_RTL) w - w * progress else 0f
        canvas.drawRect(fill, 0f, fill + w * progress, h, fillPaint)
    }
}
