package dev.omma.md3agent.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Attach_file
import com.composables.icons.materialsymbols.rounded.Edit_square
import com.composables.icons.materialsymbols.rounded.Height
import com.composables.icons.materialsymbols.rounded.Layers
import com.composables.icons.materialsymbols.rounded.Mic
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Send
import com.composables.icons.materialsymbols.rounded.Text_fields
import com.composables.icons.materialsymbols.rounded.Visibility
import com.composables.icons.materialsymbols.rounded.Web_asset
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.AttachMenuStyle
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.ComposerBackground
import dev.omma.md3agent.data.settings.ComposerOptions
import dev.omma.md3agent.data.settings.ComposerSendStyle
import dev.omma.md3agent.data.settings.ComposerShape
import dev.omma.md3agent.ui.components.DropdownOption
import kotlin.math.roundToInt

/**
 * Settings › Chat › Input: attach-menu style plus every composer option.
 * Each change writes through [update] immediately, so the floating
 * before → after preview (which renders the real composer) reacts live.
 */
@Composable
internal fun ComposerCards(
    chat: ChatSettings,
    update: ((ChatSettings) -> ChatSettings) -> Unit,
) {
    val composer = chat.composer
    fun set(transform: (ComposerOptions) -> ComposerOptions) =
        update { it.copy(composer = transform(it.composer)) }
    var pickingColor by rememberSaveable { mutableStateOf(false) }

    CardGroup {
        card("attach-menu") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Attach_file,
                title = stringResource(R.string.chat_settings_attach_menu),
                options = AttachMenuStyle.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = chat.attachMenu,
                onSelect = { style -> update { it.copy(attachMenu = style) } },
                shape = shape,
            )
        }
        card("composer-shape") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Web_asset,
                title = stringResource(R.string.composer_shape),
                options = ComposerShape.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = composer.shape,
                onSelect = { value -> set { it.copy(shape = value) } },
                shape = shape,
            )
        }
        if (composer.shape != ComposerShape.SQUARE) {
            card("composer-radius") { shape ->
                SliderCard(
                    icon = MaterialSymbols.Rounded.Edit_square,
                    title = stringResource(R.string.composer_corner_radius),
                    value = composer.clampedCornerRadiusDp.toFloat(),
                    range = ComposerOptions.MIN_CORNER_RADIUS_DP.toFloat()..ComposerOptions.MAX_CORNER_RADIUS_DP.toFloat(),
                    steps = ComposerOptions.MAX_CORNER_RADIUS_DP - ComposerOptions.MIN_CORNER_RADIUS_DP - 1,
                    valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                    onCommit = { value -> set { it.copy(cornerRadiusDp = value.roundToInt()) } },
                    shape = shape,
                )
            }
        }
        card("composer-background") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Palette,
                title = stringResource(R.string.composer_background),
                options = ComposerBackground.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = composer.background,
                onSelect = { value -> set { it.copy(background = value) } },
                shape = shape,
            )
        }
        if (composer.background == ComposerBackground.CUSTOM) {
            card("composer-background-color") { shape ->
                CustomColorCard(
                    title = stringResource(R.string.composer_background_color),
                    argb = composer.backgroundArgb,
                    shape = shape,
                    onClick = { pickingColor = true },
                )
            }
        }
        card("composer-border") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Visibility,
                title = stringResource(R.string.composer_border),
                checked = composer.border,
                onCheckedChange = { value -> set { it.copy(border = value) } },
                shape = shape,
            )
        }
        card("composer-shadow") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Layers,
                title = stringResource(R.string.composer_shadow),
                value = composer.clampedShadowDp.toFloat(),
                range = ComposerOptions.MIN_SHADOW_DP.toFloat()..ComposerOptions.MAX_SHADOW_DP.toFloat(),
                steps = ComposerOptions.MAX_SHADOW_DP - ComposerOptions.MIN_SHADOW_DP - 1,
                valueLabel = { stringResource(R.string.chat_appearance_dp_value, it.roundToInt()) },
                onCommit = { value -> set { it.copy(shadowDp = value.roundToInt()) } },
                shape = shape,
            )
        }
        card("composer-text-size") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Text_fields,
                title = stringResource(R.string.composer_text_size),
                value = composer.clampedTextScale,
                range = ComposerOptions.MIN_TEXT_SCALE..ComposerOptions.MAX_TEXT_SCALE,
                steps = TEXT_SIZE_STEPS,
                valueLabel = { stringResource(R.string.appearance_percent_value, (it * PERCENT).roundToInt()) },
                onCommit = { value -> set { it.copy(textScale = value) } },
                shape = shape,
            )
        }
        card("composer-max-lines") { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Height,
                title = stringResource(R.string.composer_max_lines),
                value = composer.clampedMaxLines.toFloat(),
                range = ComposerOptions.MIN_MAX_LINES.toFloat()..ComposerOptions.MAX_MAX_LINES.toFloat(),
                steps = ComposerOptions.MAX_MAX_LINES - ComposerOptions.MIN_MAX_LINES - 1,
                valueLabel = { "${it.roundToInt()}" },
                onCommit = { value -> set { it.copy(maxLines = value.roundToInt()) } },
                shape = shape,
            )
        }
        card("composer-attach") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Attach_file,
                title = stringResource(R.string.composer_show_attach),
                checked = composer.showAttachButton,
                onCheckedChange = { value -> set { it.copy(showAttachButton = value) } },
                shape = shape,
            )
        }
        card("composer-mic") { shape ->
            SwitchCard(
                icon = MaterialSymbols.Rounded.Mic,
                title = stringResource(R.string.composer_show_mic),
                checked = composer.showMicButton,
                onCheckedChange = { value -> set { it.copy(showMicButton = value) } },
                shape = shape,
            )
        }
        card("composer-send-style") { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Send,
                title = stringResource(R.string.composer_send_style),
                options = ComposerSendStyle.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = composer.sendStyle,
                onSelect = { value -> set { it.copy(sendStyle = value) } },
                shape = shape,
            )
        }
        card("composer-placeholder") { shape ->
            FieldsCard(shape) {
                Text(stringResource(R.string.composer_placeholder), style = MaterialTheme.typography.titleSmall)
                var draft by rememberSaveable { mutableStateOf(composer.placeholder) }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { value ->
                        draft = value.take(MAX_PLACEHOLDER_CHARS)
                        set { it.copy(placeholder = draft) }
                    },
                    label = { Text(stringResource(R.string.composer_placeholder_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (pickingColor) {
        ColorPickerSheet(
            title = stringResource(R.string.composer_background_color),
            initial = colorOfArgb(composer.backgroundArgb) ?: MaterialTheme.colorScheme.primary,
            onDismiss = { pickingColor = false },
            onPick = { color ->
                set { it.copy(backgroundArgb = argbOf(color)) }
                pickingColor = false
            },
        )
    }
}

@get:StringRes
internal val AttachMenuStyle.label: Int
    get() = when (this) {
        AttachMenuStyle.COMPACT -> R.string.chat_attach_menu_compact
        AttachMenuStyle.PANEL -> R.string.chat_attach_menu_panel
    }

@get:StringRes
internal val ComposerShape.label: Int
    get() = when (this) {
        ComposerShape.PILL -> R.string.composer_shape_pill
        ComposerShape.ROUNDED -> R.string.composer_shape_rounded
        ComposerShape.SQUARE -> R.string.composer_shape_square
    }

@get:StringRes
internal val ComposerBackground.label: Int
    get() = when (this) {
        ComposerBackground.SURFACE -> R.string.composer_background_surface
        ComposerBackground.ACCENT -> R.string.composer_background_accent
        ComposerBackground.TRANSLUCENT -> R.string.composer_background_translucent
        ComposerBackground.INVERSE -> R.string.composer_background_inverse
        ComposerBackground.CUSTOM -> R.string.chat_bubble_custom
    }

@get:StringRes
internal val ComposerSendStyle.label: Int
    get() = when (this) {
        ComposerSendStyle.FILLED -> R.string.composer_send_filled
        ComposerSendStyle.TONAL -> R.string.composer_send_tonal
        ComposerSendStyle.PLAIN -> R.string.composer_send_plain
    }

private const val PERCENT = 100
private const val TEXT_SIZE_STEPS = 8
private const val MAX_PLACEHOLDER_CHARS = 80
