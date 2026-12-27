package dev.omma.md3agent.ui.theme

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import dev.omma.md3agent.data.settings.ThemeAccent
import dev.omma.md3agent.data.settings.ThemePaletteStyle
import dev.omma.md3agent.data.settings.UiContrast

object DynamicColorSupport {
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    val isAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

object BrandColors {
    val dark: ColorScheme = darkColorScheme(
        primary = Color(0xFFB0C6FF),
        onPrimary = Color(0xFF152E60),
        primaryContainer = Color(0xFF2D4578),
        onPrimaryContainer = Color(0xFFD9E2FF),
        secondaryContainer = Color(0xFF3F4759),
        onSecondaryContainer = Color(0xFFDBE2F9),
        surface = Color(0xFF121318),
        surfaceContainer = Color(0xFF1E1F25),
        surfaceContainerHigh = Color(0xFF282A2F),
        surfaceContainerHighest = Color(0xFF33353A),
    )

    val light: ColorScheme = lightColorScheme(
        primary = Color(0xFF455D93),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD9E2FF),
        onPrimaryContainer = Color(0xFF2D4578),
        secondaryContainer = Color(0xFFDBE2F9),
        onSecondaryContainer = Color(0xFF3F4759),
        surface = Color(0xFFFAF8FF),
        surfaceContainer = Color(0xFFEEEDF4),
        surfaceContainerHigh = Color(0xFFE8E7EF),
        surfaceContainerHighest = Color(0xFFE2E2E9),
    )
}

/**
 * Full Material 3 colour scheme derived from one seed colour, following the
 * tonal-spot recipe: five HCT tonal palettes (primary / secondary / tertiary /
 * neutral / neutral-variant) plus the fixed error palette, mapped onto the
 * standard MD3 tones for light and dark. [ThemePaletteStyle] only changes how
 * colourful the palettes are and where the tertiary hue sits.
 */
object SeedColors {
    fun scheme(
        seed: Color,
        dark: Boolean,
        style: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
        amoledBlack: Boolean = false,
    ): ColorScheme {
        val source = Hct.fromInt(seed.toArgb())
        val hue = source.hue
        val chroma = source.chroma
        val palettes = when (style) {
            ThemePaletteStyle.TONAL_SPOT -> Palettes(
                primary = Palette(hue, maxOf(36.0, chroma)),
                secondary = Palette(hue, 16.0),
                tertiary = Palette(hue + 60.0, 24.0),
                neutral = Palette(hue, 6.0),
                neutralVariant = Palette(hue, 8.0),
            )
            ThemePaletteStyle.VIBRANT -> Palettes(
                primary = Palette(hue, maxOf(64.0, chroma)),
                secondary = Palette(hue + 30.0, 40.0),
                tertiary = Palette(hue + 90.0, 48.0),
                neutral = Palette(hue, 10.0),
                neutralVariant = Palette(hue, 14.0),
            )
            ThemePaletteStyle.EXPRESSIVE -> Palettes(
                primary = Palette(hue, maxOf(48.0, chroma)),
                secondary = Palette(hue + 45.0, 32.0),
                tertiary = Palette(hue + 120.0, 40.0),
                neutral = Palette(hue + 15.0, 12.0),
                neutralVariant = Palette(hue + 15.0, 16.0),
            )
            ThemePaletteStyle.NEUTRAL -> Palettes(
                primary = Palette(hue, minOf(24.0, chroma)),
                secondary = Palette(hue, 10.0),
                tertiary = Palette(hue + 60.0, 14.0),
                neutral = Palette(hue, 4.0),
                neutralVariant = Palette(hue, 6.0),
            )
            ThemePaletteStyle.MONOCHROME -> Palettes(
                primary = Palette(hue, 0.0),
                secondary = Palette(hue, 0.0),
                tertiary = Palette(hue, 0.0),
                neutral = Palette(hue, 0.0),
                neutralVariant = Palette(hue, 0.0),
            )
        }
        val error = Palette(ERROR_HUE, 84.0)
        val p = palettes.primary
        val s = palettes.secondary
        val t = palettes.tertiary
        val n = palettes.neutral
        val nv = palettes.neutralVariant
        return if (dark) {
            val scheme = darkColorScheme(
                primary = p.tone(80.0), onPrimary = p.tone(20.0),
                primaryContainer = p.tone(30.0), onPrimaryContainer = p.tone(90.0),
                inversePrimary = p.tone(40.0),
                secondary = s.tone(80.0), onSecondary = s.tone(20.0),
                secondaryContainer = s.tone(30.0), onSecondaryContainer = s.tone(90.0),
                tertiary = t.tone(80.0), onTertiary = t.tone(20.0),
                tertiaryContainer = t.tone(30.0), onTertiaryContainer = t.tone(90.0),
                background = n.tone(6.0), onBackground = n.tone(90.0),
                surface = n.tone(6.0), onSurface = n.tone(90.0),
                surfaceVariant = nv.tone(30.0), onSurfaceVariant = nv.tone(80.0),
                surfaceTint = p.tone(80.0),
                inverseSurface = n.tone(90.0), inverseOnSurface = n.tone(20.0),
                error = error.tone(80.0), onError = error.tone(20.0),
                errorContainer = error.tone(30.0), onErrorContainer = error.tone(90.0),
                outline = nv.tone(60.0), outlineVariant = nv.tone(30.0),
                scrim = Color.Black,
                surfaceBright = n.tone(24.0), surfaceDim = n.tone(6.0),
                surfaceContainerLowest = n.tone(4.0), surfaceContainerLow = n.tone(10.0),
                surfaceContainer = n.tone(12.0), surfaceContainerHigh = n.tone(17.0),
                surfaceContainerHighest = n.tone(22.0),
            )
            if (amoledBlack) scheme.amoled(n) else scheme
        } else {
            lightColorScheme(
                primary = p.tone(40.0), onPrimary = p.tone(100.0),
                primaryContainer = p.tone(90.0), onPrimaryContainer = p.tone(10.0),
                inversePrimary = p.tone(80.0),
                secondary = s.tone(40.0), onSecondary = s.tone(100.0),
                secondaryContainer = s.tone(90.0), onSecondaryContainer = s.tone(10.0),
                tertiary = t.tone(40.0), onTertiary = t.tone(100.0),
                tertiaryContainer = t.tone(90.0), onTertiaryContainer = t.tone(10.0),
                background = n.tone(98.0), onBackground = n.tone(10.0),
                surface = n.tone(98.0), onSurface = n.tone(10.0),
                surfaceVariant = nv.tone(90.0), onSurfaceVariant = nv.tone(30.0),
                surfaceTint = p.tone(40.0),
                inverseSurface = n.tone(20.0), inverseOnSurface = n.tone(95.0),
                error = error.tone(40.0), onError = error.tone(100.0),
                errorContainer = error.tone(90.0), onErrorContainer = error.tone(10.0),
                outline = nv.tone(50.0), outlineVariant = nv.tone(80.0),
                scrim = Color.Black,
                surfaceBright = n.tone(98.0), surfaceDim = n.tone(87.0),
                surfaceContainerLowest = n.tone(100.0), surfaceContainerLow = n.tone(96.0),
                surfaceContainer = n.tone(94.0), surfaceContainerHigh = n.tone(92.0),
                surfaceContainerHighest = n.tone(90.0),
            )
        }
    }

    fun scheme(
        seedArgb: Long,
        dark: Boolean,
        style: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
        amoledBlack: Boolean = false,
    ): ColorScheme = scheme(Color(seedArgb or OPAQUE_ALPHA), dark, style, amoledBlack)

    /** Pure-black background/surface with barely lifted containers, for AMOLED screens. */
    fun ColorScheme.amoled(): ColorScheme = copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0A),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF161616),
        surfaceContainerHighest = Color(0xFF1E1E1E),
        surfaceBright = Color(0xFF242424),
    )

    private fun ColorScheme.amoled(neutral: Palette): ColorScheme = amoled().copy(
        surfaceVariant = neutral.tone(16.0),
    )

    private class Palette(private val hue: Double, private val chroma: Double) {
        fun tone(tone: Double): Color = Color(Hct.from(hue, chroma, tone).toInt())
    }

    private class Palettes(
        val primary: Palette,
        val secondary: Palette,
        val tertiary: Palette,
        val neutral: Palette,
        val neutralVariant: Palette,
    )

    private const val ERROR_HUE = 25.0
    private const val OPAQUE_ALPHA = 0xFF000000L
}

/**
 * The «Внешний вид» contrast + background-tint adjustments on top of any
 * scheme (accent, custom, dynamic or brand). Defaults (STANDARD, tint 0)
 * return the scheme untouched, so the stock look is unchanged.
 */
fun ColorScheme.withAppearanceAdjustments(
    contrast: UiContrast,
    backgroundTint: Float,
    dark: Boolean,
): ColorScheme {
    var scheme = this
    val tint = backgroundTint.coerceIn(0f, 1f)
    if (tint > 0f) {
        val target = scheme.primaryContainer
        fun tinted(color: Color, strength: Float) = lerp(color, target, tint * strength)
        scheme = scheme.copy(
            background = tinted(scheme.background, TINT_BACKGROUND),
            surface = tinted(scheme.surface, TINT_BACKGROUND),
            surfaceDim = tinted(scheme.surfaceDim, TINT_BACKGROUND),
            surfaceBright = tinted(scheme.surfaceBright, TINT_CONTAINER),
            surfaceContainerLowest = tinted(scheme.surfaceContainerLowest, TINT_BACKGROUND),
            surfaceContainerLow = tinted(scheme.surfaceContainerLow, TINT_CONTAINER),
            surfaceContainer = tinted(scheme.surfaceContainer, TINT_CONTAINER),
            surfaceContainerHigh = tinted(scheme.surfaceContainerHigh, TINT_CONTAINER),
            surfaceContainerHighest = tinted(scheme.surfaceContainerHighest, TINT_CONTAINER),
            surfaceVariant = tinted(scheme.surfaceVariant, TINT_CONTAINER),
        )
    }
    scheme = when (contrast) {
        UiContrast.STANDARD -> scheme
        UiContrast.HIGH -> scheme.copy(
            onSurface = if (dark) Color.White else Color.Black,
            onBackground = if (dark) Color.White else Color.Black,
            onSurfaceVariant = lerp(scheme.onSurfaceVariant, scheme.onSurface, HIGH_VARIANT_SHIFT),
            outline = scheme.onSurfaceVariant,
            outlineVariant = lerp(scheme.outlineVariant, scheme.outline, HIGH_VARIANT_SHIFT),
        )
        UiContrast.SOFT -> scheme.copy(
            onSurface = lerp(scheme.onSurface, scheme.surface, SOFT_TEXT_SHIFT),
            onBackground = lerp(scheme.onBackground, scheme.background, SOFT_TEXT_SHIFT),
            onSurfaceVariant = lerp(scheme.onSurfaceVariant, scheme.surface, SOFT_TEXT_SHIFT),
            outline = lerp(scheme.outline, scheme.surface, SOFT_OUTLINE_SHIFT),
            outlineVariant = lerp(scheme.outlineVariant, scheme.surface, SOFT_OUTLINE_SHIFT),
        )
    }
    return scheme
}

private const val TINT_BACKGROUND = 0.45f
private const val TINT_CONTAINER = 0.3f
private const val HIGH_VARIANT_SHIFT = 0.55f
private const val SOFT_TEXT_SHIFT = 0.28f
private const val SOFT_OUTLINE_SHIFT = 0.45f

/** Accent presets: one seed colour each, the scheme is derived by [SeedColors]. */
object AccentColors {
    fun scheme(
        accent: ThemeAccent,
        dark: Boolean,
        amoledBlack: Boolean = false,
        style: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    ): ColorScheme? {
        // Spark stays monochrome by design; the palette style colours the
        // accent presets (and custom themes carry a style of their own).
        if (accent == ThemeAccent.SPARK) return SeedColors.scheme(Color.White, dark, ThemePaletteStyle.MONOCHROME, amoledBlack)
        if (accent == ThemeAccent.DYNAMIC) return null
        if (accent == ThemeAccent.BLUE && !amoledBlack && style == ThemePaletteStyle.TONAL_SPOT) {
            return if (dark) BrandColors.dark else BrandColors.light
        }
        return SeedColors.scheme(seed(accent), dark, style, amoledBlack)
    }

    fun seed(accent: ThemeAccent): Color = when (accent) {
        ThemeAccent.SPARK -> Color.White
        ThemeAccent.DYNAMIC -> Color(0xFF8AB4F8)
        ThemeAccent.BLUE -> Color(0xFF455D93)
        ThemeAccent.VIOLET -> Color(0xFF6750A4)
        ThemeAccent.PINK -> Color(0xFF9C4068)
        ThemeAccent.GREEN -> Color(0xFF3E6B45)
        ThemeAccent.ORANGE -> Color(0xFF8F4E00)
        ThemeAccent.TEAL -> Color(0xFF006A66)
        ThemeAccent.RED -> Color(0xFFB3261E)
        ThemeAccent.CORAL -> Color(0xFFE4572E)
        ThemeAccent.AMBER -> Color(0xFFB26A00)
        ThemeAccent.LIME -> Color(0xFF5B7A00)
        ThemeAccent.MINT -> Color(0xFF1E7A5A)
        ThemeAccent.CYAN -> Color(0xFF0077A8)
        ThemeAccent.INDIGO -> Color(0xFF3F51B5)
        ThemeAccent.FUCHSIA -> Color(0xFFA61C8C)
        ThemeAccent.BROWN -> Color(0xFF7A4A21)
        ThemeAccent.SLATE -> Color(0xFF5A6672)
        ThemeAccent.LAVENDER -> Color(0xFF8E7CC3)
        ThemeAccent.PEACH -> Color(0xFFC96F4A)
        ThemeAccent.OLIVE -> Color(0xFF6B7C2E)
        ThemeAccent.NAVY -> Color(0xFF1F3A6E)
        ThemeAccent.ROSE -> Color(0xFFB23A5E)
        ThemeAccent.GOLD -> Color(0xFF9A7400)
    }

    fun swatch(accent: ThemeAccent): Color = seed(accent)
}
