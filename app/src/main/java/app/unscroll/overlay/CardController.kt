package app.unscroll.overlay

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import app.unscroll.engine.catalog.PromptCatalog
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.interventions.InterventionDecision
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.time.Clock
import app.unscroll.overlay.cards.CardActions
import app.unscroll.overlay.cards.CardExit
import app.unscroll.overlay.cards.CardMapper
import app.unscroll.overlay.cards.CardOutcome
import app.unscroll.overlay.cards.CardRecorder
import app.unscroll.overlay.cards.CardUiState
import app.unscroll.overlay.cards.CardViewModel
import app.unscroll.overlay.cards.InterventionCard
import app.unscroll.overlay.cards.StringKeys
import app.unscroll.overlay.cards.SuggestionPicker
import app.unscroll.ui.theme.UnscrollTheme
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shows the card interventions, each in its own touchable `TYPE_APPLICATION_OVERLAY` window: the breath pause
 * covers the screen, the wind-down chip sits at the top, and the stopping point and soft landing at the bottom,
 * so the app around them stays usable. A new card of the same kind replaces the old one. Without the overlay
 * permission nothing is shown. Call from the main thread.
 *
 * @param onOutcome every rating and "I don't need this now", for the bandit's reward.
 * @param onDismissed a card was dismissed ([CardExit.WENT_HOME] or [CardExit.DISMISSED]), on the main thread. The
 * intervention coordinator asks the policy what follows (the soft landing).
 */
class CardController(
    private val context: Context,
    private val prompts: PromptCatalog,
    private val suggestions: SuggestionPicker,
    private val config: AppConfig,
    private val recorder: CardRecorder,
    private val clock: Clock,
    var onOutcome: (CardOutcome) -> Unit = {},
    var onDismissed: (InterventionId) -> Unit = {}
) {
    private class CardWindow(val view: ComposeView, val owner: OverlayLifecycleOwner, val viewModel: CardViewModel)

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val strings = StringKeys(context)
    private val windows = mutableMapOf<InterventionId, CardWindow>()

    // Outlives each card so its writes finish after the window is gone. A failed write is logged, never thrown.
    private val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main +
                CoroutineExceptionHandler { _, e -> Log.w(TAG, "Could not save a card result", e) }
        )

    fun isShowing(id: InterventionId): Boolean = id in windows

    /**
     * Shows the card for [decision]. [openId] is the `OpenEvent` of the open, whose outcome the breath pause sets.
     * Returns false if not shown.
     */
    fun show(decision: InterventionDecision, openId: Long? = null): Boolean {
        check(Looper.myLooper() == Looper.getMainLooper()) { "CardController.show must run on the main thread" }
        if (!Settings.canDrawOverlays(context)) return false
        // A bad catalog or a window error must never crash the service that calls this.
        return try {
            showCard(decision, openId)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show the ${decision.id} card", e)
            false
        }
    }

    private fun showCard(decision: InterventionDecision, openId: Long?): Boolean {
        val suggestion = if (decision.id == InterventionId.SOFT_LANDING) suggestions.pick() else null
        val initial = CardMapper.toUiState(decision, prompts, suggestion, config.openPause.minSeconds) ?: return false
        val prompt = promptText(initial) ?: return false
        hide(decision.id)

        lateinit var window: CardWindow
        val viewModel = CardViewModel(
            initial,
            openId,
            recorder,
            clock,
            scope,
            onOutcome = { onOutcome(it) },
            // Removed on the next frame, not inside the click that ended the card.
            // Only if this card is still the one shown: a newer card of the same kind may have replaced it.
            onExit = { exit -> scope.launch { if (windows[decision.id] === window) onCardExit(decision.id, exit) } }
        )
        val actions = CardActions(
            onRate = viewModel::rate,
            onSkipCountdown = viewModel::skipCountdown,
            onDontNeed = viewModel::dontNeedThis,
            onOpenAnyway = viewModel::openAnyway,
            onAccept = viewModel::acceptSuggestion,
            onClose = viewModel::close
        )
        val reduceMotion = animationsOff()
        val view = ComposeView(context).apply {
            setContent {
                UnscrollTheme {
                    val state by viewModel.uiState.collectAsState()
                    InterventionCard(state, prompt, reduceMotion, actions)
                }
            }
        }
        val owner = OverlayLifecycleOwner().also { it.attachTo(view) }
        window = CardWindow(view, owner, viewModel)
        try {
            windowManager.addView(view, layoutParams(decision.id))
        } catch (e: RuntimeException) {
            owner.destroy()
            Log.w(TAG, "Could not add the ${decision.id} card", e)
            return false
        }
        windows[decision.id] = window
        viewModel.start()
        return true
    }

    fun hide(id: InterventionId) {
        val window = windows.remove(id) ?: return
        window.viewModel.dispose()
        window.owner.destroy()
        try {
            windowManager.removeView(window.view)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not remove the $id card", e)
        }
    }

    fun hideAll() = windows.keys.toList().forEach(::hide)

    /** Hides every card but those in [keep]. */
    fun hideAllExcept(keep: Set<InterventionId>) = windows.keys.filterNot { it in keep }.forEach(::hide)

    private fun onCardExit(id: InterventionId, exit: CardExit) {
        hide(id)
        if (exit == CardExit.WENT_HOME) goHome()
        if (exit != CardExit.CLOSED) onDismissed(id)
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            // The overlay permission lets the app start an activity from the background.
            context.startActivity(home)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No home screen to go to", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to open the home screen", e)
        }
    }

    private fun promptText(state: CardUiState): String? {
        val promptRes = strings.resId(state.textKey).takeIf { it != 0 } ?: return null
        val suggestionKey = state.suggestionKey ?: return context.getString(promptRes)
        val suggestionRes = strings.resId(suggestionKey).takeIf { it != 0 } ?: return null
        return context.getString(promptRes, context.getString(suggestionRes))
    }

    private fun animationsOff(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun layoutParams(id: InterventionId): WindowManager.LayoutParams {
        val fullScreen = id == InterventionId.OPEN_PAUSE
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Not focusable: the app keeps the keyboard, and touches outside a small card reach it.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = if (id == InterventionId.WIND_DOWN) Gravity.TOP else Gravity.BOTTOM
        }
    }

    private companion object {
        const val TAG = "CardController"
    }
}
