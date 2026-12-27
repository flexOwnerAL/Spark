package dev.omma.md3agent.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.isSpecified
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.UiFontFamily

private val GoogleSans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            resId = R.font.google_sans,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

private fun TextStyle.inGoogleSans() = copy(fontFamily = GoogleSans)

private val BaseTypography: Typography = Typography().run {
    copy(
        displayLarge = displayLarge.inGoogleSans(),
        displayMedium = displayMedium.inGoogleSans(),
        displaySmall = displaySmall.inGoogleSans(),
        headlineLarge = headlineLarge.inGoogleSans(),
        headlineMedium = headlineMedium.inGoogleSans(),
        headlineSmall = headlineSmall.inGoogleSans(),
        titleLarge = titleLarge.inGoogleSans(),
        titleMedium = titleMedium.inGoogleSans(),
        titleSmall = titleSmall.inGoogleSans(),
        bodyLarge = bodyLarge.inGoogleSans(),
        bodyMedium = bodyMedium.inGoogleSans(),
        bodySmall = bodySmall.inGoogleSans(),
        labelLarge = labelLarge.inGoogleSans(),
        labelMedium = labelMedium.inGoogleSans(),
        labelSmall = labelSmall.inGoogleSans(),
        displayLargeEmphasized = displayLargeEmphasized.inGoogleSans(),
        displayMediumEmphasized = displayMediumEmphasized.inGoogleSans(),
        displaySmallEmphasized = displaySmallEmphasized.inGoogleSans(),
        headlineLargeEmphasized = headlineLargeEmphasized.inGoogleSans(),
        headlineMediumEmphasized = headlineMediumEmphasized.inGoogleSans(),
        headlineSmallEmphasized = headlineSmallEmphasized.inGoogleSans(),
        titleLargeEmphasized = titleLargeEmphasized.inGoogleSans(),
        titleMediumEmphasized = titleMediumEmphasized.inGoogleSans(),
        titleSmallEmphasized = titleSmallEmphasized.inGoogleSans(),
        bodyLargeEmphasized = bodyLargeEmphasized.inGoogleSans(),
        bodyMediumEmphasized = bodyMediumEmphasized.inGoogleSans(),
        bodySmallEmphasized = bodySmallEmphasized.inGoogleSans(),
        labelLargeEmphasized = labelLargeEmphasized.inGoogleSans(),
        labelMediumEmphasized = labelMediumEmphasized.inGoogleSans(),
        labelSmallEmphasized = labelSmallEmphasized.inGoogleSans(),
    )
}

val AssistantTypography: Typography = BaseTypography

/**
 * The stock typography with every font size multiplied by [scale] and every
 * line height by [scale] × [lineHeightScale] (the «Внешний вид» text
 * settings; 1 = stock), in the chosen [font] family. Letter spacing is left
 * alone so scaled text does not drift apart.
 */
fun assistantTypography(
    scale: Float,
    lineHeightScale: Float = 1f,
    font: UiFontFamily = UiFontFamily.DEFAULT,
): Typography {
    if (scale == 1f && lineHeightScale == 1f && font == UiFontFamily.DEFAULT) return BaseTypography
    val clamped = scale.coerceIn(MIN_UI_TEXT_SCALE, MAX_UI_TEXT_SCALE)
    val clampedLineHeight = lineHeightScale.coerceIn(MIN_UI_LINE_HEIGHT_SCALE, MAX_UI_LINE_HEIGHT_SCALE)
    val family = when (font) {
        UiFontFamily.DEFAULT -> null
        UiFontFamily.SANS -> FontFamily.SansSerif
        UiFontFamily.SERIF -> FontFamily.Serif
        UiFontFamily.MONOSPACE -> FontFamily.Monospace
        UiFontFamily.CURSIVE -> FontFamily.Cursive
    }
    fun TextStyle.scaled(): TextStyle = copy(
        fontFamily = family ?: fontFamily,
        fontSize = if (fontSize.isSpecified) fontSize * clamped else fontSize,
        lineHeight = if (lineHeight.isSpecified) lineHeight * clamped * clampedLineHeight else lineHeight,
    )
    return BaseTypography.run {
        copy(
        displayLarge = displayLarge.scaled(),
        displayMedium = displayMedium.scaled(),
        displaySmall = displaySmall.scaled(),
        headlineLarge = headlineLarge.scaled(),
        headlineMedium = headlineMedium.scaled(),
        headlineSmall = headlineSmall.scaled(),
        titleLarge = titleLarge.scaled(),
        titleMedium = titleMedium.scaled(),
        titleSmall = titleSmall.scaled(),
        bodyLarge = bodyLarge.scaled(),
        bodyMedium = bodyMedium.scaled(),
        bodySmall = bodySmall.scaled(),
        labelLarge = labelLarge.scaled(),
        labelMedium = labelMedium.scaled(),
        labelSmall = labelSmall.scaled(),
        displayLargeEmphasized = displayLargeEmphasized.scaled(),
        displayMediumEmphasized = displayMediumEmphasized.scaled(),
        displaySmallEmphasized = displaySmallEmphasized.scaled(),
        headlineLargeEmphasized = headlineLargeEmphasized.scaled(),
        headlineMediumEmphasized = headlineMediumEmphasized.scaled(),
        headlineSmallEmphasized = headlineSmallEmphasized.scaled(),
        titleLargeEmphasized = titleLargeEmphasized.scaled(),
        titleMediumEmphasized = titleMediumEmphasized.scaled(),
        titleSmallEmphasized = titleSmallEmphasized.scaled(),
        bodyLargeEmphasized = bodyLargeEmphasized.scaled(),
        bodyMediumEmphasized = bodyMediumEmphasized.scaled(),
        bodySmallEmphasized = bodySmallEmphasized.scaled(),
        labelLargeEmphasized = labelLargeEmphasized.scaled(),
        labelMediumEmphasized = labelMediumEmphasized.scaled(),
        labelSmallEmphasized = labelSmallEmphasized.scaled(),
        )
    }
}

private const val MIN_UI_TEXT_SCALE = 0.85f
private const val MAX_UI_TEXT_SCALE = 1.3f
private const val MIN_UI_LINE_HEIGHT_SCALE = 0.9f
private const val MAX_UI_LINE_HEIGHT_SCALE = 1.4f
