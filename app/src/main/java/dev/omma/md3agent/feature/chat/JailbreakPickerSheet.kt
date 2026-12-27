package dev.omma.md3agent.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Edit_note
import com.composables.icons.materialsymbols.rounded.Image
import com.composables.icons.materialsymbols.rounded.Psychology
import com.composables.icons.materialsymbols.rounded.Restore_from_trash
import com.composables.icons.materialsymbols.rounded.Visibility
import com.composables.icons.materialsymbols.roundedfilled.Check_circle
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.JailbreakPreset
import dev.omma.md3agent.data.settings.matchesQuery
import dev.omma.md3agent.ui.components.AppBottomSheet
import dev.omma.md3agent.ui.components.SearchField
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.haptics.clickHaptics

@Composable
internal fun JailbreakPickerSheet(
    presets: List<JailbreakPreset>,
    selectedId: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = presets.distinctBy { it.id }.filter { it.matchesQuery(query.trim()) }
    AppBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.clickHaptics()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "hint") {
                SectionHeader(stringResource(R.string.chat_jailbreak_session), topPadding = 8.dp)
                Text(
                    stringResource(R.string.jailbreak_picker_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
                )
            }
            item(key = "search") {
                SearchField(
                    query,
                    { query = it },
                    stringResource(R.string.jailbreaks_search),
                    Modifier.padding(bottom = 8.dp),
                )
            }
            item(key = "reset") {
                SegmentedListItem(
                    onClick = { onPick(null); onDismiss() },
                    selected = selectedId == null,
                    shapes = ListItemDefaults.segmentedShapes(0, visible.size + 1),
                    colors = ListItemDefaults.segmentedColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    leadingContent = {
                        ShapeBadge(
                            MaterialSymbols.Rounded.Restore_from_trash,
                            containerColor = if (selectedId == null) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (selectedId == null) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    trailingContent = if (selectedId == null) {
                        { Icon(MaterialSymbols.RoundedFilled.Check_circle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                ) { Text(stringResource(R.string.jailbreak_reset), style = MaterialTheme.typography.titleMediumEmphasized) }
            }
            if (visible.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.jailbreaks_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                    )
                    Text(
                        stringResource(R.string.jailbreaks_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            itemsIndexed(visible, key = { _, preset -> preset.id }) { index, preset ->
                val selected = preset.id == selectedId
                SegmentedListItem(
                    onClick = { onPick(preset.id); onDismiss() },
                    selected = selected,
                    shapes = ListItemDefaults.segmentedShapes(index + 1, visible.size + 1),
                    colors = ListItemDefaults.segmentedColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    leadingContent = {
                        ShapeBadge(
                            preset.pickerIcon(),
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    supportingContent = {
                        Text(
                            preset.description.ifBlank { preset.tags.joinToString(", ") },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = if (selected) {
                        { Icon(MaterialSymbols.RoundedFilled.Check_circle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                ) { Text(preset.name, style = MaterialTheme.typography.titleMediumEmphasized) }
            }
            item(key = "bottom-spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun JailbreakPreset.pickerIcon() = when {
    "vision" in tags -> MaterialSymbols.Rounded.Visibility
    "images" in tags -> MaterialSymbols.Rounded.Image
    "reasoning" in tags -> MaterialSymbols.Rounded.Psychology
    !builtIn -> MaterialSymbols.Rounded.Edit_note
    else -> MaterialSymbols.Rounded.Auto_awesome
}
