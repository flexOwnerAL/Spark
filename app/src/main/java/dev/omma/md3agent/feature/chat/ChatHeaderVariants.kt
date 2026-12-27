package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_back
import com.composables.icons.materialsymbols.rounded.Arrow_drop_down
import com.composables.icons.materialsymbols.rounded.Folder
import com.composables.icons.materialsymbols.rounded.More_vert
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ChatHeaderOptions
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.ContextDisplay
import dev.omma.md3agent.data.settings.HeaderBackground
import dev.omma.md3agent.data.settings.HeaderShape
import dev.omma.md3agent.data.settings.HeaderSize
import dev.omma.md3agent.data.settings.HeaderTitleAlignment
import dev.omma.md3agent.ui.components.ChatBadge
import dev.omma.md3agent.ui.components.VendorGlyph
import dev.omma.md3agent.ui.components.pressMorphShape
import dev.omma.md3agent.ui.components.pressedScale

/** Height of the header band itself, without the status-bar inset. */
internal fun headerBaseHeight(style: ChatHeaderStyle, size: HeaderSize): Dp = when (style) {
    ChatHeaderStyle.COMPACT -> when (size) {
        HeaderSize.SMALL -> 52.dp
        HeaderSize.MEDIUM -> 60.dp
        HeaderSize.LARGE -> 70.dp
    }
    ChatHeaderStyle.CENTERED -> when (size) {
        HeaderSize.SMALL -> 84.dp
        HeaderSize.MEDIUM -> 96.dp
        HeaderSize.LARGE -> 112.dp
    }
    ChatHeaderStyle.FLOATING -> when (size) {
        HeaderSize.SMALL -> 52.dp
        HeaderSize.MEDIUM -> 60.dp
        HeaderSize.LARGE -> 70.dp
    }
    ChatHeaderStyle.MINIMAL -> when (size) {
        HeaderSize.SMALL -> 42.dp
        HeaderSize.MEDIUM -> 48.dp
        HeaderSize.LARGE -> 56.dp
    }
    ChatHeaderStyle.LARGE -> when (size) {
        HeaderSize.SMALL -> 84.dp
        HeaderSize.MEDIUM -> 96.dp
        HeaderSize.LARGE -> 112.dp
    }
    ChatHeaderStyle.CLASSIC -> 64.dp
}

/** Space the message list must leave above itself for an overlay header. */
@Composable
internal fun chatHeaderClearance(state: ChatUiState): Dp {
    if (state.header == ChatHeaderStyle.CLASSIC) return 0.dp
    val inset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val floatingGap = if (state.header == ChatHeaderStyle.FLOATING) FLOATING_MARGIN * 2 else 0.dp
    return inset + headerBaseHeight(state.header, state.headerOptions.size) + floatingGap
}

@Composable
internal fun Modifier.headerBackground(options: ChatHeaderOptions, overGradient: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val alpha = options.clampedOpacity
    return when (options.background) {
        // Over a gradient chat background an opaque background-coloured fade
        // paints a visible stripe under the header. Use only a light surface
        // scrim there and let the gradient itself show through, so the
        // header sits in the same gradient with no hard edge.
        HeaderBackground.FADE ->
            if (overGradient) headerFade(colors.surface, alpha, soft = true, topAlpha = GRADIENT_SCRIM_TOP_ALPHA, bandAlpha = GRADIENT_SCRIM_BAND_ALPHA)
            else headerFade(colors.background, alpha, soft = false)
        HeaderBackground.BLUR_FADE ->
            if (overGradient) headerFade(colors.surface, alpha, soft = true, topAlpha = GRADIENT_SCRIM_TOP_ALPHA, bandAlpha = GRADIENT_SCRIM_BAND_ALPHA)
            else headerFade(colors.surfaceContainer, alpha, soft = true)
        HeaderBackground.SOLID -> background(colors.background.copy(alpha = alpha))
        HeaderBackground.TRANSLUCENT -> background(
            colors.surfaceContainer.copy(
                alpha = (if (overGradient) GRADIENT_TRANSLUCENT_ALPHA else TRANSLUCENT_ALPHA) * alpha,
            ),
        )
        HeaderBackground.TRANSPARENT -> this
        HeaderBackground.ACCENT -> background(colors.primaryContainer.copy(alpha = alpha))
        HeaderBackground.GRADIENT -> background(
            Brush.horizontalGradient(
                listOf(colors.primaryContainer.copy(alpha = alpha), colors.tertiaryContainer.copy(alpha = alpha)),
            ),
        )
        HeaderBackground.INVERSE -> background(colors.inverseSurface.copy(alpha = alpha))
    }
}

/** Fill for the floating header card, derived from the background option. */
@Composable
internal fun headerSurfaceColor(options: ChatHeaderOptions): Color {
    val colors = MaterialTheme.colorScheme
    val alpha = options.clampedOpacity
    // The floating card sits over scrolling text: anything translucent
    // makes the title unreadable (text shows through the card). Keep it
    // effectively opaque whatever the background option says; the option
    // only picks the tint now.
    val solidAlpha = alpha.coerceAtLeast(FLOATING_MIN_ALPHA)
    return when (options.background) {
        HeaderBackground.ACCENT, HeaderBackground.GRADIENT -> colors.primaryContainer.copy(alpha = solidAlpha)
        HeaderBackground.INVERSE -> colors.inverseSurface.copy(alpha = solidAlpha)
        else -> colors.surfaceContainerHigh.copy(alpha = solidAlpha)
    }
}

private fun Modifier.headerFade(
    color: Color,
    alpha: Float,
    soft: Boolean,
    topAlpha: Float = TOP_ALPHA,
    bandAlpha: Float? = null,
): Modifier = drawBehind {
    val fade = if (soft) SOFT_FADE_HEIGHT else FADE_HEIGHT
    val total = size.height + fade.toPx()
    val band = (bandAlpha ?: if (soft) SOFT_BAND_ALPHA else BAND_ALPHA) * alpha
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0f to color.copy(alpha = topAlpha * alpha),
                size.height / total to color.copy(alpha = band),
                1f to color.copy(alpha = 0f),
            ),
            startY = 0f,
            endY = total,
        ),
        size = Size(size.width, total),
    )
}

@Composable
internal fun HeaderBackButton(state: ChatUiState, onBack: () -> Unit, circle: Boolean = true) {
    if (!state.headerOptions.showBackButton) {
        Spacer(Modifier.size(HEADER_BUTTON))
        return
    }
    if (circle) {
        HeaderCircle(onClick = onBack) {
            Icon(MaterialSymbols.Rounded.Arrow_back, contentDescription = stringResource(R.string.common_back))
        }
    } else {
        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
            Icon(MaterialSymbols.Rounded.Arrow_back, contentDescription = stringResource(R.string.common_back))
        }
    }
}

@Composable
internal fun HeaderCircle(onClick: () -> Unit, content: @Composable () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = pressMorphShape(interactions, restRadius = 22.dp, pressedRadius = 4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CIRCLE_ALPHA),
        interactionSource = interactions,
        modifier = Modifier.size(HEADER_BUTTON).pressedScale(interactions, pressedScale = 0.90f),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * Right-hand side of a header: the chat avatar (tap = menu, long-press = look)
 * or a plain menu button, depending on the options. Renders a spacer when
 * both are off so a centred title stays centred.
 */
@Composable
internal fun HeaderMenuButton(state: ChatUiState, actions: ChatMenuActions, circle: Boolean = true) {
    val options = state.headerOptions
    if (!state.isStarted || (!options.showAvatar && !options.showMenuButton)) {
        Spacer(Modifier.size(HEADER_BUTTON))
        return
    }
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        if (options.showAvatar) {
            Box(
                Modifier
                    .size(HEADER_BUTTON)
                    .clip(CircleShape)
                    .morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).combinedClickable(
                        onClickLabel = stringResource(R.string.chat_more_options),
                        onLongClickLabel = stringResource(R.string.chat_look_title),
                        onLongClick = actions.look,
                        onClick = { if (options.showMenuButton) open = true else actions.look() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                ChatBadge(state.look, size = AVATAR_SIZE)
            }
        } else if (circle) {
            HeaderCircle(onClick = { open = true }) {
                Icon(MaterialSymbols.Rounded.More_vert, contentDescription = stringResource(R.string.chat_more_options))
            }
        } else {
            IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(MaterialSymbols.Rounded.More_vert, contentDescription = stringResource(R.string.chat_more_options))
            }
        }
        if (options.showMenuButton) {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                ChatMenuItems(state, actions) { open = false }
            }
        }
    }
}

/**
 * The line under the title: model / agent / project / context, each part
 * toggleable in the header options. Renders nothing when every part is off.
 */
@Composable
internal fun HeaderSubtitleLine(state: ChatUiState, actions: ChatMenuActions) {
    val options = state.headerOptions
    val colors = MaterialTheme.colorScheme
    val meter = state.context.takeIf {
        state.isStarted && options.showContext && state.contextDisplay != ContextDisplay.MENU
    }
    val parts = mutableListOf<@Composable RowScope.() -> Unit>()
    if (options.showModel) {
        parts += { HeaderModelPart(state, actions) }
    }
    if (options.showAgent && state.agentName.isNotBlank()) {
        parts += {
            Text(
                state.agentName,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = TAP_PADDING_H, vertical = TAP_PADDING_V),
            )
        }
    }
    val project = state.projectName?.takeIf { options.showProject && it.isNotBlank() }
    if (project != null) {
        parts += {
            Row(
                Modifier.weight(1f, fill = false).padding(horizontal = TAP_PADDING_H, vertical = TAP_PADDING_V),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RING_GAP),
            ) {
                Icon(
                    MaterialSymbols.Rounded.Folder,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(PROJECT_GLYPH),
                )
                Text(
                    project,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    if (meter != null) {
        parts += {
            val description = meter.description()
            Row(
                Modifier
                    .clip(CircleShape)
                    .morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).clickable(onClick = actions.openContext)
                    .semantics { contentDescription = description }
                    .padding(horizontal = TAP_PADDING_H, vertical = TAP_PADDING_V),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RING_GAP),
            ) {
                ContextRing(meter.fraction, SUBTITLE_RING)
                if (state.contextDisplay == ContextDisplay.NUMBERS) {
                    Text(meter.tokenLabel(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
    if (parts.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.graphicsLayer { translationX = state.layout.modelOffsetXDp.dp.toPx() },
    ) {
        parts.forEachIndexed { index, part ->
            if (index > 0) {
                Text(SUBTITLE_SEPARATOR, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            part()
        }
    }
}

@Composable
internal fun RowScope.HeaderModelPart(state: ChatUiState, actions: ChatMenuActions) {
    val colors = MaterialTheme.colorScheme
    val model = state.modelName?.let(ModelDisplayName::short) ?: stringResource(R.string.chat_change_model)
    if (state.isStarted) {
        Text(
            model,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(CircleShape)
                .morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).clickable(onClick = actions.pickModel)
                .padding(start = 0.dp, end = TAP_PADDING_H, top = TAP_PADDING_V, bottom = TAP_PADDING_V),
        )
    } else {
        val interactions = remember { MutableInteractionSource() }
        Surface(
            onClick = actions.pickModel,
            shape = pressMorphShape(interactions, restRadius = 20.dp, pressedRadius = 4.dp),
            color = colors.surfaceContainerHigh.copy(alpha = CIRCLE_ALPHA),
            interactionSource = interactions,
            modifier = Modifier.pressedScale(interactions, pressedScale = 0.93f),
        ) {
            Row(
                Modifier.padding(start = MODEL_START_PADDING, end = MODEL_END_PADDING, top = TAP_PADDING_V, bottom = TAP_PADDING_V),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RING_GAP),
            ) {
                VendorGlyph(state.modelFamily, size = MODEL_GLYPH, tint = colors.onSurfaceVariant)
                Text(
                    model,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    MaterialSymbols.Rounded.Arrow_drop_down,
                    contentDescription = stringResource(R.string.chat_change_model),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(MODEL_ARROW),
                )
            }
        }
    }
}

@Composable
internal fun HeaderTitleText(title: String, state: ChatUiState, actions: ChatMenuActions, centered: Boolean, large: Boolean = false) {
    Text(
        title,
        style = when {
            large -> MaterialTheme.typography.titleLarge
            state.headerOptions.size == HeaderSize.SMALL -> MaterialTheme.typography.titleSmall
            state.headerOptions.size == HeaderSize.LARGE -> MaterialTheme.typography.titleLarge
            else -> MaterialTheme.typography.titleMediumEmphasized
        },
        color = headerContentColor(state.headerOptions),
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (state.isStarted) Modifier.renameOnLongPress(actions.rename) else Modifier,
    )
}

private fun ColumnAlignment(options: ChatHeaderOptions, forceCenter: Boolean = false): Alignment.Horizontal =
    if (forceCenter || options.titleAlignment == HeaderTitleAlignment.CENTER) Alignment.CenterHorizontally else Alignment.Start

/** A detached card floating over the chat, with margins on every side. */
@Composable
internal fun FloatingChatHeader(
    title: String,
    state: ChatUiState,
    topInset: Dp,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
) {
    val options = state.headerOptions
    val shape = when (options.shape) {
        HeaderShape.ROUNDED -> RoundedCornerShape(FLOATING_RADIUS)
        HeaderShape.PILL -> CircleShape
        HeaderShape.SQUARE -> RoundedCornerShape(SQUARE_RADIUS)
    }
    Box(modifier.fillMaxWidth().padding(top = topInset + FLOATING_MARGIN, start = FLOATING_SIDE, end = FLOATING_SIDE)) {
        Surface(
            shape = shape,
            color = headerSurfaceColor(options),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)),
            shadowElevation = FLOATING_ELEVATION,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier
                    .height(headerBaseHeight(ChatHeaderStyle.FLOATING, options.size))
                    .padding(horizontal = SIDE_PADDING),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SIDE_GAP),
            ) {
                HeaderBackButton(state, onBack)
                if (!state.isStarted) {
                    NewChatTitleRow(title, state, actions)
                } else {
                    Column(Modifier.weight(1f), horizontalAlignment = ColumnAlignment(options)) {
                        HeaderTitleText(title, state, actions, centered = options.titleAlignment == HeaderTitleAlignment.CENTER)
                        HeaderSubtitleLine(state, actions)
                    }
                }
                HeaderMenuButton(state, actions)
            }
        }
    }
}

/** Avatar, title and subtitle stacked in the middle; buttons in the corners. */
@Composable
internal fun CenteredChatHeader(
    title: String,
    state: ChatUiState,
    topInset: Dp,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
) {
    val options = state.headerOptions
    Box(
        modifier
            .fillMaxWidth()
            .headerBackground(options, overGradient = state.appearance.hasGradientBackground)
            .padding(top = topInset)
            .height(headerBaseHeight(ChatHeaderStyle.CENTERED, options.size))
            .padding(horizontal = SIDE_PADDING),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) { HeaderBackButton(state, onBack) }
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = HEADER_BUTTON),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.isStarted && options.showAvatar) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).combinedClickable(
                            onClickLabel = stringResource(R.string.chat_look_title),
                            onLongClickLabel = stringResource(R.string.chat_look_title),
                            onLongClick = actions.look,
                            onClick = actions.look,
                        ),
                ) {
                    ChatBadge(state.look, size = CENTERED_AVATAR)
                }
                Spacer(Modifier.height(CENTERED_GAP))
            }
            HeaderTitleText(title, state, actions, centered = true)
            HeaderSubtitleLine(state, actions)
        }
        Box(Modifier.align(Alignment.CenterEnd)) {
            // The avatar already sits in the middle; the corner keeps only the menu.
            HeaderMenuButton(state.copy(headerOptions = options.copy(showAvatar = false)), actions)
        }
    }
}

/** Just back, title and menu — no subtitle, no avatar. */
@Composable
internal fun MinimalChatHeader(
    title: String,
    state: ChatUiState,
    topInset: Dp,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
) {
    val options = state.headerOptions
    val centered = options.titleAlignment == HeaderTitleAlignment.CENTER
    Row(
        modifier
            .fillMaxWidth()
            .headerBackground(options, overGradient = state.appearance.hasGradientBackground)
            .padding(top = topInset)
            .height(headerBaseHeight(ChatHeaderStyle.MINIMAL, options.size))
            .padding(horizontal = SIDE_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SIDE_GAP),
    ) {
        HeaderBackButton(state, onBack, circle = false)
        Box(Modifier.weight(1f), contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
            HeaderTitleText(title, state, actions, centered = centered)
        }
        HeaderMenuButton(state.copy(headerOptions = options.copy(showAvatar = false)), actions, circle = false)
    }
}

/** Big title block under a slim button row, like a large top app bar. */
@Composable
internal fun LargeChatHeader(
    title: String,
    state: ChatUiState,
    topInset: Dp,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
) {
    val options = state.headerOptions
    val centered = options.titleAlignment == HeaderTitleAlignment.CENTER
    Column(
        modifier
            .fillMaxWidth()
            .headerBackground(options, overGradient = state.appearance.hasGradientBackground)
            .padding(top = topInset)
            .height(headerBaseHeight(ChatHeaderStyle.LARGE, options.size))
            .padding(horizontal = SIDE_PADDING),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeaderBackButton(state, onBack)
            Spacer(Modifier.weight(1f))
            HeaderMenuButton(state, actions)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = LARGE_SIDE),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LARGE_GAP),
        ) {
            if (state.isStarted && options.showAvatar && !centered) {
                ChatBadge(state.look, size = LARGE_AVATAR)
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = ColumnAlignment(options),
            ) {
                HeaderTitleText(title, state, actions, centered = centered, large = true)
                HeaderSubtitleLine(state, actions)
            }
        }
    }
}

internal val HEADER_BUTTON = 44.dp
private val AVATAR_SIZE = 40.dp
private val CENTERED_AVATAR = 36.dp
private val LARGE_AVATAR = 44.dp
private val SIDE_PADDING = 8.dp
private val SIDE_GAP = 4.dp
private val TAP_PADDING_H = 6.dp
private val TAP_PADDING_V = 3.dp
private val RING_GAP = 5.dp
private val MODEL_START_PADDING = 8.dp
private val MODEL_END_PADDING = 2.dp
private val MODEL_GLYPH = 12.dp
private val MODEL_ARROW = 18.dp
private val PROJECT_GLYPH = 12.dp
private val SUBTITLE_RING = 12.dp
private val FADE_HEIGHT = 28.dp
private val SOFT_FADE_HEIGHT = 44.dp
private val FLOATING_MARGIN = 8.dp
private val FLOATING_SIDE = 12.dp
private val FLOATING_RADIUS = 24.dp
private val SQUARE_RADIUS = 8.dp
private val FLOATING_ELEVATION = 10.dp
private val CENTERED_GAP = 4.dp
private val LARGE_SIDE = 8.dp
private val LARGE_GAP = 12.dp
private const val SUBTITLE_SEPARATOR = "·"
private const val CIRCLE_ALPHA = 0.8f
private const val TOP_ALPHA = 0.97f
private const val BAND_ALPHA = 0.9f
private const val SOFT_BAND_ALPHA = 0.75f
private const val TRANSLUCENT_ALPHA = 0.72f
private const val TRANSPARENT_CARD_ALPHA = 0.45f
private const val FLOATING_MIN_ALPHA = 0.97f
private const val BORDER_ALPHA = 0.6f
private const val GRADIENT_SCRIM_TOP_ALPHA = 0.38f
private const val GRADIENT_SCRIM_BAND_ALPHA = 0.2f
private const val GRADIENT_TRANSLUCENT_ALPHA = 0.45f

/**
 * New-chat header content: title and the model chip on ONE row, left
 * aligned and vertically centred on the same baseline. The old layout put
 * the chip in the subtitle line under a centred title, so the chip sat
 * lower and to the right of the title and looked crooked.
 */
@Composable
internal fun RowScope.NewChatTitleRow(title: String, state: ChatUiState, actions: ChatMenuActions) {
    Row(
        Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.headerOptions.showModel) HeaderModelPart(state, actions)
    }
}

/** Title colour readable on the chosen header background. */
@androidx.compose.runtime.Composable
internal fun headerContentColor(options: dev.omma.md3agent.data.settings.ChatHeaderOptions): Color {
    val colors = MaterialTheme.colorScheme
    return when (options.background) {
        HeaderBackground.INVERSE -> colors.inverseOnSurface
        HeaderBackground.ACCENT, HeaderBackground.GRADIENT -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
}
