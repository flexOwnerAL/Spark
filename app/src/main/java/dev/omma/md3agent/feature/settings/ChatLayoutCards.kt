package dev.omma.md3agent.feature.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_back
import com.composables.icons.materialsymbols.rounded.Arrow_forward
import com.composables.icons.materialsymbols.rounded.Refresh
import com.composables.icons.materialsymbols.rounded.Tune
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ChatLayout
import dev.omma.md3agent.data.settings.HeaderPart
import dev.omma.md3agent.ui.components.morphPress
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Layout editor cards: scale/offset sliders, header part order, reset. */
internal fun CardGroupScope.layoutCards(
    layout: ChatLayout,
    onChange: (ChatLayout) -> Unit,
) {
    fun scale(title: Int, value: Float, set: (Float) -> ChatLayout) {
        card("layout-$title") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Tune,
                title = stringResource(title),
                value = value,
                range = 0.7f..1.4f,
                valueLabel = { "${(it * 100).toInt()}%" },
                onCommit = { onChange(set(it)) },
                shape = shape,
            )
        }
    }
    fun offset(title: Int, value: Int, set: (Int) -> ChatLayout) {
        card("layout-$title") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Tune,
                title = stringResource(title),
                value = value.toFloat(),
                range = -40f..40f,
                valueLabel = { "${it.toInt()} dp" },
                onCommit = { onChange(set(it.toInt())) },
                shape = shape,
            )
        }
    }
    scale(R.string.layout_header_scale, layout.headerScale) { layout.copy(headerScale = it) }
    offset(R.string.layout_header_offset, layout.headerOffsetXDp) { layout.copy(headerOffsetXDp = it) }
    offset(R.string.layout_title_offset, layout.titleOffsetXDp) { layout.copy(titleOffsetXDp = it) }
    offset(R.string.layout_model_offset, layout.modelOffsetXDp) { layout.copy(modelOffsetXDp = it) }
    scale(R.string.layout_avatar_scale, layout.avatarScale) { layout.copy(avatarScale = it) }
    offset(R.string.layout_avatar_offset, layout.avatarOffsetXDp) { layout.copy(avatarOffsetXDp = it) }
    scale(R.string.layout_messages_scale, layout.messagesScale) { layout.copy(messagesScale = it) }
    offset(R.string.layout_messages_offset, layout.messagesOffsetXDp) { layout.copy(messagesOffsetXDp = it) }
    scale(R.string.layout_composer_scale, layout.composerScale) { layout.copy(composerScale = it) }
    offset(R.string.layout_composer_offset_x, layout.composerOffsetXDp) { layout.copy(composerOffsetXDp = it) }
    offset(R.string.layout_composer_offset_y, layout.composerOffsetYDp) { layout.copy(composerOffsetYDp = it) }

    val order = layout.normalizedOrder()
    order.forEachIndexed { index, part ->
        card("layout-order-${part.name}") { shape ->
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
                                    onChange(layout.copy(headerOrder = next))
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.9f),
                        ) { Icon(MaterialSymbols.Rounded.Arrow_back, contentDescription = stringResource(R.string.layout_move_left)) }
                        IconButton(
                            onClick = {
                                if (index < order.lastIndex) {
                                    val next = order.toMutableList()
                                    next[index] = next[index + 1].also { next[index + 1] = part }
                                    onChange(layout.copy(headerOrder = next))
                                }
                            },
                            enabled = index < order.lastIndex,
                            modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.9f),
                        ) { Icon(MaterialSymbols.Rounded.Arrow_forward, contentDescription = stringResource(R.string.layout_move_right)) }
                    }
                },
            )
        }
    }
    card("layout-reset") { shape ->
        SettingCard(
            icon = MaterialSymbols.Rounded.Refresh,
            title = stringResource(R.string.layout_reset),
            shape = shape,
            onClick = { onChange(ChatLayout()) },
        )
    }
}
