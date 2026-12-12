package app.unscroll.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** The design tokens of `docs/new_fe/DESIGN_HANDOFF.md`. Screens use these names, not raw hex values. */
object UnscrollColors {
    /** Warm cream screen background. */
    val Cream = Color(0xFFFAF7F0)
    val Surface = Color(0xFFFFFFFF)

    /** Text, primary buttons and dark cards. */
    val Ink = Color(0xFF16181D)

    /** A dark card's inner surface (inactive segments, secondary buttons on ink). */
    val InkSoft = Color(0xFF2B2F38)
    val InkLine = Color(0xFF4A4F5C)

    /** Secondary text on a dark card. */
    val OnInkMuted = Color(0xFFC9CCD3)
    val Body = Color(0xFF3F4450)
    val Label = Color(0xFF5A5F6B)

    /** Weekend days and other quiet text (only for short labels next to stronger ones). */
    val Quiet = Color(0xFF9A9EA8)
    val Outline = Color(0xFFE3DED3)
    val OutlineSoft = Color(0xFFEFEAE0)
    val TileOutline = Color(0xFFECE7DC)
    val Track = Color(0xFFE7E1D4)
    val TrackLight = Color(0xFFEEE8DC)
    val EmptyDot = Color(0xFFD6D0C3)
    val Disabled = Color(0xFFE7E3DA)

    val Amber = Color(0xFFF5A524)
    val AmberSoft = Color(0xFFFFF1D6)
    val AmberPale = Color(0xFFFFE3AE)

    /** A lighter orange than Clemi's body, so Clemi stands out on it (the breath pause). */
    val AmberBright = Color(0xFFFFC56B)

    /** Amber text on a dark card. */
    val AmberOnInk = Color(0xFFF5C46B)

    /** Amber label text on [AmberSoft]. */
    val AmberText = Color(0xFF7A5310)

    val Teal = Color(0xFF0E7C66)
    val TealSoft = Color(0xFFDDF1EA)
    val TealText = Color(0xFF0B4A3E)

    val Blue = Color(0xFF2E5BDB)
    val BlueSoft = Color(0xFFE6ECFB)
    val Ochre = Color(0xFFB7791F)
    val Coral = Color(0xFFFF7A59)

    val SwitchOff = Color(0xFFA9AEB8)
}

// The error roles are amber on purpose: the app never uses red.
internal val LightColors =
    lightColorScheme(
        primary = UnscrollColors.Ink,
        onPrimary = Color.White,
        primaryContainer = UnscrollColors.AmberSoft,
        onPrimaryContainer = UnscrollColors.Ink,
        inversePrimary = UnscrollColors.Amber,
        secondary = UnscrollColors.Teal,
        onSecondary = Color.White,
        secondaryContainer = UnscrollColors.TealSoft,
        onSecondaryContainer = UnscrollColors.TealText,
        tertiary = UnscrollColors.Blue,
        onTertiary = Color.White,
        tertiaryContainer = UnscrollColors.BlueSoft,
        onTertiaryContainer = UnscrollColors.Ink,
        background = UnscrollColors.Cream,
        onBackground = UnscrollColors.Ink,
        surface = UnscrollColors.Surface,
        onSurface = UnscrollColors.Ink,
        surfaceVariant = Color(0xFFF3EFE6),
        onSurfaceVariant = UnscrollColors.Label,
        surfaceTint = Color.Transparent,
        surfaceBright = UnscrollColors.Surface,
        surfaceDim = Color(0xFFEDE8DE),
        surfaceContainerLowest = UnscrollColors.Surface,
        surfaceContainerLow = UnscrollColors.Surface,
        surfaceContainer = UnscrollColors.Surface,
        surfaceContainerHigh = UnscrollColors.Cream,
        surfaceContainerHighest = Color(0xFFF3EFE6),
        inverseSurface = UnscrollColors.Ink,
        inverseOnSurface = Color.White,
        outline = UnscrollColors.Outline,
        outlineVariant = UnscrollColors.OutlineSoft,
        error = Color(0xFF8A5A00),
        onError = Color.White,
        errorContainer = UnscrollColors.AmberSoft,
        onErrorContainer = Color(0xFF5C3A00),
        scrim = UnscrollColors.Ink
    )
