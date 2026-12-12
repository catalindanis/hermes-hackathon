package app.unscroll.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// "Sand & terracotta". The error roles are a soft amber on purpose: the app never uses red.

internal val LightColors =
    lightColorScheme(
        primary = Color(0xFF9C4A2F),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDBCF),
        onPrimaryContainer = Color(0xFF3A0B00),
        inversePrimary = Color(0xFFFFB59C),
        secondary = Color(0xFF566246),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDAE7C4),
        onSecondaryContainer = Color(0xFF141F08),
        tertiary = Color(0xFF725C2E),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFEDFA6),
        onTertiaryContainer = Color(0xFF261900),
        background = Color(0xFFFFF8F0),
        onBackground = Color(0xFF221A15),
        surface = Color(0xFFFFF8F0),
        onSurface = Color(0xFF221A15),
        surfaceVariant = Color(0xFFF2E3D8),
        onSurfaceVariant = Color(0xFF51443B),
        surfaceTint = Color(0xFF9C4A2F),
        surfaceBright = Color(0xFFFFF8F0),
        surfaceDim = Color(0xFFE4D8CE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF1E8),
        surfaceContainer = Color(0xFFF6EBE1),
        surfaceContainerHigh = Color(0xFFF0E5DB),
        surfaceContainerHighest = Color(0xFFEADFD5),
        inverseSurface = Color(0xFF382E29),
        inverseOnSurface = Color(0xFFFDEEE5),
        outline = Color(0xFF83746A),
        outlineVariant = Color(0xFFD6C3B7),
        error = Color(0xFF8A5A00),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFE2B0),
        onErrorContainer = Color(0xFF2B1A00)
    )

internal val DarkColors =
    darkColorScheme(
        primary = Color(0xFFFFB59C),
        onPrimary = Color(0xFF5B1B06),
        primaryContainer = Color(0xFF79331A),
        onPrimaryContainer = Color(0xFFFFDBCF),
        inversePrimary = Color(0xFF9C4A2F),
        secondary = Color(0xFFBECBA9),
        onSecondary = Color(0xFF29341B),
        secondaryContainer = Color(0xFF3F4A30),
        onSecondaryContainer = Color(0xFFDAE7C4),
        tertiary = Color(0xFFE1C38C),
        onTertiary = Color(0xFF3F2D04),
        tertiaryContainer = Color(0xFF584319),
        onTertiaryContainer = Color(0xFFFEDFA6),
        background = Color(0xFF1A1410),
        onBackground = Color(0xFFF0DFD6),
        surface = Color(0xFF1A1410),
        onSurface = Color(0xFFF0DFD6),
        surfaceVariant = Color(0xFF51443B),
        onSurfaceVariant = Color(0xFFD6C3B7),
        surfaceTint = Color(0xFFFFB59C),
        surfaceBright = Color(0xFF423731),
        surfaceDim = Color(0xFF1A1410),
        surfaceContainerLowest = Color(0xFF140F0B),
        surfaceContainerLow = Color(0xFF221A15),
        surfaceContainer = Color(0xFF271E19),
        surfaceContainerHigh = Color(0xFF322823),
        surfaceContainerHighest = Color(0xFF3D322D),
        inverseSurface = Color(0xFFF0DFD6),
        inverseOnSurface = Color(0xFF382E29),
        outline = Color(0xFF9F8D83),
        outlineVariant = Color(0xFF51443B),
        error = Color(0xFFFFC46B),
        onError = Color(0xFF472A00),
        errorContainer = Color(0xFF663E00),
        onErrorContainer = Color(0xFFFFE2B0)
    )
