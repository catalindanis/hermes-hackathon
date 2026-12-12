package app.unscroll.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import app.unscroll.R

/**
 * Spike version: one full-screen, touch-through tint window over the target app. #14 grows this into layers.
 * Call from the main thread.
 */
class OverlayManager(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    val isShowing: Boolean get() = view != null

    fun show() {
        if (view != null || !Settings.canDrawOverlays(context)) return
        val tint = View(context).apply { setBackgroundColor(context.getColor(R.color.overlay_test_tint)) }
        val params =
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                // Android 12+ only lets touches pass through an untrusted overlay whose window alpha is <= 0.8.
                alpha = TEST_TINT_ALPHA.coerceAtMost(MAX_TOUCH_THROUGH_ALPHA)
            }
        try {
            windowManager.addView(tint, params)
            view = tint
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not add overlay", e)
        }
    }

    fun hide() {
        val current = view ?: return
        view = null
        try {
            windowManager.removeView(current)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not remove overlay", e)
        }
    }

    private companion object {
        const val TAG = "OverlayManager"
        const val TEST_TINT_ALPHA = 0.35f
        const val MAX_TOUCH_THROUGH_ALPHA = 0.8f
    }
}
