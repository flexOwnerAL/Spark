package dev.omma.md3agent.feature.settings
import androidx.compose.ui.input.pointer.pointerInput

import dev.omma.md3agent.ui.components.morphPress

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Chat
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Handyman
import com.composables.icons.materialsymbols.rounded.Image
import com.composables.icons.materialsymbols.rounded.Layers
import com.composables.icons.materialsymbols.rounded.Line_weight
import com.composables.icons.materialsymbols.rounded.Neurology
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Schedule
import com.composables.icons.materialsymbols.rounded.Smart_toy
import com.composables.icons.materialsymbols.rounded.Speed
import com.composables.icons.materialsymbols.rounded.Text_fields
import com.composables.icons.materialsymbols.rounded.Tune
import com.composables.icons.materialsymbols.rounded.Visibility
import dev.omma.md3agent.R
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.settings.AssistantBubble
import dev.omma.md3agent.data.settings.AvatarShape
import dev.omma.md3agent.data.settings.BubbleColor
import dev.omma.md3agent.data.settings.ChatAppearance
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.ChatBackground
import dev.omma.md3agent.data.settings.ChatColumnWidth
import dev.omma.md3agent.data.settings.ChatDensity
import dev.omma.md3agent.data.settings.ChatFont
import dev.omma.md3agent.data.settings.MessageTimeFormat
import dev.omma.md3agent.data.settings.ReasoningDisplay
import dev.omma.md3agent.data.settings.ToolDisplay
import dev.omma.md3agent.data.settings.TypingStyle
import dev.omma.md3agent.data.settings.UserBubbleSide
import dev.omma.md3agent.feature.chat.AssistantReply
import dev.omma.md3agent.feature.chat.ChatHeaderBar
import dev.omma.md3agent.feature.chat.ChatInput
import dev.omma.md3agent.feature.chat.ChatItem
import dev.omma.md3agent.feature.chat.ChatMenuActions
import dev.omma.md3agent.feature.chat.ChatUiState
import dev.omma.md3agent.feature.chat.chatContentColor
import dev.omma.md3agent.feature.chat.LocalChatAppearance
import dev.omma.md3agent.feature.chat.ReplyEnd
import dev.omma.md3agent.feature.chat.ReplyPart
import dev.omma.md3agent.feature.chat.ToolCallUi
import dev.omma.md3agent.feature.chat.ToolStatus
import dev.omma.md3agent.feature.chat.UserMessage
import dev.omma.md3agent.feature.chat.WorkStep
import dev.omma.md3agent.feature.chat.chatBackground
import dev.omma.md3agent.feature.chat.scaledMessageGap
import dev.omma.md3agent.tools.ReplyUi
import dev.omma.md3agent.ui.components.DropdownOption
import dev.omma.md3agent.ui.components.SectionHeader
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

private enum class ColorTarget { USER_BUBBLE, ASSISTANT_BUBBLE, BACKGROUND }

/**
 * Live preview of the whole chat — real header, real message items and the
 * real composer, all driven by the current settings, so it cannot drift
 * from the chat and updates the moment a setting changes.
 */
@Composable
internal fun ChatAppearancePreview(chat: ChatSettings, modifier: Modifier = Modifier) {
    val appearance = chat.appearance
    val now = remember { System.currentTimeMillis() }
    val userText = stringResource(R.string.chat_appearance_preview_user)
    val replyText = stringResource(R.string.chat_appearance_preview_reply)
    val thoughtText = stringResource(R.string.chat_appearance_preview_thought)
    var draft by remember { mutableStateOf("") }
    val sample = ChatUiState(
        chatId = "preview",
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
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        CompositionLocalProvider(
            LocalChatAppearance provides appearance,
            LocalContentColor provides chatContentColor(appearance),
        ) {
            Column(Modifier.chatBackground(appearance)) {
                Box {
                    ChatHeaderBar(
                        title = stringResource(R.string.chat_header_preview_title),
                        state = sample,
                        topInset = 0.dp,
                        onBack = {},
                        actions = ChatMenuActions.None,
                        classicWindowInsets = WindowInsets(0),
                    )
                    // Header taps are inert in the preview (no menus/keyboard).
                    Box(
                        Modifier.matchParentSize()
                            .androidxPointerBlocker(),
                    )
                }
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(appearance.scaledMessageGap),
                ) {
                    UserMessage(
                        ChatItem.User(id = "preview-user", content = userText, attachments = emptyList(), createdAt = now),
                    )
                    AssistantReply(
                        reply = ChatItem.Reply(
                            id = "preview-reply",
                            parts = listOf(
                                ReplyPart.Work(
                                    listOf(
                                        WorkStep.Thought(thoughtText, isStreaming = false),
                                        WorkStep.Call(
                                            ToolCallUi(
                                                id = "preview-tool",
                                                name = "web_search",
                                                arguments = JsonObject(emptyMap()),
                                                status = ToolStatus.DONE,
                                                result = null,
                                            ),
                                        ),
                                    ),
                                ),
                                ReplyPart.Text(replyText, isStreaming = false),
                            ),
                            isActive = false,
                            isWaiting = false,
                            startedAt = now - PREVIEW_REPLY_MS,
                            finishedAt = now,
                            usage = null,
                            end = ReplyEnd(emptyList(), ReplyUi(emptyList()), replyText, isLatest = false),
                            anchor = MessageEntity(
                                id = "preview-reply",
                                chatId = "preview",
                                role = MessageRole.ASSISTANT,
                                content = replyText,
                                reasoning = thoughtText,
                                status = MessageStatus.COMPLETE,
                                errorText = null,
                                createdAt = now - PREVIEW_REPLY_MS,
                                modelId = null,
                                toolCallsJson = null,
                                toolCallId = null,
                                finishedAt = now,
                            ),
                        ),
                        showUsage = false,
                        typing = TypingStyle(),
                        isSpeaking = false,
                        onRegenerate = {},
                        onContinue = {},
                        onToggleSpeech = {},
                        onSend = {},
                        onApproval = { _, _ -> },
                    )
                }
                ChatInput(
                    text = draft,
                    onTextChange = { draft = it },
                    isStreaming = false,
                    canSend = draft.isNotBlank(),
                    onSend = { draft = "" },
                    onStop = {},
                    composer = chat.composer,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                )
            }
        }
    }
}

private fun Modifier.androidxPointerBlocker(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent().changes.forEach { it.consume() }
            }
        }
    }

/** All chat-look sections of the Chat settings tab. */
@Composable
internal fun ChatAppearanceSections(appearance: ChatAppearance, onChange: (ChatAppearance) -> Unit) {
    var pickingColor by remember { mutableStateOf<ColorTarget?>(null) }

    SectionHeader(stringResource(R.string.chat_appearance_section_text))
    CardGroup {
        card("text-scale") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Text_fields,
                title = stringResource(R.string.chat_appearance_text_size),
                value = appearance.textScale,
                range = ChatAppearance.MIN_TEXT_SCALE..ChatAppearance.MAX_TEXT_SCALE,
                steps = TEXT_SCALE_STEPS,
                valueLabel = { percentLabel(it) },
                onCommit = { onChange(appearance.copy(textScale = it)) },
                shape = shape,
            )
        }
        card("font") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Text_fields,
                title = stringResource(R.string.chat_appearance_font),
                options = ChatFont.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.font,
                onSelect = { onChange(appearance.copy(font = it)) },
                shape = shape,
            )
        }
        card("line-spacing") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Line_weight,
                title = stringResource(R.string.chat_appearance_line_spacing),
                value = appearance.lineSpacing,
                range = ChatAppearance.MIN_LINE_SPACING..ChatAppearance.MAX_LINE_SPACING,
                steps = LINE_SPACING_STEPS,
                valueLabel = { percentLabel(it) },
                onCommit = { onChange(appearance.copy(lineSpacing = it)) },
                shape = shape,
            )
        }
    }

    SectionHeader(stringResource(R.string.chat_appearance_section_bubbles))
    CardGroup {
        card("bubble-radius") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Chat,
                title = stringResource(R.string.chat_appearance_bubble_radius),
                value = appearance.bubbleRadiusDp.toFloat(),
                range = ChatAppearance.MIN_BUBBLE_RADIUS_DP.toFloat()..ChatAppearance.MAX_BUBBLE_RADIUS_DP.toFloat(),
                steps = ChatAppearance.MAX_BUBBLE_RADIUS_DP - ChatAppearance.MIN_BUBBLE_RADIUS_DP - 1,
                valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                onCommit = { onChange(appearance.copy(bubbleRadiusDp = it.roundToInt())) },
                shape = shape,
            )
        }
        card("bubble-border") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Chat,
                title = stringResource(R.string.chat_appearance_bubble_border),
                summary = stringResource(R.string.chat_appearance_bubble_border_summary),
                checked = appearance.bubbleBorder,
                onCheckedChange = { onChange(appearance.copy(bubbleBorder = it)) },
                shape = shape,
            )
        }
        card("bubble-shadow") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Layers,
                title = stringResource(R.string.chat_appearance_bubble_shadow),
                value = appearance.bubbleShadowDp.toFloat(),
                range = ChatAppearance.MIN_BUBBLE_SHADOW_DP.toFloat()..ChatAppearance.MAX_BUBBLE_SHADOW_DP.toFloat(),
                steps = ChatAppearance.MAX_BUBBLE_SHADOW_DP - ChatAppearance.MIN_BUBBLE_SHADOW_DP - 1,
                valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                onCommit = { onChange(appearance.copy(bubbleShadowDp = it.roundToInt())) },
                shape = shape,
            )
        }
        card("bubble-tail") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Forum,
                title = stringResource(R.string.chat_appearance_bubble_tail),
                summary = stringResource(R.string.chat_appearance_bubble_tail_summary),
                checked = appearance.bubbleTail,
                onCheckedChange = { onChange(appearance.copy(bubbleTail = it)) },
                shape = shape,
            )
        }
        card("user-bubble-side") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Forum,
                title = stringResource(R.string.chat_appearance_user_bubble_side),
                options = UserBubbleSide.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.userBubbleSide,
                onSelect = { onChange(appearance.copy(userBubbleSide = it)) },
                shape = shape,
            )
        }
        card("user-bubble-width") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Chat,
                title = stringResource(R.string.chat_appearance_user_bubble_width),
                value = appearance.userBubbleMaxWidthDp.toFloat(),
                range = ChatAppearance.MIN_USER_BUBBLE_MAX_WIDTH_DP.toFloat()..ChatAppearance.MAX_USER_BUBBLE_MAX_WIDTH_DP.toFloat(),
                steps = (ChatAppearance.MAX_USER_BUBBLE_MAX_WIDTH_DP - ChatAppearance.MIN_USER_BUBBLE_MAX_WIDTH_DP) / BUBBLE_WIDTH_STEP - 1,
                valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                onCommit = { onChange(appearance.copy(userBubbleMaxWidthDp = it.roundToInt())) },
                shape = shape,
            )
        }
        card("user-bubble") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Palette,
                title = stringResource(R.string.chat_appearance_user_bubble),
                options = BubbleColor.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.userBubble,
                onSelect = { onChange(appearance.copy(userBubble = it)) },
                shape = shape,
            )
        }
        if (appearance.userBubble == BubbleColor.CUSTOM) {
            card("user-bubble-color") { shape ->
                CustomColorCard(
                    title = stringResource(R.string.chat_appearance_user_bubble_color),
                    argb = appearance.userBubbleArgb,
                    shape = shape,
                    onClick = { pickingColor = ColorTarget.USER_BUBBLE },
                )
            }
        }
        card("assistant-bubble") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Smart_toy,
                title = stringResource(R.string.chat_appearance_assistant_bubble),
                options = AssistantBubble.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.assistantBubble,
                onSelect = { onChange(appearance.copy(assistantBubble = it)) },
                shape = shape,
            )
        }
        if (appearance.assistantBubble == AssistantBubble.CUSTOM) {
            card("assistant-bubble-color") { shape ->
                CustomColorCard(
                    title = stringResource(R.string.chat_appearance_assistant_bubble_color),
                    argb = appearance.assistantBubbleArgb,
                    shape = shape,
                    onClick = { pickingColor = ColorTarget.ASSISTANT_BUBBLE },
                )
            }
        }
    }

    SectionHeader(stringResource(R.string.chat_appearance_section_background))
    CardGroup {
        card("background") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Image,
                title = stringResource(R.string.chat_appearance_background),
                options = ChatBackground.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.background,
                onSelect = { onChange(appearance.copy(background = it)) },
                shape = shape,
            )
        }
        if (appearance.background == ChatBackground.CUSTOM || appearance.background == ChatBackground.CUSTOM_GRADIENT) {
            card("background-color") { shape ->
                CustomColorCard(
                    title = stringResource(R.string.chat_appearance_background_color),
                    argb = appearance.backgroundArgb,
                    shape = shape,
                    onClick = { pickingColor = ColorTarget.BACKGROUND },
                )
            }
        }
    }

    SectionHeader(stringResource(R.string.chat_appearance_section_layout))
    CardGroup {
        card("density") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Layers,
                title = stringResource(R.string.chat_appearance_density),
                options = ChatDensity.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.density,
                onSelect = { onChange(appearance.copy(density = it)) },
                shape = shape,
            )
        }
        card("message-gap") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Layers,
                title = stringResource(R.string.chat_appearance_message_gap),
                value = appearance.messageGapScale,
                range = ChatAppearance.MIN_MESSAGE_GAP_SCALE..ChatAppearance.MAX_MESSAGE_GAP_SCALE,
                steps = MESSAGE_GAP_STEPS,
                valueLabel = { percentLabel(it) },
                onCommit = { onChange(appearance.copy(messageGapScale = it)) },
                shape = shape,
            )
        }
        card("column-width") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Tune,
                title = stringResource(R.string.chat_appearance_column_width),
                options = ChatColumnWidth.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.columnWidth,
                onSelect = { onChange(appearance.copy(columnWidth = it)) },
                shape = shape,
            )
        }
        card("animations") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Speed,
                title = stringResource(R.string.chat_appearance_animations),
                summary = stringResource(R.string.chat_appearance_animations_summary),
                checked = appearance.animations,
                onCheckedChange = { onChange(appearance.copy(animations = it)) },
                shape = shape,
            )
        }
        if (appearance.animations) {
            card("animation-speed") { shape ->
                SliderCard(
                    icon = MaterialSymbols.Rounded.Speed,
                    title = stringResource(R.string.chat_appearance_animation_speed),
                    value = appearance.animationSpeed,
                    range = ChatAppearance.MIN_ANIMATION_SPEED..ChatAppearance.MAX_ANIMATION_SPEED,
                    steps = ANIMATION_SPEED_STEPS,
                    valueLabel = { stringResource(R.string.chat_appearance_speed_value, it) },
                    onCommit = { onChange(appearance.copy(animationSpeed = it)) },
                    shape = shape,
                )
            }
        }
        card("reply-actions") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Visibility,
                title = stringResource(R.string.chat_appearance_reply_actions),
                checked = appearance.showReplyActions,
                onCheckedChange = { onChange(appearance.copy(showReplyActions = it)) },
                shape = shape,
            )
        }
    }

    SectionHeader(stringResource(R.string.chat_appearance_section_avatar))
    CardGroup {
        card("show-avatar") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Smart_toy,
                title = stringResource(R.string.chat_appearance_show_avatar),
                checked = appearance.showAvatar,
                onCheckedChange = { onChange(appearance.copy(showAvatar = it)) },
                shape = shape,
            )
        }
        if (appearance.showAvatar) {
            card("avatar-size") { shape ->
                SliderCard(
                    icon = MaterialSymbols.Rounded.Smart_toy,
                    title = stringResource(R.string.chat_appearance_avatar_size),
                    value = appearance.avatarSizeDp.toFloat(),
                    range = ChatAppearance.MIN_AVATAR_SIZE_DP.toFloat()..ChatAppearance.MAX_AVATAR_SIZE_DP.toFloat(),
                    steps = (ChatAppearance.MAX_AVATAR_SIZE_DP - ChatAppearance.MIN_AVATAR_SIZE_DP) / AVATAR_SIZE_STEP - 1,
                    valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                    onCommit = { onChange(appearance.copy(avatarSizeDp = it.roundToInt())) },
                    shape = shape,
                )
            }
            card("avatar-shape") { shape ->
                MenuCard(
                    icon = MaterialSymbols.Rounded.Palette,
                    title = stringResource(R.string.chat_appearance_avatar_shape),
                    options = AvatarShape.entries.map { DropdownOption(it, stringResource(it.label)) },
                    selected = appearance.avatarShape,
                    onSelect = { onChange(appearance.copy(avatarShape = it)) },
                    shape = shape,
                )
            }
        }
    }

    SectionHeader(stringResource(R.string.chat_appearance_section_blocks))
    CardGroup {
        card("tool-display") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Handyman,
                title = stringResource(R.string.chat_appearance_tools),
                options = ToolDisplay.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.toolDisplay,
                onSelect = { onChange(appearance.copy(toolDisplay = it)) },
                shape = shape,
            )
        }
        card("reasoning-display") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Neurology,
                title = stringResource(R.string.chat_appearance_reasoning),
                options = ReasoningDisplay.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = appearance.reasoningDisplay,
                onSelect = { onChange(appearance.copy(reasoningDisplay = it)) },
                shape = shape,
            )
        }
        card("message-time") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Schedule,
                title = stringResource(R.string.chat_appearance_message_time),
                checked = appearance.showMessageTime,
                onCheckedChange = { onChange(appearance.copy(showMessageTime = it)) },
                shape = shape,
            )
        }
        if (appearance.showMessageTime) {
            card("message-time-format") { shape ->
                MenuCard(
                    icon = MaterialSymbols.Rounded.Schedule,
                    title = stringResource(R.string.chat_appearance_message_time_format),
                    options = MessageTimeFormat.entries.map { DropdownOption(it, stringResource(it.label)) },
                    selected = appearance.messageTime,
                    onSelect = { onChange(appearance.copy(messageTime = it)) },
                    shape = shape,
                )
            }
        }
    }

    Surface(
        onClick = { onChange(ChatAppearance()) },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp).morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.985f),
    ) {
        Text(
            stringResource(R.string.chat_appearance_reset),
            style = MaterialTheme.typography.titleMediumEmphasized,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        )
    }

    pickingColor?.let { target ->
        val currentArgb = when (target) {
            ColorTarget.USER_BUBBLE -> appearance.userBubbleArgb
            ColorTarget.ASSISTANT_BUBBLE -> appearance.assistantBubbleArgb
            ColorTarget.BACKGROUND -> appearance.backgroundArgb
        }
        ColorPickerSheet(
            title = stringResource(
                when (target) {
                    ColorTarget.USER_BUBBLE -> R.string.chat_appearance_user_bubble_color
                    ColorTarget.ASSISTANT_BUBBLE -> R.string.chat_appearance_assistant_bubble_color
                    ColorTarget.BACKGROUND -> R.string.chat_appearance_background_color
                },
            ),
            initial = colorOfArgb(currentArgb) ?: MaterialTheme.colorScheme.primary,
            onDismiss = { pickingColor = null },
            onPick = { color ->
                val argb = argbOf(color)
                onChange(
                    when (target) {
                        ColorTarget.USER_BUBBLE -> appearance.copy(userBubbleArgb = argb)
                        ColorTarget.ASSISTANT_BUBBLE -> appearance.copy(assistantBubbleArgb = argb)
                        ColorTarget.BACKGROUND -> appearance.copy(backgroundArgb = argb)
                    },
                )
                pickingColor = null
            },
        )
    }
}

@Composable
internal fun CustomColorCard(
    title: String,
    argb: Long?,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val color = colorOfArgb(argb)
    SettingCard(
        icon = MaterialSymbols.Rounded.Palette,
        title = title,
        summary = color?.toHexString() ?: stringResource(R.string.chat_appearance_color_not_set),
        shape = shape,
        onClick = onClick,
        trailing = {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(color ?: Color.Transparent)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
            )
        },
    )
}

@get:StringRes
internal val ChatFont.label: Int
    get() = when (this) {
        ChatFont.DEFAULT -> R.string.chat_font_default
        ChatFont.SANS -> R.string.chat_font_sans
        ChatFont.SERIF -> R.string.chat_font_serif
        ChatFont.MONOSPACE -> R.string.chat_font_monospace
        ChatFont.CURSIVE -> R.string.chat_font_cursive
    }

@get:StringRes
internal val BubbleColor.label: Int
    get() = when (this) {
        BubbleColor.PRIMARY_CONTAINER -> R.string.chat_bubble_primary_container
        BubbleColor.PRIMARY -> R.string.chat_bubble_primary
        BubbleColor.SECONDARY_CONTAINER -> R.string.chat_bubble_secondary_container
        BubbleColor.TERTIARY_CONTAINER -> R.string.chat_bubble_tertiary_container
        BubbleColor.SURFACE -> R.string.chat_bubble_surface
        BubbleColor.CUSTOM -> R.string.chat_bubble_custom
        BubbleColor.SECONDARY -> R.string.chat_bubble_secondary
        BubbleColor.TERTIARY -> R.string.chat_bubble_tertiary
        BubbleColor.ERROR_CONTAINER -> R.string.chat_bubble_error_container
        BubbleColor.INVERSE -> R.string.chat_bubble_inverse
    }

@get:StringRes
internal val AssistantBubble.label: Int
    get() = when (this) {
        AssistantBubble.NONE -> R.string.chat_assistant_bubble_none
        AssistantBubble.SURFACE -> R.string.chat_bubble_surface
        AssistantBubble.SECONDARY_CONTAINER -> R.string.chat_bubble_secondary_container
        AssistantBubble.TERTIARY_CONTAINER -> R.string.chat_bubble_tertiary_container
        AssistantBubble.PRIMARY_CONTAINER -> R.string.chat_bubble_primary_container
        AssistantBubble.CUSTOM -> R.string.chat_bubble_custom
        AssistantBubble.PRIMARY -> R.string.chat_bubble_primary
        AssistantBubble.ERROR_CONTAINER -> R.string.chat_bubble_error_container
        AssistantBubble.INVERSE -> R.string.chat_bubble_inverse
    }

@get:StringRes
internal val ChatBackground.label: Int
    get() = when (this) {
        ChatBackground.DEFAULT -> R.string.chat_background_default
        ChatBackground.TINTED -> R.string.chat_background_tinted
        ChatBackground.GRADIENT -> R.string.chat_background_gradient
        ChatBackground.GRADIENT_WARM -> R.string.chat_background_gradient_warm
        ChatBackground.GRADIENT_COOL -> R.string.chat_background_gradient_cool
        ChatBackground.CUSTOM -> R.string.chat_background_custom
        ChatBackground.CUSTOM_GRADIENT -> R.string.chat_background_custom_gradient
        ChatBackground.GRADIENT_SUNSET -> R.string.chat_background_gradient_sunset
        ChatBackground.DOTS -> R.string.chat_background_dots
        ChatBackground.GRID -> R.string.chat_background_grid
    }

@get:StringRes
internal val UserBubbleSide.label: Int
    get() = when (this) {
        UserBubbleSide.END -> R.string.chat_bubble_side_end
        UserBubbleSide.START -> R.string.chat_bubble_side_start
    }

@get:StringRes
internal val ChatDensity.label: Int
    get() = when (this) {
        ChatDensity.COMPACT -> R.string.chat_density_compact
        ChatDensity.COMFORTABLE -> R.string.chat_density_comfortable
        ChatDensity.SPACIOUS -> R.string.chat_density_spacious
    }

@get:StringRes
internal val AvatarShape.label: Int
    get() = when (this) {
        AvatarShape.AS_IS -> R.string.chat_avatar_shape_as_is
        AvatarShape.CIRCLE -> R.string.chat_avatar_shape_circle
        AvatarShape.ROUNDED -> R.string.chat_avatar_shape_rounded
        AvatarShape.SQUARE -> R.string.chat_avatar_shape_square
    }

@get:StringRes
internal val ToolDisplay.label: Int
    get() = when (this) {
        ToolDisplay.DETAILED -> R.string.chat_tools_detailed
        ToolDisplay.COMPACT -> R.string.chat_tools_compact
        ToolDisplay.HIDDEN -> R.string.chat_tools_hidden
    }

@get:StringRes
internal val ReasoningDisplay.label: Int
    get() = when (this) {
        ReasoningDisplay.COLLAPSED -> R.string.chat_reasoning_collapsed
        ReasoningDisplay.EXPANDED -> R.string.chat_reasoning_expanded
        ReasoningDisplay.HIDDEN -> R.string.chat_tools_hidden
    }

@get:StringRes
internal val MessageTimeFormat.label: Int
    get() = when (this) {
        MessageTimeFormat.CLOCK -> R.string.chat_time_clock
        MessageTimeFormat.DATE_AND_CLOCK -> R.string.chat_time_date_clock
    }

@get:StringRes
internal val ChatColumnWidth.label: Int
    get() = when (this) {
        ChatColumnWidth.FULL -> R.string.chat_column_full
        ChatColumnWidth.WIDE -> R.string.chat_column_wide
        ChatColumnWidth.MEDIUM -> R.string.chat_column_medium
        ChatColumnWidth.NARROW -> R.string.chat_column_narrow
        ChatColumnWidth.COMPACT -> R.string.chat_column_compact
    }

private const val PREVIEW_REPLY_MS = 4_200L
private const val TEXT_SCALE_STEPS = 11
private const val LINE_SPACING_STEPS = 11
private const val ANIMATION_SPEED_STEPS = 14
private const val AVATAR_SIZE_STEP = 2
private const val BUBBLE_WIDTH_STEP = 20
private const val MESSAGE_GAP_STEPS = 14
