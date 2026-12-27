package dev.omma.md3agent.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.isSpecified
import dev.omma.md3agent.R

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
 * The stock typography with every font size and line height multiplied by
 * [scale] (the «Внешний вид» → interface text size setting; 1 = stock).
 * Letter spacing is left alone so scaled text does not drift apart.
 */
fun assistantTypography(scale: Float): Typography {
    if (scale == 1f) return BaseTypography
    val clamped = scale.coerceIn(MIN_UI_TEXT_SCALE, MAX_UI_TEXT_SCALE)
    fun TextStyle.scaled(factor: Float): TextStyle = copy(
        fontSize = if (fontSize.isSpecified) fontSize * factor else fontSize,
        lineHeight = if (lineHeight.isSpecified) lineHeight * factor else lineHeight,
    )
    return BaseTypography.run {
        copy(
        displayLarge = displayLarge.scaled(scale),
        displayMedium = displayMedium.scaled(scale),
        displaySmall = displaySmall.scaled(scale),
        headlineLarge = headlineLarge.scaled(scale),
        headlineMedium = headlineMedium.scaled(scale),
        headlineSmall = headlineSmall.scaled(scale),
        titleLarge = titleLarge.scaled(scale),
        titleMedium = titleMedium.scaled(scale),
        titleSmall = titleSmall.scaled(scale),
        bodyLarge = bodyLarge.scaled(scale),
        bodyMedium = bodyMedium.scaled(scale),
        bodySmall = bodySmall.scaled(scale),
        labelLarge = labelLarge.scaled(scale),
        labelMedium = labelMedium.scaled(scale),
        labelSmall = labelSmall.scaled(scale),
        displayLargeEmphasized = displayLargeEmphasized.scaled(scale),
        displayMediumEmphasized = displayMediumEmphasized.scaled(scale),
        displaySmallEmphasized = displaySmallEmphasized.scaled(scale),
        headlineLargeEmphasized = headlineLargeEmphasized.scaled(scale),
        headlineMediumEmphasized = headlineMediumEmphasized.scaled(scale),
        headlineSmallEmphasized = headlineSmallEmphasized.scaled(scale),
        titleLargeEmphasized = titleLargeEmphasized.scaled(scale),
        titleMediumEmphasized = titleMediumEmphasized.scaled(scale),
        titleSmallEmphasized = titleSmallEmphasized.scaled(scale),
        bodyLargeEmphasized = bodyLargeEmphasized.scaled(scale),
        bodyMediumEmphasized = bodyMediumEmphasized.scaled(scale),
        bodySmallEmphasized = bodySmallEmphasized.scaled(scale),
        labelLargeEmphasized = labelLargeEmphasized.scaled(scale),
        labelMediumEmphasized = labelMediumEmphasized.scaled(scale),
        labelSmallEmphasized = labelSmallEmphasized.scaled(scale),
        )
    }
}

private const val MIN_UI_TEXT_SCALE = 0.85f
private const val MAX_UI_TEXT_SCALE = 1.3f
