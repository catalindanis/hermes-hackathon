package app.unscroll.overlay.cards

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A direction a card can be swiped off screen in. */
enum class SwipeDirection { LEFT, RIGHT, UP, DOWN }

/** The axis a drag locked onto with its first movement. */
enum class SwipeAxis { HORIZONTAL, VERTICAL }

/** When a swipe closes a card. Pure, so it is unit tested; the modifiers below only feed it. */
object SwipeDismiss {
    /** A drag past this share of the card's width (sideways) or height (up/down) closes it. */
    const val DISTANCE_FRACTION = 0.35f

    /** The card fades to this alpha as it reaches the edge. */
    const val MIN_ALPHA = 0.4f

    fun lockAxis(dx: Float, dy: Float): SwipeAxis = if (abs(dx) >= abs(dy)) SwipeAxis.HORIZONTAL else SwipeAxis.VERTICAL

    /** Keeps [offset] on [axis] to the sides the card may leave by: 0 toward a side it may not. */
    fun clamp(offset: Float, axis: SwipeAxis, directions: Set<SwipeDirection>): Float {
        val (negative, positive) = when (axis) {
            SwipeAxis.HORIZONTAL -> SwipeDirection.LEFT to SwipeDirection.RIGHT
            SwipeAxis.VERTICAL -> SwipeDirection.UP to SwipeDirection.DOWN
        }
        val min = if (negative in directions) Float.NEGATIVE_INFINITY else 0f
        val max = if (positive in directions) Float.POSITIVE_INFINITY else 0f
        return offset.coerceIn(min, max)
    }

    /**
     * True when a drag released at [offset] (already clamped) with [velocity] on the same axis closes a card of
     * [extent] px: far enough, or flung at [flingVelocity] px/s or faster the way it was dragged.
     */
    fun shouldDismiss(offset: Float, extent: Float, velocity: Float, flingVelocity: Float): Boolean {
        if (offset == 0f || extent <= 0f) return false
        if (abs(offset) >= extent * DISTANCE_FRACTION) return true
        return abs(velocity) >= flingVelocity && sign(velocity) == sign(offset)
    }

    fun alpha(offset: Float, extent: Float): Float {
        if (extent <= 0f) return 1f
        val progress = (abs(offset) / extent).coerceIn(0f, 1f)
        return 1f - progress * (1f - MIN_ALPHA)
    }
}

private val FlingVelocity = 1000.dp // per second
private const val EXIT_MS = 150

/**
 * Lets the card be swiped off in [directions], like a notification, and then calls [onClose]. A drag that is too short
 * springs back. Taps still reach the card's buttons: a drag only starts past the touch slop. Put it before any padding
 * so the card leaves the screen whole. For a card without its own scroll.
 */
@Composable
fun Modifier.swipeToClose(directions: Set<SwipeDirection>, onClose: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onClose)
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    var height by remember { mutableIntStateOf(0) }
    var settle by remember { mutableStateOf<Job?>(null) }
    var closing by remember { mutableStateOf(false) }

    return this
        .onSizeChanged {
            width = it.width
            height = it.height
        }
        .graphicsLayer {
            translationX = offsetX
            translationY = offsetY
            alpha = minOf(SwipeDismiss.alpha(offsetX, width.toFloat()), SwipeDismiss.alpha(offsetY, height.toFloat()))
        }
        .pointerInput(directions) {
            val flingPx = FlingVelocity.toPx()

            // Both offsets go back to 0, or the locked one leaves the screen (and the other goes back).
            fun settleTo(axis: SwipeAxis, dismiss: Boolean) {
                val horizontal = axis == SwipeAxis.HORIZONTAL
                val extent = (if (horizontal) width else height).toFloat()
                val spec = if (dismiss) tween<Float>(EXIT_MS) else spring()
                val targetX = if (dismiss && horizontal) sign(offsetX) * extent else 0f
                val targetY = if (dismiss && !horizontal) sign(offsetY) * extent else 0f
                if (dismiss) closing = true
                settle = scope.launch {
                    val x = launch { animate(offsetX, targetX, animationSpec = spec) { v, _ -> offsetX = v } }
                    val y = launch { animate(offsetY, targetY, animationSpec = spec) { v, _ -> offsetY = v } }
                    x.join()
                    y.join()
                    if (dismiss) close()
                }
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // A card that is leaving ignores new touches, so its exit always finishes.
                if (closing) return@awaitEachGesture
                val tracker = VelocityTracker()
                var axis = SwipeAxis.HORIZONTAL
                // The card moves under the finger, so track the drag's own sum, not the local position.
                var total = Offset.Zero

                fun move(change: PointerInputChange, delta: Offset) {
                    change.consume()
                    total += delta
                    tracker.addPosition(change.uptimeMillis, total)
                    when (axis) {
                        SwipeAxis.HORIZONTAL ->
                            offsetX = SwipeDismiss.clamp(offsetX + delta.x, SwipeAxis.HORIZONTAL, directions)
                        SwipeAxis.VERTICAL ->
                            offsetY = SwipeDismiss.clamp(offsetY + delta.y, SwipeAxis.VERTICAL, directions)
                    }
                }

                val start = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
                    settle?.cancel()
                    axis = SwipeDismiss.lockAxis(overSlop.x, overSlop.y)
                    move(change, overSlop)
                } ?: return@awaitEachGesture

                val completed = drag(start.id) { change -> move(change, change.positionChange()) }
                if (!completed) {
                    // A cancel by the system springs back rather than closing the card.
                    settleTo(axis, dismiss = false)
                    return@awaitEachGesture
                }
                // The lift counts too, so a drag that stopped before lifting is not a fling.
                currentEvent.changes.firstOrNull { it.id == start.id }?.let {
                    tracker.addPosition(it.uptimeMillis, total)
                }
                val velocity = tracker.calculateVelocity()
                val horizontal = axis == SwipeAxis.HORIZONTAL
                val dismiss = SwipeDismiss.shouldDismiss(
                    if (horizontal) offsetX else offsetY,
                    (if (horizontal) width else height).toFloat(),
                    if (horizontal) velocity.x else velocity.y,
                    flingPx
                )
                settleTo(axis, dismiss)
            }
        }
}

/**
 * Lets a bottom sheet whose content scrolls be dragged down to close it, then calls [onClose]. The sheet takes the
 * downward drag its scroll can't use (at the top, or content that fits), so scrolling inside keeps working.
 */
@Composable
fun Modifier.dragDownToClose(onClose: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onClose)
    val flingPx = with(LocalDensity.current) { FlingVelocity.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    var settle by remember { mutableStateOf<Job?>(null) }
    var closing by remember { mutableStateOf(false) }

    val connection = remember(flingPx) {
        object : NestedScrollConnection {
            /** Moves the sheet by [delta] (never above its place) and returns what it used. */
            fun dragBy(delta: Float): Offset {
                settle?.cancel()
                val next = SwipeDismiss.clamp(offset + delta, SwipeAxis.VERTICAL, setOf(SwipeDirection.DOWN))
                val used = next - offset
                offset = next
                return Offset(0f, used)
            }

            // An upward drag first gives back what the sheet moved down.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (closing || source != NestedScrollSource.UserInput) return Offset.Zero
                if (offset <= 0f || available.y >= 0f) return Offset.Zero
                return dragBy(available.y)
            }

            // What the scroll left of a downward drag moves the sheet.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (closing || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                return dragBy(available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (closing || offset <= 0f) return Velocity.Zero
                val extent = height.toFloat()
                val dismiss = SwipeDismiss.shouldDismiss(offset, extent, available.y, flingPx)
                if (dismiss) closing = true
                val start = offset
                settle = scope.launch {
                    val target = if (dismiss) extent else 0f
                    val spec = if (dismiss) tween<Float>(EXIT_MS) else spring()
                    animate(start, target, animationSpec = spec) { value, _ -> offset = value }
                    if (dismiss) close()
                }
                return available
            }
        }
    }

    return this
        .onSizeChanged { height = it.height }
        .graphicsLayer {
            translationY = offset
            alpha = SwipeDismiss.alpha(offset, height.toFloat())
        }
        .nestedScroll(connection)
}
