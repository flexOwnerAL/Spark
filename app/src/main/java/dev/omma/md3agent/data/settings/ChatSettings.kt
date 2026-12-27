package dev.omma.md3agent.data.settings

import kotlinx.serialization.Serializable

@Serializable
data class ChatSettings(
    val showTokenUsage: Boolean = false,
    val showContext: Boolean = false,
    val autoTitle: Boolean = true,
    /** Transient provider/network failures retry on their own; on by default. */
    val autoRetry: Boolean = true,
    /** Summarize older history automatically as the context window fills. */
    val autoCompactContext: Boolean = true,
    /** Output cap sent to the provider; null keeps the provider/model default. */
    val maxOutputTokens: Int? = null,
    /** Sampling temperature 0..2; null keeps the provider/model default. */
    val temperature: Float? = null,
    /** Tool rounds allowed in one reply before it stops and asks to continue. */
    val maxToolRounds: Int = DEFAULT_MAX_TOOL_ROUNDS,
    /** Cumulative prompt+completion tokens for one reply's tool loop; 0 = no cap. */
    val maxToolLoopTokens: Int = DEFAULT_MAX_TOOL_LOOP_TOKENS,
    val attachMenu: AttachMenuStyle = AttachMenuStyle.COMPACT,
    val header: ChatHeaderStyle = ChatHeaderStyle.COMPACT,
    val headerOptions: ChatHeaderOptions = ChatHeaderOptions(),
    val contextDisplay: ContextDisplay = ContextDisplay.NUMBERS,
    /** Composer (message input) look and behaviour. */
    val composer: ComposerOptions = ComposerOptions(),
    /** Tap gestures on messages. */
    val gestures: ChatGestures = ChatGestures(),
    /** Format the chat-export settings page shares/saves chats in. */
    val exportFormat: ChatExportFormat = ChatExportFormat.MARKDOWN,
    val typing: TypingStyle = TypingStyle(),
    val appearance: ChatAppearance = ChatAppearance(),
    val layout: ChatLayout = ChatLayout(),
    val contextWindows: Map<String, Int> = emptyMap(),
    /** How strongly attached photos are downscaled/recompressed before sending. */
    val imageQuality: ImageQuality = ImageQuality.BALANCED,
) {
    fun contextWindow(selection: ModelSelection): Int? = contextWindows[contextWindowKey(selection)]

    fun withContextWindow(selection: ModelSelection, tokens: Int?): ChatSettings {
        val key = contextWindowKey(selection)
        return copy(contextWindows = if (tokens == null) contextWindows - key else contextWindows + (key to tokens))
    }

    private fun contextWindowKey(selection: ModelSelection) = "${selection.providerId}:${selection.modelId}"

    companion object {
        const val DEFAULT_MAX_TOOL_ROUNDS = 25
        const val DEFAULT_MAX_TOOL_LOOP_TOKENS = 1_500_000
    }
}

/**
 * Downscale/recompress preset for photos attached for the model.
 * [BALANCED] reproduces the previous fixed behaviour (1600 px, JPEG 85),
 * so a stored ChatSettings JSON without the field behaves unchanged.
 */
@Serializable
enum class ImageQuality(val maxSidePx: Int, val jpegQuality: Int) {
    LOW(1024, 70),
    BALANCED(1600, 85),
    HIGH(2560, 92),
    ORIGINAL(Int.MAX_VALUE, 95),
}

/** What a tap gesture on a message does. EDIT only applies to own messages. */
@Serializable
enum class MessageGestureAction { NONE, COPY, EDIT, ACTIONS }

/**
 * Message tap gestures. A plain tap on an own bubble still toggles its
 * action row; these only add the double-tap / long-press shortcuts.
 * Defaults keep the previous behaviour (no double-tap action), so a stored
 * ChatSettings JSON from before this object existed behaves unchanged.
 */
@Serializable
data class ChatGestures(
    val doubleTapOwn: MessageGestureAction = MessageGestureAction.NONE,
    val longPressOwn: MessageGestureAction = MessageGestureAction.NONE,
    /** COPY or NONE; anything else is treated as COPY for replies. */
    val doubleTapReply: MessageGestureAction = MessageGestureAction.NONE,
)

@Serializable
enum class ChatExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    PLAIN_TEXT("txt", "text/plain"),
    JSON("json", "application/json"),
}

@Serializable
enum class AttachMenuStyle { COMPACT, PANEL }

@Serializable
enum class ChatHeaderStyle { COMPACT, CLASSIC, FLOATING, CENTERED, MINIMAL, LARGE }

/**
 * Fine-grained chat-header customisation, applied on top of [ChatHeaderStyle].
 * Defaults reproduce the original compact/classic look, so a stored
 * ChatSettings JSON from before this object existed renders unchanged.
 */
@Serializable
data class ChatHeaderOptions(
    val showModel: Boolean = true,
    val showAgent: Boolean = false,
    val showProject: Boolean = true,
    val showAvatar: Boolean = true,
    val showBackButton: Boolean = true,
    val showMenuButton: Boolean = true,
    /** Title text size multiplier, [MIN_TITLE_SCALE]..[MAX_TITLE_SCALE]. */
    val titleScale: Float = 1f,
    val background: HeaderBackground = HeaderBackground.FADE,
    val size: HeaderSize = HeaderSize.MEDIUM,
    /** Corner shape of the floating header. */
    val shape: HeaderShape = HeaderShape.ROUNDED,
    /** Title + model sit at the left edge by default; CENTER only when chosen. */
    val titleAlignment: HeaderTitleAlignment = HeaderTitleAlignment.START,
    /** Header background opacity, [MIN_OPACITY]..[MAX_OPACITY]. */
    val opacity: Float = 1f,
    /**
     * Strength of the gradient fade under the header, 0..1. For
     * [HeaderBackground.TRANSPARENT] this is the alpha of the light scrim
     * behind the title (0 = fully transparent, the old behaviour); for
     * FADE / BLUR_FADE it scales their fade alphas, with
     * [DEFAULT_FADE_STRENGTH] reproducing the original look.
     */
    val fadeStrength: Float = DEFAULT_FADE_STRENGTH,
    /** How far below the header the fade tail reaches, in dp, 0..[MAX_FADE_HEIGHT_DP]. */
    val fadeHeightDp: Int = DEFAULT_FADE_HEIGHT_DP,
) {
    val clampedOpacity: Float get() = opacity.coerceIn(MIN_OPACITY, MAX_OPACITY)

    val clampedFadeStrength: Float
        get() = if (fadeStrength.isFinite()) fadeStrength.coerceIn(MIN_FADE_STRENGTH, MAX_FADE_STRENGTH)
        else DEFAULT_FADE_STRENGTH

    val clampedFadeHeightDp: Int get() = fadeHeightDp.coerceIn(MIN_FADE_HEIGHT_DP, MAX_FADE_HEIGHT_DP)

    val clampedTitleScale: Float
        get() = if (titleScale.isFinite()) titleScale.coerceIn(MIN_TITLE_SCALE, MAX_TITLE_SCALE) else 1f

    companion object {
        const val MIN_TITLE_SCALE = 0.8f
        const val MAX_TITLE_SCALE = 1.3f
        const val MIN_OPACITY = 0.35f
        const val MAX_OPACITY = 1f
        const val MIN_FADE_STRENGTH = 0f
        const val MAX_FADE_STRENGTH = 1f
        const val DEFAULT_FADE_STRENGTH = 0.45f
        const val MIN_FADE_HEIGHT_DP = 0
        const val MAX_FADE_HEIGHT_DP = 96
        const val DEFAULT_FADE_HEIGHT_DP = 40
    }
}

@Serializable
enum class HeaderBackground {
    /** Soft vertical fade into the chat (the original compact look). */
    FADE,
    /** Stronger fade with a translucent band — a soft "blurred" feel without a backdrop blur. */
    BLUR_FADE,
    SOLID,
    TRANSLUCENT,
    /** No header band of its own — only a light gradient fade (fadeStrength / fadeHeightDp). */
    TRANSPARENT,
    /** primaryContainer tint. */
    ACCENT,
    /** Accent-to-tertiary gradient band. */
    GRADIENT,
    /** inverseSurface band (dark on light theme, light on dark). */
    INVERSE,
}

@Serializable
enum class HeaderSize { SMALL, MEDIUM, LARGE }

@Serializable
enum class HeaderShape { ROUNDED, PILL, SQUARE }

@Serializable
enum class HeaderTitleAlignment { START, CENTER }

@Serializable
enum class ContextDisplay { NUMBERS, RING, MENU }

@Serializable
enum class TypingMode { FADE, TYPEWRITER, RAW }

@Serializable
data class TypingStyle(
    val mode: TypingMode = TypingMode.FADE,
    val charsPerSecond: Int = DEFAULT_CHARS_PER_SECOND,
) {
    val isAnimated: Boolean get() = mode != TypingMode.RAW

    companion object {
        const val MIN_CHARS_PER_SECOND = 30
        const val MAX_CHARS_PER_SECOND = 300
        const val DEFAULT_CHARS_PER_SECOND = 90
    }
}

/**
 * How the conversation itself looks. Every default matches the original look,
 * so an old stored ChatSettings JSON (without this object) renders unchanged.
 * Colours marked CUSTOM use the matching *Argb seed the user picked.
 */
@Serializable
data class ChatAppearance(
    /** Message text size multiplier, [MIN_TEXT_SCALE]..[MAX_TEXT_SCALE]. */
    val textScale: Float = 1f,
    val font: ChatFont = ChatFont.DEFAULT,
    /** Extra line-height multiplier, [MIN_LINE_SPACING]..[MAX_LINE_SPACING]. */
    val lineSpacing: Float = 1f,
    /** Corner radius of message bubbles, in dp. */
    val bubbleRadiusDp: Int = DEFAULT_BUBBLE_RADIUS_DP,
    /** Small corner ("tail") on the sender side of the user bubble. */
    val bubbleTail: Boolean = true,
    val userBubble: BubbleColor = BubbleColor.PRIMARY_CONTAINER,
    val userBubbleArgb: Long? = null,
    val assistantBubble: AssistantBubble = AssistantBubble.NONE,
    val assistantBubbleArgb: Long? = null,
    val background: ChatBackground = ChatBackground.DEFAULT,
    val backgroundArgb: Long? = null,
    val density: ChatDensity = ChatDensity.COMFORTABLE,
    val animations: Boolean = true,
    /** Animation speed multiplier, [MIN_ANIMATION_SPEED]..[MAX_ANIMATION_SPEED]. */
    val animationSpeed: Float = 1f,
    val showAvatar: Boolean = true,
    val avatarSizeDp: Int = DEFAULT_AVATAR_SIZE_DP,
    val avatarShape: AvatarShape = AvatarShape.AS_IS,
    val toolDisplay: ToolDisplay = ToolDisplay.DETAILED,
    val reasoningDisplay: ReasoningDisplay = ReasoningDisplay.COLLAPSED,
    val showMessageTime: Boolean = false,
    val messageTime: MessageTimeFormat = MessageTimeFormat.CLOCK,
    val columnWidth: ChatColumnWidth = ChatColumnWidth.FULL,
    val showReplyActions: Boolean = true,
    /** Which side own messages sit on. */
    val userBubbleSide: UserBubbleSide = UserBubbleSide.END,
    /** Widest an own-message bubble may grow, in dp. */
    val userBubbleMaxWidthDp: Int = DEFAULT_USER_BUBBLE_MAX_WIDTH_DP,
    /** Message-gap multiplier on top of [density], [MIN_MESSAGE_GAP_SCALE]..[MAX_MESSAGE_GAP_SCALE]. */
    val messageGapScale: Float = 1f,
    /** Outline around the user bubble (and the reply bubble when one is shown). */
    val bubbleBorder: Boolean = false,
    /** Bubble shadow elevation in dp, 0 = flat (the original look). */
    val bubbleShadowDp: Int = 0,
    /** Greeting text on the empty (new) chat screen. */
    val showGreeting: Boolean = true,
    /** Greeting text size multiplier, [MIN_GREETING_SCALE]..[MAX_GREETING_SCALE]. */
    val greetingScale: Float = 1f,
) {
    val clampedGreetingScale: Float
        get() = if (greetingScale.isFinite()) greetingScale.coerceIn(MIN_GREETING_SCALE, MAX_GREETING_SCALE) else 1f

    companion object {
        const val MIN_TEXT_SCALE = 0.8f
        const val MAX_TEXT_SCALE = 1.4f
        const val MIN_LINE_SPACING = 0.9f
        const val MAX_LINE_SPACING = 1.5f
        const val MIN_BUBBLE_RADIUS_DP = 4
        const val MAX_BUBBLE_RADIUS_DP = 32
        const val DEFAULT_BUBBLE_RADIUS_DP = 24
        const val MIN_ANIMATION_SPEED = 0.5f
        const val MAX_ANIMATION_SPEED = 2f
        const val MIN_AVATAR_SIZE_DP = 20
        const val MAX_AVATAR_SIZE_DP = 48
        const val DEFAULT_AVATAR_SIZE_DP = 28
        const val MIN_USER_BUBBLE_MAX_WIDTH_DP = 200
        const val MAX_USER_BUBBLE_MAX_WIDTH_DP = 440
        const val DEFAULT_USER_BUBBLE_MAX_WIDTH_DP = 320
        const val MIN_MESSAGE_GAP_SCALE = 0.5f
        const val MAX_MESSAGE_GAP_SCALE = 2f
        const val MIN_BUBBLE_SHADOW_DP = 0
        const val MAX_BUBBLE_SHADOW_DP = 12
        const val MIN_GREETING_SCALE = 0.7f
        const val MAX_GREETING_SCALE = 1.5f
    }
}

@Serializable
enum class UserBubbleSide { END, START }

@Serializable
enum class ChatFont { DEFAULT, SANS, SERIF, MONOSPACE, CURSIVE }

@Serializable
enum class BubbleColor { PRIMARY_CONTAINER, PRIMARY, SECONDARY_CONTAINER, TERTIARY_CONTAINER, SURFACE, CUSTOM, SECONDARY, TERTIARY, ERROR_CONTAINER, INVERSE }

@Serializable
enum class AssistantBubble { NONE, SURFACE, SECONDARY_CONTAINER, TERTIARY_CONTAINER, PRIMARY_CONTAINER, CUSTOM, PRIMARY, ERROR_CONTAINER, INVERSE }

@Serializable
enum class ChatBackground { DEFAULT, TINTED, GRADIENT, GRADIENT_WARM, GRADIENT_COOL, CUSTOM, CUSTOM_GRADIENT, GRADIENT_SUNSET, DOTS, GRID }

@Serializable
enum class ChatDensity { COMPACT, COMFORTABLE, SPACIOUS }

@Serializable
enum class AvatarShape { AS_IS, CIRCLE, ROUNDED, SQUARE }

@Serializable
enum class ToolDisplay { DETAILED, COMPACT, HIDDEN }

@Serializable
enum class ReasoningDisplay { COLLAPSED, EXPANDED, HIDDEN }

@Serializable
enum class MessageTimeFormat { CLOCK, DATE_AND_CLOCK }

@Serializable
enum class ChatColumnWidth { FULL, WIDE, MEDIUM, NARROW, COMPACT }

/** Free layout editor: move/scale chat elements and reorder header parts. */
@Serializable
data class ChatLayout(
    val headerScale: Float = 1f,
    val headerOffsetXDp: Int = 0,
    val titleOffsetXDp: Int = 0,
    val modelOffsetXDp: Int = 0,
    val avatarScale: Float = 1f,
    val avatarOffsetXDp: Int = 0,
    val composerScale: Float = 1f,
    val composerOffsetYDp: Int = 0,
    val composerOffsetXDp: Int = 0,
    val messagesScale: Float = 1f,
    val messagesOffsetXDp: Int = 0,
    /** Order of header parts; applied by every header style. */
    val headerOrder: List<HeaderPart> = listOf(HeaderPart.BACK, HeaderPart.TITLE, HeaderPart.MENU),
) {
    fun normalizedOrder(): List<HeaderPart> =
        (headerOrder.distinct() + HeaderPart.entries).distinct()
}

@Serializable
enum class HeaderPart { BACK, TITLE, MENU }

/**
 * Composer (message input) customisation. Defaults reproduce the original
 * pill composer, so a stored ChatSettings JSON without this object renders
 * unchanged. CUSTOM background uses [backgroundArgb].
 */
@Serializable
data class ComposerOptions(
    val shape: ComposerShape = ComposerShape.PILL,
    /** Corner radius for ROUNDED and for the stacked (multi-line) pill, in dp. */
    val cornerRadiusDp: Int = DEFAULT_CORNER_RADIUS_DP,
    val background: ComposerBackground = ComposerBackground.SURFACE,
    val backgroundArgb: Long? = null,
    /** Outline around the composer. */
    val border: Boolean = false,
    /** Input text size multiplier, [MIN_TEXT_SCALE]..[MAX_TEXT_SCALE]. */
    val textScale: Float = 1f,
    /** Visible input lines before it scrolls, [MIN_MAX_LINES]..[MAX_MAX_LINES]. */
    val maxLines: Int = DEFAULT_MAX_LINES,
    val showAttachButton: Boolean = true,
    /** When off, an empty composer shows a disabled send button instead of the mic. */
    val showMicButton: Boolean = true,
    val sendStyle: ComposerSendStyle = ComposerSendStyle.FILLED,
    /** Custom placeholder; empty means the stock one. */
    val placeholder: String = "",
    /** Composer shadow elevation in dp, 0 = flat (the original look). */
    val shadowDp: Int = 0,
) {
    val clampedShadowDp: Int get() = shadowDp.coerceIn(MIN_SHADOW_DP, MAX_SHADOW_DP)
    val clampedCornerRadiusDp: Int get() = cornerRadiusDp.coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP)
    val clampedTextScale: Float
        get() = if (textScale.isFinite()) textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE) else 1f
    val clampedMaxLines: Int get() = maxLines.coerceIn(MIN_MAX_LINES, MAX_MAX_LINES)

    companion object {
        const val MIN_CORNER_RADIUS_DP = 8
        const val MAX_CORNER_RADIUS_DP = 36
        const val DEFAULT_CORNER_RADIUS_DP = 28
        const val MIN_TEXT_SCALE = 0.85f
        const val MAX_TEXT_SCALE = 1.3f
        const val MIN_MAX_LINES = 2
        const val MAX_MAX_LINES = 12
        const val DEFAULT_MAX_LINES = 8
        const val MIN_SHADOW_DP = 0
        const val MAX_SHADOW_DP = 16
    }
}

@Serializable
enum class ComposerShape { PILL, ROUNDED, SQUARE }

@Serializable
enum class ComposerBackground { SURFACE, ACCENT, TRANSLUCENT, INVERSE, CUSTOM }

@Serializable
enum class ComposerSendStyle { FILLED, TONAL, PLAIN }
