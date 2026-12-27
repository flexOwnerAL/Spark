package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Call_split
import com.composables.icons.materialsymbols.rounded.Content_copy
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Edit
import com.composables.icons.materialsymbols.rounded.Error
import com.composables.icons.materialsymbols.rounded.Refresh
import com.composables.icons.materialsymbols.rounded.Stop_circle
import com.composables.icons.materialsymbols.rounded.Volume_up
import dev.omma.md3agent.R
import dev.omma.md3agent.feature.chat.diagram.DiagramCard
import dev.omma.md3agent.data.settings.ChatAppearance
import dev.omma.md3agent.data.settings.UserBubbleSide
import dev.omma.md3agent.data.settings.MessageGestureAction
import dev.omma.md3agent.data.settings.TypingStyle
import dev.omma.md3agent.conversation.ApprovalDecision
import dev.omma.md3agent.ui.avatar.AvatarHandoff
import dev.omma.md3agent.ui.components.AgentAvatar
import dev.omma.md3agent.ui.components.ShimmerText
import dev.omma.md3agent.ui.components.copyText
import dev.omma.md3agent.ui.text.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

private val ActionTouchSize = 48.dp
private val ActionIconSize = 18.dp
private const val DISABLED_ACTION_ALPHA = 0.38f

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserMessage(
    message: ChatItem.User,
    modifier: Modifier = Modifier,
    onEdit: ((ChatItem.User) -> Unit)? = null,
    onSelectVersion: ((String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var actionsShown by rememberSaveable(message.id) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val appearance = chatAppearance()
    val gestures = LocalChatGestures.current
    val (bubbleColor, bubbleContent) = appearance.userBubble.colors(appearance.userBubbleArgb)
    val runGesture: (MessageGestureAction) -> Unit = { action ->
        when (action) {
            MessageGestureAction.NONE -> Unit
            MessageGestureAction.COPY -> scope.launch { clipboard.copyText(message.content) }
            MessageGestureAction.EDIT -> onEdit?.invoke(message)
            MessageGestureAction.ACTIONS -> actionsShown = true
        }
    }
    val side = if (appearance.userBubbleSide == UserBubbleSide.END) Alignment.End else Alignment.Start
    Column(modifier.fillMaxWidth(), horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (message.attachments.isNotEmpty()) AttachmentStrip(message.attachments)
        if (message.content.isNotEmpty() || message.versions != null) {
            Column(horizontalAlignment = side) {
                if (message.content.isNotEmpty()) {
                    Surface(
                        shape = appearance.userBubbleShape(),
                        color = bubbleColor,
                        contentColor = bubbleContent,
                        border = appearance.bubbleBorderStroke(),
                        shadowElevation = appearance.bubbleShadow(),
                        modifier = Modifier.widthIn(
                            max = appearance.userBubbleMaxWidthDp.coerceIn(
                                ChatAppearance.MIN_USER_BUBBLE_MAX_WIDTH_DP,
                                ChatAppearance.MAX_USER_BUBBLE_MAX_WIDTH_DP,
                            ).dp,
                        )
                            .morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.985f)
                            // Null double/long handlers keep the plain tap instant;
                            // configured gestures (settings › Gestures) add the shortcuts.
                            .combinedClickable(
                                onClick = { actionsShown = !actionsShown },
                                onDoubleClick = if (gestures.doubleTapOwn == MessageGestureAction.NONE) {
                                    null
                                } else {
                                    { runGesture(gestures.doubleTapOwn) }
                                },
                                onLongClick = if (gestures.longPressOwn == MessageGestureAction.NONE) {
                                    null
                                } else {
                                    { runGesture(gestures.longPressOwn) }
                                },
                            ),
                    ) {
                        FoldableText(
                            text = message.content,
                            stateKey = message.id,
                            fadeColor = bubbleColor,
                            modifier = Modifier.padding(
                                horizontal = appearance.density.bubblePaddingH,
                                vertical = appearance.density.bubblePaddingV,
                            ),
                        )
                    }
                }
                if (appearance.showMessageTime && message.createdAt > 0L) {
                    Text(
                        formatMessageTime(message.createdAt, appearance.messageTime),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, end = 6.dp),
                    )
                }
                AnimatedVisibility(
                    visible = actionsShown || message.versions != null,
                    enter = appearance.expandEnter(),
                    exit = appearance.expandExit(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        message.versions?.let { VersionSwitcher(it, onSelectVersion) }
                        AnimatedVisibility(
                            visible = actionsShown,
                            enter = appearance.expandEnter(horizontal = true),
                            exit = appearance.expandExit(horizontal = true),
                        ) {
                            Row {
                                ActionIcon(MaterialSymbols.Rounded.Content_copy, stringResource(R.string.chat_copy)) {
                                    scope.launch { clipboard.copyText(message.content) }
                                    actionsShown = false
                                }
                                onEdit?.let { edit ->
                                    ActionIcon(MaterialSymbols.Rounded.Edit, stringResource(R.string.chat_edit)) {
                                        actionsShown = false
                                        edit(message)
                                    }
                                }
                                onDelete?.let { delete ->
                                    ActionIcon(MaterialSymbols.Rounded.Delete, stringResource(R.string.chat_delete_message)) {
                                        actionsShown = false
                                        delete()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AssistantReply(
    reply: ChatItem.Reply,
    showUsage: Boolean,
    typing: TypingStyle,
    isSpeaking: Boolean,
    onRegenerate: (() -> Unit)?,
    onContinue: (() -> Unit)?,
    onToggleSpeech: () -> Unit,
    onSend: (String) -> Unit,
    onApproval: (ToolCallUi, ApprovalDecision) -> Unit,
    modifier: Modifier = Modifier,
    avatarHandoff: AvatarHandoff? = null,
    onFork: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    canSpeak: Boolean = true,
    subagents: List<SubagentUi> = emptyList(),
    onOpenSubagents: () -> Unit = {},
) {
    val appearance = chatAppearance()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val effectiveTyping = typing.withChatAnimations(appearance)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(appearance.density.partGap)) {
        val awaitingAvatar = avatarHandoff?.isActive == true
        val avatarSize = appearance.avatarSizeDp
            .coerceIn(ChatAppearance.MIN_AVATAR_SIZE_DP, ChatAppearance.MAX_AVATAR_SIZE_DP).dp
        if (appearance.showAvatar) {
            val clip = appearance.avatarClip()
            AgentAvatar(
                isWorking = reply.isActive && !awaitingAvatar,
                size = avatarSize,
                modifier = (avatarHandoff?.targetModifier() ?: Modifier)
                    .then(if (clip != null) Modifier.clip(clip) else Modifier)
                    .alpha(if (awaitingAvatar) 0f else 1f),
            )
        } else if (avatarHandoff?.isActive == true) {
            // Only while a handoff is actually flying (it never starts
            // when the avatar is off): keep its landing target in place.
            // Otherwise reserve nothing — no invisible avatar-sized gap
            // above the reply.
            Box((avatarHandoff.targetModifier()).size(avatarSize))
        }
        reply.parts.forEachIndexed { index, part ->
            key(index) {
                when (part) {
                    is ReplyPart.Text -> AssistantText(
                        part,
                        effectiveTyping,
                        appearance,
                        onDoubleTapCopy = if (LocalChatGestures.current.doubleTapReply != MessageGestureAction.NONE &&
                            reply.end?.fullText?.isNotEmpty() == true
                        ) {
                            { scope.launch { clipboard.copyText(reply.end.fullText) } }
                        } else {
                            null
                        },
                    )
                    is ReplyPart.Work -> {
                        key(appearance.toolDisplay, appearance.reasoningDisplay) { WorkBlock(part) }
                        part.calls.firstOrNull { it.status == ToolStatus.AWAITING_APPROVAL }?.let { call ->
                            key(call.id) { ApprovalCard(call, onDecision = { onApproval(call, it) }) }
                        }
                    }
                    is ReplyPart.Media -> MediaGallery(part.attachments)
                    is ReplyPart.Chart -> ChartCard(part.spec)
                    is ReplyPart.Diagram -> DiagramCard(part.spec)
                    is ReplyPart.Error -> ErrorNotice(part.text.asString(), onContinue = onContinue.takeIf { reply.end?.isLatest == true })
                }
            }
        }
        if (reply.isWaiting && reply.retry == null) ShimmerText(stringResource(R.string.chat_thinking))
        reply.retry?.let { RetryBanner(it) }
        reply.end?.let { end -> ReplyExtras(end, onSend) }
        if (subagents.isNotEmpty() && !reply.isActive) SubagentTrace(subagents, onOpenSubagents)
        if (appearance.showReplyActions || appearance.showMessageTime) {
            ReplyFooter(reply, showUsage, isSpeaking, canSpeak, onRegenerate, onToggleSpeech, onFork, onDelete)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AssistantText(
    part: ReplyPart.Text,
    typing: TypingStyle,
    appearance: ChatAppearance,
    onDoubleTapCopy: (() -> Unit)? = null,
) {
    val bubble = appearance.assistantBubble.colors(appearance.assistantBubbleArgb)
    // Double-tap-to-copy sits on the bubble/plain text; text selection inside
    // SelectionContainer keeps working for long-press selection.
    val gesture = if (onDoubleTapCopy != null) {
        Modifier.combinedClickable(onClick = {}, onDoubleClick = onDoubleTapCopy)
    } else {
        Modifier
    }
    if (bubble == null) {
        Box(gesture) {
            SelectionContainer { ReplyText(part.content, part.isStreaming, typing, isStopped = part.isStopped) }
        }
    } else {
        Surface(
            shape = appearance.assistantBubbleShape(),
            color = bubble.first,
            contentColor = bubble.second,
            border = appearance.bubbleBorderStroke(),
            shadowElevation = appearance.bubbleShadow(),
            modifier = Modifier.fillMaxWidth().then(gesture),
        ) {
            SelectionContainer {
                ReplyText(
                    part.content,
                    part.isStreaming,
                    typing,
                    modifier = Modifier.padding(
                        horizontal = appearance.density.bubblePaddingH,
                        vertical = appearance.density.bubblePaddingV,
                    ),
                    isStopped = part.isStopped,
                )
            }
        }
    }
}

/** Bubble outline from the chat settings; null keeps the flat original look. */
@Composable
private fun ChatAppearance.bubbleBorderStroke(): BorderStroke? =
    if (bubbleBorder) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null

private fun ChatAppearance.bubbleShadow() =
    bubbleShadowDp.coerceIn(ChatAppearance.MIN_BUBBLE_SHADOW_DP, ChatAppearance.MAX_BUBBLE_SHADOW_DP).dp

private fun ChatAppearance.expandEnter(horizontal: Boolean = false): EnterTransition {
    if (!animations) return EnterTransition.None
    val spec = tween<IntSize>(animationMillis(ACTIONS_ANIM_MS))
    val fade = fadeIn(tween<Float>(animationMillis(ACTIONS_ANIM_MS)))
    return if (horizontal) expandHorizontally(spec) + fade else expandVertically(spec) + fade
}

private fun ChatAppearance.expandExit(horizontal: Boolean = false): ExitTransition {
    if (!animations) return ExitTransition.None
    val spec = tween<IntSize>(animationMillis(ACTIONS_ANIM_MS))
    val fade = fadeOut(tween<Float>(animationMillis(ACTIONS_ANIM_MS)))
    return if (horizontal) shrinkHorizontally(spec) + fade else shrinkVertically(spec) + fade
}

private const val ACTIONS_ANIM_MS = 240

@Composable
private fun ReplyExtras(end: ReplyEnd, onSend: (String) -> Unit) {
    if (end.sources.isNotEmpty()) SourcePills(end.sources)
    if (end.ui.buttons.isNotEmpty()) ReplyButtons(end.ui.buttons, onSend)
}

@Composable
private fun ReplyFooter(
    reply: ChatItem.Reply,
    showUsage: Boolean,
    isSpeaking: Boolean,
    canSpeak: Boolean,
    onRegenerate: (() -> Unit)?,
    onToggleSpeech: () -> Unit,
    onFork: (() -> Unit)?,
    onDelete: (() -> Unit)? = null,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val appearance = chatAppearance()
    val end = reply.end
    val hasText = end != null && end.fullText.isNotEmpty()
    val hasActions = appearance.showReplyActions &&
        (hasText || isSpeaking || (end != null && end.isLatest && onRegenerate != null))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = if (hasActions) Modifier.offset(x = -(ActionTouchSize - ActionIconSize) / 2) else Modifier) {
        if (appearance.showReplyActions && end != null && end.fullText.isNotEmpty()) {
            ActionIcon(MaterialSymbols.Rounded.Content_copy, stringResource(R.string.chat_copy)) { scope.launch { clipboard.copyText(end.fullText) } }
        }
        if (appearance.showReplyActions && isSpeaking) {
            ActionIcon(MaterialSymbols.Rounded.Stop_circle, stringResource(R.string.chat_stop_speaking), onClick = onToggleSpeech)
        } else if (appearance.showReplyActions && canSpeak && end != null && end.fullText.isNotEmpty()) {
            ActionIcon(MaterialSymbols.Rounded.Volume_up, stringResource(R.string.chat_speak), onClick = onToggleSpeech)
        }
        if (appearance.showReplyActions && end != null && end.isLatest && onRegenerate != null) {
            ActionIcon(MaterialSymbols.Rounded.Refresh, stringResource(R.string.chat_regenerate), onClick = onRegenerate)
        }
        if (appearance.showReplyActions && hasActions && onFork != null) {
            ActionIcon(MaterialSymbols.Rounded.Call_split, stringResource(R.string.chat_fork), onClick = onFork)
        }
        if (appearance.showReplyActions && end != null && onDelete != null) {
            ActionIcon(MaterialSymbols.Rounded.Delete, stringResource(R.string.chat_delete_message), onClick = onDelete)
        }
        val shownUsage = reply.usage?.takeIf { showUsage }
        val meta = listOfNotNull(
            if (appearance.showMessageTime) formatMessageTime(reply.startedAt, appearance.messageTime) else null,
            replyDuration(reply)?.let(ReplyMetaFormat::duration)?.asString(),
            shownUsage?.let(ReplyMetaFormat::usage)?.asString(),
            shownUsage?.let(ReplyMetaFormat::cached)?.asString(),
        )
        if (meta.isNotEmpty()) {
            Text(
                meta.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = if (hasActions) 6.dp else 0.dp),
            )
        }
    }
}

@Composable
private fun replyDuration(reply: ChatItem.Reply): Long? {
    if (!reply.isActive) return reply.finishedAt?.let { it - reply.startedAt }
    val now by produceState(System.currentTimeMillis(), reply.startedAt) {
        while (true) {
            value = System.currentTimeMillis()
            delay(TIMER_TICK_MS)
        }
    }
    return (now - reply.startedAt).coerceAtLeast(0)
}

private const val TIMER_TICK_MS = 100L
private const val RETRY_TICK_MS = 250L
private const val MILLIS_PER_SECOND = 1000.0
private const val RETRY_REASON_LINES = 2

@Composable
internal fun ActionIcon(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(ActionTouchSize).morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
        Icon(
            icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DISABLED_ACTION_ALPHA),
            modifier = Modifier.size(ActionIconSize),
        )
    }
}

@Composable
private fun RetryBanner(notice: RetryNotice) {
    val seconds by produceState(secondsLeft(notice), notice) {
        while (true) {
            value = secondsLeft(notice)
            delay(RETRY_TICK_MS)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ShimmerText(
            if (seconds > 0) stringResource(R.string.chat_retry_waiting, seconds, notice.attempt, notice.limit)
            else stringResource(R.string.chat_retry_now, notice.attempt, notice.limit),
        )
        Text(
            notice.reason.asString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = RETRY_REASON_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun secondsLeft(notice: RetryNotice): Int =
    ceil((notice.resumesAt - System.currentTimeMillis()).coerceAtLeast(0) / MILLIS_PER_SECOND).toInt()

@Composable
private fun ErrorNotice(text: String, onContinue: (() -> Unit)?) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = if (onContinue == null) 14.dp else 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Icon(MaterialSymbols.Rounded.Error, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            if (onContinue != null) {
                TextButton(
                    onClick = onContinue,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
                    modifier = Modifier.align(Alignment.End).morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.chat_error_continue)) }
            }
        }
    }
}
