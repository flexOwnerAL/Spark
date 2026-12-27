package dev.omma.md3agent.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Arrow_back
import com.composables.icons.materialsymbols.rounded.Arrow_forward
import com.composables.icons.materialsymbols.rounded.Attach_file
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Chat
import com.composables.icons.materialsymbols.rounded.Close
import com.composables.icons.materialsymbols.rounded.Edit_square
import com.composables.icons.materialsymbols.rounded.Face
import com.composables.icons.materialsymbols.rounded.Folder
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Handyman
import com.composables.icons.materialsymbols.rounded.Image
import com.composables.icons.materialsymbols.rounded.Layers
import com.composables.icons.materialsymbols.rounded.Menu
import com.composables.icons.materialsymbols.rounded.Mic
import com.composables.icons.materialsymbols.rounded.Neurology
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Schedule
import com.composables.icons.materialsymbols.rounded.Send
import com.composables.icons.materialsymbols.rounded.Smart_toy
import com.composables.icons.materialsymbols.rounded.Speed
import com.composables.icons.materialsymbols.rounded.Text_fields
import com.composables.icons.materialsymbols.rounded.Tune
import com.composables.icons.materialsymbols.rounded.Visibility
import com.composables.icons.materialsymbols.rounded.Visibility_off
import com.composables.icons.materialsymbols.rounded.Web_asset
import dev.omma.md3agent.R
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.settings.AssistantBubble
import dev.omma.md3agent.data.settings.AttachMenuStyle
import dev.omma.md3agent.data.settings.AvatarShape
import dev.omma.md3agent.data.settings.BubbleColor
import dev.omma.md3agent.data.settings.ChatAppearance
import dev.omma.md3agent.data.settings.ChatBackground
import dev.omma.md3agent.data.settings.ChatColumnWidth
import dev.omma.md3agent.data.settings.ChatDensity
import dev.omma.md3agent.data.settings.ChatFont
import dev.omma.md3agent.data.settings.ChatHeaderOptions
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.ChatLayout
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.ComposerOptions
import dev.omma.md3agent.data.settings.ComposerSendStyle
import dev.omma.md3agent.data.settings.ContextDisplay
import dev.omma.md3agent.data.settings.HeaderPart
import dev.omma.md3agent.data.settings.HeaderTitleAlignment
import dev.omma.md3agent.data.settings.MessageTimeFormat
import dev.omma.md3agent.data.settings.ReasoningDisplay
import dev.omma.md3agent.data.settings.ToolDisplay
import dev.omma.md3agent.data.settings.UserBubbleSide
import dev.omma.md3agent.feature.chat.AssistantReply
import dev.omma.md3agent.feature.chat.ChatHeaderBar
import dev.omma.md3agent.feature.chat.ChatInput
import dev.omma.md3agent.feature.chat.ChatItem
import dev.omma.md3agent.feature.chat.ChatMenuActions
import dev.omma.md3agent.feature.chat.ChatUiState
import dev.omma.md3agent.feature.chat.DictationControls
import dev.omma.md3agent.feature.chat.EditorPart
import dev.omma.md3agent.feature.chat.LocalEditorPartTap
import dev.omma.md3agent.feature.chat.rememberGreeting
import dev.omma.md3agent.feature.chat.scaledBy
import dev.omma.md3agent.feature.chat.LocalChatAppearance
import dev.omma.md3agent.feature.chat.ReplyEnd
import dev.omma.md3agent.feature.chat.ReplyPart
import dev.omma.md3agent.feature.chat.ScrollToBottomButton
import dev.omma.md3agent.feature.chat.ToolCallUi
import dev.omma.md3agent.feature.chat.ToolStatus
import dev.omma.md3agent.feature.chat.UserMessage
import dev.omma.md3agent.feature.chat.WorkBlock
import dev.omma.md3agent.feature.chat.WorkStep
import dev.omma.md3agent.feature.chat.avatarClip
import dev.omma.md3agent.feature.chat.chatBackground
import dev.omma.md3agent.feature.chat.chatContentColor
import dev.omma.md3agent.feature.chat.maxWidth
import dev.omma.md3agent.feature.chat.partGap
import dev.omma.md3agent.feature.chat.scaledMessageGap
import dev.omma.md3agent.llm.TokenUsage
import dev.omma.md3agent.tools.ReplyUi
import dev.omma.md3agent.ui.components.AgentAvatar
import dev.omma.md3agent.ui.components.BackButton
import dev.omma.md3agent.ui.components.DropdownOption
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.voice.DictationState
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

/**
 * Elements of the chat the visual editor can select, by tapping the
 * element itself in the preview or via the chips. Header and composer
 * sub-elements (title, model, plus, mic, send…) are tapped precisely
 * through LocalEditorPartTap on the real components.
 */
private enum class EditorElement(val labelRes: Int, val icon: ImageVector) {
    HEADER(R.string.chat_editor_element_header, MaterialSymbols.Rounded.Web_asset),
    TITLE(R.string.chat_editor_element_title, MaterialSymbols.Rounded.Text_fields),
    MODEL(R.string.chat_editor_element_model, MaterialSymbols.Rounded.Smart_toy),
    GREETING(R.string.chat_editor_element_greeting, MaterialSymbols.Rounded.Auto_awesome),
    USER(R.string.chat_editor_element_user, MaterialSymbols.Rounded.Chat),
    ASSISTANT(R.string.chat_editor_element_assistant, MaterialSymbols.Rounded.Smart_toy),
    AVATAR(R.string.chat_editor_element_avatar, MaterialSymbols.Rounded.Face),
    REASONING(R.string.chat_editor_element_reasoning, MaterialSymbols.Rounded.Neurology),
    TOOLS(R.string.chat_editor_element_tools, MaterialSymbols.Rounded.Handyman),
    ACTIONS(R.string.chat_editor_element_actions, MaterialSymbols.Rounded.Tune),
    TIME(R.string.chat_editor_element_time, MaterialSymbols.Rounded.Schedule),
    TEXT(R.string.chat_editor_element_text, MaterialSymbols.Rounded.Text_fields),
    BACKGROUND(R.string.chat_editor_element_background, MaterialSymbols.Rounded.Image),
    COMPOSER(R.string.chat_editor_element_composer, MaterialSymbols.Rounded.Edit_square),
    ATTACH(R.string.chat_editor_element_attach, MaterialSymbols.Rounded.Add),
    MIC(R.string.chat_editor_element_mic, MaterialSymbols.Rounded.Mic),
    SEND(R.string.chat_editor_element_send, MaterialSymbols.Rounded.Send),
    BUTTONS(R.string.chat_editor_element_buttons, MaterialSymbols.Rounded.Tune),
}

/** Which editor element a tapped header/composer part opens. */
private fun EditorPart.toElement(): EditorElement = when (this) {
    EditorPart.HEADER_BACK, EditorPart.HEADER_MENU -> EditorElement.BUTTONS
    EditorPart.HEADER_TITLE -> EditorElement.TITLE
    EditorPart.HEADER_MODEL -> EditorElement.MODEL
    EditorPart.HEADER_CONTEXT, EditorPart.HEADER_SUBTITLE -> EditorElement.HEADER
    EditorPart.COMPOSER_ATTACH -> EditorElement.ATTACH
    EditorPart.COMPOSER_INPUT -> EditorElement.COMPOSER
    EditorPart.COMPOSER_MIC -> EditorElement.MIC
    EditorPart.COMPOSER_SEND -> EditorElement.SEND
}

private val HEADER_ELEMENTS = setOf(EditorElement.HEADER, EditorElement.TITLE, EditorElement.MODEL)
private val COMPOSER_ELEMENTS = setOf(
    EditorElement.COMPOSER, EditorElement.ATTACH, EditorElement.MIC, EditorElement.SEND,
)

private enum class EditorColorTarget { USER_BUBBLE, ASSISTANT_BUBBLE, BACKGROUND }

private class AddItem(val label: String, val element: EditorElement, val action: () -> Unit)

/**
 * Settings › Chat, first screen: the chat itself, full-screen, built from
 * the real header / bubble / reply / composer components on the current
 * settings. Tapping an element (or its chip) opens a panel under the
 * preview; every control writes through [update] immediately, so the
 * preview and the real chat change together. Hidden elements can be
 * brought back from «Добавить» or their ghost placeholder, and the full
 * settings list stays one tap away in «Все настройки».
 */
@Composable
internal fun ChatVisualEditor(
    chat: ChatSettings,
    update: ((ChatSettings) -> ChatSettings) -> Unit,
    onBack: () -> Unit,
    onAllSettings: () -> Unit,
) {
    var selected by remember { mutableStateOf<EditorElement?>(null) }
    // Kept during the panel's exit animation: with selected == null the
    // content would vanish instantly and the shrink/fade would animate
    // an empty surface (the panel looked like it snapped shut).
    var lastSelected by remember { mutableStateOf<EditorElement?>(null) }
    SideEffect { if (selected != null) lastSelected = selected }
    var addOpen by remember { mutableStateOf(false) }
    var pickingColor by remember { mutableStateOf<EditorColorTarget?>(null) }
    BackHandler(enabled = selected != null) { selected = null }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            // The floating main navigation overlays the bottom of settings.
            .padding(bottom = NAV_CLEARANCE),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.chat_editor_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.chat_editor_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { addOpen = true },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
                ) {
                    Icon(MaterialSymbols.Rounded.Add, contentDescription = stringResource(R.string.chat_editor_add))
                }
                DropdownMenu(expanded = addOpen, onDismissRequest = { addOpen = false }) {
                    val items = addItems(chat, update)
                    if (items.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_editor_add_none)) },
                            onClick = { addOpen = false },
                        )
                    } else {
                        items.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.label) },
                                leadingIcon = { Icon(MaterialSymbols.Rounded.Add, contentDescription = null) },
                                onClick = {
                                    item.action()
                                    selected = item.element
                                    addOpen = false
                                },
                                modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),
                            )
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = onAllSettings,
                modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.94f),
            ) {
                Icon(MaterialSymbols.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.chat_editor_all_settings),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(EditorElement.entries, key = { it.name }) { element ->
                FilterChip(
                    selected = selected == element,
                    onClick = { selected = if (selected == element) null else element },
                    label = { Text(stringResource(element.labelRes), maxLines = 1) },
                    leadingIcon = { Icon(element.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
        EditorPreview(
            chat = chat,
            selected = selected,
            onSelect = { selected = it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        AnimatedVisibility(
            visible = selected != null,
            enter = fadeIn(tween(PANEL_ENTER_MS)) + expandVertically(tween(PANEL_ENTER_MS)),
            exit = fadeOut(tween(PANEL_EXIT_MS)) + shrinkVertically(tween(PANEL_EXIT_MS)),
        ) {
            val element = selected ?: lastSelected ?: return@AnimatedVisibility
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = element,
                    transitionSpec = {
                        (fadeIn(tween(PANEL_ENTER_MS)) +
                            slideInVertically(tween(PANEL_ENTER_MS)) { it / PANEL_SLIDE_DIVISOR }) togetherWith
                            (fadeOut(tween(PANEL_EXIT_MS)) +
                                slideOutVertically(tween(PANEL_EXIT_MS)) { -it / PANEL_SLIDE_DIVISOR })
                    },
                    label = "editor-panel",
                ) { current ->
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(current.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(current.labelRes),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            modifier = Modifier.weight(1f).padding(start = 10.dp),
                        )
                        IconButton(
                            onClick = { selected = null },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
                        ) {
                            Icon(MaterialSymbols.Rounded.Close, contentDescription = stringResource(R.string.common_close))
                        }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = PANEL_MAX_HEIGHT)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EditorPanelContent(
                            element = current,
                            chat = chat,
                            update = update,
                            onPickColor = { pickingColor = it },
                        )
                    }
                }
                }
            }
        }
    }

    pickingColor?.let { target ->
        val appearance = chat.appearance
        val currentArgb = when (target) {
            EditorColorTarget.USER_BUBBLE -> appearance.userBubbleArgb
            EditorColorTarget.ASSISTANT_BUBBLE -> appearance.assistantBubbleArgb
            EditorColorTarget.BACKGROUND -> appearance.backgroundArgb
        }
        ColorPickerSheet(
            title = stringResource(
                when (target) {
                    EditorColorTarget.USER_BUBBLE -> R.string.chat_appearance_user_bubble_color
                    EditorColorTarget.ASSISTANT_BUBBLE -> R.string.chat_appearance_assistant_bubble_color
                    EditorColorTarget.BACKGROUND -> R.string.chat_appearance_background_color
                },
            ),
            initial = colorOfArgb(currentArgb) ?: MaterialTheme.colorScheme.primary,
            onDismiss = { pickingColor = null },
            onPick = { color ->
                val argb = argbOf(color)
                update {
                    it.copy(
                        appearance = when (target) {
                            EditorColorTarget.USER_BUBBLE -> it.appearance.copy(userBubbleArgb = argb)
                            EditorColorTarget.ASSISTANT_BUBBLE -> it.appearance.copy(assistantBubbleArgb = argb)
                            EditorColorTarget.BACKGROUND -> it.appearance.copy(backgroundArgb = argb)
                        },
                    )
                }
                pickingColor = null
            },
        )
    }
}

/** Everything currently hidden that «Добавить» can bring back. */
@Composable
private fun addItems(chat: ChatSettings, update: ((ChatSettings) -> ChatSettings) -> Unit): List<AddItem> {
    val appearance = chat.appearance
    val header = chat.headerOptions
    val pending = mutableListOf<Triple<Int, EditorElement, (ChatSettings) -> ChatSettings>>()
    fun add(show: Boolean, labelRes: Int, element: EditorElement, action: (ChatSettings) -> ChatSettings) {
        if (!show) pending += Triple(labelRes, element, action)
    }
    add(appearance.showAvatar, R.string.chat_appearance_show_avatar, EditorElement.AVATAR) {
        it.copy(appearance = it.appearance.copy(showAvatar = true))
    }
    add(appearance.showGreeting, R.string.chat_editor_greeting_show, EditorElement.GREETING) {
        it.copy(appearance = it.appearance.copy(showGreeting = true))
    }
    add(header.showModel, R.string.chat_header_show_model, EditorElement.MODEL) {
        it.copy(headerOptions = it.headerOptions.copy(showModel = true))
    }
    add(header.showAgent, R.string.chat_header_show_agent, EditorElement.HEADER) {
        it.copy(headerOptions = it.headerOptions.copy(showAgent = true))
    }
    add(header.showProject, R.string.chat_header_show_project, EditorElement.HEADER) {
        it.copy(headerOptions = it.headerOptions.copy(showProject = true))
    }
    add(header.showBackButton, R.string.chat_header_show_back, EditorElement.BUTTONS) {
        it.copy(headerOptions = it.headerOptions.copy(showBackButton = true))
    }
    add(header.showMenuButton, R.string.chat_header_show_menu, EditorElement.BUTTONS) {
        it.copy(headerOptions = it.headerOptions.copy(showMenuButton = true))
    }
    add(chat.showContext, R.string.chat_settings_show_context, EditorElement.HEADER) { it.copy(showContext = true) }
    add(appearance.showMessageTime, R.string.chat_appearance_message_time, EditorElement.TIME) {
        it.copy(appearance = it.appearance.copy(showMessageTime = true))
    }
    add(appearance.showReplyActions, R.string.chat_appearance_reply_actions, EditorElement.ACTIONS) {
        it.copy(appearance = it.appearance.copy(showReplyActions = true))
    }
    add(chat.showTokenUsage, R.string.chat_settings_show_tokens, EditorElement.TIME) {
        it.copy(showTokenUsage = true)
    }
    add(appearance.toolDisplay != ToolDisplay.HIDDEN, R.string.chat_appearance_tools, EditorElement.TOOLS) {
        it.copy(appearance = it.appearance.copy(toolDisplay = ToolDisplay.DETAILED))
    }
    add(appearance.reasoningDisplay != ReasoningDisplay.HIDDEN, R.string.chat_appearance_reasoning, EditorElement.REASONING) {
        it.copy(appearance = it.appearance.copy(reasoningDisplay = ReasoningDisplay.COLLAPSED))
    }
    add(appearance.assistantBubble != AssistantBubble.NONE, R.string.chat_appearance_assistant_bubble, EditorElement.ASSISTANT) {
        it.copy(appearance = it.appearance.copy(assistantBubble = AssistantBubble.SURFACE))
    }
    add(appearance.bubbleBorder, R.string.chat_appearance_bubble_border, EditorElement.USER) {
        it.copy(appearance = it.appearance.copy(bubbleBorder = true))
    }
    add(chat.composer.showAttachButton, R.string.composer_show_attach, EditorElement.ATTACH) {
        it.copy(composer = it.composer.copy(showAttachButton = true))
    }
    add(chat.composer.showMicButton, R.string.composer_show_mic, EditorElement.MIC) {
        it.copy(composer = it.composer.copy(showMicButton = true))
    }
    add(chat.composer.border, R.string.composer_border, EditorElement.COMPOSER) {
        it.copy(composer = it.composer.copy(border = true))
    }
    return pending.map { (labelRes, element, action) ->
        AddItem(stringResource(labelRes), element) { update(action) }
    }
}
/**
 * The full-screen chat preview: real header, user bubbles, avatar, work
 * block, reply, time/buttons footer and composer, each in a tap zone.
 * Layout-editor transforms (header/messages/composer scale + offset) are
 * applied exactly like ChatScreen applies them, so what is seen here is
 * what the chat renders.
 */
@Composable
private fun EditorPreview(
    chat: ChatSettings,
    selected: EditorElement?,
    onSelect: (EditorElement) -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance = chat.appearance
    val now = remember { System.currentTimeMillis() }
    var draft by remember { mutableStateOf("") }
    val userText = stringResource(R.string.chat_appearance_preview_user)
    val replyText = stringResource(R.string.chat_appearance_preview_reply)
    val thoughtText = stringResource(R.string.chat_appearance_preview_thought)
    val sample = ChatUiState(
        chatId = "visual-editor",
        agentName = stringResource(R.string.chat_header_preview_agent),
        projectName = stringResource(R.string.chat_header_preview_project),
        modelName = stringResource(R.string.chat_header_preview_model),
        contextTokens = SAMPLE_TOKENS,
        showContext = chat.showContext,
        header = chat.header,
        headerOptions = chat.headerOptions,
        contextDisplay = chat.contextDisplay,
        appearance = appearance,
        layout = chat.layout,
        composer = chat.composer,
    )
    val replyEnd = ReplyEnd(
        sources = emptyList(),
        ui = ReplyUi(
            buttons = listOf(
                dev.omma.md3agent.tools.ReplyButton(
                    label = stringResource(R.string.chat_editor_sample_button),
                    action = dev.omma.md3agent.tools.ButtonAction.SEND,
                    value = stringResource(R.string.chat_editor_sample_button),
                ),
            ),
        ),
        fullText = replyText,
        isLatest = true,
    )
    fun sampleReply(id: String, parts: List<ReplyPart>, end: ReplyEnd?) = ChatItem.Reply(
        id = id,
        parts = parts,
        isActive = false,
        isWaiting = false,
        startedAt = now - SAMPLE_REPLY_MS,
        finishedAt = now,
        usage = TokenUsage(promptTokens = 1_200, completionTokens = 340, cachedTokens = 200),
        end = end,
        anchor = MessageEntity(
            id = id,
            chatId = "visual-editor",
            role = MessageRole.ASSISTANT,
            content = replyText,
            reasoning = thoughtText,
            status = MessageStatus.COMPLETE,
            errorText = null,
            createdAt = now - SAMPLE_REPLY_MS,
            modelId = null,
            toolCallsJson = null,
            toolCallId = null,
            finishedAt = now,
        ),
    )

    CompositionLocalProvider(
        LocalChatAppearance provides appearance,
        LocalContentColor provides chatContentColor(appearance),
    ) {
        Column(modifier.chatBackground(appearance)) {
            EditorZone(
                element = selected?.takeIf { it in HEADER_ELEMENTS } ?: EditorElement.HEADER,
                selected = selected != null && selected in HEADER_ELEMENTS,
                onSelect = onSelect,
                overlay = false,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    scaleX = chat.layout.headerScale; scaleY = chat.layout.headerScale
                    translationX = chat.layout.headerOffsetXDp.dp.toPx()
                },
            ) {
                Box(Modifier.fillMaxWidth()) {
                    // Empty header area selects the header itself; title,
                    // model, back and menu intercept their own taps.
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(EditorElement.HEADER) },
                    )
                    CompositionLocalProvider(
                        LocalEditorPartTap provides { part -> onSelect(part.toElement()) },
                    ) {
                        ChatHeaderBar(
                            title = stringResource(R.string.chat_header_preview_title),
                            state = sample,
                            topInset = 0.dp,
                            onBack = {},
                            actions = ChatMenuActions.None,
                            classicWindowInsets = WindowInsets(0),
                        )
                    }
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(
                        if (selected == EditorElement.BACKGROUND) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(EditorElement.BACKGROUND) },
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .graphicsLayer {
                            scaleX = chat.layout.messagesScale; scaleY = chat.layout.messagesScale
                            translationX = chat.layout.messagesOffsetXDp.dp.toPx()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier
                            .then(
                                appearance.columnWidth.maxWidth?.let { Modifier.widthIn(max = it) }
                                    ?: Modifier,
                            )
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(appearance.scaledMessageGap),
                    ) {
                        if (appearance.showGreeting) {
                            EditorZone(EditorElement.GREETING, selected == EditorElement.GREETING, onSelect, Modifier.fillMaxWidth()) {
                                Text(
                                    rememberGreeting(),
                                    style = MaterialTheme.typography.titleLargeEmphasized
                                        .scaledBy(appearance.clampedGreetingScale),
                                    color = chatContentColor(appearance),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        } else {
                            GhostZone(EditorElement.GREETING, onSelect)
                        }
                        EditorZone(EditorElement.USER, selected == EditorElement.USER, onSelect, Modifier.fillMaxWidth()) {
                            UserMessage(
                                ChatItem.User(id = "editor-user", content = userText, attachments = emptyList(), createdAt = now),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(appearance.density.partGap)) {
                            if (appearance.showAvatar) {
                                EditorZone(EditorElement.AVATAR, selected == EditorElement.AVATAR, onSelect, showLabel = false) {
                                    val clip = appearance.avatarClip()
                                    AgentAvatar(
                                        isWorking = false,
                                        size = appearance.avatarSizeDp
                                            .coerceIn(ChatAppearance.MIN_AVATAR_SIZE_DP, ChatAppearance.MAX_AVATAR_SIZE_DP).dp,
                                        modifier = if (clip != null) Modifier.clip(clip) else Modifier,
                                    )
                                }
                            } else {
                                GhostZone(EditorElement.AVATAR, onSelect)
                            }
                            if (appearance.reasoningDisplay != ReasoningDisplay.HIDDEN) {
                                EditorZone(EditorElement.REASONING, selected == EditorElement.REASONING, onSelect, Modifier.fillMaxWidth()) {
                                    WorkBlock(
                                        ReplyPart.Work(
                                            listOf(WorkStep.Thought(thoughtText, isStreaming = false)),
                                        ),
                                    )
                                }
                            } else {
                                GhostZone(EditorElement.REASONING, onSelect)
                            }
                            if (appearance.toolDisplay != ToolDisplay.HIDDEN) {
                                EditorZone(EditorElement.TOOLS, selected == EditorElement.TOOLS, onSelect, Modifier.fillMaxWidth()) {
                                    WorkBlock(
                                        ReplyPart.Work(
                                            listOf(
                                                WorkStep.Call(
                                                    ToolCallUi(
                                                        id = "editor-tool",
                                                        name = "web_search",
                                                        arguments = JsonObject(emptyMap()),
                                                        status = ToolStatus.DONE,
                                                        result = null,
                                                    ),
                                                ),
                                            ),
                                        ),
                                    )
                                }
                            } else {
                                GhostZone(EditorElement.TOOLS, onSelect)
                            }
                            EditorZone(EditorElement.ASSISTANT, selected == EditorElement.ASSISTANT, onSelect, Modifier.fillMaxWidth()) {
                                // Text only here: avatar, work and footer are
                                // their own zones above/below.
                                CompositionLocalProvider(
                                    LocalChatAppearance provides appearance.copy(
                                        showAvatar = false,
                                        showReplyActions = false,
                                        showMessageTime = false,
                                    ),
                                ) {
                                    AssistantReply(
                                        reply = sampleReply(
                                            "editor-reply",
                                            listOf(ReplyPart.Text(replyText, isStreaming = false)),
                                            end = null,
                                        ),
                                        showUsage = false,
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
                            // Buttons and time are separate zones (in the real
                            // chat they share one footer row; here each gets
                            // its own sample row so both are tappable).
                            EditorZone(EditorElement.ACTIONS, selected == EditorElement.ACTIONS, onSelect, Modifier.fillMaxWidth()) {
                                CompositionLocalProvider(
                                    LocalChatAppearance provides appearance.copy(
                                        showAvatar = false,
                                        showMessageTime = false,
                                    ),
                                ) {
                                    AssistantReply(
                                        reply = sampleReply("editor-actions", emptyList(), end = replyEnd),
                                        showUsage = false,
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
                            EditorZone(EditorElement.TIME, selected == EditorElement.TIME, onSelect, Modifier.fillMaxWidth()) {
                                CompositionLocalProvider(
                                    LocalChatAppearance provides appearance.copy(
                                        showAvatar = false,
                                        showReplyActions = false,
                                    ),
                                ) {
                                    AssistantReply(
                                        reply = sampleReply("editor-time", emptyList(), end = replyEnd),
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
                        }
                        EditorZone(EditorElement.USER, selected == EditorElement.USER, onSelect, Modifier.fillMaxWidth()) {
                            UserMessage(
                                ChatItem.User(
                                    id = "editor-user-second",
                                    content = stringResource(R.string.chat_editor_sample_user_second),
                                    attachments = emptyList(),
                                    createdAt = now,
                                ),
                            )
                        }
                    }
                }
                EditorZone(
                    element = EditorElement.BUTTONS,
                    selected = selected == EditorElement.BUTTONS,
                    onSelect = onSelect,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 8.dp),
                    showLabel = false,
                ) {
                    ScrollToBottomButton(visible = true, onClick = {})
                }
            }
            EditorZone(
                element = selected?.takeIf { it in COMPOSER_ELEMENTS } ?: EditorElement.COMPOSER,
                selected = selected != null && selected in COMPOSER_ELEMENTS,
                onSelect = onSelect,
                overlay = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = chat.layout.composerScale; scaleY = chat.layout.composerScale
                        translationX = chat.layout.composerOffsetXDp.dp.toPx()
                        translationY = chat.layout.composerOffsetYDp.dp.toPx()
                    }
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(EditorElement.COMPOSER) },
                    )
                    // Plus / input / mic-or-send intercept their own taps;
                    // the field is inert here, so the sample stays empty
                    // and the mic (or send, when the mic is off) shows.
                    CompositionLocalProvider(
                        LocalEditorPartTap provides { part -> onSelect(part.toElement()) },
                    ) {
                        ChatInput(
                            text = draft,
                            onTextChange = { draft = it },
                            isStreaming = false,
                            canSend = draft.isNotBlank(),
                            onSend = { draft = "" },
                            onStop = {},
                            onAttach = {},
                            dictation = DictationControls(DictationState.Idle, androidx.compose.runtime.mutableStateOf(emptyList()), androidx.compose.runtime.mutableStateOf(0L), {}, {}, {}, {}),
                            composer = chat.composer,
                        )
                    }
                }
            }
        }
    }
}

/** A tappable element: the real component, inert, with a selection frame. */
@Composable
private fun EditorZone(
    element: EditorElement,
    selected: Boolean,
    onSelect: (EditorElement) -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    /** False when the content handles taps itself (header/composer parts). */
    overlay: Boolean = true,
    content: @Composable () -> Unit,
) {
    val label = stringResource(element.labelRes)
    Box(
        modifier.then(
            if (selected) {
                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
            } else {
                Modifier
            },
        ),
    ) {
        content()
        if (overlay) {
            Box(
                Modifier
                    .matchParentSize()
                    .semantics { contentDescription = label }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(element) },
            )
        }
        if (selected && showLabel) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmallEmphasized,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** Placeholder for a hidden element: tap to open its panel and add it back. */
@Composable
private fun GhostZone(element: EditorElement, onSelect: (EditorElement) -> Unit) {
    Surface(
        onClick = { onSelect(element) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = GHOST_ALPHA),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                MaterialSymbols.Rounded.Visibility_off,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                stringResource(R.string.chat_editor_hidden, stringResource(element.labelRes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The panel for one element. Every control writes through [update] at once
 * (sliders commit while dragging), so the preview above reacts live and
 * the change is already saved. Existing card groups are reused where they
 * exist (header options, composer, typing), so the editor and «Все
 * настройки» can never disagree about a setting.
 */
@Composable
private fun EditorPanelContent(
    element: EditorElement,
    chat: ChatSettings,
    update: ((ChatSettings) -> ChatSettings) -> Unit,
    onPickColor: (EditorColorTarget) -> Unit,
) {
    val appearance = chat.appearance
    fun setAppearance(transform: (ChatAppearance) -> ChatAppearance) =
        update { it.copy(appearance = transform(it.appearance)) }
    fun setComposer(transform: (ComposerOptions) -> ComposerOptions) =
        update { it.copy(composer = transform(it.composer)) }
    fun setHeader(transform: (ChatHeaderOptions) -> ChatHeaderOptions) =
        update { it.copy(headerOptions = transform(it.headerOptions)) }
    fun setLayout(transform: (ChatLayout) -> ChatLayout) =
        update { it.copy(layout = transform(it.layout)) }

    when (element) {
        EditorElement.HEADER -> CardGroup {
            menuCard(
                "header-style", MaterialSymbols.Rounded.Web_asset, R.string.chat_settings_header_style,
                ChatHeaderStyle.entries.map { it to it.label },
                chat.header,
            ) { style -> update { it.copy(header = style) } }
            menuCard(
                "context-display", MaterialSymbols.Rounded.Tune, R.string.chat_settings_context_display,
                ContextDisplay.entries.map { it to it.label },
                chat.contextDisplay,
            ) { display -> update { it.copy(contextDisplay = display) } }
            switchCard(
                "show-context", MaterialSymbols.Rounded.Tune, R.string.chat_settings_show_context,
                chat.showContext,
            ) { value -> update { it.copy(showContext = value) } }
            headerOptionCards(chat, update)
            layoutScaleCard("header-scale", R.string.layout_header_scale, chat.layout.headerScale) {
                setLayout { layout -> layout.copy(headerScale = it) }
            }
            layoutOffsetCard("header-offset", R.string.layout_header_offset, chat.layout.headerOffsetXDp) {
                setLayout { layout -> layout.copy(headerOffsetXDp = it) }
            }
            layoutOffsetCard("title-offset", R.string.layout_title_offset, chat.layout.titleOffsetXDp) {
                setLayout { layout -> layout.copy(titleOffsetXDp = it) }
            }
            layoutOffsetCard("model-offset", R.string.layout_model_offset, chat.layout.modelOffsetXDp) {
                setLayout { layout -> layout.copy(modelOffsetXDp = it) }
            }
            headerOrderCards(chat.layout) { setLayout(it) }
        }

        EditorElement.USER -> CardGroup {
            menuCard(
                "user-bubble", MaterialSymbols.Rounded.Palette, R.string.chat_appearance_user_bubble,
                BubbleColor.entries.map { it to it.label },
                appearance.userBubble,
            ) { value -> setAppearance { it.copy(userBubble = value) } }
            if (appearance.userBubble == BubbleColor.CUSTOM) {
                card("user-bubble-color") { shape ->
                    CustomColorCard(
                        title = stringResource(R.string.chat_appearance_user_bubble_color),
                        argb = appearance.userBubbleArgb,
                        shape = shape,
                        onClick = { onPickColor(EditorColorTarget.USER_BUBBLE) },
                    )
                }
            }
            menuCard(
                "user-side", MaterialSymbols.Rounded.Forum, R.string.chat_appearance_user_bubble_side,
                UserBubbleSide.entries.map { it to it.label },
                appearance.userBubbleSide,
            ) { value -> setAppearance { it.copy(userBubbleSide = value) } }
            sliderCard(
                "user-width", MaterialSymbols.Rounded.Chat, R.string.chat_appearance_user_bubble_width,
                appearance.userBubbleMaxWidthDp.toFloat(),
                ChatAppearance.MIN_USER_BUBBLE_MAX_WIDTH_DP.toFloat()..ChatAppearance.MAX_USER_BUBBLE_MAX_WIDTH_DP.toFloat(),
                steps = 11,
                valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
            ) { value -> setAppearance { it.copy(userBubbleMaxWidthDp = value.roundToInt()) } }
            bubbleShapeCards(appearance) { setAppearance(it) }
            textSizeCard(appearance) { setAppearance(it) }
            switchCard(
                "user-time", MaterialSymbols.Rounded.Schedule, R.string.chat_appearance_message_time,
                appearance.showMessageTime,
            ) { value -> setAppearance { it.copy(showMessageTime = value) } }
        }

        EditorElement.ASSISTANT -> CardGroup {
            menuCard(
                "assistant-bubble", MaterialSymbols.Rounded.Smart_toy, R.string.chat_appearance_assistant_bubble,
                AssistantBubble.entries.map { it to it.label },
                appearance.assistantBubble,
            ) { value -> setAppearance { it.copy(assistantBubble = value) } }
            if (appearance.assistantBubble == AssistantBubble.CUSTOM) {
                card("assistant-bubble-color") { shape ->
                    CustomColorCard(
                        title = stringResource(R.string.chat_appearance_assistant_bubble_color),
                        argb = appearance.assistantBubbleArgb,
                        shape = shape,
                        onClick = { onPickColor(EditorColorTarget.ASSISTANT_BUBBLE) },
                    )
                }
            }
            bubbleShapeCards(appearance) { setAppearance(it) }
            textSizeCard(appearance) { setAppearance(it) }
            switchCard(
                "animations", MaterialSymbols.Rounded.Speed, R.string.chat_appearance_animations,
                appearance.animations,
            ) { value -> setAppearance { it.copy(animations = value) } }
            if (appearance.animations) {
                sliderCard(
                    "animation-speed", MaterialSymbols.Rounded.Speed, R.string.chat_appearance_animation_speed,
                    appearance.animationSpeed,
                    ChatAppearance.MIN_ANIMATION_SPEED..ChatAppearance.MAX_ANIMATION_SPEED,
                    steps = 14,
                    valueLabel = { stringResource(R.string.chat_appearance_speed_value, it) },
                ) { value -> setAppearance { it.copy(animationSpeed = value) } }
            }
            typingCards(chat.typing) { style -> update { it.copy(typing = style) } }
            switchCard(
                "reply-actions", MaterialSymbols.Rounded.Visibility, R.string.chat_appearance_reply_actions,
                appearance.showReplyActions,
            ) { value -> setAppearance { it.copy(showReplyActions = value) } }
            switchCard(
                "tokens", MaterialSymbols.Rounded.Tune, R.string.chat_settings_show_tokens,
                chat.showTokenUsage,
            ) { value -> update { it.copy(showTokenUsage = value) } }
        }

        EditorElement.AVATAR -> CardGroup {
            switchCard(
                "show-avatar", MaterialSymbols.Rounded.Smart_toy, R.string.chat_appearance_show_avatar,
                appearance.showAvatar,
            ) { value -> setAppearance { it.copy(showAvatar = value) } }
            if (appearance.showAvatar) {
                sliderCard(
                    "avatar-size", MaterialSymbols.Rounded.Smart_toy, R.string.chat_appearance_avatar_size,
                    appearance.avatarSizeDp.toFloat(),
                    ChatAppearance.MIN_AVATAR_SIZE_DP.toFloat()..ChatAppearance.MAX_AVATAR_SIZE_DP.toFloat(),
                    steps = 13,
                    valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                ) { value -> setAppearance { it.copy(avatarSizeDp = value.roundToInt()) } }
                menuCard(
                    "avatar-shape", MaterialSymbols.Rounded.Palette, R.string.chat_appearance_avatar_shape,
                    AvatarShape.entries.map { it to it.label },
                    appearance.avatarShape,
                ) { value -> setAppearance { it.copy(avatarShape = value) } }
            }
        }

        EditorElement.TITLE -> CardGroup {
            sliderCard(
                "title-size", MaterialSymbols.Rounded.Text_fields, R.string.chat_header_title_size,
                chat.headerOptions.clampedTitleScale,
                ChatHeaderOptions.MIN_TITLE_SCALE..ChatHeaderOptions.MAX_TITLE_SCALE,
                steps = 9,
                valueLabel = { percentLabel(it) },
            ) { value -> setHeader { it.copy(titleScale = value) } }
            menuCard(
                "title-alignment", MaterialSymbols.Rounded.Text_fields, R.string.chat_header_title_alignment,
                HeaderTitleAlignment.entries.map { it to it.label },
                chat.headerOptions.titleAlignment,
            ) { value -> setHeader { it.copy(titleAlignment = value) } }
            layoutOffsetCard("title-offset", R.string.layout_title_offset, chat.layout.titleOffsetXDp) {
                setLayout { layout -> layout.copy(titleOffsetXDp = it) }
            }
            switchCard(
                "show-agent", MaterialSymbols.Rounded.Face, R.string.chat_header_show_agent,
                chat.headerOptions.showAgent,
            ) { value -> setHeader { it.copy(showAgent = value) } }
            switchCard(
                "show-project", MaterialSymbols.Rounded.Folder, R.string.chat_header_show_project,
                chat.headerOptions.showProject,
            ) { value -> setHeader { it.copy(showProject = value) } }
        }

        EditorElement.MODEL -> CardGroup {
            switchCard(
                "show-model", MaterialSymbols.Rounded.Smart_toy, R.string.chat_header_show_model,
                chat.headerOptions.showModel,
            ) { value -> setHeader { it.copy(showModel = value) } }
            layoutOffsetCard("model-offset", R.string.layout_model_offset, chat.layout.modelOffsetXDp) {
                setLayout { layout -> layout.copy(modelOffsetXDp = it) }
            }
            switchCard(
                "show-context", MaterialSymbols.Rounded.Tune, R.string.chat_settings_show_context,
                chat.showContext,
            ) { value -> update { it.copy(showContext = value) } }
            menuCard(
                "context-display", MaterialSymbols.Rounded.Tune, R.string.chat_settings_context_display,
                ContextDisplay.entries.map { it to it.label },
                chat.contextDisplay,
            ) { display -> update { it.copy(contextDisplay = display) } }
        }

        EditorElement.GREETING -> CardGroup {
            switchCard(
                "show-greeting", MaterialSymbols.Rounded.Auto_awesome, R.string.chat_editor_greeting_show,
                appearance.showGreeting,
            ) { value -> setAppearance { it.copy(showGreeting = value) } }
            if (appearance.showGreeting) {
                sliderCard(
                    "greeting-size", MaterialSymbols.Rounded.Text_fields, R.string.chat_editor_greeting_size,
                    appearance.clampedGreetingScale,
                    ChatAppearance.MIN_GREETING_SCALE..ChatAppearance.MAX_GREETING_SCALE,
                    steps = 15,
                    valueLabel = { percentLabel(it) },
                ) { value -> setAppearance { it.copy(greetingScale = value) } }
            }
            switchCard(
                "greeting-avatar", MaterialSymbols.Rounded.Smart_toy, R.string.chat_appearance_show_avatar,
                appearance.showAvatar,
            ) { value -> setAppearance { it.copy(showAvatar = value) } }
        }

        EditorElement.REASONING -> CardGroup {
            menuCard(
                "reasoning-display", MaterialSymbols.Rounded.Neurology, R.string.chat_appearance_reasoning,
                ReasoningDisplay.entries.map { it to it.label },
                appearance.reasoningDisplay,
            ) { value -> setAppearance { it.copy(reasoningDisplay = value) } }
        }

        EditorElement.TOOLS -> CardGroup {
            menuCard(
                "tool-display", MaterialSymbols.Rounded.Handyman, R.string.chat_appearance_tools,
                ToolDisplay.entries.map { it to it.label },
                appearance.toolDisplay,
            ) { value -> setAppearance { it.copy(toolDisplay = value) } }
        }

        EditorElement.ACTIONS -> CardGroup {
            switchCard(
                "reply-actions", MaterialSymbols.Rounded.Visibility, R.string.chat_appearance_reply_actions,
                appearance.showReplyActions,
            ) { value -> setAppearance { it.copy(showReplyActions = value) } }
            switchCard(
                "tokens", MaterialSymbols.Rounded.Tune, R.string.chat_settings_show_tokens,
                chat.showTokenUsage,
            ) { value -> update { it.copy(showTokenUsage = value) } }
        }

        EditorElement.TIME -> CardGroup {
            switchCard(
                "message-time", MaterialSymbols.Rounded.Schedule, R.string.chat_appearance_message_time,
                appearance.showMessageTime,
            ) { value -> setAppearance { it.copy(showMessageTime = value) } }
            if (appearance.showMessageTime) {
                menuCard(
                    "time-format", MaterialSymbols.Rounded.Schedule, R.string.chat_appearance_message_time_format,
                    MessageTimeFormat.entries.map { it to it.label },
                    appearance.messageTime,
                ) { value -> setAppearance { it.copy(messageTime = value) } }
            }
            switchCard(
                "tokens", MaterialSymbols.Rounded.Tune, R.string.chat_settings_show_tokens,
                chat.showTokenUsage,
            ) { value -> update { it.copy(showTokenUsage = value) } }
        }

        EditorElement.ATTACH -> CardGroup {
            switchCard(
                "attach", MaterialSymbols.Rounded.Attach_file, R.string.composer_show_attach,
                chat.composer.showAttachButton,
            ) { value -> setComposer { it.copy(showAttachButton = value) } }
            menuCard(
                "attach-menu", MaterialSymbols.Rounded.Attach_file, R.string.chat_settings_attach_menu,
                AttachMenuStyle.entries.map { it to it.label },
                chat.attachMenu,
            ) { value -> update { it.copy(attachMenu = value) } }
        }

        EditorElement.MIC -> CardGroup {
            switchCard(
                "mic", MaterialSymbols.Rounded.Mic, R.string.composer_show_mic,
                chat.composer.showMicButton,
            ) { value -> setComposer { it.copy(showMicButton = value) } }
        }

        EditorElement.SEND -> CardGroup {
            menuCard(
                "send-style", MaterialSymbols.Rounded.Send, R.string.composer_send_style,
                ComposerSendStyle.entries.map { it to it.label },
                chat.composer.sendStyle,
            ) { value -> setComposer { it.copy(sendStyle = value) } }
            switchCard(
                "mic", MaterialSymbols.Rounded.Mic, R.string.composer_show_mic,
                chat.composer.showMicButton,
            ) { value -> setComposer { it.copy(showMicButton = value) } }
        }

        EditorElement.TEXT -> CardGroup {
            textSizeCard(appearance) { setAppearance(it) }
            menuCard(
                "font", MaterialSymbols.Rounded.Text_fields, R.string.chat_appearance_font,
                ChatFont.entries.map { it to it.label },
                appearance.font,
            ) { value -> setAppearance { it.copy(font = value) } }
            sliderCard(
                "line-spacing", MaterialSymbols.Rounded.Layers, R.string.chat_appearance_line_spacing,
                appearance.lineSpacing,
                ChatAppearance.MIN_LINE_SPACING..ChatAppearance.MAX_LINE_SPACING,
                steps = 11,
                valueLabel = { percentLabel(it) },
            ) { value -> setAppearance { it.copy(lineSpacing = value) } }
            densityCards(appearance) { setAppearance(it) }
        }

        EditorElement.BACKGROUND -> CardGroup {
            menuCard(
                "background", MaterialSymbols.Rounded.Image, R.string.chat_appearance_background,
                ChatBackground.entries.map { it to it.label },
                appearance.background,
            ) { value -> setAppearance { it.copy(background = value) } }
            if (appearance.background == ChatBackground.CUSTOM ||
                appearance.background == ChatBackground.CUSTOM_GRADIENT
            ) {
                card("background-color") { shape ->
                    CustomColorCard(
                        title = stringResource(R.string.chat_appearance_background_color),
                        argb = appearance.backgroundArgb,
                        shape = shape,
                        onClick = { onPickColor(EditorColorTarget.BACKGROUND) },
                    )
                }
            }
            densityCards(appearance) { setAppearance(it) }
            layoutScaleCard("messages-scale", R.string.layout_messages_scale, chat.layout.messagesScale) {
                setLayout { layout -> layout.copy(messagesScale = it) }
            }
            layoutOffsetCard("messages-offset", R.string.layout_messages_offset, chat.layout.messagesOffsetXDp) {
                setLayout { layout -> layout.copy(messagesOffsetXDp = it) }
            }
        }

        EditorElement.COMPOSER -> {
            ComposerCards(chat, update)
            CardGroup {
                layoutScaleCard("composer-scale", R.string.layout_composer_scale, chat.layout.composerScale) {
                    setLayout { layout -> layout.copy(composerScale = it) }
                }
                layoutOffsetCard("composer-offset-x", R.string.layout_composer_offset_x, chat.layout.composerOffsetXDp) {
                    setLayout { layout -> layout.copy(composerOffsetXDp = it) }
                }
                layoutOffsetCard("composer-offset-y", R.string.layout_composer_offset_y, chat.layout.composerOffsetYDp) {
                    setLayout { layout -> layout.copy(composerOffsetYDp = it) }
                }
            }
        }

        EditorElement.BUTTONS -> CardGroup {
            switchCard(
                "reply-actions", MaterialSymbols.Rounded.Visibility, R.string.chat_appearance_reply_actions,
                appearance.showReplyActions,
            ) { value -> setAppearance { it.copy(showReplyActions = value) } }
            switchCard(
                "attach", MaterialSymbols.Rounded.Attach_file, R.string.composer_show_attach,
                chat.composer.showAttachButton,
            ) { value -> setComposer { it.copy(showAttachButton = value) } }
            switchCard(
                "mic", MaterialSymbols.Rounded.Mic, R.string.composer_show_mic,
                chat.composer.showMicButton,
            ) { value -> setComposer { it.copy(showMicButton = value) } }
            menuCard(
                "send-style", MaterialSymbols.Rounded.Send, R.string.composer_send_style,
                ComposerSendStyle.entries.map { it to it.label },
                chat.composer.sendStyle,
            ) { value -> setComposer { it.copy(sendStyle = value) } }
            menuCard(
                "attach-menu", MaterialSymbols.Rounded.Attach_file, R.string.chat_settings_attach_menu,
                AttachMenuStyle.entries.map { it to it.label },
                chat.attachMenu,
            ) { value -> update { it.copy(attachMenu = value) } }
            switchCard(
                "header-back", MaterialSymbols.Rounded.Arrow_back, R.string.chat_header_show_back,
                chat.headerOptions.showBackButton,
            ) { value -> setHeader { it.copy(showBackButton = value) } }
            switchCard(
                "header-menu", MaterialSymbols.Rounded.Menu, R.string.chat_header_show_menu,
                chat.headerOptions.showMenuButton,
            ) { value -> setHeader { it.copy(showMenuButton = value) } }
            switchCard(
                "header-model", MaterialSymbols.Rounded.Smart_toy, R.string.chat_header_show_model,
                chat.headerOptions.showModel,
            ) { value -> setHeader { it.copy(showModel = value) } }
            switchCard(
                "header-agent", MaterialSymbols.Rounded.Face, R.string.chat_header_show_agent,
                chat.headerOptions.showAgent,
            ) { value -> setHeader { it.copy(showAgent = value) } }
            switchCard(
                "header-project", MaterialSymbols.Rounded.Folder, R.string.chat_header_show_project,
                chat.headerOptions.showProject,
            ) { value -> setHeader { it.copy(showProject = value) } }
        }
    }
}

/** Bubble shape cards shared by the user-bubble and reply panels. */
private fun CardGroupScope.bubbleShapeCards(
    appearance: ChatAppearance,
    setAppearance: ((ChatAppearance) -> ChatAppearance) -> Unit,
) {
    sliderCard(
        "bubble-radius", MaterialSymbols.Rounded.Chat, R.string.chat_appearance_bubble_radius,
        appearance.bubbleRadiusDp.toFloat(),
        ChatAppearance.MIN_BUBBLE_RADIUS_DP.toFloat()..ChatAppearance.MAX_BUBBLE_RADIUS_DP.toFloat(),
        steps = ChatAppearance.MAX_BUBBLE_RADIUS_DP - ChatAppearance.MIN_BUBBLE_RADIUS_DP - 1,
        valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
    ) { value -> setAppearance { it.copy(bubbleRadiusDp = value.roundToInt()) } }
    switchCard(
        "bubble-tail", MaterialSymbols.Rounded.Forum, R.string.chat_appearance_bubble_tail,
        appearance.bubbleTail,
    ) { value -> setAppearance { it.copy(bubbleTail = value) } }
    switchCard(
        "bubble-border", MaterialSymbols.Rounded.Chat, R.string.chat_appearance_bubble_border,
        appearance.bubbleBorder,
    ) { value -> setAppearance { it.copy(bubbleBorder = value) } }
    sliderCard(
        "bubble-shadow", MaterialSymbols.Rounded.Layers, R.string.chat_appearance_bubble_shadow,
        appearance.bubbleShadowDp.toFloat(),
        ChatAppearance.MIN_BUBBLE_SHADOW_DP.toFloat()..ChatAppearance.MAX_BUBBLE_SHADOW_DP.toFloat(),
        steps = ChatAppearance.MAX_BUBBLE_SHADOW_DP - ChatAppearance.MIN_BUBBLE_SHADOW_DP - 1,
        valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
    ) { value -> setAppearance { it.copy(bubbleShadowDp = value.roundToInt()) } }
}

private fun CardGroupScope.textSizeCard(
    appearance: ChatAppearance,
    setAppearance: ((ChatAppearance) -> ChatAppearance) -> Unit,
) {
    sliderCard(
        "text-scale", MaterialSymbols.Rounded.Text_fields, R.string.chat_appearance_text_size,
        appearance.textScale,
        ChatAppearance.MIN_TEXT_SCALE..ChatAppearance.MAX_TEXT_SCALE,
        steps = 11,
        valueLabel = { percentLabel(it) },
    ) { value -> setAppearance { it.copy(textScale = value) } }
}

private fun CardGroupScope.densityCards(
    appearance: ChatAppearance,
    setAppearance: ((ChatAppearance) -> ChatAppearance) -> Unit,
) {
    menuCard(
        "density", MaterialSymbols.Rounded.Layers, R.string.chat_appearance_density,
        ChatDensity.entries.map { it to it.label },
        appearance.density,
    ) { value -> setAppearance { it.copy(density = value) } }
    sliderCard(
        "message-gap", MaterialSymbols.Rounded.Layers, R.string.chat_appearance_message_gap,
        appearance.messageGapScale,
        ChatAppearance.MIN_MESSAGE_GAP_SCALE..ChatAppearance.MAX_MESSAGE_GAP_SCALE,
        steps = 14,
        valueLabel = { percentLabel(it) },
    ) { value -> setAppearance { it.copy(messageGapScale = value) } }
    menuCard(
        "column-width", MaterialSymbols.Rounded.Tune, R.string.chat_appearance_column_width,
        ChatColumnWidth.entries.map { it to it.label },
        appearance.columnWidth,
    ) { value -> setAppearance { it.copy(columnWidth = value) } }
}

/** Header part order (back / title / menu) with move buttons. */
private fun CardGroupScope.headerOrderCards(layout: ChatLayout, setLayout: ((ChatLayout) -> ChatLayout) -> Unit) {
    val order = layout.normalizedOrder()
    order.forEachIndexed { index, part ->
        card("editor-order-${part.name}") { shape ->
            SettingCard(
                icon = MaterialSymbols.Rounded.Tune,
                title = stringResource(
                    when (part) {
                        HeaderPart.BACK -> R.string.layout_part_back
                        HeaderPart.TITLE -> R.string.layout_part_title
                        HeaderPart.MENU -> R.string.layout_part_menu
                    },
                ),
                summary = stringResource(R.string.layout_part_position, index + 1),
                shape = shape,
                trailing = {
                    Row {
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    val next = order.toMutableList()
                                    next[index] = next[index - 1].also { next[index - 1] = part }
                                    setLayout { it.copy(headerOrder = next) }
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.9f),
                        ) {
                            Icon(
                                MaterialSymbols.Rounded.Arrow_back,
                                contentDescription = stringResource(R.string.layout_move_left),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (index < order.lastIndex) {
                                    val next = order.toMutableList()
                                    next[index] = next[index + 1].also { next[index + 1] = part }
                                    setLayout { it.copy(headerOrder = next) }
                                }
                            },
                            enabled = index < order.lastIndex,
                            modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.9f),
                        ) {
                            Icon(
                                MaterialSymbols.Rounded.Arrow_forward,
                                contentDescription = stringResource(R.string.layout_move_right),
                            )
                        }
                    }
                },
            )
        }
    }
}

private fun CardGroupScope.layoutScaleCard(
    key: String,
    titleRes: Int,
    value: Float,
    onCommit: (Float) -> Unit,
) {
    sliderCard(
        key, MaterialSymbols.Rounded.Tune, titleRes,
        value, LAYOUT_MIN_SCALE..LAYOUT_MAX_SCALE,
        steps = 13,
        valueLabel = { percentLabel(it) },
        onCommit = onCommit,
    )
}

private fun CardGroupScope.layoutOffsetCard(
    key: String,
    titleRes: Int,
    valueDp: Int,
    onCommit: (Int) -> Unit,
) {
    sliderCard(
        key, MaterialSymbols.Rounded.Tune, titleRes,
        valueDp.toFloat(), -LAYOUT_MAX_OFFSET_DP..LAYOUT_MAX_OFFSET_DP,
        steps = 39,
        valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
    ) { onCommit(it.roundToInt()) }
}

/** Slider that commits while dragging, so the preview follows the thumb. */
private fun CardGroupScope.sliderCard(
    key: String,
    icon: ImageVector,
    titleRes: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: @Composable (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    card(key) { shape ->
        SliderCard(
            icon = icon,
            title = stringResource(titleRes),
            value = value,
            range = range,
            steps = steps,
            valueLabel = valueLabel,
            onDrag = onCommit,
            onCommit = onCommit,
            shape = shape,
        )
    }
}

private fun <T> CardGroupScope.menuCard(
    key: String,
    icon: ImageVector,
    titleRes: Int,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    card(key) { shape ->
        MenuCard(
            icon = icon,
            title = stringResource(titleRes),
            options = options.map { (value, labelRes) -> DropdownOption(value, stringResource(labelRes)) },
            selected = selected,
            onSelect = onSelect,
            shape = shape,
        )
    }
}

private fun CardGroupScope.switchCard(
    key: String,
    icon: ImageVector,
    titleRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    card(key) { shape ->
        SwitchCard(
            icon = icon,
            title = stringResource(titleRes),
            checked = checked,
            onCheckedChange = onCheckedChange,
            shape = shape,
        )
    }
}

private val NAV_CLEARANCE = 76.dp
private const val PANEL_ENTER_MS = 240
private const val PANEL_EXIT_MS = 180
private const val PANEL_SLIDE_DIVISOR = 8
private val PANEL_MAX_HEIGHT = 340.dp
private const val SAMPLE_TOKENS = 24_400
private const val SAMPLE_REPLY_MS = 4_200L
private const val GHOST_ALPHA = 0.55f
private const val LAYOUT_MIN_SCALE = 0.7f
private const val LAYOUT_MAX_SCALE = 1.4f
private const val LAYOUT_MAX_OFFSET_DP = 40f
