package dev.omma.md3agent.feature.settings

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Check
import com.composables.icons.materialsymbols.rounded.Check_circle
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Download
import com.composables.icons.materialsymbols.rounded.Edit_note
import com.composables.icons.materialsymbols.rounded.Folder_open
import com.composables.icons.materialsymbols.rounded.Graphic_eq
import com.composables.icons.materialsymbols.rounded.Image
import com.composables.icons.materialsymbols.rounded.Info
import com.composables.icons.materialsymbols.rounded.Library_books
import com.composables.icons.materialsymbols.rounded.Open_in_new
import com.composables.icons.materialsymbols.rounded.Psychology
import com.composables.icons.materialsymbols.rounded.Push_pin
import com.composables.icons.materialsymbols.rounded.Refresh
import com.composables.icons.materialsymbols.rounded.Search
import com.composables.icons.materialsymbols.rounded.Tune
import com.composables.icons.materialsymbols.rounded.Visibility
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.JailbreakPreset
import dev.omma.md3agent.data.settings.ModelSelection
import dev.omma.md3agent.data.settings.PresetRepo
import dev.omma.md3agent.data.settings.PresetRepoClient
import dev.omma.md3agent.data.settings.PresetSource
import dev.omma.md3agent.data.settings.matchesQuery
import dev.omma.md3agent.feature.models.CapabilityFilter
import dev.omma.md3agent.llm.models.ModelInfo
import dev.omma.md3agent.ui.components.FormField
import dev.omma.md3agent.ui.components.ItemFadeSpec
import dev.omma.md3agent.ui.components.SearchField
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.components.appViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@Composable
fun JailbreaksScreen(onBack: () -> Unit, onEditPreset: (String?) -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val container = (LocalContext.current.applicationContext as App).container
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repoClient = remember(container) { PresetRepoClient(container.httpClients) }
    var query by rememberSaveable { mutableStateOf("") }
    // Stored as a name, not the enum itself, so restoring state saved by an
    // older build can never fail on a renamed/removed entry.
    var capabilityName by rememberSaveable { mutableStateOf<String?>(null) }
    val capability = CapabilityFilter.entries.firstOrNull { it.name == capabilityName }
    var matchModel by rememberSaveable { mutableStateOf(false) }
    var newSourceDraft by rememberSaveable { mutableStateOf("") }
    var busySources by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importingKey by remember { mutableStateOf<String?>(null) }
    var repoStatus by remember { mutableStateOf<String?>(null) }

    // Refreshes one source's cached index. Returns the entry count, or null
    // on failure (no network, bad URL, save error): the tab must never crash
    // because a repository is unreachable.
    suspend fun refreshSource(source: PresetSource): Int? {
        if (source.id in busySources) return null
        busySources = busySources + source.id
        val result = runCatching {
            val entries = repoClient.fetchIndex(source.url)
            container.settings.updateJailbreaks {
                it.updateSourceCache(source.id, entries, System.currentTimeMillis())
            }
            entries.size
        }
        busySources = busySources - source.id
        return result.getOrNull()
    }

    SettingsScaffold(stringResource(R.string.settings_jailbreaks), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        val selection = current.activeSelection
        val info = selection?.let { container.modelCatalog.info(it.providerId, it.modelId) } ?: ModelInfo("")
        val modelTags = info.modelTags(selection)
        val needle = query.trim()
        val searching = needle.isNotEmpty() || capability != null || matchModel
        val allPresets = current.jailbreaks.available()
        val globalPreset = current.jailbreaks.find(current.jailbreaks.globalPresetId)
        val presets = allPresets
            .filter { preset ->
                val matchesCapability = capability == null || preset.tags.contains(capability.name.lowercase())
                val matchesModel = !matchModel || modelTags.any { tag -> preset.tags.contains(tag) }
                preset.matchesQuery(needle) && matchesCapability && matchesModel
            }
            .sortedByDescending { preset -> modelTags.count { tag -> preset.tags.contains(tag) } }
        val sources = current.jailbreaks.sources()
        val allRemoteEntries = current.jailbreaks.remoteEntries()
        val repoEntries = allRemoteEntries.filter { it.matchesQuery(needle) }
        val builtIns = presets.filter { it.builtIn }.distinctBy { it.id }
        val custom = presets.filterNot { it.builtIn }.distinctBy { it.id }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = settingsPagePadding(padding),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "hero") {
                PresetLibraryHero(
                    globalName = globalPreset?.name,
                    libraryCount = allPresets.count { it.builtIn },
                    customCount = allPresets.count { !it.builtIn },
                    enabledSources = sources.count { it.enabled },
                    modelId = selection?.modelId,
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "credit") {
                val uriHandler = LocalUriHandler.current
                // Full-width card: credit text wraps over the whole width and
                // the link sits on its own line below it, so it can never be
                // squeezed into a narrow column and broken up letter by letter.
                // The whole card opens the fork.
                SettingCard(
                    icon = MaterialSymbols.Rounded.Info,
                    title = stringResource(R.string.jailbreaks_credit),
                    summary = "omEZZka/MD3-Agent",
                    summaryMaxLines = 1,
                    summaryColor = MaterialTheme.colorScheme.primary,
                    centerBadge = true,
                    modifier = Modifier.padding(top = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                    onClick = { uriHandler.openUri("https://github.com/omEZZka/MD3-Agent") },
                    trailing = {
                        Icon(
                            MaterialSymbols.Rounded.Open_in_new,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
            item(key = "search") {
                SearchField(
                    query,
                    { query = it },
                    stringResource(R.string.jailbreaks_search),
                    Modifier.padding(top = 12.dp, bottom = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "filters") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                ) {
                    FilterChip(
                        selected = matchModel,
                        onClick = { matchModel = !matchModel },
                        label = { Text(stringResource(R.string.jailbreaks_match_model)) },
                        leadingIcon = { Icon(MaterialSymbols.Rounded.Tune, contentDescription = null) },
                        modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                    )
                    CapabilityFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = capability == filter,
                            onClick = { capabilityName = if (capability == filter) null else filter.name },
                            label = { Text(stringResource(filter.label)) },
                            leadingIcon = { Icon(filter.icon, contentDescription = null) },
                            modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        )
                    }
                    if (needle.isNotEmpty()) {
                        AssistChip(
                            onClick = { query = "" },
                            label = { Text(stringResource(R.string.jailbreaks_found_count, presets.size + repoEntries.size)) },
                            leadingIcon = { Icon(MaterialSymbols.Rounded.Search, contentDescription = null) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        )
                    }
                }
            }
            if (builtIns.isNotEmpty() || !searching) {
                item(key = "header-built-in") {
                    PresetSectionHeader(
                        stringResource(R.string.jailbreaks_section_builtin),
                        builtIns.size,
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
            }
            itemsIndexed(builtIns, key = { _, preset -> "built-in:${preset.id}" }) { index, preset ->
                JailbreakCard(
                    preset = preset,
                    shape = segmentShape(index, builtIns.size),
                    badgeIndex = index,
                    recommended = modelTags.any { tag -> preset.tags.contains(tag) },
                    isGlobal = current.jailbreaks.isGlobal(preset.id),
                    onToggleGlobal = {
                        viewModel.updateJailbreaks {
                            it.applyGlobal(if (it.isGlobal(preset.id)) null else preset.id)
                        }
                    },
                    onClick = { onEditPreset(preset.id) },
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            if (custom.isNotEmpty() || !searching) {
                item(key = "header-custom") {
                    PresetSectionHeader(
                        stringResource(R.string.jailbreaks_section_custom),
                        custom.size,
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
            }
            itemsIndexed(custom, key = { _, preset -> "custom:${preset.id}" }) { index, preset ->
                JailbreakCard(
                    preset = preset,
                    shape = segmentShape(index, custom.size + 1),
                    badgeIndex = index + 1,
                    recommended = modelTags.any { tag -> preset.tags.contains(tag) },
                    isGlobal = current.jailbreaks.isGlobal(preset.id),
                    onToggleGlobal = {
                        viewModel.updateJailbreaks {
                            it.applyGlobal(if (it.isGlobal(preset.id)) null else preset.id)
                        }
                    },
                    onClick = { onEditPreset(preset.id) },
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "add") {
                SettingCard(
                    icon = MaterialSymbols.Rounded.Add,
                    title = stringResource(R.string.jailbreaks_add),
                    summary = stringResource(R.string.jailbreaks_add_hint),
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    shape = segmentShape(custom.size, custom.size + 1),
                    badgeContainer = MaterialTheme.colorScheme.secondaryContainer,
                    badgeContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    centerBadge = true,
                    onClick = { onEditPreset(null) },
                )
            }
            if (presets.isEmpty() && repoEntries.isEmpty()) {
                item(key = "empty") {
                    PresetEmptyState(
                        searching = searching,
                        onReset = {
                            query = ""
                            capabilityName = null
                            matchModel = false
                        },
                        modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
            }
            item(key = "header-repo") {
                PresetSectionHeader(
                    stringResource(R.string.jailbreaks_sources_section),
                    sources.size,
                    Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "repo-hint") {
                SectionCaption(stringResource(R.string.jailbreaks_repo_hint), Modifier.animateItem(fadeInSpec = ItemFadeSpec))
            }
            itemsIndexed(sources, key = { _, source -> "source:${source.id}" }) { index, source ->
                val busy = source.id in busySources
                SourceCard(
                    source = source,
                    busy = busy,
                    shape = segmentShape(index, sources.size),
                    onEnabledChange = { checked ->
                        viewModel.updateJailbreaks { it.setSourceEnabled(source.id, checked) }
                    },
                    onRefresh = {
                        if (busy) return@SourceCard
                        repoStatus = null
                        scope.launch {
                            val count = refreshSource(source)
                            repoStatus = if (count != null) {
                                context.getString(R.string.jailbreaks_repo_loaded, count)
                            } else {
                                context.getString(R.string.jailbreaks_repo_error)
                            }
                        }
                    },
                    onRemove = if (source.builtIn) {
                        null
                    } else {
                        {
                            viewModel.updateJailbreaks { it.removeSource(source.id) }
                            repoStatus = context.getString(R.string.jailbreaks_source_removed)
                        }
                    },
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "repo-refresh-all") {
                val enabledSources = sources.filter { it.enabled }
                FilledTonalButton(
                    onClick = {
                        repoStatus = null
                        scope.launch {
                            val results = enabledSources
                                .map { source -> async { refreshSource(source) } }
                                .awaitAll()
                            val ok = results.count { it != null }
                            repoStatus = if (ok == enabledSources.size) {
                                context.getString(R.string.jailbreaks_sources_refreshed, ok, enabledSources.size)
                            } else {
                                context.getString(R.string.jailbreaks_sources_refreshed_partial, ok, enabledSources.size)
                            }
                        }
                    },
                    enabled = enabledSources.isNotEmpty() && busySources.isEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        .animateItem(fadeInSpec = ItemFadeSpec)
                        .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    if (busySources.isNotEmpty()) {
                        CircularProgressIndicator(Modifier.padding(end = 8.dp).size(18.dp))
                    } else {
                        Icon(MaterialSymbols.Rounded.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(stringResource(R.string.jailbreaks_refresh_all))
                }
            }
            item(key = "repo-add") {
                val parsed = PresetRepo.parse(newSourceDraft)
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FormField(
                            value = newSourceDraft,
                            onValueChange = { newSourceDraft = it },
                            label = stringResource(R.string.jailbreaks_repo_url),
                            placeholder = "https://github.com/owner/repo",
                            supportingText = if (newSourceDraft.isNotBlank() && parsed == null) {
                                stringResource(R.string.jailbreaks_repo_url_invalid)
                            } else {
                                null
                            },
                            isError = newSourceDraft.isNotBlank() && parsed == null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                val draft = newSourceDraft.trim()
                                val source = current.jailbreaks.sourceFor(draft) ?: return@Button
                                val alreadyKnown = sources.any { it.id == source.id }
                                newSourceDraft = ""
                                repoStatus = null
                                scope.launch {
                                    // Save first, then refresh, so the fetched index
                                    // lands on the stored source instead of racing it.
                                    runCatching { container.settings.updateJailbreaks { it.addSource(draft) } }
                                    val count = refreshSource(source.copy(enabled = true))
                                    repoStatus = when {
                                        count != null && alreadyKnown ->
                                            context.getString(R.string.jailbreaks_source_added_known, count)
                                        count != null ->
                                            context.getString(R.string.jailbreaks_source_added, count)
                                        alreadyKnown ->
                                            context.getString(R.string.jailbreaks_source_known_failed)
                                        else ->
                                            context.getString(R.string.jailbreaks_source_added_failed)
                                    }
                                }
                            },
                            enabled = parsed != null,
                            modifier = Modifier.fillMaxWidth()
                                .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        ) {
                            Icon(MaterialSymbols.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(stringResource(R.string.jailbreaks_add_source))
                        }
                    }
                }
            }
            repoStatus?.let { status ->
                item(key = "repo-status") {
                    StatusCard(status, Modifier.padding(top = 8.dp).animateItem(fadeInSpec = ItemFadeSpec))
                }
            }
            when {
                sources.none { it.enabled } -> item(key = "repo-none-enabled") {
                    SectionCaption(
                        stringResource(R.string.jailbreaks_sources_none_enabled),
                        Modifier.padding(top = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
                allRemoteEntries.isEmpty() -> item(key = "repo-empty") {
                    SectionCaption(
                        stringResource(R.string.jailbreaks_repo_empty),
                        Modifier.padding(top = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
                // When local presets are empty too, the empty state above
                // already says it (with the reset button); don't repeat it.
                repoEntries.isEmpty() -> if (presets.isNotEmpty()) item(key = "repo-no-match") {
                    SectionCaption(
                        stringResource(R.string.jailbreaks_empty),
                        Modifier.padding(top = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
                else -> item(key = "repo-entries-count") {
                    PresetSectionHeader(
                        stringResource(R.string.jailbreaks_repo_entries_count, repoEntries.size),
                        null,
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
            }
            itemsIndexed(repoEntries, key = { _, entry -> "repo:${entry.source.id}:${entry.ref.path}" }) { index, entry ->
                val entryKey = "${entry.source.id}:${entry.ref.path}"
                val imported = current.jailbreaks.isImported(entry.source, entry.ref)
                SettingCard(
                    icon = if (imported) MaterialSymbols.Rounded.Check_circle else MaterialSymbols.Rounded.Download,
                    title = entry.ref.name,
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    summary = listOf(entry.source.displayName, entry.ref.provider, entry.ref.path)
                        .filter { it.isNotBlank() }.distinct().joinToString(" / "),
                    summaryMaxLines = 2,
                    centerBadge = true,
                    shape = segmentShape(index, repoEntries.size),
                    badgeContainer = MaterialTheme.colorScheme.tertiaryContainer,
                    badgeContent = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = {
                        if (importingKey != null) return@SettingCard
                        importingKey = entryKey
                        repoStatus = null
                        scope.launch {
                            var importedId: String? = null
                            val result = runCatching {
                                val markdown = repoClient.fetchPrompt(entry.source.url, entry.ref)
                                container.settings.updateJailbreaks { stored ->
                                    stored.importRemote(entry.source, entry.ref, markdown)
                                        .also { importedId = it.remotePresetId(entry.source, entry.ref) }
                                }
                            }
                            importingKey = null
                            result.onSuccess {
                                repoStatus = context.getString(R.string.jailbreaks_repo_imported, entry.ref.name)
                                importedId?.let(onEditPreset)
                            }.onFailure {
                                repoStatus = context.getString(R.string.jailbreaks_repo_error)
                            }
                        }
                    },
                    trailing = {
                        if (importingKey == entryKey) {
                            CircularProgressIndicator(Modifier.size(20.dp))
                        }
                    },
                    below = {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TagPill(entry.source.displayName)
                            if (entry.ref.provider.isNotBlank() && entry.ref.provider != entry.source.displayName) {
                                TagPill(entry.ref.provider)
                            }
                            if (imported) {
                                TagPill(
                                    stringResource(R.string.jailbreaks_repo_imported_mark),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    icon = MaterialSymbols.Rounded.Check,
                                )
                            } else {
                                TagPill(stringResource(R.string.jailbreaks_tap_to_import))
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PresetLibraryHero(
    globalName: String?,
    libraryCount: Int,
    customCount: Int,
    enabledSources: Int,
    modelId: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ShapeBadge(
                MaterialSymbols.Rounded.Library_books,
                size = 52.dp,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (globalName != null) {
                        stringResource(R.string.jailbreaks_hero_global, globalName)
                    } else {
                        stringResource(R.string.jailbreaks_hero_no_global)
                    },
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.jailbreaks_hero_counts, libraryCount, customCount, enabledSources),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                )
                Text(
                    stringResource(
                        R.string.jailbreaks_hint,
                        modelId ?: stringResource(R.string.jailbreaks_no_model),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun PresetSectionHeader(text: String, count: Int?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            TagPill(
                count.toString(),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun TagPill(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    icon: ImageVector? = null,
) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PresetEmptyState(searching: Boolean, onReset: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShapeBadge(
                MaterialSymbols.Rounded.Search,
                size = 56.dp,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                stringResource(R.string.jailbreaks_empty),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            Text(
                stringResource(R.string.jailbreaks_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (searching) {
                FilledTonalButton(
                    onClick = onReset,
                    modifier = Modifier.padding(top = 4.dp)
                        .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.jailbreaks_reset_filters)) }
            }
        }
    }
}

@Composable
private fun StatusCard(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(MaterialSymbols.Rounded.Info, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SourceCard(
    source: PresetSource,
    busy: Boolean,
    shape: Shape,
    onEnabledChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val status = when {
        !source.enabled -> stringResource(R.string.jailbreaks_source_disabled)
        source.cache.isEmpty() -> stringResource(R.string.jailbreaks_source_not_loaded)
        else -> stringResource(R.string.jailbreaks_source_count, source.cache.size)
    }
    val updated = remember(source.cacheAt) {
        if (source.cacheAt > 0) {
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(source.cacheAt))
        } else {
            null
        }
    }
    SettingCard(
        icon = MaterialSymbols.Rounded.Folder_open,
        title = source.displayName,
        modifier = modifier,
        summary = "${source.url}\n$status",
        summaryMaxLines = 3,
        centerBadge = true,
        shape = shape,
        badgeContainer = if (source.enabled) colors.tertiaryContainer else colors.surfaceContainerHighest,
        badgeContent = if (source.enabled) colors.onTertiaryContainer else colors.onSurfaceVariant,
        trailing = {
            Switch(
                checked = source.enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
            )
        },
        below = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TagPill(
                    stringResource(if (source.enabled) R.string.jailbreaks_source_on else R.string.jailbreaks_source_off),
                    containerColor = if (source.enabled) colors.primaryContainer else colors.surfaceContainerHighest,
                    contentColor = if (source.enabled) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    icon = if (source.enabled) MaterialSymbols.Rounded.Check else null,
                )
                if (source.builtIn) {
                    TagPill(
                        stringResource(R.string.jailbreaks_source_builtin),
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    )
                }
                if (updated != null) {
                    TagPill(stringResource(R.string.jailbreaks_source_updated, updated))
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !busy,
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.padding(end = 8.dp).size(18.dp))
                    } else {
                        Icon(MaterialSymbols.Rounded.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(stringResource(R.string.jailbreaks_repo_refresh))
                }
                if (onRemove != null) {
                    TextButton(
                        onClick = onRemove,
                        enabled = !busy,
                        modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                    ) {
                        Icon(
                            MaterialSymbols.Rounded.Delete,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(stringResource(R.string.common_delete), color = colors.error)
                    }
                }
            }
        },
    )
}

@Composable
private fun JailbreakCard(
    preset: JailbreakPreset,
    shape: Shape,
    badgeIndex: Int,
    recommended: Boolean,
    isGlobal: Boolean,
    onToggleGlobal: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val (badgeContainer, badgeContent) = when (badgeIndex % 3) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    SettingCard(
        icon = preset.icon(),
        title = preset.name,
        modifier = modifier,
        summary = preset.description.ifBlank { preset.prompt.take(120) }
            .replace("•", "").replace("·", ",").trim(),
        summaryMaxLines = 2,
        centerBadge = true,
        shape = shape,
        selected = isGlobal,
        badgeContainer = badgeContainer,
        badgeContent = badgeContent,
        onClick = onClick,
        trailing = {
            // Pin = "apply always", toggled right from the library; the
            // labelled switch in the editor does exactly the same thing.
            if (isGlobal) {
                FilledTonalIconButton(
                    onClick = onToggleGlobal,
                    modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    Icon(
                        MaterialSymbols.Rounded.Push_pin,
                        contentDescription = stringResource(R.string.jailbreaks_apply_always),
                    )
                }
            } else {
                IconButton(
                    onClick = onToggleGlobal,
                    modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    Icon(
                        MaterialSymbols.Rounded.Push_pin,
                        contentDescription = stringResource(R.string.jailbreaks_apply_always),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        },
        below = {
            val tags = preset.tags.filterNot { it == "general" }.take(3)
            if (recommended || isGlobal || tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isGlobal) {
                        TagPill(
                            stringResource(R.string.jailbreaks_applied_always),
                            containerColor = colors.tertiaryContainer,
                            contentColor = colors.onTertiaryContainer,
                            icon = MaterialSymbols.Rounded.Push_pin,
                        )
                    }
                    if (recommended) {
                        TagPill(
                            stringResource(R.string.jailbreaks_recommended),
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            icon = MaterialSymbols.Rounded.Check,
                        )
                    }
                    tags.forEach { tag -> TagPill(tag) }
                }
            }
        },
    )
}

private fun JailbreakPreset.icon(): ImageVector = when {
    "vision" in tags -> MaterialSymbols.Rounded.Visibility
    "images" in tags -> MaterialSymbols.Rounded.Image
    "reasoning" in tags -> MaterialSymbols.Rounded.Psychology
    !builtIn -> MaterialSymbols.Rounded.Edit_note
    else -> MaterialSymbols.Rounded.Auto_awesome
}

@Composable
fun JailbreakEditorScreen(presetId: String?, onDone: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val container = (LocalContext.current.applicationContext as App).container
    val scope = rememberCoroutineScope()
    var loaded by remember(presetId) { mutableStateOf(false) }
    var saving by remember(presetId) { mutableStateOf(false) }
    var saveError by remember(presetId) { mutableStateOf(false) }
    var draft by remember(presetId) {
        mutableStateOf(
            JailbreakPreset(
                id = UUID.randomUUID().toString(),
                name = "",
                prompt = "",
            ),
        )
    }
    LaunchedEffect(settings, presetId) {
        if (!loaded && settings != null) {
            settings!!.jailbreaks.find(presetId)?.let { draft = it }
            loaded = true
        }
    }
    val existing = settings?.jailbreaks?.find(presetId)
    val isGlobal = settings?.jailbreaks?.isGlobal(draft.id) == true
    // Long prompts start hidden behind a spoiler so the editor opens on
    // name/description/actions instead of a wall of text.
    var promptHidden by remember(presetId) { mutableStateOf<Boolean?>(null) }
    val hidePrompt = promptHidden ?: (draft.prompt.length > PROMPT_SPOILER_CHARS)

    fun toggleGlobal(checked: Boolean) {
        val id = draft.id
        scope.launch {
            runCatching {
                container.settings.updateJailbreaks { current ->
                    // Save first so a brand-new preset can be global too.
                    val saved = if (draft.name.isNotBlank() && draft.prompt.isNotBlank()) {
                        current.upsert(draft.copy(name = draft.name.trim()))
                    } else {
                        current
                    }
                    saved.applyGlobal(if (checked) id else null)
                }
            }
        }
    }

    SettingsScaffold(stringResource(if (presetId == null) R.string.jailbreaks_add else R.string.jailbreaks_edit), onDone) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = settingsPagePadding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loaded && presetId != null && existing == null) {
                item(key = "missing") { StatusCard(stringResource(R.string.jailbreaks_missing)) }
            }
            item(key = "name") {
                FormField(
                    value = draft.name,
                    onValueChange = { draft = draft.copy(name = it) },
                    label = stringResource(R.string.jailbreaks_name),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "description") {
                FormField(
                    value = draft.description,
                    onValueChange = { draft = draft.copy(description = it) },
                    label = stringResource(R.string.jailbreaks_description),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "prompt-toggle") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.jailbreaks_prompt),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    TagPill(stringResource(R.string.jailbreaks_prompt_chars, draft.prompt.length))
                    Box(Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = { promptHidden = !hidePrompt },
                        modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                    ) {
                        Text(stringResource(if (hidePrompt) R.string.jailbreaks_prompt_show else R.string.jailbreaks_prompt_hide))
                    }
                }
            }
            if (!hidePrompt) {
                item(key = "prompt") {
                    FormField(
                        value = draft.prompt,
                        onValueChange = { draft = draft.copy(prompt = it) },
                        label = stringResource(R.string.jailbreaks_prompt),
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
                    )
                }
            }
            item(key = "global") {
                SettingCard(
                    icon = MaterialSymbols.Rounded.Push_pin,
                    title = stringResource(R.string.jailbreaks_apply_always),
                    summary = stringResource(R.string.jailbreaks_apply_always_hint),
                    shape = MaterialTheme.shapes.extraLarge,
                    selected = isGlobal,
                    centerBadge = true,
                    badgeContainer = MaterialTheme.colorScheme.tertiaryContainer,
                    badgeContent = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { toggleGlobal(!isGlobal) },
                    trailing = {
                        Switch(
                            checked = isGlobal,
                            onCheckedChange = { checked -> toggleGlobal(checked) },
                            modifier = Modifier.morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        )
                    },
                )
            }
            item(key = "tags") {
                FormField(
                    value = draft.tags.joinToString(", "),
                    onValueChange = { text ->
                        draft = draft.copy(tags = text.split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet())
                    },
                    label = stringResource(R.string.jailbreaks_tags),
                    supportingText = stringResource(R.string.jailbreaks_tags_hint),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (saveError) {
                item(key = "save-error") {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.jailbreaks_save_error),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            }
            item(key = "save") {
                Button(
                    onClick = {
                        if (saving) return@Button
                        saving = true
                        saveError = false
                        val toSave = draft.copy(name = draft.name.trim())
                        // Write through the repository and only leave after it
                        // lands: launching in the (about to be cleared) screen
                        // ViewModel and popping immediately could drop the save,
                        // and an uncaught DataStore failure crashed the app.
                        scope.launch {
                            runCatching { container.settings.updateJailbreaks { it.upsert(toSave) } }
                                .onSuccess { onDone() }
                                .onFailure {
                                    saving = false
                                    saveError = true
                                }
                        }
                    },
                    enabled = !saving && loaded && draft.name.isNotBlank() && draft.prompt.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.padding(end = 8.dp).size(18.dp))
                    }
                    Text(stringResource(R.string.settings_save))
                }
            }
            if (existing != null) {
                item(key = "duplicate-delete") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                draft = draft.copy(id = UUID.randomUUID().toString(), name = draft.name + " copy", builtIn = false)
                                promptHidden = true
                            },
                            modifier = Modifier.weight(1f)
                                .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        ) { Text(stringResource(R.string.jailbreaks_duplicate)) }
                        OutlinedButton(
                            onClick = {
                                if (saving) return@OutlinedButton
                                saving = true
                                saveError = false
                                val id = draft.id
                                scope.launch {
                                    runCatching { container.settings.updateJailbreaks { it.remove(id) } }
                                        .onSuccess { onDone() }
                                        .onFailure {
                                            saving = false
                                            saveError = true
                                        }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.weight(1f)
                                .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        ) {
                            Icon(
                                MaterialSymbols.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Text(stringResource(R.string.jailbreaks_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

private fun ModelInfo.modelTags(selection: ModelSelection?): Set<String> = buildSet {
    val traits = traits
    if (traits.reasoning) add("reasoning")
    if (traits.vision) add("vision")
    if (traits.generatesImages) add("images")
    family?.let {
        add(it.name.lowercase())
        add(it.displayName.lowercase())
        add(it.vendor.name.lowercase())
        add(it.vendor.displayName.lowercase())
    }
    selection?.modelId?.lowercase()?.let(::add)
}

private val CapabilityFilter.label: Int
    get() = when (this) {
        CapabilityFilter.VISION -> R.string.model_filter_vision
        CapabilityFilter.REASONING -> R.string.model_filter_reasoning
        CapabilityFilter.IMAGES -> R.string.model_filter_images
    }

private val CapabilityFilter.icon: ImageVector
    get() = when (this) {
        CapabilityFilter.VISION -> MaterialSymbols.Rounded.Visibility
        CapabilityFilter.REASONING -> MaterialSymbols.Rounded.Graphic_eq
        CapabilityFilter.IMAGES -> MaterialSymbols.Rounded.Image
    }

private const val PROMPT_SPOILER_CHARS = 600
