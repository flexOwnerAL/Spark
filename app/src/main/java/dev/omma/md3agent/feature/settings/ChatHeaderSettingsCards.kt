package dev.omma.md3agent.feature.settings

import dev.omma.md3agent.ui.components.morphPress

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_back
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Face
import com.composables.icons.materialsymbols.rounded.Folder
import com.composables.icons.materialsymbols.rounded.Gradient
import com.composables.icons.materialsymbols.rounded.Height
import com.composables.icons.materialsymbols.rounded.Menu
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Pie_chart
import com.composables.icons.materialsymbols.rounded.Smart_toy
import com.composables.icons.materialsymbols.rounded.Text_fields
import com.composables.icons.materialsymbols.rounded.Tune
import com.composables.icons.materialsymbols.rounded.Visibility
import com.composables.icons.materialsymbols.rounded.Web_asset
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ChatHeaderOptions
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.HeaderBackground
import dev.omma.md3agent.data.settings.HeaderShape
import dev.omma.md3agent.data.settings.HeaderSize
import dev.omma.md3agent.data.settings.HeaderTitleAlignment
import dev.omma.md3agent.ui.components.DropdownOption
import kotlin.math.roundToInt

/** All header customisation cards: style is picked in the screen itself. */
internal fun CardGroupScope.headerOptionCards(
    chat: ChatSettings,
    update: ((ChatSettings) -> ChatSettings) -> Unit,
) {
    val options = chat.headerOptions
    fun set(transform: (ChatHeaderOptions) -> ChatHeaderOptions) =
        update { it.copy(headerOptions = transform(it.headerOptions)) }

    card { shape ->
        MenuCard(
            icon = MaterialSymbols.Rounded.Palette,
            title = stringResource(R.string.chat_header_background),
            options = HeaderBackground.entries.map { DropdownOption(it, stringResource(it.label)) },
            selected = options.background,
            onSelect = { value -> set { it.copy(background = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SliderCard(
            icon = MaterialSymbols.Rounded.Visibility,
            title = stringResource(R.string.chat_header_opacity),
            value = options.clampedOpacity,
            range = ChatHeaderOptions.MIN_OPACITY..ChatHeaderOptions.MAX_OPACITY,
            valueLabel = { "${(it * 100).roundToInt()}%" },
            onCommit = { value -> set { it.copy(opacity = value) } },
            shape = shape,
        )
    }
    if (options.background == HeaderBackground.FADE ||
        options.background == HeaderBackground.BLUR_FADE ||
        options.background == HeaderBackground.TRANSPARENT
    ) {
        card { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Gradient,
                title = stringResource(R.string.chat_header_fade_strength),
                value = options.clampedFadeStrength,
                range = ChatHeaderOptions.MIN_FADE_STRENGTH..ChatHeaderOptions.MAX_FADE_STRENGTH,
                valueLabel = { "${(it * 100).roundToInt()}%" },
                onCommit = { value -> set { it.copy(fadeStrength = value) } },
                shape = shape,
            )
        }
        card { shape ->
            SliderCard(
                icon = MaterialSymbols.Rounded.Height,
                title = stringResource(R.string.chat_header_fade_height),
                value = options.clampedFadeHeightDp.toFloat(),
                range = ChatHeaderOptions.MIN_FADE_HEIGHT_DP.toFloat()..ChatHeaderOptions.MAX_FADE_HEIGHT_DP.toFloat(),
                valueLabel = { "${it.roundToInt()} dp" },
                onCommit = { value -> set { it.copy(fadeHeightDp = value.roundToInt()) } },
                shape = shape,
            )
        }
    }
    card { shape ->
        MenuCard(
            icon = MaterialSymbols.Rounded.Tune,
            title = stringResource(R.string.chat_header_size),
            options = HeaderSize.entries.map { DropdownOption(it, stringResource(it.label)) },
            selected = options.size,
            onSelect = { value -> set { it.copy(size = value) } },
            shape = shape,
        )
    }
    if (chat.header == ChatHeaderStyle.FLOATING) {
        card { shape ->
            MenuCard(
                icon = MaterialSymbols.Rounded.Web_asset,
                title = stringResource(R.string.chat_header_shape),
                options = HeaderShape.entries.map { DropdownOption(it, stringResource(it.label)) },
                selected = options.shape,
                onSelect = { value -> set { it.copy(shape = value) } },
                shape = shape,
            )
        }
    }
    card { shape ->
        MenuCard(
            icon = MaterialSymbols.Rounded.Text_fields,
            title = stringResource(R.string.chat_header_title_alignment),
            options = HeaderTitleAlignment.entries.map { DropdownOption(it, stringResource(it.label)) },
            selected = options.titleAlignment,
            onSelect = { value -> set { it.copy(titleAlignment = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Smart_toy,
            title = stringResource(R.string.chat_header_show_model),
            checked = options.showModel,
            onCheckedChange = { value -> set { it.copy(showModel = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Face,
            title = stringResource(R.string.chat_header_show_agent),
            checked = options.showAgent,
            onCheckedChange = { value -> set { it.copy(showAgent = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Folder,
            title = stringResource(R.string.chat_header_show_project),
            checked = options.showProject,
            onCheckedChange = { value -> set { it.copy(showProject = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Visibility,
            title = stringResource(R.string.chat_header_show_avatar),
            checked = options.showAvatar,
            onCheckedChange = { value -> set { it.copy(showAvatar = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Arrow_back,
            title = stringResource(R.string.chat_header_show_back),
            checked = options.showBackButton,
            onCheckedChange = { value -> set { it.copy(showBackButton = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Menu,
            title = stringResource(R.string.chat_header_show_menu),
            checked = options.showMenuButton,
            onCheckedChange = { value -> set { it.copy(showMenuButton = value) } },
            shape = shape,
        )
    }
    card { shape ->
        SwitchCard(
            icon = MaterialSymbols.Rounded.Pie_chart,
            title = stringResource(R.string.chat_header_show_context),
            checked = options.showContext,
            onCheckedChange = { value -> set { it.copy(showContext = value) } },
            shape = shape,
        )
    }
}

/**
 * Custom prompt-template editor. The quick-action chips above the composer
 * (and their master switch) were removed at the user's request; the
 * templates themselves stay editable here.
 */
internal fun CardGroupScope.quickActionCards(
    chat: ChatSettings,
    update: ((ChatSettings) -> ChatSettings) -> Unit,
) {
    card { shape ->
        FieldsCard(shape) {
            Text(stringResource(R.string.prompt_templates_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.prompt_templates_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (chat.customPromptTemplates.isEmpty()) {
                Text(
                    stringResource(R.string.prompt_templates_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            chat.customPromptTemplates.forEachIndexed { index, template ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(template, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            update { current ->
                                current.copy(
                                    customPromptTemplates = current.customPromptTemplates
                                        .filterIndexed { i, _ -> i != index },
                                )
                            }
                        },
                        shapes = IconButtonDefaults.shapes(),
                     modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f),) {
                        Icon(
                            MaterialSymbols.Rounded.Delete,
                            contentDescription = stringResource(R.string.prompt_templates_remove),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            var draft by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(stringResource(R.string.prompt_templates_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 1,
                maxLines = 3,
            )
            Button(
                onClick = {
                    val template = draft.trim()
                    if (template.isNotEmpty()) {
                        update { current ->
                            if (template in current.customPromptTemplates) {
                                current
                            } else {
                                current.copy(
                                    customPromptTemplates = (current.customPromptTemplates + template)
                                        .take(MAX_TEMPLATES),
                                )
                            }
                        }
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier.fillMaxWidth().morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
            ) {
                Text(stringResource(R.string.prompt_templates_add))
            }
        }
    }
}

private const val MAX_TEMPLATES = 30

@get:StringRes
internal val ChatHeaderStyle.label: Int
    get() = when (this) {
        ChatHeaderStyle.COMPACT -> R.string.chat_header_compact
        ChatHeaderStyle.CLASSIC -> R.string.chat_header_classic
        ChatHeaderStyle.FLOATING -> R.string.chat_header_floating
        ChatHeaderStyle.CENTERED -> R.string.chat_header_centered
        ChatHeaderStyle.MINIMAL -> R.string.chat_header_minimal
        ChatHeaderStyle.LARGE -> R.string.chat_header_large
    }

@get:StringRes
private val HeaderBackground.label: Int
    get() = when (this) {
        HeaderBackground.FADE -> R.string.chat_header_background_fade
        HeaderBackground.BLUR_FADE -> R.string.chat_header_background_blur_fade
        HeaderBackground.SOLID -> R.string.chat_header_background_solid
        HeaderBackground.TRANSLUCENT -> R.string.chat_header_background_translucent
        HeaderBackground.TRANSPARENT -> R.string.chat_header_background_transparent
        HeaderBackground.ACCENT -> R.string.chat_header_background_accent
        HeaderBackground.GRADIENT -> R.string.chat_header_background_gradient
        HeaderBackground.INVERSE -> R.string.chat_header_background_inverse
    }

@get:StringRes
private val HeaderSize.label: Int
    get() = when (this) {
        HeaderSize.SMALL -> R.string.chat_header_size_small
        HeaderSize.MEDIUM -> R.string.chat_header_size_medium
        HeaderSize.LARGE -> R.string.chat_header_size_large
    }

@get:StringRes
private val HeaderShape.label: Int
    get() = when (this) {
        HeaderShape.ROUNDED -> R.string.chat_header_shape_rounded
        HeaderShape.PILL -> R.string.chat_header_shape_pill
        HeaderShape.SQUARE -> R.string.chat_header_shape_square
    }

@get:StringRes
private val HeaderTitleAlignment.label: Int
    get() = when (this) {
        HeaderTitleAlignment.START -> R.string.chat_header_align_start
        HeaderTitleAlignment.CENTER -> R.string.chat_header_align_center
    }
