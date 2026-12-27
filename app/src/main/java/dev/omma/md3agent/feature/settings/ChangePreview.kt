package dev.omma.md3agent.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_forward
import com.composables.icons.materialsymbols.rounded.Close
import com.composables.icons.materialsymbols.rounded.History
import dev.omma.md3agent.R
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.InterfaceSettings
import dev.omma.md3agent.data.settings.ThemeMode
import dev.omma.md3agent.feature.chat.AssistantReply
import dev.omma.md3agent.feature.chat.ChatHeaderBar
import dev.omma.md3agent.feature.chat.ChatInput
import dev.omma.md3agent.feature.chat.DictationControls
import dev.omma.md3agent.voice.DictationState
import dev.omma.md3agent.feature.chat.ChatItem
import dev.omma.md3agent.feature.chat.ChatMenuActions
import dev.omma.md3agent.feature.chat.ChatUiState
import dev.omma.md3agent.feature.chat.LocalChatAppearance
import dev.omma.md3agent.feature.chat.ReplyEnd
import dev.omma.md3agent.feature.chat.ReplyPart
import dev.omma.md3agent.feature.chat.UserMessage
import dev.omma.md3agent.feature.chat.chatBackground
import dev.omma.md3agent.feature.chat.chatContentColor
import dev.omma.md3agent.feature.chat.scaledMessageGap
import dev.omma.md3agent.tools.ReplyUi
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.theme.AccentColors
import dev.omma.md3agent.ui.theme.BrandColors
import dev.omma.md3agent.ui.theme.DynamicColorSupport
import dev.omma.md3agent.ui.theme.SeedColors
import dev.omma.md3agent.ui.theme.assistantShapes
import dev.omma.md3agent.ui.theme.assistantTypography
import dev.omma.md3agent.ui.theme.withAppearanceAdjustments
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Floating "before → after" preview for the appearance settings: when the
 * theme/accent/AMOLED changes, a full-width card (equal side margins,
 * bottom-centred) appears with the
 * real chat header and message components rendered under the old and the new
 * colour scheme, names what changed, and hides itself after a few seconds.
 */
@Composable
internal fun AppearanceChangePreview(ui: InterfaceSettings, chat: ChatSettings, modifier: Modifier = Modifier) {
    val state = rememberBeforeAfter(ui) { before, after -> before != after }
    val before = state.before ?: return
    val labels = describeInterfaceChange(before, state.after ?: ui)
    FloatingChangePreview(
        state,
        labels,
        modifier,
        before = {
            MiniChat(
                chat, schemeFor(before), state.changes, Modifier.fillMaxWidth(),
                shapes = assistantShapes(before.cornerScale, before.uiShapeStyle),
                typography = assistantTypography(before.uiTextScale, before.uiLineHeightScale, before.uiFont),
            )
        },
        after = {
            val afterUi = state.after ?: ui
            MiniChat(
                chat, schemeFor(afterUi), state.changes, Modifier.fillMaxWidth(),
                shapes = assistantShapes(afterUi.cornerScale, afterUi.uiShapeStyle),
                typography = assistantTypography(afterUi.uiTextScale, afterUi.uiLineHeightScale, afterUi.uiFont),
            )
        },
    )
}

/**
 * Same floating preview for the chat settings: the mini-chats are the real
 * header/bubble/reply components driven by the previous and current
 * [ChatSettings], so header style, bubble colour, text size, density and
 * friends all show exactly as they will in the chat.
 */
@Composable
internal fun ChatChangePreview(chat: ChatSettings, modifier: Modifier = Modifier) {
    val state = rememberBeforeAfter(chat) { before, after ->
        before.copy(contextWindows = after.contextWindows) != after
    }
    val before = state.before ?: return
    val labels = describeChatChange(before, state.after ?: chat)
    FloatingChangePreview(
        state,
        labels,
        modifier,
        before = { MiniChat(before, null, state.changes, Modifier.fillMaxWidth()) },
        after = { MiniChat(state.after ?: chat, null, state.changes, Modifier.fillMaxWidth()) },
    )
}

/** Colour scheme an [InterfaceSettings] produces — same recipe as AssistantTheme. */
@Composable
private fun schemeFor(ui: InterfaceSettings): ColorScheme {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    return remember(ui, systemDark, context) {
        val dark = when (ui.effectiveThemeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        val custom = ui.activeCustomTheme
        val scheme = when {
            custom != null -> SeedColors.scheme(custom.seedArgb, dark, custom.style, ui.amoledBlack)
            else -> AccentColors.scheme(ui.themeAccent, dark, ui.amoledBlack, ui.paletteStyle) ?: when {
                DynamicColorSupport.isAvailable ->
                    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                dark -> BrandColors.dark
                else -> BrandColors.light
            }
        }
        val base = if (dark && ui.amoledBlack) with(SeedColors) { scheme.amoled() } else scheme
        base.withAppearanceAdjustments(ui.uiContrast, ui.backgroundTint, dark)
    }
}

private class BeforeAfter<T> {
    var before by mutableStateOf<T?>(null)
    var after by mutableStateOf<T?>(null)
    var visible by mutableStateOf(false)
    var changes by mutableIntStateOf(0)
}

/**
 * Tracks [value]: the first value is the baseline (no preview), every later
 * relevant change shows the preview with the value from before the change —
 * kept stable while the preview is up, so dragging through several values
 * still compares against where the user started. Auto-hides after
 * [PREVIEW_VISIBLE_MS] without a new change.
 */
@Composable
private fun <T> rememberBeforeAfter(value: T, isRelevant: (T, T) -> Boolean): BeforeAfter<T> {
    val state = remember { BeforeAfter<T>() }
    var last by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(value) {
        val previous = last
        if (previous != null && previous != value && isRelevant(previous, value)) {
            if (!state.visible) state.before = previous
            state.after = value
            state.visible = true
            state.changes++
        } else if (state.visible) {
            state.after = value
        }
        last = value
    }
    LaunchedEffect(state.changes, state.visible) {
        if (state.visible) {
            delay(PREVIEW_VISIBLE_MS)
            state.visible = false
        }
    }
    return state
}

@Composable
private fun FloatingChangePreview(
    state: BeforeAfter<*>,
    labels: List<String>,
    modifier: Modifier,
    before: @Composable () -> Unit,
    after: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = state.visible && labels.isNotEmpty(),
        modifier = modifier,
        enter = fadeIn(spring()) + slideInVertically(spring()) { it / 3 } +
            scaleIn(spring(), initialScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 1f)),
        exit = fadeOut(spring()) + slideOutVertically(spring()) { it / 3 } +
            scaleOut(spring(), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 1f)),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        MaterialSymbols.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (labels.size == 1) {
                            stringResource(R.string.preview_changed, labels.first())
                        } else {
                            stringResource(R.string.preview_changed_more, labels.first(), labels.size - 1)
                        },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    IconButton(
                        onClick = { state.visible = false },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(48.dp)
                            .morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
                    ) {
                        Icon(
                            MaterialSymbols.Rounded.Close,
                            contentDescription = stringResource(R.string.preview_dismiss),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PreviewCaption(stringResource(R.string.preview_before))
                        before()
                    }
                    Icon(
                        MaterialSymbols.Rounded.Arrow_forward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PreviewCaption(stringResource(R.string.preview_after))
                        after()
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewCaption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmallEmphasized,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * One side of the preview: the real chat header, user bubble and assistant
 * reply, driven by [chat] (and [scheme] when the theme itself is what
 * changed). The sample reply is marked streaming and driven by the side's
 * own typing style, keyed on [restartKey] (the change counter) plus the
 * style itself — so every change replays the letter-by-letter typing from
 * the first character instead of showing static text. Taps are swallowed
 * so the sample header stays inert.
 */
@Composable
private fun MiniChat(
    chat: ChatSettings,
    scheme: ColorScheme?,
    restartKey: Int,
    modifier: Modifier = Modifier,
    shapes: Shapes? = null,
    typography: Typography? = null,
) {
    val appearance = chat.appearance
    val now = remember { System.currentTimeMillis() }
    val userText = stringResource(R.string.preview_sample_user)
    val replyText = stringResource(R.string.preview_sample_reply)
    val sample = ChatUiState(
        chatId = "change-preview",
        agentName = stringResource(R.string.chat_header_preview_agent),
        projectName = stringResource(R.string.chat_header_preview_project),
        modelName = stringResource(R.string.chat_header_preview_model),
        contextTokens = 24_400,
        showContext = chat.showContext,
        header = chat.header,
        headerOptions = chat.headerOptions,
        contextDisplay = chat.contextDisplay,
        appearance = appearance,
        layout = chat.layout,
        composer = chat.composer,
    )
    val typography = typography ?: MaterialTheme.typography
    val shapes = shapes ?: MaterialTheme.shapes
    Surface(
        shape = shapes.large,
        color = scheme?.surface ?: MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Box {
            MaterialTheme(
                colorScheme = scheme ?: MaterialTheme.colorScheme,
                typography = typography,
                shapes = shapes,
            ) {
                CompositionLocalProvider(
                    LocalChatAppearance provides appearance,
                    LocalContentColor provides chatContentColor(appearance),
                ) {
                    Column(
                        Modifier
                            .scaledDown(PREVIEW_SCALE)
                            .chatBackground(appearance),
                    ) {
                        ChatHeaderBar(
                            title = stringResource(R.string.chat_header_preview_title),
                            state = sample,
                            topInset = 0.dp,
                            onBack = {},
                            actions = ChatMenuActions.None,
                            classicWindowInsets = WindowInsets(0),
                        )
                        Column(
                            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(appearance.scaledMessageGap),
                        ) {
                            UserMessage(
                                ChatItem.User(
                                    id = "change-preview-user",
                                    content = userText,
                                    attachments = emptyList(),
                                    createdAt = now,
                                ),
                            )
                            key(restartKey, chat.typing) {
                            AssistantReply(
                                reply = ChatItem.Reply(
                                    id = "change-preview-reply",
                                    parts = listOf(ReplyPart.Text(replyText, isStreaming = true)),
                                    isActive = false,
                                    isWaiting = false,
                                    startedAt = now - PREVIEW_REPLY_MS,
                                    finishedAt = now,
                                    usage = null,
                                    end = ReplyEnd(emptyList(), ReplyUi(emptyList()), replyText, isLatest = false),
                                    anchor = MessageEntity(
                                        id = "change-preview-reply",
                                        chatId = "change-preview",
                                        role = MessageRole.ASSISTANT,
                                        content = replyText,
                                        reasoning = null,
                                        status = MessageStatus.COMPLETE,
                                        errorText = null,
                                        createdAt = now - PREVIEW_REPLY_MS,
                                        modelId = null,
                                        toolCallsJson = null,
                                        toolCallId = null,
                                        finishedAt = now,
                                    ),
                                ),
                                showUsage = chat.showTokenUsage,
                                typing = chat.typing,
                                isSpeaking = false,
                                onRegenerate = {},
                                onContinue = {},
                                onToggleSpeech = {},
                                onSend = {},
                                onApproval = { _, _ -> },
                            )
                            }
                        }
                        ChatInput(
                            text = "",
                            onTextChange = {},
                            isStreaming = false,
                            canSend = false,
                            onSend = {},
                            onStop = {},
                            onAttach = {},
                            dictation = DictationControls(DictationState.Idle, androidx.compose.runtime.mutableStateOf(emptyList()), androidx.compose.runtime.mutableStateOf(0L), {}, {}, {}, {}),
                            composer = chat.composer,
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        )
                    }
                }
            }
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
        }
    }
}

/** Lays the content out at natural size but reports/draws it at [scale]. */
private fun Modifier.scaledDown(scale: Float): Modifier = this
    .layout { measurable, constraints ->
        val widened = constraints.copy(
            minWidth = 0,
            maxWidth = if (constraints.hasBoundedWidth) (constraints.maxWidth / scale).roundToInt() else constraints.maxWidth,
            minHeight = 0,
            maxHeight = if (constraints.hasBoundedHeight) (constraints.maxHeight / scale).roundToInt() else constraints.maxHeight,
        )
        val placeable = measurable.measure(widened)
        layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
            placeable.place(0, 0)
        }
    }
    .graphicsLayer {
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(0f, 0f)
    }

@Composable
private fun describeInterfaceChange(before: InterfaceSettings, after: InterfaceSettings): List<String> {
    val labels = mutableListOf<String>()
    if (before.effectiveThemeMode != after.effectiveThemeMode) {
        labels += "${stringResource(R.string.change_theme_mode)}: " +
            "${stringResource(before.effectiveThemeMode.labelRes())} → ${stringResource(after.effectiveThemeMode.labelRes())}"
    }
    if (before.activeCustomTheme != after.activeCustomTheme) {
        labels += stringResource(R.string.change_custom_theme) +
            (after.activeCustomTheme?.let { ": ${it.name}" } ?: "")
    } else if (before.themeAccent != after.themeAccent) {
        labels += "${stringResource(R.string.change_accent)}: ${before.themeAccent.name} → ${after.themeAccent.name}"
    }
    if (before.amoledBlack != after.amoledBlack) {
        labels += "${stringResource(R.string.change_amoled)}: ${onOff(before.amoledBlack)} → ${onOff(after.amoledBlack)}"
    }
    if (before.cornerScale != after.cornerScale) {
        labels += "${stringResource(R.string.change_corners)}: " +
            "${(before.cornerScale * 100).roundToInt()}% → ${(after.cornerScale * 100).roundToInt()}%"
    }
    if (before.uiTextScale != after.uiTextScale) {
        labels += "${stringResource(R.string.change_ui_text)}: " +
            "${(before.uiTextScale * 100).roundToInt()}% → ${(after.uiTextScale * 100).roundToInt()}%"
    }
    if (before.motionStyle != after.motionStyle) {
        labels += stringResource(R.string.change_motion)
    }
    if (before.navLabels != after.navLabels) {
        labels += stringResource(R.string.appearance_nav_labels)
    }
    if (before.uiShapeStyle != after.uiShapeStyle) {
        labels += stringResource(R.string.appearance_shape_style)
    }
    if (before.paletteStyle != after.paletteStyle) {
        labels += stringResource(R.string.custom_theme_style)
    }
    if (before.uiContrast != after.uiContrast) {
        labels += stringResource(R.string.appearance_contrast)
    }
    if (before.backgroundTint != after.backgroundTint) {
        labels += "${stringResource(R.string.appearance_background_tint)}: " +
            "${(before.backgroundTint * 100).roundToInt()}% → ${(after.backgroundTint * 100).roundToInt()}%"
    }
    if (before.uiFont != after.uiFont) {
        labels += stringResource(R.string.appearance_ui_font)
    }
    if (before.uiLineHeightScale != after.uiLineHeightScale) {
        labels += "${stringResource(R.string.appearance_line_height)}: " +
            "${(before.uiLineHeightScale * 100).roundToInt()}% → ${(after.uiLineHeightScale * 100).roundToInt()}%"
    }
    if (before.navPosition != after.navPosition) {
        labels += stringResource(R.string.appearance_nav_position)
    }
    if (before.navShowNewChat != after.navShowNewChat) {
        labels += stringResource(R.string.appearance_nav_new_chat)
    }
    if (before.navIconScale != after.navIconScale) {
        labels += stringResource(R.string.appearance_nav_icon_size)
    }
    if (before.swipeRight != after.swipeRight || before.swipeLeft != after.swipeLeft) {
        labels += stringResource(R.string.change_swipe)
    }
    if (before.haptics != after.haptics || before.hapticStrength != after.hapticStrength) {
        labels += stringResource(R.string.change_haptics)
    }
    if (before.customThemes != after.customThemes && before.activeCustomTheme == after.activeCustomTheme) {
        labels += stringResource(R.string.change_custom_theme)
    }
    return labels.ifEmpty { listOf(stringResource(R.string.change_generic)) }
}

@Composable
private fun onOff(value: Boolean): String =
    stringResource(if (value) R.string.change_on else R.string.change_off)

@Composable
private fun describeChatChange(before: ChatSettings, after: ChatSettings): List<String> {
    val labels = mutableListOf<String>()
    fun add(changed: Boolean, label: String) {
        if (changed) labels += label
    }
    val b = before.appearance
    val a = after.appearance
    add(before.header != after.header, stringResource(R.string.chat_settings_header_style))
    add(before.headerOptions != after.headerOptions, stringResource(R.string.chat_settings_section_header))
    add(before.contextDisplay != after.contextDisplay, stringResource(R.string.chat_settings_context_display))
    add(before.layout != after.layout, stringResource(R.string.layout_section))
    add(
        b.textScale != a.textScale,
        "${stringResource(R.string.chat_appearance_text_size)}: ${(b.textScale * 100).roundToInt()}% → ${(a.textScale * 100).roundToInt()}%",
    )
    add(b.font != a.font, stringResource(R.string.chat_appearance_font))
    add(b.lineSpacing != a.lineSpacing, stringResource(R.string.chat_appearance_line_spacing))
    add(
        b.bubbleRadiusDp != a.bubbleRadiusDp,
        "${stringResource(R.string.chat_appearance_bubble_radius)}: ${b.bubbleRadiusDp} → ${a.bubbleRadiusDp} dp",
    )
    add(b.bubbleTail != a.bubbleTail, stringResource(R.string.chat_appearance_bubble_tail))
    add(b.bubbleBorder != a.bubbleBorder, stringResource(R.string.chat_appearance_bubble_border))
    add(
        b.bubbleShadowDp != a.bubbleShadowDp,
        "${stringResource(R.string.chat_appearance_bubble_shadow)}: ${b.bubbleShadowDp} → ${a.bubbleShadowDp} dp",
    )
    add(b.userBubble != a.userBubble || b.userBubbleArgb != a.userBubbleArgb, stringResource(R.string.chat_appearance_user_bubble))
    add(
        b.assistantBubble != a.assistantBubble || b.assistantBubbleArgb != a.assistantBubbleArgb,
        stringResource(R.string.chat_appearance_assistant_bubble),
    )
    add(b.background != a.background || b.backgroundArgb != a.backgroundArgb, stringResource(R.string.chat_appearance_background))
    add(b.density != a.density, stringResource(R.string.chat_appearance_density))
    add(b.userBubbleSide != a.userBubbleSide, stringResource(R.string.chat_appearance_user_bubble_side))
    add(
        b.userBubbleMaxWidthDp != a.userBubbleMaxWidthDp,
        "${stringResource(R.string.chat_appearance_user_bubble_width)}: ${b.userBubbleMaxWidthDp} → ${a.userBubbleMaxWidthDp} dp",
    )
    add(
        b.messageGapScale != a.messageGapScale,
        "${stringResource(R.string.chat_appearance_message_gap)}: ${(b.messageGapScale * 100).roundToInt()}% → ${(a.messageGapScale * 100).roundToInt()}%",
    )
    add(b.animations != a.animations, stringResource(R.string.chat_appearance_animations))
    add(b.animationSpeed != a.animationSpeed, stringResource(R.string.chat_appearance_animation_speed))
    add(b.showAvatar != a.showAvatar, stringResource(R.string.chat_appearance_show_avatar))
    add(b.avatarSizeDp != a.avatarSizeDp, stringResource(R.string.chat_appearance_avatar_size))
    add(b.avatarShape != a.avatarShape, stringResource(R.string.chat_appearance_avatar_shape))
    add(b.toolDisplay != a.toolDisplay, stringResource(R.string.chat_appearance_tools))
    add(b.reasoningDisplay != a.reasoningDisplay, stringResource(R.string.chat_appearance_reasoning))
    add(b.showMessageTime != a.showMessageTime, stringResource(R.string.chat_appearance_message_time))
    add(b.messageTime != a.messageTime, stringResource(R.string.chat_appearance_message_time_format))
    add(b.columnWidth != a.columnWidth, stringResource(R.string.chat_appearance_column_width))
    add(b.showReplyActions != a.showReplyActions, stringResource(R.string.chat_appearance_reply_actions))
    add(before.typing != after.typing, stringResource(R.string.chat_settings_section_typing))
    add(before.attachMenu != after.attachMenu, stringResource(R.string.chat_settings_attach_menu))
    add(before.showTokenUsage != after.showTokenUsage, stringResource(R.string.chat_settings_show_tokens))
    add(before.showContext != after.showContext, stringResource(R.string.chat_settings_show_context))
    add(before.autoTitle != after.autoTitle, stringResource(R.string.chat_settings_auto_title))
    add(before.autoRetry != after.autoRetry, stringResource(R.string.chat_settings_auto_retry))
    add(before.composer != after.composer, stringResource(R.string.chat_settings_section_input))
    add(before.gestures != after.gestures, stringResource(R.string.settings_gestures))
    add(before.exportFormat != after.exportFormat, stringResource(R.string.settings_export))
    return labels.ifEmpty { listOf(stringResource(R.string.change_generic)) }
}

private const val PREVIEW_VISIBLE_MS = 4_500L
private const val PREVIEW_SCALE = 0.65f
private const val PREVIEW_REPLY_MS = 4_000L
