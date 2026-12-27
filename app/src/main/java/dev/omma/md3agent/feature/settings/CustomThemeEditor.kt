package dev.omma.md3agent.feature.settings

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import dev.omma.md3agent.feature.chat.readableContentColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Check
import com.composables.icons.materialsymbols.rounded.Content_copy
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Edit
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.CustomTheme
import dev.omma.md3agent.data.settings.InterfaceSettings
import dev.omma.md3agent.data.settings.ThemeMode
import dev.omma.md3agent.data.settings.ThemePaletteStyle
import dev.omma.md3agent.ui.components.AppBottomSheet
import dev.omma.md3agent.ui.components.pressedScale
import dev.omma.md3agent.ui.theme.SeedColors
import java.util.UUID

/**
 * "My themes": saved custom themes (apply / edit / duplicate / delete) plus
 * the editor sheet used to create and rename them.
 */
@Composable
internal fun CustomThemesSection(
    ui: InterfaceSettings,
    onApply: (String) -> Unit,
    onSave: (CustomTheme, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    var editing by remember { mutableStateOf<CustomTheme?>(null) }
    var deleting by remember { mutableStateOf<CustomTheme?>(null) }
    val defaultName = stringResource(R.string.custom_theme_default_name, ui.customThemes.size + 1)
    val copyName = stringResource(R.string.custom_theme_copy_name)

    if (ui.customThemes.isEmpty()) {
        Text(
            stringResource(R.string.custom_theme_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
        )
    } else {
        CardGroup {
            ui.customThemes.forEach { theme ->
                card(theme.id) { shape ->
                    CustomThemeRow(
                        theme = theme,
                        active = theme.id == ui.activeCustomThemeId,
                        shape = shape,
                        onApply = { onApply(theme.id) },
                        onEdit = { editing = theme },
                        onDuplicate = {
                            onSave(
                                theme.copy(
                                    id = UUID.randomUUID().toString(),
                                    name = copyName.format(theme.name),
                                ),
                                false,
                            )
                        },
                        onDelete = { deleting = theme },
                    )
                }
            }
        }
    }

    val createInteractions = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            editing = CustomTheme(
                id = UUID.randomUUID().toString(),
                name = defaultName,
                seedArgb = argbOf(MaterialThemeSeedFallback),
            )
        },
        interactionSource = createInteractions,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).pressedScale(createInteractions, pressedScale = 0.94f),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(MaterialSymbols.Rounded.Add, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(stringResource(R.string.custom_theme_create), style = MaterialTheme.typography.titleMediumEmphasized)
        }
    }

    editing?.let { theme ->
        CustomThemeEditorSheet(
            initial = theme,
            isNew = ui.customThemes.none { it.id == theme.id },
            onDismiss = { editing = null },
            onSave = { saved, apply ->
                onSave(saved, apply)
                editing = null
            },
        )
    }

    deleting?.let { theme ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.custom_theme_delete_title)) },
            text = { Text(stringResource(R.string.custom_theme_delete_text, theme.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(theme.id)
                    deleting = null
                }, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun CustomThemeRow(
    theme: CustomTheme,
    active: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val seed = colorOfArgb(theme.seedArgb) ?: MaterialThemeSeedFallback
    val dark = when (theme.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = remember(theme.seedArgb, theme.style, dark) { SeedColors.scheme(theme.seedArgb, dark, theme.style) }
    Surface(
        onClick = onApply,
        shape = shape,
        color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.985f),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(seed, scheme.tertiaryContainer)))
                    .border(
                        width = if (active) 3.dp else 1.dp,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (active) {
                    Icon(
                        MaterialSymbols.Rounded.Check,
                        contentDescription = stringResource(R.string.custom_theme_active),
                        tint = readableContentColor(seed),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    theme.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.custom_theme_summary,
                        stringResource(theme.mode.labelRes()),
                        seed.toHexString(),
                        stringResource(theme.style.labelRes()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(MaterialSymbols.Rounded.Edit, contentDescription = stringResource(R.string.custom_theme_edit))
            }
            IconButton(onClick = onDuplicate, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(MaterialSymbols.Rounded.Content_copy, contentDescription = stringResource(R.string.custom_theme_duplicate))
            }
            IconButton(onClick = onDelete, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) {
                Icon(
                    MaterialSymbols.Rounded.Delete,
                    contentDescription = stringResource(R.string.common_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun CustomThemeEditorSheet(
    initial: CustomTheme,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (CustomTheme, Boolean) -> Unit,
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var seed by remember(initial.id) { mutableStateOf(colorOfArgb(initial.seedArgb) ?: MaterialThemeSeedFallback) }
    var mode by remember(initial.id) { mutableStateOf(initial.mode) }
    var style by remember(initial.id) { mutableStateOf(initial.style) }
    val systemDark = isSystemInDarkTheme()
    val previewDark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = remember(seed, previewDark, style) { SeedColors.scheme(seed, previewDark, style) }
    val trimmedName = name.trim()

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(if (isNew) R.string.custom_theme_create else R.string.custom_theme_edit),
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.custom_theme_name)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )

            ThemePreviewMock(scheme = scheme, seed = seed)

            Text(stringResource(R.string.custom_theme_seed), style = MaterialTheme.typography.titleMediumEmphasized)
            ColorPicker(color = seed, onColorChange = { seed = it })

            Text(stringResource(R.string.appearance_section_theme), style = MaterialTheme.typography.titleMediumEmphasized)
            SegmentedChoices(
                choices = listOf(
                    Choice(ThemeMode.SYSTEM, R.string.appearance_theme_system),
                    Choice(ThemeMode.LIGHT, R.string.appearance_theme_light),
                    Choice(ThemeMode.DARK, R.string.appearance_theme_dark),
                ),
                selected = mode,
                onSelect = { mode = it },
            )

            Text(stringResource(R.string.custom_theme_style), style = MaterialTheme.typography.titleMediumEmphasized)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemePaletteStyle.entries.forEach { entry ->
                    FilterChip(
                        selected = entry == style,
                        onClick = { style = entry },
                        label = { Text(stringResource(entry.labelRes())) },
                        leadingIcon = if (entry == style) {
                            { Icon(MaterialSymbols.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                     modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.common_cancel)) }
                TextButton(
                    enabled = trimmedName.isNotEmpty(),
                    onClick = { onSave(initial.copy(name = trimmedName, seedArgb = argbOf(seed), mode = mode, style = style), false) },
                 modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),) { Text(stringResource(R.string.settings_save)) }
                Button(
                    enabled = trimmedName.isNotEmpty(),
                    onClick = { onSave(initial.copy(name = trimmedName, seedArgb = argbOf(seed), mode = mode, style = style), true) },
                 modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),) { Text(stringResource(R.string.custom_theme_save_apply)) }
            }
        }
    }
}

/** Miniature of the app in the edited scheme: surface, bubbles and a button. */
@Composable
private fun ThemePreviewMock(scheme: androidx.compose.material3.ColorScheme, seed: Color) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = scheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(24.dp)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(seed))
                Box(
                    Modifier
                        .width(120.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(scheme.onSurface.copy(alpha = 0.75f)),
                )
            }
            Box(
                Modifier
                    .fillMaxWidth(0.72f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    stringResource(R.string.custom_theme_preview_incoming),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
            Box(
                Modifier
                    .align(Alignment.End)
                    .fillMaxWidth(0.62f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 6.dp, bottomStart = 18.dp))
                    .background(scheme.primaryContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    stringResource(R.string.custom_theme_preview_outgoing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onPrimaryContainer,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(scheme.primary)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        stringResource(R.string.custom_theme_preview_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onPrimary,
                    )
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(scheme.tertiaryContainer)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        stringResource(R.string.custom_theme_preview_chip),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onTertiaryContainer,
                    )
                }
            }
        }
    }
}

internal fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.appearance_theme_system
    ThemeMode.LIGHT -> R.string.appearance_theme_light
    ThemeMode.DARK -> R.string.appearance_theme_dark
}

internal fun ThemePaletteStyle.labelRes(): Int = when (this) {
    ThemePaletteStyle.TONAL_SPOT -> R.string.theme_style_tonal_spot
    ThemePaletteStyle.VIBRANT -> R.string.theme_style_vibrant
    ThemePaletteStyle.EXPRESSIVE -> R.string.theme_style_expressive
    ThemePaletteStyle.NEUTRAL -> R.string.theme_style_neutral
    ThemePaletteStyle.MONOCHROME -> R.string.theme_style_monochrome
}

private val MaterialThemeSeedFallback = Color(0xFF6750A4)
