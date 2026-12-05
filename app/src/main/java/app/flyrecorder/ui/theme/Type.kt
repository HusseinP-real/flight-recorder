package app.flyrecorder.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Brand font. TODO: bundle Google Sans Flex (OFL) as a variable font in res/font and
 * use FontVariation settings (wght / wdth / ROND). Falls back to the system font until then.
 */
val BrandFontFamily: FontFamily = FontFamily.Default

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = BrandFontFamily,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = (tracking / size).em,
)

/** M3 type scale (mirrors Figma text styles). */
val FlyTypography = Typography(
    displayLarge = style(57, 64, FontWeight.Normal, -0.25),
    displayMedium = style(45, 52, FontWeight.Normal),
    displaySmall = style(36, 44, FontWeight.Normal),
    headlineLarge = style(32, 40, FontWeight.Normal),
    headlineMedium = style(28, 36, FontWeight.Normal),
    headlineSmall = style(24, 32, FontWeight.Normal),
    titleLarge = style(22, 28, FontWeight.Medium),
    titleMedium = style(16, 24, FontWeight.Medium, 0.15),
    titleSmall = style(14, 20, FontWeight.Medium, 0.1),
    bodyLarge = style(16, 24, FontWeight.Normal, 0.5),
    bodyMedium = style(14, 20, FontWeight.Normal, 0.25),
    bodySmall = style(12, 16, FontWeight.Normal, 0.4),
    labelLarge = style(14, 20, FontWeight.Medium, 0.1),
    labelMedium = style(12, 16, FontWeight.Medium, 0.5),
    labelSmall = style(11, 16, FontWeight.Medium, 0.5),
)

/** Tabular numerals for times, codes, distances and stats (Figma numeric styles). */
@Immutable
data class NumericTypography(
    val hero: TextStyle,
    val large: TextStyle,
    val medium: TextStyle,
    val small: TextStyle,
)

private fun numeric(size: Int, line: Int, weight: FontWeight, tracking: Double) =
    style(size, line, weight, tracking).copy(fontFeatureSettings = "tnum")

val FlyNumericTypography = NumericTypography(
    hero = numeric(56, 60, FontWeight.Bold, -1.0),
    large = numeric(34, 40, FontWeight.SemiBold, -0.5),
    medium = numeric(22, 28, FontWeight.SemiBold, 0.0),
    small = numeric(14, 20, FontWeight.SemiBold, 0.1),
)

val LocalNumericTypography = staticCompositionLocalOf { FlyNumericTypography }
