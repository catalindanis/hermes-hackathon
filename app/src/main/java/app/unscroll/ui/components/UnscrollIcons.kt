package app.unscroll.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The line icons of the design handoff (24 x 24, round strokes), generated from the SVG paths in
 * `docs/new_fe/screens`. They are drawn in black: `Icon` tints them.
 */
object UnscrollIcons {
    val Back: ImageVector by lazy {
        icon("Back", 1.9f) {
            path("M15 5l-7 7 7 7")
        }
    }

    val Check: ImageVector by lazy {
        icon("Check", 3.4f) {
            path("M5 12.5l4.5 4.5L19 7.5")
        }
    }

    val Moon: ImageVector by lazy {
        icon("Moon", 1.9f) {
            path("M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
        }
    }

    val Timer: ImageVector by lazy {
        icon("Timer", 1.9f) {
            path("M4 13a8 8 0 1 0 16 0a8 8 0 1 0 -16 0")
            path("M12 9v4l2.5 2M9 2h6")
        }
    }

    val Sun: ImageVector by lazy {
        icon("Sun", 1.9f) {
            path("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0")
            path("M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
        }
    }

    val Leaf: ImageVector by lazy {
        icon("Leaf", 1.9f) {
            path("M5 19c0-8 5-14 15-14 0 10-6 15-14 15")
            path("M5 19l7-7")
        }
    }

    val Minus: ImageVector by lazy {
        icon("Minus", 1.9f) {
            path("M5 12h14")
        }
    }

    val Plus: ImageVector by lazy {
        icon("Plus", 1.9f) {
            path("M12 5v14M5 12h14")
        }
    }

    val Copy: ImageVector by lazy {
        icon("Copy", 1.9f) {
            path(
                "M10.5 8h7a2.5 2.5 0 0 1 2.5 2.5v7a2.5 2.5 0 0 1 -2.5 2.5h-7a2.5 2.5 0 0 1 -2.5 -2.5v-7a2.5 2.5 0 0 1 2.5 -2.5z"
            )
            path("M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2")
        }
    }

    val Share: ImageVector by lazy {
        icon("Share", 1.9f) {
            path("M12 3v13M7 8l5-5 5 5M5 14v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5")
        }
    }

    val Owl: ImageVector by lazy {
        icon("Owl", 1.9f) {
            path("M5 5l3 2.5h8L19 5v10a7 7 0 0 1-14 0z")
            path("M7.5 11.5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0")
            path("M12.5 11.5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0")
            path("M11.2 14.6l.8 1 .8-1")
        }
    }

    val EyeOff: ImageVector by lazy {
        icon("EyeOff", 1.9f) {
            path(
                "M3 3l18 18M10.6 5.1A10 10 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-3 3.8M6.6 6.6C3.8 8.4 2 12 2 12s3.5 7 10 7a9.7 9.7 0 0 0 5.4-1.6"
            )
        }
    }

    val Star: ImageVector by lazy {
        icon("Star", 1.9f) {
            path("M12 3l2.3 5.4 5.7.5-4.3 3.8 1.3 5.6L12 15.4 7 18.3l1.3-5.6L4 8.9l5.7-.5z")
        }
    }

    val Flame: ImageVector by lazy {
        icon("Flame", 1.9f) {
            path(
                "M12 21c-4 0-7-2.8-7-6.6C5 10 9 8 9 3c3 2 4 4 4 6 1-1 1.5-2 1.5-3 2.5 2 4.5 5 4.5 8.4C19 18.2 16 21 12 21z"
            )
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt", 1.9f) {
            path("M13 2L4 14h7l-1 8 9-12h-7z")
        }
    }

    val Home: ImageVector by lazy {
        icon("Home", 1.9f) {
            path("M3.5 11L12 4l8.5 7")
            path("M6 9.5V20h12V9.5")
        }
    }

    val Flag: ImageVector by lazy {
        icon("Flag", 1.9f) {
            path("M5 21V4M5 4h11l-2 4 2 4H5")
        }
    }

    val People: ImageVector by lazy {
        icon("People", 1.9f) {
            path("M5.8 8a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0")
            path("M14.4 9a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0")
            path("M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6M15 14.2c3 .2 5.5 2.6 5.5 5.8")
        }
    }

    val TimeBar: ImageVector by lazy {
        icon("TimeBar", 1.9f) {
            path("M6 9h12a3 3 0 0 1 3 3v0a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-0a3 3 0 0 1 3 -3z")
            path("M6 12h6")
        }
    }

    val Buzz: ImageVector by lazy {
        icon("Buzz", 1.9f) {
            path(
                "M9.5 3h5a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1 -2.5 2.5h-5a2.5 2.5 0 0 1 -2.5 -2.5v-13a2.5 2.5 0 0 1 2.5 -2.5z"
            )
            path("M3 9v6M21 9v6")
        }
    }

    val Drop: ImageVector by lazy {
        icon("Drop", 1.9f) {
            path("M12 3s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z")
        }
    }

    val Instagram: ImageVector by lazy {
        icon("Instagram", 1.9f) {
            path("M8 3h8a5 5 0 0 1 5 5v8a5 5 0 0 1 -5 5h-8a5 5 0 0 1 -5 -5v-8a5 5 0 0 1 5 -5z")
            path("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0")
            path("M16.5 6.7a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0")
        }
    }

    val TikTok: ImageVector by lazy {
        icon("TikTok", 1.9f) {
            path("M9 2h6a3 3 0 0 1 3 3v14a3 3 0 0 1 -3 3h-6a3 3 0 0 1 -3 -3v-14a3 3 0 0 1 3 -3z")
            path("M10.5 9.5v5l4-2.5z")
        }
    }

    val Eye: ImageVector by lazy {
        icon("Eye", 1.9f) {
            path("M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z")
            path("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
        }
    }

    val Heart: ImageVector by lazy {
        icon("Heart", 1.9f) {
            path("M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0 1 12 7.6 4.3 4.3 0 0 1 19.5 10c0 5.4-7.5 10-7.5 10z")
        }
    }

    val Stretch: ImageVector by lazy {
        icon("Stretch", 1.9f) {
            path("M10.2 4.5a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0")
            path("M4 8.5l8 1.5 8-1.5M12 10v4.5l-3 6M12 14.5l3 6")
        }
    }

    val Pencil: ImageVector by lazy {
        icon("Pencil", 1.9f) {
            path("M4 20l4-1 11-11-3-3L5 16z")
            path("M14 6l3 3")
        }
    }

    val Guitar: ImageVector by lazy {
        icon("Guitar", 1.9f) {
            path("M3.5 16a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0")
            path("M11 13l8-8M17 3l4 4")
            path("M6.8 16a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0")
        }
    }

    val Walk: ImageVector by lazy {
        icon("Walk", 1.9f) {
            path("M11.2 4a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0")
            path("M10 21l2-6 3 3v3M9 11l3-4 3 3 3 1M12 7l-2 5")
        }
    }

    val Book: ImageVector by lazy {
        icon("Book", 1.9f) {
            path("M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z")
            path("M4 19V5M9 7h6")
        }
    }

    val Chat: ImageVector by lazy {
        icon("Chat", 1.9f) {
            path("M4 5h16v11H9l-5 4z")
        }
    }

    val BarChart: ImageVector by lazy {
        icon("BarChart", 1.9f) {
            path("M4 20V10M10 20V4M16 20v-7M22 20H2")
        }
    }

    val Layers: ImageVector by lazy {
        icon("Layers", 1.9f) {
            path(
                "M5.5 3h8a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1 -2.5 2.5h-8a2.5 2.5 0 0 1 -2.5 -2.5v-8a2.5 2.5 0 0 1 2.5 -2.5z"
            )
            path(
                "M10.5 8h8a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1 -2.5 2.5h-8a2.5 2.5 0 0 1 -2.5 -2.5v-8a2.5 2.5 0 0 1 2.5 -2.5z"
            )
        }
    }

    val Bell: ImageVector by lazy {
        icon("Bell", 1.9f) {
            path("M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z")
            path("M10 20.5a2.2 2.2 0 0 0 4 0")
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock", 1.9f) {
            path(
                "M7.5 11h9a2.5 2.5 0 0 1 2.5 2.5v5a2.5 2.5 0 0 1 -2.5 2.5h-9a2.5 2.5 0 0 1 -2.5 -2.5v-5a2.5 2.5 0 0 1 2.5 -2.5z"
            )
            path("M8 11V8a4 4 0 0 1 8 0v3")
        }
    }

    val Close: ImageVector by lazy {
        icon("Close", 1.9f) {
            path("M6 6l12 12M18 6L6 18")
        }
    }

    val Glass: ImageVector by lazy {
        icon("Glass", 1.3f) {
            path("M7 3h10l-1.5 17a1.5 1.5 0 0 1-1.5 1.3h-4A1.5 1.5 0 0 1 8.5 20z")
            path("M7.6 9h8.8")
        }
    }

    val Flask: ImageVector by lazy {
        icon("Flask", 1.9f) {
            path("M9 3h6M10 3v6l-5 9a2 2 0 0 0 1.8 3h10.4a2 2 0 0 0 1.8-3l-5-9V3")
            path("M7.5 15h9")
        }
    }

    val Contrast: ImageVector by lazy {
        icon("Contrast", 1.9f) {
            path("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0")
            path("M12 3v18")
            path("M12 3a9 9 0 0 1 0 18z", filled = true)
        }
    }

    val Calendar: ImageVector by lazy {
        icon("Calendar", 1.9f) {
            path("M6 5h12a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-10a3 3 0 0 1 3 -3z")
            path("M3 10h18M8 3v4M16 3v4")
        }
    }

    val ThumbUp: ImageVector by lazy {
        icon("ThumbUp", 1.9f) {
            path("M7 11v9H4v-9zM7 11l4-8a2.5 2.5 0 0 1 2.5 2.5V9h5.2a2 2 0 0 1 2 2.3l-1.2 7A2 2 0 0 1 17.5 20H7")
        }
    }

    val ThumbDown: ImageVector by lazy {
        icon("ThumbDown", 1.9f) {
            path("M7 13V4H4v9zM7 13l4 8a2.5 2.5 0 0 0 2.5-2.5V15h5.2a2 2 0 0 0 2-2.3l-1.2-7A2 2 0 0 0 17.5 4H7")
        }
    }

    val Gear: ImageVector by lazy {
        icon("Gear", 1.9f) {
            path("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
            path(
                "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"
            )
        }
    }

    val Forward: ImageVector by lazy {
        icon("Forward", 1.9f) {
            path("M9 5l7 7-7 7")
        }
    }
}

private class IconScope(private val builder: ImageVector.Builder, private val strokeWidth: Float) {
    fun path(data: String, filled: Boolean = false) {
        builder.addPath(
            pathData = addPathNodes(data),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
}

private fun icon(name: String, strokeWidth: Float, paths: IconScope.() -> Unit): ImageVector {
    val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    IconScope(builder, strokeWidth).paths()
    return builder.build()
}
