@file:OptIn(ExperimentalTextApi::class)

package app.unscroll.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.unscroll.R

private fun figtree(weight: Int) = Font(
    R.font.figtree,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

// The optical size suits the large headings the serif is used for.
private fun fraunces(weight: Int) = Font(
    R.font.fraunces,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", 72f))
)

/** Body text, labels and buttons (bundled, SIL Open Font License, see `assets/licenses`). */
val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700), figtree(800))

/** Headings. */
val Fraunces = FontFamily(fraunces(500), fraunces(600), fraunces(700))

private val serif = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
private val sans = TextStyle(fontFamily = Figtree)

/** Fraunces for headlines and display text, Figtree for everything else. */
internal val AppTypography = Typography(
    displayLarge = serif.copy(fontSize = 52.sp, lineHeight = 54.sp),
    displayMedium = serif.copy(fontSize = 40.sp, lineHeight = 44.sp),
    displaySmall = serif.copy(fontSize = 34.sp, lineHeight = 38.sp),
    headlineLarge = serif.copy(fontSize = 32.sp, lineHeight = 36.sp),
    headlineMedium = serif.copy(fontSize = 28.sp, lineHeight = 32.sp),
    headlineSmall = serif.copy(fontSize = 24.sp, lineHeight = 28.sp),
    titleLarge = sans.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = sans.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold),
    titleSmall = sans.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
    bodyLarge = sans.copy(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = sans.copy(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = sans.copy(fontSize = 13.sp, lineHeight = 17.sp),
    labelLarge = sans.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
    labelMedium = sans.copy(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.7.sp
    ),
    labelSmall = sans.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
)
