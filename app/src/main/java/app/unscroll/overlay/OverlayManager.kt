package app.unscroll.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import app.unscroll.R
import app.unscroll.engine.interventions.InterventionDecision

/**
 * Renders the ambient interventions: the tint and the time bar share one full-screen, touch-through
 * `TYPE_APPLICATION_OVERLAY` window; haptics and system grayscale need no window. Cards are #15.
 *
 * Pass every tick's decisions to [render]: a layer stays on only while its decision is in the list. Call [clear] when
 * the person leaves the target app or the service stops. Call from the main thread.
 *
 * Use the one instance in `AppContainer`: two touch-through windows of one app add up past the 0.8 opacity limit
 * and block touches, and two instances would undo each other's grayscale.
 */
class OverlayManager(
    private val context: Context,
    private val haptics: Haptics = Haptics(context),
    private val grayscale: SystemGrayscale = SystemGrayscale.create(context)
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val tint = TintLayer(context, WINDOW_ALPHA)
    private val timeBar = TimeBarLayer(context)
    private val root = FrameLayout(context).apply {
        importantForAccessibility = FrameLayout.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(
            tint,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        addView(
            timeBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                context.resources.getDimensionPixelSize(R.dimen.overlay_time_bar_height),
                Gravity.TOP
            )
        )
    }
    private var attached = false

    init {
        // A grayscale left on by a killed process is undone as soon as the overlay exists again.
        grayscale.restore()
    }

    val isShowing: Boolean get() = attached

    /** False until `WRITE_SECURE_SETTINGS` is granted over adb: then only the tint fade is used. */
    val canUseGrayscale: Boolean get() = grayscale.isAllowed

    fun render(decisions: List<InterventionDecision>) {
        val state = AmbientState.from(decisions)
        if (state.pulse) haptics.pulse()
        if (state.grayscale) grayscale.enable() else grayscale.restore()

        if (state.tint == null && state.timeBarProgress == null) {
            tint.update(null)
            timeBar.update(null)
            detach()
            return
        }
        if (!attach()) return
        tint.update(state.tint)
        timeBar.update(state.timeBarProgress)
    }

    /** Removes every layer and restores the display colours. */
    fun clear() {
        tint.update(null)
        timeBar.update(null)
        detach()
        grayscale.restore()
    }

    private fun attach(): Boolean {
        if (attached) return true
        if (!Settings.canDrawOverlays(context)) return false
        try {
            windowManager.addView(root, layoutParams())
            attached = true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not add overlay", e)
        }
        return attached
    }

    private fun detach() {
        if (!attached) return
        attached = false
        try {
            windowManager.removeView(root)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not remove overlay", e)
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Android 12+ only lets touches pass through an untrusted overlay whose window alpha is <= 0.8. The
        // window stays at that limit and each layer sets its own strength.
        alpha = WINDOW_ALPHA
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        // Android 11+: cover the status and navigation bars too.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
    }

    private companion object {
        const val TAG = "OverlayManager"
        const val WINDOW_ALPHA = AmbientState.MAX_TOUCH_THROUGH_ALPHA
    }
}
