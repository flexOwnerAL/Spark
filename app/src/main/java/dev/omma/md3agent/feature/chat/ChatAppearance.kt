package dev.omma.md3agent.feature.chat

import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp
import dev.omma.md3agent.data.settings.AssistantBubble
import dev.omma.md3agent.data.settings.AvatarShape
import dev.omma.md3agent.data.settings.BubbleColor
import dev.omma.md3agent.data.settings.ChatAppearance
import dev.omma.md3agent.data.settings.ChatGestures
import dev.omma.md3agent.data.settings.ChatBackground
import dev.omma.md3agent.data.settings.ChatColumnWidth
import dev.omma.md3agent.data.settings.ChatDensity
import dev.omma.md3agent.data.settings.ChatFont
import dev.omma.md3agent.data.settings.MessageTimeFormat
import dev.omma.md3agent.data.settings.TypingMode
import dev.omma.md3agent.data.settings.TypingStyle
import dev.omma.md3agent.data.settings.UserBubbleSide
import dev.omma.md3agent.ui.theme.SeedColors
import java.text.DateFormat
import java.util.Date

/** The chat look in effect for the message list below this point. */
val LocalChatAppearance = compositionLocalOf { ChatAppearance() }

/** Message tap gestures in effect below this point (settings › Gestures). */
val LocalChatGestures = compositionLocalOf { ChatGestures() }

@Composable
fun chatAppearance(): ChatAppearance = LocalChatAppearance.current

val ChatDensity.messageGap: Dp
    get() = when (this) {
        ChatDensity.COMPACT -> 10.dp
        ChatDensity.COMFORTABLE -> 20.dp
        ChatDensity.SPACIOUS -> 30.dp
    }

val ChatDensity.partGap: Dp
    get() = when (this) {
        ChatDensity.COMPACT -> 5.dp
        ChatDensity.COMFORTABLE -> 8.dp
        ChatDensity.SPACIOUS -> 12.dp
    }

val ChatDensity.bubblePaddingH: Dp
    get() = when (this) {
        ChatDensity.COMPACT -> 14.dp
        ChatDensity.COMFORTABLE -> 18.dp
        ChatDensity.SPACIOUS -> 22.dp
    }

val ChatDensity.bubblePaddingV: Dp
    get() = when (this) {
        ChatDensity.COMPACT -> 8.dp
        ChatDensity.COMFORTABLE -> 12.dp
        ChatDensity.SPACIOUS -> 16.dp
    }

/** Widest the message column may grow; null means the full width. */
val ChatColumnWidth.maxWidth: Dp?
    get() = when (this) {
        ChatColumnWidth.FULL -> null
        ChatColumnWidth.WIDE -> 840.dp
        ChatColumnWidth.MEDIUM -> 640.dp
        ChatColumnWidth.NARROW -> 480.dp
        ChatColumnWidth.COMPACT -> 360.dp
    }

val ChatAppearance.fontFamily: FontFamily?
    get() = when (font) {
        ChatFont.DEFAULT -> null
        ChatFont.SANS -> FontFamily.SansSerif
        ChatFont.SERIF -> FontFamily.Serif
        ChatFont.MONOSPACE -> FontFamily.Monospace
        ChatFont.CURSIVE -> FontFamily.Cursive
    }

/** This style at the user's chat text size / font / line spacing. */
fun TextStyle.chatScaled(appearance: ChatAppearance): TextStyle {
    val scale = appearance.textScale.coerceIn(ChatAppearance.MIN_TEXT_SCALE, ChatAppearance.MAX_TEXT_SCALE)
    val spacing = appearance.lineSpacing.coerceIn(ChatAppearance.MIN_LINE_SPACING, ChatAppearance.MAX_LINE_SPACING)
    return copy(
        fontFamily = appearance.fontFamily ?: fontFamily,
        fontSize = if (fontSize.type == TextUnitType.Sp) (fontSize.value * scale).sp else fontSize,
        lineHeight = if (lineHeight.type == TextUnitType.Sp) (lineHeight.value * scale * spacing).sp else lineHeight,
    )
}

fun ChatAppearance.userBubbleShape(): Shape {
    val radius = bubbleRadiusDp.coerceIn(ChatAppearance.MIN_BUBBLE_RADIUS_DP, ChatAppearance.MAX_BUBBLE_RADIUS_DP).dp
    val tail = if (bubbleTail) TAIL_RADIUS else radius
    // The tail corner follows the side own messages sit on.
    return if (userBubbleSide == UserBubbleSide.END) {
        RoundedCornerShape(topStart = radius, topEnd = radius, bottomEnd = tail, bottomStart = radius)
    } else {
        RoundedCornerShape(topStart = radius, topEnd = radius, bottomEnd = radius, bottomStart = tail)
    }
}

/** Vertical gap between messages: the density gap at the user's scale. */
val ChatAppearance.scaledMessageGap: Dp
    get() = density.messageGap * messageGapScale.coerceIn(
        ChatAppearance.MIN_MESSAGE_GAP_SCALE,
        ChatAppearance.MAX_MESSAGE_GAP_SCALE,
    )

fun ChatAppearance.assistantBubbleShape(): Shape {
    val radius = bubbleRadiusDp.coerceIn(ChatAppearance.MIN_BUBBLE_RADIUS_DP, ChatAppearance.MAX_BUBBLE_RADIUS_DP).dp
    val tail = if (bubbleTail) TAIL_RADIUS else radius
    return RoundedCornerShape(topStart = radius, topEnd = radius, bottomEnd = radius, bottomStart = tail)
}

fun ChatAppearance.avatarClip(): Shape? = when (avatarShape) {
    AvatarShape.AS_IS -> null
    AvatarShape.CIRCLE -> CircleShape
    AvatarShape.ROUNDED -> RoundedCornerShape(percent = 32)
    AvatarShape.SQUARE -> RoundedCornerShape(6.dp)
}

/** Container/content colour pair for a bubble choice. */
@Composable
fun BubbleColor.colors(customArgb: Long?): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when (this) {
        BubbleColor.PRIMARY_CONTAINER -> scheme.primaryContainer to scheme.onPrimaryContainer
        BubbleColor.PRIMARY -> scheme.primary to scheme.onPrimary
        BubbleColor.SECONDARY_CONTAINER -> scheme.secondaryContainer to scheme.onSecondaryContainer
        BubbleColor.TERTIARY_CONTAINER -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        BubbleColor.SURFACE -> scheme.surfaceContainerHigh to scheme.onSurface
        BubbleColor.SECONDARY -> scheme.secondary to scheme.onSecondary
        BubbleColor.TERTIARY -> scheme.tertiary to scheme.onTertiary
        BubbleColor.ERROR_CONTAINER -> scheme.errorContainer to scheme.onErrorContainer
        BubbleColor.INVERSE -> scheme.inverseSurface to scheme.inverseOnSurface
        BubbleColor.CUSTOM -> customPair(customArgb, scheme.primaryContainer, scheme.onPrimaryContainer)
    }
}

/** Container/content pair for the assistant bubble; null means plain text, no bubble. */
@Composable
fun AssistantBubble.colors(customArgb: Long?): Pair<Color, Color>? {
    val scheme = MaterialTheme.colorScheme
    return when (this) {
        AssistantBubble.NONE -> null
        AssistantBubble.SURFACE -> scheme.surfaceContainer to scheme.onSurface
        AssistantBubble.SECONDARY_CONTAINER -> scheme.secondaryContainer to scheme.onSecondaryContainer
        AssistantBubble.TERTIARY_CONTAINER -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        AssistantBubble.PRIMARY_CONTAINER -> scheme.primaryContainer to scheme.onPrimaryContainer
        AssistantBubble.PRIMARY -> scheme.primary to scheme.onPrimary
        AssistantBubble.ERROR_CONTAINER -> scheme.errorContainer to scheme.onErrorContainer
        AssistantBubble.INVERSE -> scheme.inverseSurface to scheme.inverseOnSurface
        AssistantBubble.CUSTOM -> customPair(customArgb, scheme.surfaceContainer, scheme.onSurface)
    }
}

private fun customPair(argb: Long?, fallbackContainer: Color, fallbackContent: Color): Pair<Color, Color> {
    val container = argb?.let { Color(it or OPAQUE_ALPHA) } ?: return fallbackContainer to fallbackContent
    return container to readableContentColor(container)
}

/**
 * Black or white, whichever actually contrasts more on [container]
 * (WCAG ratio). The old fixed luminance threshold put white text on
 * mid-tone colours at ~2:1; the crossover is at luminance ≈ 0.18.
 */
fun readableContentColor(container: Color): Color {
    val luminance = container.luminance()
    val blackContrast = (luminance + CONTRAST_OFFSET) / CONTRAST_OFFSET
    val whiteContrast = (1f + CONTRAST_OFFSET) / (luminance + CONTRAST_OFFSET)
    return if (blackContrast >= whiteContrast) Color.Black else Color.White
}

/** Background behind the messages (and the empty state), per the chat settings. */
@Composable
fun Modifier.chatBackground(appearance: ChatAppearance): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < DARK_SURFACE_LUMINANCE
    return when (appearance.background) {
        ChatBackground.DEFAULT -> background(scheme.surface)
        ChatBackground.TINTED -> background(scheme.surface)
            .background(scheme.primaryContainer.copy(alpha = TINT_ALPHA))
        ChatBackground.GRADIENT -> background(
            softChatGradient(scheme.primaryContainer, scheme.surface, scheme.tertiaryContainer),
        )
        ChatBackground.GRADIENT_WARM -> background(
            softChatGradient(scheme.tertiaryContainer, scheme.surface, scheme.secondaryContainer),
        )
        ChatBackground.GRADIENT_COOL -> background(
            softChatGradient(scheme.secondaryContainer, scheme.surface, scheme.primaryContainer),
        )
        ChatBackground.CUSTOM -> background(
            appearance.backgroundArgb?.let { Color(it or OPAQUE_ALPHA) } ?: scheme.surface,
        )
        ChatBackground.GRADIENT_SUNSET -> background(
            softChatGradient(scheme.tertiaryContainer, scheme.surface, scheme.errorContainer),
        )
        ChatBackground.DOTS -> background(scheme.surface).drawBehind {
            val step = PATTERN_STEP.toPx(); val r = PATTERN_DOT.toPx()
            var y = step / 2
            while (y < size.height) { var x = step / 2
                while (x < size.width) { drawCircle(scheme.primary.copy(alpha = PATTERN_ALPHA), r, Offset(x, y)); x += step }
                y += step }
        }
        ChatBackground.GRID -> background(scheme.surface).drawBehind {
            val step = PATTERN_STEP.toPx(); val w = PATTERN_LINE.toPx()
            var x = step
            while (x < size.width) { drawLine(scheme.outlineVariant.copy(alpha = PATTERN_ALPHA), Offset(x, 0f), Offset(x, size.height), w); x += step }
            var y = step
            while (y < size.height) { drawLine(scheme.outlineVariant.copy(alpha = PATTERN_ALPHA), Offset(0f, y), Offset(size.width, y), w); y += step }
        }
        ChatBackground.CUSTOM_GRADIENT -> {
            val seed = appearance.backgroundArgb
            if (seed == null) {
                background(scheme.surface)
            } else {
                val derived = SeedColors.scheme(seed, dark)
                background(
                    softChatGradient(derived.primaryContainer, derived.surface, derived.tertiaryContainer),
                )
            }
        }
    }
}

/** True when the chat background is a gradient the header/composer must blend into. */
val ChatAppearance.hasGradientBackground: Boolean
    get() = when (background) {
        ChatBackground.GRADIENT,
        ChatBackground.GRADIENT_WARM,
        ChatBackground.GRADIENT_COOL,
        ChatBackground.GRADIENT_SUNSET,
        ChatBackground.CUSTOM_GRADIENT,
        -> true
        ChatBackground.DEFAULT,
        ChatBackground.TINTED,
        ChatBackground.DOTS,
        ChatBackground.GRID,
        ChatBackground.CUSTOM,
        -> false
    }

/**
 * The chat gradient: tinted at the very top/bottom edges, easing through
 * near-surface stops into a plain surface middle. The edge colours are
 * muted toward the surface and the stops are spread out, so there is no
 * visible band where the gradient meets the (transparent) header above or
 * the composer scrim below.
 */
private fun softChatGradient(top: Color, surface: Color, bottom: Color): Brush =
    Brush.verticalGradient(
        colorStops = arrayOf(
            0f to lerp(surface, top, GRADIENT_EDGE_STRENGTH),
            0.2f to lerp(surface, top, GRADIENT_SHOULDER_STRENGTH),
            0.45f to surface,
            0.55f to surface,
            0.8f to lerp(surface, bottom, GRADIENT_SHOULDER_STRENGTH),
            1f to lerp(surface, bottom, GRADIENT_EDGE_STRENGTH),
        ),
    )

/** Typing animation with the chat-wide animation switch/speed applied. */
fun TypingStyle.withChatAnimations(appearance: ChatAppearance): TypingStyle {
    if (!appearance.animations) return copy(mode = TypingMode.RAW)
    val speed = appearance.animationSpeed.coerceIn(
        ChatAppearance.MIN_ANIMATION_SPEED,
        ChatAppearance.MAX_ANIMATION_SPEED,
    )
    if (speed == 1f) return this
    return copy(
        charsPerSecond = (charsPerSecond * speed).toInt()
            .coerceIn(TypingStyle.MIN_CHARS_PER_SECOND, TypingStyle.MAX_CHARS_PER_SECOND * 2),
    )
}

/** Duration of a chat animation at the user's speed; 0 when animations are off. */
fun ChatAppearance.animationMillis(baseMillis: Int): Int {
    if (!animations) return 0
    val speed = animationSpeed.coerceIn(ChatAppearance.MIN_ANIMATION_SPEED, ChatAppearance.MAX_ANIMATION_SPEED)
    return (baseMillis / speed).toInt().coerceAtLeast(1)
}

fun formatMessageTime(epochMillis: Long, format: MessageTimeFormat): String {
    val date = Date(epochMillis)
    return when (format) {
        MessageTimeFormat.CLOCK -> DateFormat.getTimeInstance(DateFormat.SHORT).format(date)
        MessageTimeFormat.DATE_AND_CLOCK -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)
    }
}

/** Content colour readable on the chat background itself (header, greeting). */
@Composable
fun chatContentColor(appearance: ChatAppearance): Color {
    val scheme = MaterialTheme.colorScheme
    return when (appearance.background) {
        ChatBackground.CUSTOM ->
            appearance.backgroundArgb?.let { contentColorOn(Color(it or OPAQUE_ALPHA), scheme) } ?: scheme.onSurface
        else -> scheme.onSurface
    }
}

/** A readable content colour for text drawn on [container]. */
fun contentColorOn(container: Color, scheme: ColorScheme): Color = readableContentColor(container)

private val PATTERN_STEP = 28.dp
private val PATTERN_DOT = 2.dp
private val PATTERN_LINE = 1.dp
private const val PATTERN_ALPHA = 0.16f
private val TAIL_RADIUS = 6.dp
private const val OPAQUE_ALPHA = 0xFF000000L
private const val CONTRAST_OFFSET = 0.05f
private const val DARK_SURFACE_LUMINANCE = 0.2f
private const val TINT_ALPHA = 0.45f
private const val GRADIENT_EDGE_STRENGTH = 0.62f
private const val GRADIENT_SHOULDER_STRENGTH = 0.2f
