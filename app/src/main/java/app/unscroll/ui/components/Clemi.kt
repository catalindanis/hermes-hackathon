package app.unscroll.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How the mascot looks. */
enum class ClemiMood { SMILE, CALM, WOW }

private const val VIEWBOX = 64f

/** Where the body ends in the viewbox. */
private const val BOTTOM = 60.5f
private const val LEAF_SWING = 60f
private val Ink = Color(0xFF16181D)
private val Shine = Color(0xFFFFD48A)
private val LeafDark = Color(0xFF2F9E6E)
private val LeafLight = Color(0xFF4CC38A)
private val Cheek = Color(0x73FF7A59)

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private val bigLeaf = path("M32 17c1-6 6-10 13-10-1 7-6 11-12 11z")
private val smallLeaf = path("M32 18c-2-5-6-8-12-8 1 6 5 9 11 9z")
private val smile = path("M27.5 47.5q4.5 3.6 9 0")
private val frown = path("M27.5 50q4.5-3.6 9 0")
private val softSmile = path("M28 48q4 2 8 0")
private val closedEyes = path("M21.5 40q3 2.4 6 0M36.5 40q3 2.4 6 0")

/**
 * Clemi, the amber blob with a two-leaf sprout, drawn from the handoff's 64 x 64 SVG. A lower growth [stage] is
 * smaller, greener and sadder; [leafGrowth] unfurls the leaves from 0 to 1. Decorative unless a [description] is
 * given.
 */
@Composable
fun Clemi(
    mood: ClemiMood,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    description: String? = null,
    stage: Int = CLEMI_RIPE_STAGE,
    leafGrowth: Float = 1f
) {
    val described = if (description != null) modifier.semantics { contentDescription = description } else modifier
    Canvas(described.size(size)) { drawClemiMascot(mood, stage, leafGrowth) }
}

/** Draws Clemi to fill this scope's size. Also used to render the share card off-screen. */
internal fun DrawScope.drawClemiMascot(mood: ClemiMood, stage: Int = CLEMI_RIPE_STAGE, leafGrowth: Float = 1f) {
    val look = clemiLook(stage)
    scale(size.width / VIEWBOX, size.height / VIEWBOX, pivot = Offset.Zero) {
        // Grows from the ground up, so a small Clemi sits where a big one does.
        scale(look.scale, pivot = Offset(VIEWBOX / 2, BOTTOM)) { drawClemi(mood, look, leafGrowth) }
    }
}

private fun DrawScope.drawClemi(mood: ClemiMood, look: ClemiLook, leafGrowth: Float) {
    val line = Stroke(width = 2.2f, cap = StrokeCap.Round)
    scale(leafGrowth, pivot = Offset(32f, 18f)) {
        rotate((1f - leafGrowth) * -LEAF_SWING, pivot = Offset(32f, 18f)) {
            drawPath(bigLeaf, LeafDark)
            if (look.secondLeaf) drawPath(smallLeaf, LeafLight)
        }
    }
    drawLine(LeafDark, Offset(32f, 17f), Offset(32f, 23f), strokeWidth = 2.6f, cap = StrokeCap.Round)
    drawOval(look.body, Offset(10f, 21.5f), Size(44f, 39f))
    if (look.shine) drawOval(Shine, Offset(20f, 30f), Size(12f, 6f))
    when (mood) {
        ClemiMood.CALM -> {
            drawPath(closedEyes, Ink, style = line)
            drawLine(Ink, Offset(28.5f, 48f), Offset(35.5f, 48f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        }
        ClemiMood.SMILE, ClemiMood.WOW -> {
            drawCircle(Ink, 3.1f, Offset(24.5f, 40f))
            drawCircle(Ink, 3.1f, Offset(39.5f, 40f))
            drawCircle(Color.White, 1f, Offset(25.5f, 39f))
            drawCircle(Color.White, 1f, Offset(40.5f, 39f))
            when (look.mouth) {
                ClemiMouth.SAD -> drawPath(frown, Ink, style = line)
                ClemiMouth.FLAT -> drawLine(Ink, Offset(28.5f, 48f), Offset(35.5f, 48f), 2.2f, StrokeCap.Round)
                ClemiMouth.SOFT_SMILE -> drawPath(softSmile, Ink, style = line)
                ClemiMouth.MOOD -> if (mood == ClemiMood.SMILE) {
                    drawPath(smile, Ink, style = line)
                } else {
                    drawOval(Ink, Offset(29.4f, 45f), Size(5.2f, 6f))
                }
            }
        }
    }
    if (look.cheeks) {
        drawCircle(Cheek, 3f, Offset(18f, 46f))
        drawCircle(Cheek, 3f, Offset(46f, 46f))
    }
}
