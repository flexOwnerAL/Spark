package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Edit
import com.composables.icons.materialsymbols.rounded.Search
import com.composables.icons.materialsymbols.rounded.Push_pin
import com.composables.icons.materialsymbols.rounded.History
import com.composables.icons.materialsymbols.rounded.More_vert
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Smart_toy
import dev.omma.md3agent.R
import dev.omma.md3agent.data.chat.ChatLook
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.ContextDisplay
import dev.omma.md3agent.data.settings.HeaderBackground
import dev.omma.md3agent.data.settings.HeaderPart
import dev.omma.md3agent.data.settings.HeaderTitleAlignment
import dev.omma.md3agent.feature.home.DeleteChatsDialog
import dev.omma.md3agent.feature.home.NameDialog
import dev.omma.md3agent.feature.models.label
import dev.omma.md3agent.ui.components.BackButton
import dev.omma.md3agent.ui.components.ChatBadge
import dev.omma.md3agent.ui.components.ModelChip
import dev.omma.md3agent.ui.haptics.clickHaptics

private enum class ChatDialog { RENAME, DELETE, LOOK }

class ChatMenuActions(
    val pickModel: () -> Unit,
    val openContext: () -> Unit,
    val jailbreak: () -> Unit,
    val rename: () -> Unit,
    val look: () -> Unit,
    val delete: () -> Unit,
    val search: () -> Unit = {},
    val togglePin: () -> Unit = {},
    val fileChanges: () -> Unit = {},
) {
    companion object {
        val None = ChatMenuActions({}, {}, {}, {}, {}, {})
    }
}

@Composable
fun ChatTopBar(
    title: String,
    state: ChatUiState,
    onBack: () -> Unit,
    onPickModel: () -> Unit,
    onOpenContext: () -> Unit,
    onJailbreak: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onLookChange: (ChatLook) -> Unit,
    onSearch: () -> Unit = {},
    onTogglePin: () -> Unit = {},
    onFileChanges: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var dialog by rememberSaveable { mutableStateOf<ChatDialog?>(null) }
    val actions = ChatMenuActions(
        pickModel = onPickModel,
        openContext = onOpenContext,
        jailbreak = onJailbreak,
        rename = { dialog = ChatDialog.RENAME },
        look = { dialog = ChatDialog.LOOK },
        delete = { dialog = ChatDialog.DELETE },
        search = onSearch,
        togglePin = onTogglePin,
        fileChanges = onFileChanges,
    )
    ChatHeaderBar(
        title = title,
        state = state,
        topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        onBack = onBack,
        actions = actions,
        modifier = modifier,
    )
    when (dialog) {
        ChatDialog.RENAME -> NameDialog(
            title = stringResource(R.string.home_rename_title),
            label = stringResource(R.string.home_chat_name),
            initial = title,
            confirmLabel = stringResource(R.string.settings_save),
            onConfirm = { onRename(it); dialog = null },
            onDismiss = { dialog = null },
        )
        ChatDialog.LOOK -> ChatLookSheet(state.look, onChange = onLookChange, onDismiss = { dialog = null })
        ChatDialog.DELETE -> DeleteChatsDialog(count = 1, onConfirm = { dialog = null; onDelete() }, onDismiss = { dialog = null })
        null -> Unit
    }
}

/** Renders the header variant chosen in settings. [topInset] is 0 in previews. */
@Composable
internal fun ChatHeaderBar(
    title: String,
    state: ChatUiState,
    topInset: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
    classicWindowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    when (state.header) {
        ChatHeaderStyle.COMPACT -> CompactChatHeader(title, state, topInset, onBack, actions, modifier)
        ChatHeaderStyle.FLOATING -> FloatingChatHeader(title, state, topInset, onBack, actions, modifier)
        ChatHeaderStyle.CENTERED -> CenteredChatHeader(title, state, topInset, onBack, actions, modifier)
        ChatHeaderStyle.MINIMAL -> MinimalChatHeader(title, state, topInset, onBack, actions, modifier)
        ChatHeaderStyle.LARGE -> LargeChatHeader(title, state, topInset, onBack, actions, modifier)
        ChatHeaderStyle.CLASSIC -> ClassicChatBar(title, state, onBack, actions, modifier, windowInsets = classicWindowInsets)
    }
}

@Composable
internal fun ClassicChatBar(
    title: String,
    state: ChatUiState,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    val options = state.headerOptions
    val colors = MaterialTheme.colorScheme
    val overGradient = state.appearance.hasGradientBackground
    // Fade backgrounds (FADE / BLUR_FADE / TRANSPARENT) paint no container
    // band of their own: the same gradient as the overlay headers is drawn
    // behind the bar and eases out below it via headerBackground, using the
    // fadeStrength / fadeHeightDp settings. Over a gradient chat background
    // that gradient is only a light surface scrim, so no stripe appears.
    val fadeBackground = options.background == HeaderBackground.FADE ||
        options.background == HeaderBackground.BLUR_FADE ||
        options.background == HeaderBackground.TRANSPARENT
    val container = when (options.background) {
        HeaderBackground.ACCENT -> colors.primaryContainer.copy(alpha = options.clampedOpacity)
        HeaderBackground.TRANSLUCENT ->
            colors.surfaceContainer.copy(alpha = (if (overGradient) 0.45f else 0.72f) * options.clampedOpacity)
        HeaderBackground.FADE, HeaderBackground.BLUR_FADE, HeaderBackground.TRANSPARENT -> Color.Transparent
        HeaderBackground.SOLID -> colors.background.copy(alpha = options.clampedOpacity)
        HeaderBackground.GRADIENT -> colors.primaryContainer.copy(alpha = options.clampedOpacity)
        HeaderBackground.INVERSE -> colors.inverseSurface.copy(alpha = options.clampedOpacity)
    }
    val barModifier = if (fadeBackground) modifier.headerBackground(options, overGradient = overGradient) else modifier
    val barColors = TopAppBarDefaults.topAppBarColors(
        containerColor = container,
        scrolledContainerColor = container,
    )
    val titleContent: @Composable () -> Unit = {
        // Start alignment uses the plain TopAppBar below (title at the
        // edge); only CENTER gets CenterAlignedTopAppBar. The layout
        // editor's title shift applies either way.
        Box(Modifier.titleOffset(state)) {
            if (state.isStarted) {
                StartedChatTitle(title, state, actions)
            } else {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized.scaledBy(options.clampedTitleScale), color = headerContentColor(options), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val navigation: @Composable () -> Unit = { if (options.showBackButton) BackButton(onBack) }
    val actionsContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (state.isStarted) {
            // The single context toggle is ChatSettings.showContext: it gates
            // state.context itself, so no second header gate here.
            state.context?.let { meter ->
                when (state.contextDisplay) {
                    ContextDisplay.NUMBERS -> ContextPill(meter, onClick = actions.openContext, modifier = Modifier.padding(end = 4.dp))
                    ContextDisplay.RING -> ContextRingButton(meter, onClick = actions.openContext, modifier = Modifier.padding(end = 4.dp))
                    ContextDisplay.MENU -> Unit
                }
            }
            if (options.showMenuButton) ChatMenu(state, actions)
        } else if (options.showModel) {
            ModelChip(family = state.modelFamily, label = state.modelLabel(), onClick = actions.pickModel, modifier = Modifier.padding(end = 8.dp))
        }
    }
    val order = state.layout.normalizedOrder()
    if (order != DEFAULT_HEADER_ORDER) {
        // Reordered parts cannot fit TopAppBar's fixed slots, so the same
        // bar is laid out as a row in the user's order. The stock order
        // keeps the real TopAppBar below, pixel for pixel.
        Row(
            barModifier
                .fillMaxWidth()
                .then(if (fadeBackground) Modifier else Modifier.background(container))
                .padding(top = windowInsets.asPaddingValues().calculateTopPadding())
                .height(CLASSIC_BAR_HEIGHT)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            order.forEach { part ->
                when (part) {
                    HeaderPart.BACK -> navigation()
                    HeaderPart.MENU -> Row(verticalAlignment = Alignment.CenterVertically) { actionsContent() }
                    HeaderPart.TITLE -> Box(
                        Modifier.weight(1f),
                        contentAlignment = if (options.titleAlignment == HeaderTitleAlignment.CENTER) {
                            Alignment.Center
                        } else {
                            Alignment.CenterStart
                        },
                    ) { titleContent() }
                }
            }
        }
        return
    }
    if (options.titleAlignment == HeaderTitleAlignment.CENTER) {
        CenterAlignedTopAppBar(
            title = titleContent,
            navigationIcon = navigation,
            actions = actionsContent,
            windowInsets = windowInsets,
            colors = barColors,
            modifier = barModifier,
        )
    } else {
        TopAppBar(
            title = titleContent,
            navigationIcon = navigation,
            actions = actionsContent,
            windowInsets = windowInsets,
            colors = barColors,
            modifier = barModifier,
        )
    }
}

@Composable
private fun StartedChatTitle(title: String, state: ChatUiState, actions: ChatMenuActions) {
    val options = state.headerOptions
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (options.showAvatar) {
            ChatBadge(
                state.look,
                size = BADGE_SIZE,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = state.layout.avatarScale; scaleY = state.layout.avatarScale
                        translationX = state.layout.avatarOffsetXDp.dp.toPx()
                    }
                    .clip(CircleShape).morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).clickable(onClickLabel = stringResource(R.string.chat_look_title), onClick = actions.look),
            )
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized.scaledBy(options.clampedTitleScale), color = headerContentColor(options), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.renameOnLongPress(actions.rename))
            if (options.showModel || options.showAgent || options.showProject) {
                // Classic shows the meter as a pill in the actions row, so
                // the subtitle line must not repeat it.
                HeaderSubtitleLine(state, actions, includeContext = false)
            }
        }
    }
}

@Composable
private fun ChatUiState.modelLabel(): String? = modelName?.let { name ->
    listOfNotNull(name, selection?.reasoningEffort?.let { stringResource(it.label) }).joinToString(LABEL_SEPARATOR)
}

@Composable
private fun ChatMenu(state: ChatUiState, actions: ChatMenuActions) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
            Icon(MaterialSymbols.Rounded.More_vert, contentDescription = stringResource(R.string.chat_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.clickHaptics()) {
            ChatMenuItems(state, actions) { open = false }
        }
    }
}

@Composable
internal fun ColumnScope.ChatMenuItems(state: ChatUiState, actions: ChatMenuActions, dismiss: () -> Unit) {
    val meter = state.context.takeIf { state.contextDisplay == ContextDisplay.MENU }
    val modelSummary = listOfNotNull(state.modelLabel(), state.agentName, state.projectName).joinToString(LABEL_SEPARATOR)
    if (meter != null) {
        DropdownMenuItem(
            text = {
                Column {
                    Text(stringResource(R.string.chat_context_title))
                    Text(meter.tokenLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            },
            leadingIcon = { ContextRing(meter.fraction, MENU_RING_SIZE) },
            onClick = { dismiss(); actions.openContext() },
         modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    }
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(R.string.chat_model_and_agent))
                Text(
                    modelSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Smart_toy, contentDescription = null) },
        onClick = { dismiss(); actions.pickModel() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(R.string.chat_jailbreak_session))
                Text(
                    state.jailbreakName ?: stringResource(R.string.jailbreak_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Auto_awesome, contentDescription = null) },
        onClick = { dismiss(); actions.jailbreak() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.home_rename)) },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Edit, contentDescription = null) },
        onClick = { dismiss(); actions.rename() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.chat_look_title)) },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Palette, contentDescription = null) },
        onClick = { dismiss(); actions.look() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.chat_search_in_chat)) },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Search, contentDescription = null) },
        onClick = { dismiss(); actions.search() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = { Text(stringResource(if (state.pinnedAt == null) R.string.home_pin else R.string.home_unpin)) },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Push_pin, contentDescription = null) },
        onClick = { dismiss(); actions.togglePin() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.chat_file_changes)) },
        leadingIcon = { Icon(MaterialSymbols.Rounded.History, contentDescription = null) },
        onClick = { dismiss(); actions.fileChanges() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.home_delete_chat), color = MaterialTheme.colorScheme.error) },
        leadingIcon = { Icon(MaterialSymbols.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        onClick = { dismiss(); actions.delete() },
     modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
}

private const val LABEL_SEPARATOR = " · "
private val BADGE_SIZE = 40.dp
private val MENU_RING_SIZE = 24.dp

private val DEFAULT_HEADER_ORDER = listOf(HeaderPart.BACK, HeaderPart.TITLE, HeaderPart.MENU)
private val CLASSIC_BAR_HEIGHT = 64.dp
