package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.graphicsLayer
import dev.omma.md3agent.data.settings.HeaderPart
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.HeaderSize
import dev.omma.md3agent.data.settings.HeaderTitleAlignment

@Composable
internal fun compactHeaderHeight(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        headerBaseHeight(ChatHeaderStyle.COMPACT, HeaderSize.MEDIUM)

/**
 * The original compact header: back circle, centred title with a model /
 * agent / project / context subtitle, avatar menu on the right. Every part
 * follows [ChatUiState.headerOptions].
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
    val centered = options.titleAlignment == HeaderTitleAlignment.CENTER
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
                HeaderPart.BACK -> HeaderBackButton(state, onBack)
                HeaderPart.MENU -> Box(Modifier.graphicsLayer {
                    scaleX = state.layout.avatarScale; scaleY = state.layout.avatarScale
                    translationX = state.layout.avatarOffsetXDp.dp.toPx()
                }) { HeaderMenuButton(state, actions) }
                HeaderPart.TITLE -> if (!state.isStarted) {
                    NewChatTitleRow(title, state, actions)
                } else {
                    Column(
                        Modifier.weight(1f).graphicsLayer {
                            translationX = state.layout.titleOffsetXDp.dp.toPx()
                        },
                        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        HeaderTitleText(title, state, actions, centered = centered)
                        HeaderSubtitleLine(state, actions)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.renameOnLongPress(rename: () -> Unit): Modifier = this
    .clip(MaterialTheme.shapes.small)
    .morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.94f).combinedClickable(onLongClickLabel = stringResource(R.string.home_rename), onLongClick = rename, onClick = {})

private val SIDE_PADDING = 8.dp
private val SIDE_GAP = 4.dp
