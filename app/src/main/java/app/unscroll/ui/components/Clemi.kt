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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How the mascot looks. */
enum class ClemiMood { SMILE, CALM, WOW }

private const val VIEWBOX = 64f
private val Ink = Color(0xFF16181D)
private val Body = Color(0xFFF5A524)
private val Shine = Color(0xFFFFD48A)
private val LeafDark = Color(0xFF2F9E6E)
private val LeafLight = Color(0xFF4CC38A)
private val Cheek = Color(0x73FF7A59)

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private val bigLeaf = path("M32 17c1-6 6-10 13-10-1 7-6 11-12 11z")
private val smallLeaf = path("M32 18c-2-5-6-8-12-8 1 6 5 9 11 9z")
private val smile = path("M27.5 47.5q4.5 3.6 9 0")
private val closedEyes = path("M21.5 40q3 2.4 6 0M36.5 40q3 2.4 6 0")

/**
 * Clemi, the amber blob with a two-leaf sprout, drawn from the handoff's 64 x 64 SVG. Decorative unless a
 * [description] is given.
 */
@Composable
fun Clemi(mood: ClemiMood, modifier: Modifier = Modifier, size: Dp = 48.dp, description: String? = null) {
    val described = if (description != null) modifier.semantics { contentDescription = description } else modifier
    Canvas(described.size(size)) {
        scale(this.size.width / VIEWBOX, this.size.height / VIEWBOX, pivot = Offset.Zero) { drawClemi(mood) }
    }
}

private fun DrawScope.drawClemi(mood: ClemiMood) {
    val line = Stroke(width = 2.2f, cap = StrokeCap.Round)
    drawPath(bigLeaf, LeafDark)
    drawPath(smallLeaf, LeafLight)
    drawLine(LeafDark, Offset(32f, 17f), Offset(32f, 23f), strokeWidth = 2.6f, cap = StrokeCap.Round)
    drawOval(Body, Offset(10f, 21.5f), Size(44f, 39f))
    drawOval(Shine, Offset(20f, 30f), Size(12f, 6f))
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
            if (mood == ClemiMood.SMILE) {
                drawPath(smile, Ink, style = line)
            } else {
                drawOval(Ink, Offset(29.4f, 45f), Size(5.2f, 6f))
            }
        }
    }
    drawCircle(Cheek, 3f, Offset(18f, 46f))
    drawCircle(Cheek, 3f, Offset(46f, 46f))
}
