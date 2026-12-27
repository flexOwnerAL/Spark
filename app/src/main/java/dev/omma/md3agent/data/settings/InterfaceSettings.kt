package dev.omma.md3agent.data.settings

import kotlinx.serialization.Serializable

@Serializable
data class InterfaceSettings(
    /** Off by default: vibration startles some users; opt-in in Appearance. */
    val haptics: Boolean = false,
    val hapticStrength: Float = DEFAULT_HAPTIC_STRENGTH,
    val swipeRight: SwipeAction = SwipeAction.TRASH,
    val swipeLeft: SwipeAction = SwipeAction.ARCHIVE,
    val lastUpdateCheckAt: Long = 0,
    /** Last failed background check; retries wait out a shorter interval. */
    val lastUpdateCheckFailedAt: Long = 0,
    val dismissedUpdateVersion: String = "",
    /** Quiet background update check on launch (banner, never a dialog). */
    val autoUpdateCheck: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themeAccent: ThemeAccent = ThemeAccent.SPARK,
    /** Saved user themes; the active one (if any) wins over [themeAccent]. */
    val customThemes: List<CustomTheme> = emptyList(),
    val activeCustomThemeId: String? = null,
    /** Pure-black surfaces in the dark theme (AMOLED). */
    val amoledBlack: Boolean = true,
    /** Multiplier for every corner radius in the app (1 = the stock M3E shapes). */
    val cornerScale: Float = 1f,
    /** Multiplier for the whole app's text size, on top of the system font scale. */
    val uiTextScale: Float = 1f,
    /** Expressive (springy M3E) or standard Material motion. */
    val motionStyle: MotionStyle = MotionStyle.EXPRESSIVE,
    /** Bottom navigation labels: selected tab only (stock), always, or never. */
    val navLabels: NavLabelStyle = NavLabelStyle.SELECTED,
    /** App-wide font family; DEFAULT is the bundled Google Sans. */
    val uiFont: UiFontFamily = UiFontFamily.DEFAULT,
    /** Multiplier for every line height in the app, on top of [uiTextScale]. */
    val uiLineHeightScale: Float = 1f,
    /** Overall corner character, multiplied by [cornerScale] where it applies. */
    val uiShapeStyle: UiShapeStyle = UiShapeStyle.ROUNDED,
    /** How colourful accent-preset palettes are (custom themes carry their own). */
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    /** Text/outline contrast against the surfaces. */
    val uiContrast: UiContrast = UiContrast.STANDARD,
    /** How strongly surfaces are tinted toward the accent container, 0..1. */
    val backgroundTint: Float = 0f,
    /** Which bottom corner the floating navigation sits in. */
    val navPosition: NavPosition = NavPosition.END,
    /** The round new-chat button attached to the navigation. */
    val navShowNewChat: Boolean = true,
    /** Navigation icon size multiplier. */
    val navIconScale: Float = 1f,
) {
    val activeCustomTheme: CustomTheme?
        get() = customThemes.firstOrNull { it.id == activeCustomThemeId }

    /** Mode that actually applies: a custom theme carries its own. */
    val effectiveThemeMode: ThemeMode
        get() = activeCustomTheme?.mode ?: themeMode

    fun withAccent(accent: ThemeAccent): InterfaceSettings =
        copy(themeAccent = accent, activeCustomThemeId = null)

    fun withCustomThemeApplied(id: String): InterfaceSettings =
        if (customThemes.any { it.id == id }) copy(activeCustomThemeId = id) else this

    fun withCustomThemeSaved(theme: CustomTheme, apply: Boolean): InterfaceSettings {
        val index = customThemes.indexOfFirst { it.id == theme.id }
        val themes = if (index == -1) customThemes + theme else customThemes.toMutableList().also { it[index] = theme }
        return copy(
            customThemes = themes,
            activeCustomThemeId = if (apply) theme.id else activeCustomThemeId,
        )
    }

    fun withCustomThemeRemoved(id: String): InterfaceSettings = copy(
        customThemes = customThemes.filterNot { it.id == id },
        activeCustomThemeId = activeCustomThemeId.takeIf { it != id },
    )

    fun withThemeMode(mode: ThemeMode): InterfaceSettings {
        val active = activeCustomTheme ?: return copy(themeMode = mode)
        return withCustomThemeSaved(active.copy(mode = mode), apply = true)
    }

    companion object {
        const val DEFAULT_HAPTIC_STRENGTH = 0.85f
        const val MIN_HAPTIC_STRENGTH = 0.2f
        const val MIN_CORNER_SCALE = 0.4f
        const val MAX_CORNER_SCALE = 1.6f
        const val MIN_UI_TEXT_SCALE = 0.85f
        const val MAX_UI_TEXT_SCALE = 1.3f
        const val MIN_UI_LINE_HEIGHT_SCALE = 0.9f
        const val MAX_UI_LINE_HEIGHT_SCALE = 1.4f
        const val MIN_BACKGROUND_TINT = 0f
        const val MAX_BACKGROUND_TINT = 1f
        const val MIN_NAV_ICON_SCALE = 0.8f
        const val MAX_NAV_ICON_SCALE = 1.3f
    }
}

/** A user-made theme: one seed colour, everything else is derived from it. */
@Serializable
data class CustomTheme(
    val id: String,
    val name: String,
    /** Seed colour as an ARGB value (alpha is ignored, the colour is opaque). */
    val seedArgb: Long,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val style: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
)

/** How colourful the palettes derived from a seed are. */
@Serializable
enum class ThemePaletteStyle { TONAL_SPOT, VIBRANT, EXPRESSIVE, NEUTRAL, MONOCHROME }

@Serializable
enum class MotionStyle { EXPRESSIVE, STANDARD }

@Serializable
enum class SwipeAction { NONE, TRASH, ARCHIVE, MOVE }

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
enum class ThemeAccent {
    SPARK, DYNAMIC, BLUE, VIOLET, PINK, GREEN, ORANGE, TEAL,
    RED, CORAL, AMBER, LIME, MINT, CYAN, INDIGO, FUCHSIA, BROWN, SLATE,
    LAVENDER, PEACH, OLIVE, NAVY, ROSE, GOLD,
}

@Serializable
enum class NavLabelStyle { SELECTED, ALWAYS, NEVER }

@Serializable
enum class UiFontFamily { DEFAULT, SANS, SERIF, MONOSPACE, CURSIVE }

@Serializable
enum class UiShapeStyle { ROUNDED, PILL, SQUARE }

@Serializable
enum class UiContrast { STANDARD, HIGH, SOFT }

@Serializable
enum class NavPosition { END, CENTER, START }
