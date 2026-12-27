package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.text.QuoteMarks

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_upward
import com.composables.icons.materialsymbols.rounded.Attach_file
import com.composables.icons.materialsymbols.rounded.Check
import com.composables.icons.materialsymbols.rounded.Close
import com.composables.icons.materialsymbols.rounded.Mic
import com.composables.icons.materialsymbols.roundedfilled.Stop
import dev.omma.md3agent.R
import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.settings.ComposerBackground
import dev.omma.md3agent.data.settings.ComposerOptions
import dev.omma.md3agent.data.settings.ComposerSendStyle
import dev.omma.md3agent.data.settings.ComposerShape
import dev.omma.md3agent.ui.haptics.clickHaptics
import dev.omma.md3agent.ui.haptics.rememberHaptics
import dev.omma.md3agent.voice.DictationState

private val InlineShape = RoundedCornerShape(percent = 50)
private const val SENT_FADE_MS = 160

@Composable
fun ChatInput(
    text: String,
    onTextChange: (String) -> Unit,
    isStreaming: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    attachments: List<Attachment> = emptyList(),
    isImporting: Boolean = false,
    onAttach: (() -> Unit)? = null,
    attachIcon: ImageVector = MaterialSymbols.Rounded.Attach_file,
    attachMenu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
    onRemoveAttachment: (Attachment) -> Unit = {},
    onPasteImages: ((List<Uri>) -> Unit)? = null,
    dictation: DictationControls? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onLetterTyped: (Offset) -> Unit = {},
    steerable: Boolean = false,
    composer: ComposerOptions = ComposerOptions(),
) {
    val haptics = rememberHaptics()
    val dictationState = dictation?.state ?: DictationState.Idle
    val isDictating = dictationState != DictationState.Idle
    var liveSeen by remember { mutableStateOf<String?>(null) }
    val liveNow = (dictationState as? DictationState.Recording)?.liveText
    val nextLive = when {
        liveNow != null -> liveNow
        dictationState == DictationState.Transcribing -> liveSeen
        else -> null
    }
    if (nextLive != liveSeen) liveSeen = nextLive
    val typingLive = nextLive != null
    val shownText = if (nextLive != null && nextLive.isNotBlank()) appendDictated(text, nextLive) else text
    val steering = steerable && isStreaming && canSend && !isDictating
    val action = when {
        isStreaming && !steering -> ComposerAction.STOP
        dictationState is DictationState.Recording -> ComposerAction.FINISH_DICTATION
        canSend || dictation == null || !composer.showMicButton || dictationState == DictationState.Transcribing -> ComposerAction.SEND
        else -> ComposerAction.DICTATE
    }
    var wrappedAt by remember { mutableStateOf<Int?>(null) }
    val settledAt = ComposerStacking.settle(wrappedAt, shownText)
    if (settledAt != wrappedAt) wrappedAt = settledAt
    val stacked = ComposerStacking.isStacked(settledAt, shownText) && (!isDictating || typingLive)
    var sentText by remember { mutableStateOf<String?>(null) }
    var attachOpen by remember { mutableStateOf(false) }
    val leading: (() -> Unit)? = when {
        isDictating -> dictation?.onCancel
        !composer.showAttachButton -> null
        attachMenu != null -> ({ attachOpen = true })
        else -> onAttach
    }

    val scheme = MaterialTheme.colorScheme
    val (containerColor, contentColor) = when (composer.background) {
        ComposerBackground.SURFACE -> scheme.surfaceContainerHigh to scheme.onSurface
        ComposerBackground.ACCENT -> scheme.primaryContainer to scheme.onPrimaryContainer
        ComposerBackground.TRANSLUCENT -> scheme.surfaceContainerHigh.copy(alpha = TRANSLUCENT_ALPHA) to scheme.onSurface
        ComposerBackground.INVERSE -> scheme.inverseSurface to scheme.inverseOnSurface
        ComposerBackground.CUSTOM -> composer.backgroundArgb
            ?.let { argb -> Color(argb or OPAQUE_ALPHA).let { it to readableContentColor(it) } }
            ?: (scheme.surfaceContainerHigh to scheme.onSurface)
    }
    val leadingButton = @Composable {
        leading?.let { click ->
            Box {
                EditorPartTap(EditorPart.COMPOSER_ATTACH) {
                    LeadingButton(isDictating, attachIcon, contentColor, click)
                }
                if (attachMenu != null) {
                    DropdownMenu(expanded = attachOpen && !isDictating, onDismissRequest = { attachOpen = false }, modifier = Modifier.clickHaptics()) {
                        attachMenu { attachOpen = false }
                    }
                }
            }
        }
    }
    val actionButton = @Composable {
        if (steering) {
            StopButton(onClick = { haptics.confirm(); onStop() })
            Spacer(Modifier.width(SIDE_BUTTON_GAP))
        }
        EditorPartTap(
            when (action) {
                ComposerAction.DICTATE, ComposerAction.FINISH_DICTATION -> EditorPart.COMPOSER_MIC
                ComposerAction.SEND, ComposerAction.STOP -> EditorPart.COMPOSER_SEND
            },
        ) {
        ActionButton(
            action = action,
            sendStyle = composer.sendStyle,
            contentColor = contentColor,
            enabled = action != ComposerAction.SEND || (canSend && !isDictating),
            onClick = {
                haptics.confirm()
                when (action) {
                    ComposerAction.STOP -> onStop()
                    ComposerAction.SEND -> {
                        sentText = text.ifBlank { null }
                        onSend()
                    }
                    ComposerAction.DICTATE -> dictation?.onStart?.invoke()
                    ComposerAction.FINISH_DICTATION -> dictation?.onFinish?.invoke()
                }
            },
        )
        }
    }
    val field = @Composable { fieldModifier: Modifier ->
        if (nextLive != null) {
            LiveDictationText(
                base = QuoteMarks.plain(text),
                live = nextLive,
                onLineCount = { lines -> wrappedAt = ComposerStacking.wrappedAfter(wrappedAt, shownText, lines) },
                modifier = fieldModifier,
            )
        } else if (isDictating && dictation != null) {
            DictationStrip(
                state = dictationState,
                levels = dictation.levels,
                elapsedMs = dictation.elapsedMs,
                onDismissError = dictation.onDismissError,
                modifier = fieldModifier,
            )
        } else {
            Box(fieldModifier) {
                EditorPartTap(EditorPart.COMPOSER_INPUT, Modifier.fillMaxWidth()) {
                MessageField(
                    composer = composer,
                    contentColor = contentColor,
                    text = text,
                    onTextChange = onTextChange,
                    focusRequester = focusRequester,
                    onLineCount = { lines, laidOut -> wrappedAt = ComposerStacking.wrappedAfter(wrappedAt, laidOut, lines) },
                    onLetterTyped = onLetterTyped,
                    onPasteImages = onPasteImages,
                    modifier = Modifier.fillMaxWidth(),
                )
                }
                sentText?.let { SentTextFade(it, containerColor, contentColor, composer.clampedTextScale, onFaded = { sentText = null }) }
            }
        }
    }

    val radius = composer.clampedCornerRadiusDp.dp
    Surface(
        shape = when (composer.shape) {
            ComposerShape.PILL ->
                if (stacked || attachments.isNotEmpty() || isImporting) RoundedCornerShape(radius) else InlineShape
            ComposerShape.ROUNDED -> RoundedCornerShape(radius)
            ComposerShape.SQUARE -> RoundedCornerShape(SQUARE_RADIUS)
        },
        color = containerColor,
        contentColor = contentColor,
        border = if (composer.border) BorderStroke(1.dp, scheme.outlineVariant) else null,
        shadowElevation = composer.clampedShadowDp.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(COMPOSER_INSET).animateContentSize()) {
            if (attachments.isNotEmpty() || isImporting) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 4.dp)) {
                    AttachmentStrip(attachments, onRemove = onRemoveAttachment, modifier = Modifier.weight(1f, fill = false))
                    if (isImporting) CircularProgressIndicator(Modifier.padding(start = 8.dp).size(20.dp), strokeWidth = 2.dp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!stacked) leadingButton()
                field(Modifier.weight(1f).padding(start = if (stacked || leading == null) FIELD_SIDE_INSET else 0.dp, end = if (stacked) FIELD_SIDE_INSET else 4.dp))
                if (!stacked) actionButton()
            }
            if (stacked) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    leadingButton()
                    Spacer(Modifier.weight(1f))
                    actionButton()
                }
            }
        }
    }
}

@Composable
private fun BoxScope.SentTextFade(text: String, containerColor: Color, contentColor: Color, textScale: Float, onFaded: () -> Unit) {
    val alpha = remember(text) { Animatable(1f) }
    LaunchedEffect(text) {
        alpha.animateTo(0f, tween(SENT_FADE_MS))
        onFaded()
    }
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { this.alpha = alpha.value }
            .background(containerColor),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.let { it.copy(fontSize = (it.fontSize.value * textScale).sp) },
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = FIELD_VERTICAL_INSET),
        )
    }
}

@Composable
private fun StopButton(onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shape = CircleShape, modifier = Modifier.size(ACTION_SIZE).morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
        Icon(MaterialSymbols.RoundedFilled.Stop, contentDescription = stringResource(R.string.chat_stop))
    }
}

@Composable
private fun LeadingButton(isDictating: Boolean, attachIcon: ImageVector, contentColor: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
        if (isDictating) {
            Icon(MaterialSymbols.Rounded.Close, contentDescription = stringResource(R.string.dictation_cancel), tint = contentColor)
        } else {
            Icon(attachIcon, contentDescription = stringResource(R.string.chat_attach_file), tint = contentColor)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageField(
    composer: ComposerOptions,
    contentColor: Color,
    text: String,
    onTextChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onLineCount: (lineCount: Int, laidOutText: String) -> Unit,
    onLetterTyped: (Offset) -> Unit,
    onPasteImages: ((List<Uri>) -> Unit)?,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val baseStyle = MaterialTheme.typography.bodyLarge
    val style = baseStyle.copy(
        color = contentColor,
        fontSize = (baseStyle.fontSize.value * composer.clampedTextScale).sp,
        lineHeight = (baseStyle.lineHeight.value * composer.clampedTextScale).sp,
    )
    val caret = remember { CaretTracker() }
    val field = rememberTextFieldState(text)
    val latestText by rememberUpdatedState(text)
    val latestOnTextChange by rememberUpdatedState(onTextChange)
    val reportEdits = remember {
        InputTransformation {
            val edited = asCharSequence().toString()
            if (!originalText.contentEquals(edited)) {
                caret.onEdit(originalText.toString(), edited)
                latestOnTextChange(edited)
            }
        }
    }
    LaunchedEffect(text) {
        if (field.text.toString() != latestText) field.setTextAndPlaceCursorAtEnd(latestText)
    }
    BasicTextField(
        state = field,
        inputTransformation = reportEdits,
        textStyle = style,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = composer.clampedMaxLines),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        onTextLayout = { layout ->
            layout()?.let { result ->
                onLineCount(result.lineCount, result.layoutInput.text.text)
                caret.onLayout(result)?.let(onLetterTyped)
            }
        },
        modifier = modifier
            .heightIn(min = FIELD_MIN_HEIGHT)
            .focusRequester(focusRequester)
            .then(if (onPasteImages == null) Modifier else Modifier.contentReceiver(pastedImages(onPasteImages))),
        decorator = { inner ->
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(vertical = FIELD_VERTICAL_INSET)) {
                if (field.text.isEmpty()) {
                    Text(
                        composer.placeholder.ifBlank { stringResource(R.string.chat_input_placeholder) },
                        style = style,
                        color = contentColor.copy(alpha = PLACEHOLDER_ALPHA),
                    )
                }
                Box(Modifier.onGloballyPositioned { caret.textCoordinates = it }) { inner() }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun pastedImages(onImages: (List<Uri>) -> Unit) = ReceiveContentListener { content ->
    if (!content.hasMediaType(MediaType.Image)) return@ReceiveContentListener content
    val uris = mutableListOf<Uri>()
    val rest = content.consume { item -> item.uri?.let(uris::add) == true }
    if (uris.isNotEmpty()) onImages(uris)
    rest
}

private class CaretTracker {
    var textCoordinates: LayoutCoordinates? = null
    private var pendingIndex: Int? = null

    fun onEdit(before: String, after: String) {
        val prefix = before.commonPrefixWith(after).length
        val suffix = before.substring(prefix).commonSuffixWith(after.substring(prefix)).length
        pendingIndex = after.length - suffix
    }

    fun onLayout(layout: TextLayoutResult): Offset? {
        val index = pendingIndex ?: return null
        pendingIndex = null
        val coordinates = textCoordinates?.takeIf { it.isAttached } ?: return null
        val cursor = layout.getCursorRect(index.coerceIn(0, layout.layoutInput.text.length))
        return coordinates.localToRoot(cursor.center)
    }
}

private val COMPOSER_INSET = 6.dp
private val FIELD_SIDE_INSET = 12.dp
private val FIELD_VERTICAL_INSET = 12.dp
internal val FIELD_MIN_HEIGHT = 48.dp
private val ACTION_SIZE = 48.dp
private val SIDE_BUTTON_GAP = 6.dp

private enum class ComposerAction(val icon: ImageVector, @StringRes val description: Int) {
    SEND(MaterialSymbols.Rounded.Arrow_upward, R.string.chat_send),
    STOP(MaterialSymbols.RoundedFilled.Stop, R.string.chat_stop),
    DICTATE(MaterialSymbols.Rounded.Mic, R.string.dictation_start),
    FINISH_DICTATION(MaterialSymbols.Rounded.Check, R.string.dictation_finish),
}

@Composable
private fun ActionButton(
    action: ComposerAction,
    sendStyle: ComposerSendStyle,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val icon: @Composable () -> Unit = {
        AnimatedContent(
            targetState = action,
            transitionSpec = { scaleIn() togetherWith scaleOut() },
            label = "composer-action-icon",
        ) { shown ->
            Icon(shown.icon, contentDescription = stringResource(shown.description))
        }
    }
    val buttonModifier = Modifier.size(ACTION_SIZE).morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.90f)
    when (sendStyle) {
        ComposerSendStyle.FILLED -> FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                disabledContainerColor = scheme.surfaceContainerHighest,
                disabledContentColor = scheme.onSurfaceVariant,
            ),
            modifier = buttonModifier,
            content = icon,
        )
        ComposerSendStyle.TONAL -> FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            modifier = buttonModifier,
            content = icon,
        )
        ComposerSendStyle.PLAIN -> IconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = contentColor,
                disabledContentColor = contentColor.copy(alpha = PLACEHOLDER_ALPHA),
            ),
            modifier = buttonModifier,
            content = icon,
        )
    }
}

private val SQUARE_RADIUS = 8.dp
private const val TRANSLUCENT_ALPHA = 0.72f
private const val PLACEHOLDER_ALPHA = 0.6f
private const val OPAQUE_ALPHA = 0xFF000000L
