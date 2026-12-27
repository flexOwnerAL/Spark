package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.omma.md3agent.data.settings.HeaderPart
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.HeaderSize

@Composable
internal fun compactHeaderHeight(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        headerBaseHeight(ChatHeaderStyle.COMPACT, HeaderSize.MEDIUM)

/**
 * The compact header: back circle on the left, title centred with the
 * model in smaller text centred under it, menu button on the right.
 * Every part follows [ChatUiState.headerOptions]; the stored
 * title-alignment setting does not move the centred stack.
 */
@Composable
internal fun CompactChatHeader(
    title: String,
    state: ChatUiState,
    topInset: Dp,
    onBack: () -> Unit,
    actions: ChatMenuActions,
    modifier: Modifier = Modifier,
) {
    val options = state.headerOptions
    val centered = true
    Row(
        modifier
            .fillMaxWidth()
            .headerBackground(options, overGradient = state.appearance.hasGradientBackground)
            .padding(top = topInset)
            .height(headerBaseHeight(ChatHeaderStyle.COMPACT, options.size))
            .padding(horizontal = SIDE_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SIDE_GAP),
    ) {
        state.layout.normalizedOrder().forEach { part ->
            when (part) {
                // Hidden buttons reserve their slot so the centred
                // title stays centred.
                HeaderPart.BACK -> HeaderBackButton(state, onBack, reserveSpace = centered)
                HeaderPart.MENU -> HeaderMenuButton(state, actions, reserveSpace = centered)
                HeaderPart.TITLE -> Column(
                    Modifier.weight(1f).titleOffset(state),
                    horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    HeaderTitleModelRow(title, state, actions, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Plain header band for sub-pages (subagent screen, own-screen page). */
@Composable
internal fun HeaderBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .headerBackground(
                dev.omma.md3agent.data.settings.ChatHeaderOptions(),
                overGradient = false,
            )
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .height(headerBaseHeight(ChatHeaderStyle.COMPACT, HeaderSize.MEDIUM))
            .padding(horizontal = SIDE_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SIDE_GAP),
        content = content,
    )
}

@Composable
internal fun Modifier.renameOnLongPress(rename: () -> Unit): Modifier = this
    .clip(MaterialTheme.shapes.small)
    .morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).combinedClickable(onLongClickLabel = stringResource(R.string.home_rename), onLongClick = rename, onClick = {})

private val SIDE_PADDING = 8.dp
private val SIDE_GAP = 4.dp
