package dev.omma.md3agent.feature.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Hub
import com.composables.icons.materialsymbols.roundedfilled.Check_circle
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.AppSettings
import dev.omma.md3agent.ui.components.ItemFadeSpec
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.pressedScale
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.components.groupedListColors

@Composable
fun ModelsScreen(onBack: () -> Unit, onEditProvider: (providerId: String?) -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    SettingsScaffold(stringResource(R.string.settings_models), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "providers-header") {
                SectionHeader(
                    stringResource(R.string.settings_section_providers),
                    Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            providerItems(current, onEditProvider)
            // Provider limits section removed from the UI at the user's request
            // (ProviderLimits.kt stays, unreachable).
        }
    }
}

private fun LazyListScope.providerItems(settings: AppSettings, onEditProvider: (String?) -> Unit) {
    val count = settings.providers.size + 1
    itemsIndexed(settings.providers, key = { _, provider -> provider.id }) { index, provider ->
        val isActive = settings.activeSelection?.providerId == provider.id
        val remembered = settings.rememberedModels[provider.id]?.modelId
        val interactions = remember { MutableInteractionSource() }
        SegmentedListItem(
            onClick = { onEditProvider(provider.id) },
            interactionSource = interactions,
            modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec).pressedScale(interactions, pressedScale = 0.985f),
            shapes = ListItemDefaults.segmentedShapes(index, count),
            colors = groupedListColors(),
            leadingContent = { ShapeBadge(MaterialSymbols.Rounded.Hub) },
            supportingContent = {
                Text(
                    remembered ?: provider.baseUrl,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingContent = if (isActive) {
                { Icon(MaterialSymbols.RoundedFilled.Check_circle, contentDescription = stringResource(R.string.settings_provider_active), tint = MaterialTheme.colorScheme.primary) }
            } else {
                null
            },
        ) { Text(provider.name, style = MaterialTheme.typography.titleMediumEmphasized) }
    }
    item(key = "add-provider") {
        val interactions = remember { MutableInteractionSource() }
        SegmentedListItem(
            onClick = { onEditProvider(null) },
            interactionSource = interactions,
            modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec).pressedScale(interactions, pressedScale = 0.985f),
            shapes = ListItemDefaults.segmentedShapes(count - 1, count),
            colors = groupedListColors(),
            leadingContent = {
                ShapeBadge(
                    MaterialSymbols.Rounded.Add,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            },
        ) { Text(stringResource(R.string.settings_add_provider), style = MaterialTheme.typography.titleMediumEmphasized) }
    }
}
