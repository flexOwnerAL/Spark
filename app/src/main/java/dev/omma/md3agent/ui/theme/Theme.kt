package dev.omma.md3agent.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.App
import dev.omma.md3agent.data.settings.InterfaceSettings
import dev.omma.md3agent.data.settings.MotionStyle
import dev.omma.md3agent.data.settings.ThemeMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun AssistantTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val uiFlow = remember(container) {
        container.settings.settings.map { it.ui }.distinctUntilChanged()
    }
    val ui by uiFlow.collectAsStateWithLifecycle(InterfaceSettings())
    val darkTheme = when (ui.effectiveThemeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val custom = ui.activeCustomTheme
    val target = remember(ui, darkTheme, context) {
        val scheme = when {
            custom != null -> SeedColors.scheme(custom.seedArgb, darkTheme, custom.style, ui.amoledBlack)
            else -> AccentColors.scheme(ui.themeAccent, darkTheme, ui.amoledBlack, ui.paletteStyle) ?: when {
                DynamicColorSupport.isAvailable ->
                    if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                darkTheme -> BrandColors.dark
                else -> BrandColors.light
            }
        }
        val base = if (darkTheme && ui.amoledBlack) with(SeedColors) { scheme.amoled() } else scheme
        base.withAppearanceAdjustments(ui.uiContrast, ui.backgroundTint, darkTheme)
    }
    val scheme = target.animated()
    val shapes = remember(ui.cornerScale, ui.uiShapeStyle) { assistantShapes(ui.cornerScale, ui.uiShapeStyle) }
    val typography = remember(ui.uiTextScale, ui.uiLineHeightScale, ui.uiFont) {
        assistantTypography(ui.uiTextScale, ui.uiLineHeightScale, ui.uiFont)
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = when (ui.motionStyle) {
            MotionStyle.EXPRESSIVE -> MotionScheme.expressive()
            MotionStyle.STANDARD -> MotionScheme.standard()
        },
        shapes = shapes,
        typography = typography,
    ) {
        // MaterialTheme alone does not set LocalContentColor (only Surface
        // does), so any Text/Icon drawn straight on a background modifier
        // fell back to the default black — invisible on the dark theme.
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
    }
}

@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun anim(color: Color, label: String): Color =
        animateColorAsState(color, tween(THEME_ANIM_MS), label = label).value
    return copy(
        primary = anim(primary, "primary"),
        onPrimary = anim(onPrimary, "onPrimary"),
        primaryContainer = anim(primaryContainer, "primaryContainer"),
        onPrimaryContainer = anim(onPrimaryContainer, "onPrimaryContainer"),
        secondary = anim(secondary, "secondary"),
        onSecondary = anim(onSecondary, "onSecondary"),
        secondaryContainer = anim(secondaryContainer, "secondaryContainer"),
        onSecondaryContainer = anim(onSecondaryContainer, "onSecondaryContainer"),
        tertiary = anim(tertiary, "tertiary"),
        onTertiary = anim(onTertiary, "onTertiary"),
        tertiaryContainer = anim(tertiaryContainer, "tertiaryContainer"),
        onTertiaryContainer = anim(onTertiaryContainer, "onTertiaryContainer"),
        error = anim(error, "error"),
        errorContainer = anim(errorContainer, "errorContainer"),
        onErrorContainer = anim(onErrorContainer, "onErrorContainer"),
        surface = anim(surface, "surface"),
        onSurface = anim(onSurface, "onSurface"),
        surfaceVariant = anim(surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = anim(onSurfaceVariant, "onSurfaceVariant"),
        surfaceContainerLowest = anim(surfaceContainerLowest, "surfaceContainerLowest"),
        surfaceContainerLow = anim(surfaceContainerLow, "surfaceContainerLow"),
        surfaceContainer = anim(surfaceContainer, "surfaceContainer"),
        surfaceContainerHigh = anim(surfaceContainerHigh, "surfaceContainerHigh"),
        surfaceContainerHighest = anim(surfaceContainerHighest, "surfaceContainerHighest"),
        surfaceDim = anim(surfaceDim, "surfaceDim"),
        surfaceBright = anim(surfaceBright, "surfaceBright"),
        outline = anim(outline, "outline"),
        outlineVariant = anim(outlineVariant, "outlineVariant"),
        background = anim(background, "background"),
        onBackground = anim(onBackground, "onBackground"),
    )
}

private const val THEME_ANIM_MS = 350
