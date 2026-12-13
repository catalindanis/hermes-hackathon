package app.unscroll.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Kept apart from Clemi.kt, whose Android paths can't be built in a JVM test.

/** The stage of a ripe clementine, which is also how Clemi looks everywhere else in the app. */
const val CLEMI_RIPE_STAGE = 4

private val Unripe = Color(0xFF7DBB4A)
private val Body = Color(0xFFF5A524)

/**
 * The mouth of a growing Clemi, from sad to happy: sad for the first two stages, so growing feels earned. [MOOD] leaves
 * it to the [ClemiMood].
 */
internal enum class ClemiMouth { SAD, FLAT, SOFT_SMILE, MOOD }

/** What changes with the growth stage. */
internal data class ClemiLook(
    val scale: Float,
    val body: Color,
    val mouth: ClemiMouth,
    val secondLeaf: Boolean,
    val shine: Boolean,
    val cheeks: Boolean
)

/**
 * The drawing for [stage] of [stages]. The config sets how many stages there are, and the art has five, so the
 * first and the last stage always look unripe and ripe.
 */
fun clemiArtStage(stage: Int, stages: Int): Int =
    if (stage >= stages - 1) CLEMI_RIPE_STAGE else stage * CLEMI_RIPE_STAGE / (stages - 1)

internal fun clemiLook(stage: Int): ClemiLook {
    val grown = stage.coerceIn(0, CLEMI_RIPE_STAGE)
    val ripeness = grown.toFloat() / CLEMI_RIPE_STAGE
    return ClemiLook(
        scale = SMALLEST_SCALE + (1f - SMALLEST_SCALE) * ripeness,
        body = lerp(Unripe, Body, ripeness),
        mouth = when (grown) {
            0, 1 -> ClemiMouth.SAD
            2 -> ClemiMouth.FLAT
            3 -> ClemiMouth.SOFT_SMILE
            else -> ClemiMouth.MOOD
        },
        secondLeaf = grown >= 1,
        shine = grown >= 2,
        cheeks = grown >= 3
    )
}

private const val SMALLEST_SCALE = 0.6f
