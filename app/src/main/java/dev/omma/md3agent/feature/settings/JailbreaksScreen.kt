package dev.omma.md3agent.feature.settings

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Download
import com.composables.icons.materialsymbols.rounded.Folder_open
import com.composables.icons.materialsymbols.rounded.Graphic_eq
import com.composables.icons.materialsymbols.rounded.Image
import com.composables.icons.materialsymbols.rounded.Refresh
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
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.appViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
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
        val presets = current.jailbreaks.available()
            .filter { preset ->
                val matchesCapability = capability == null || preset.tags.contains(capability.name.lowercase())
                val matchesModel = !matchModel || modelTags.any { tag -> preset.tags.contains(tag) }
                preset.matchesQuery(needle) && matchesCapability && matchesModel
            }
            .sortedByDescending { preset -> modelTags.count { tag -> preset.tags.contains(tag) } }
        val sources = current.jailbreaks.sources()
        val allRemoteEntries = current.jailbreaks.remoteEntries()
        val repoEntries = allRemoteEntries.filter { it.matchesQuery(needle) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = settingsPagePadding(padding),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "search") {
                SearchField(
                    query,
                    { query = it },
                    stringResource(R.string.jailbreaks_search),
                    Modifier.padding(vertical = 8.dp).animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "filters") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                ) {
                    FilterChip(
                        selected = matchModel,
                        onClick = { matchModel = !matchModel },
                        label = { Text(stringResource(R.string.jailbreaks_match_model)) },
                        leadingIcon = { Icon(MaterialSymbols.Rounded.Tune, contentDescription = null) },
                     modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),)
                    CapabilityFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = capability == filter,
                            onClick = { capabilityName = if (capability == filter) null else filter.name },
                            label = { Text(stringResource(filter.label)) },
                            leadingIcon = { Icon(filter.icon, contentDescription = null) },
                         modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),)
                    }
                }
            }
            item(key = "hint") {
                SectionCaption(
                    stringResource(R.string.jailbreaks_hint, selection?.modelId ?: stringResource(R.string.jailbreaks_no_model)),
                    Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            if (needle.isNotEmpty()) {
                item(key = "search-count") {
                    SectionCaption(
                        "Найдено: ${presets.size + repoEntries.size}",
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
            }
            val builtIns = presets.filter { it.builtIn }.distinctBy { it.id }
            if (builtIns.isNotEmpty() || !searching) {
                item(key = "header-built-in") {
                    SectionHeader(
                        stringResource(R.string.jailbreaks_section_builtin),
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                        topPadding = 8.dp,
                    )
                }
            }
            itemsIndexed(builtIns, key = { _, preset -> "built-in:${preset.id}" }) { index, preset ->
                JailbreakCard(
                    preset = preset,
                    shape = segmentShape(index, builtIns.size),
                    recommended = modelTags.any { tag -> preset.tags.contains(tag) },
                    onClick = { onEditPreset(preset.id) },
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            val custom = presets.filterNot { it.builtIn }.distinctBy { it.id }
            if (custom.isNotEmpty() || !searching) {
                item(key = "header-custom") {
                    SectionHeader(
                        stringResource(R.string.jailbreaks_section_custom),
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
            }
            itemsIndexed(custom, key = { _, preset -> "custom:${preset.id}" }) { index, preset ->
                JailbreakCard(
                    preset = preset,
                    shape = segmentShape(index, custom.size + 1),
                    recommended = modelTags.any { tag -> preset.tags.contains(tag) },
                    onClick = { onEditPreset(preset.id) },
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "add") {
                SettingCard(
                    icon = MaterialSymbols.Rounded.Add,
                    title = stringResource(R.string.jailbreaks_add),
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    shape = segmentShape(custom.size, custom.size + 1),
                    badgeContainer = MaterialTheme.colorScheme.surfaceContainerHighest,
                    badgeContent = MaterialTheme.colorScheme.onSurface,
                    onClick = { onEditPreset(null) },
                )
            }
            if (presets.isEmpty() && repoEntries.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.animateItem(fadeInSpec = ItemFadeSpec)) {
                        SectionCaption(stringResource(R.string.jailbreaks_empty))
                        if (searching) {
                            TextButton(
                                onClick = {
                                    query = ""
                                    capabilityName = null
                                    matchModel = false
                                },
                                modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                            ) { Text("Сбросить поиск и фильтры") }
                        }
                    }
                }
            }
            item(key = "header-repo") {
                SectionHeader(
                    "Источники пресетов",
                    Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "repo-hint") {
                SectionCaption(stringResource(R.string.jailbreaks_repo_hint), Modifier.animateItem(fadeInSpec = ItemFadeSpec))
            }
            itemsIndexed(sources, key = { _, source -> "source:${source.id}" }) { index, source ->
                val busy = source.id in busySources
                SettingCard(
                    icon = MaterialSymbols.Rounded.Folder_open,
                    title = source.displayName + if (source.builtIn) " · встроенный" else "",
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    summary = listOf(
                        source.url,
                        when {
                            !source.enabled -> "Выключен — пресеты из него не показываются"
                            source.cache.isEmpty() -> "Список пресетов не загружен"
                            else -> "Пресетов в списке: ${source.cache.size}"
                        },
                    ).joinToString("\n"),
                    summaryMaxLines = 3,
                    centerBadge = true,
                    shape = segmentShape(index, sources.size),
                    trailing = {
                        Switch(
                            checked = source.enabled,
                            onCheckedChange = { checked ->
                                viewModel.updateJailbreaks { it.setSourceEnabled(source.id, checked) }
                            },
                            modifier = Modifier.morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                        )
                    },
                    below = {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    if (busy) return@TextButton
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
                            if (!source.builtIn) {
                                TextButton(
                                    onClick = {
                                        viewModel.updateJailbreaks { it.removeSource(source.id) }
                                        repoStatus = "Источник удалён. Уже импортированные из него пресеты остались в «Ваших промптах»."
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                                ) {
                                    Icon(MaterialSymbols.Rounded.Delete, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    },
                )
            }
            item(key = "repo-refresh-all") {
                val enabledSources = sources.filter { it.enabled }
                TextButton(
                    onClick = {
                        repoStatus = null
                        scope.launch {
                            val results = enabledSources
                                .map { source -> async { refreshSource(source) } }
                                .awaitAll()
                            val ok = results.count { it != null }
                            repoStatus = "Обновлено источников: $ok из ${enabledSources.size}" +
                                if (ok < enabledSources.size) ". Остальные не удалось — проверьте соединение." else ""
                        }
                    },
                    enabled = enabledSources.isNotEmpty() && busySources.isEmpty(),
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec)
                        .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    Icon(MaterialSymbols.Rounded.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Обновить все включённые")
                }
            }
            item(key = "repo-add-url") {
                val parsed = PresetRepo.parse(newSourceDraft)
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
                    modifier = Modifier.fillMaxWidth().animateItem(fadeInSpec = ItemFadeSpec),
                )
            }
            item(key = "repo-add") {
                TextButton(
                    onClick = {
                        val draft = newSourceDraft.trim()
                        val source = current.jailbreaks.sourceFor(draft) ?: return@TextButton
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
                                    "Этот источник уже был добавлен, я его включил и обновил. Пресетов в списке: $count"
                                count != null -> "Источник добавлен. Пресетов в списке: $count"
                                alreadyKnown ->
                                    "Этот источник уже был добавлен и включён, но обновить список не удалось."
                                else ->
                                    "Источник добавлен, но загрузить список не удалось. Проверьте соединение и нажмите обновление у источника."
                            }
                        }
                    },
                    enabled = PresetRepo.parse(newSourceDraft) != null,
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec)
                        .morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) {
                    Icon(MaterialSymbols.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Добавить источник")
                }
            }
            repoStatus?.let { status ->
                item(key = "repo-status") { SectionCaption(status, Modifier.animateItem(fadeInSpec = ItemFadeSpec)) }
            }
            when {
                sources.none { it.enabled } -> item(key = "repo-none-enabled") {
                    SectionCaption(
                        "Все источники выключены. Включите хотя бы один, чтобы видеть пресеты из репозиториев.",
                        Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    )
                }
                allRemoteEntries.isEmpty() -> item(key = "repo-empty") {
                    SectionCaption(stringResource(R.string.jailbreaks_repo_empty), Modifier.animateItem(fadeInSpec = ItemFadeSpec))
                }
                // When local presets are empty too, the empty state above
                // already says it (with the reset button); don't repeat it.
                repoEntries.isEmpty() -> if (presets.isNotEmpty()) item(key = "repo-no-match") {
                    SectionCaption(stringResource(R.string.jailbreaks_empty), Modifier.animateItem(fadeInSpec = ItemFadeSpec))
                }
                else -> item(key = "repo-entries-count") {
                    SectionCaption("Пресеты из источников: ${repoEntries.size}", Modifier.animateItem(fadeInSpec = ItemFadeSpec))
                }
            }
            itemsIndexed(repoEntries, key = { _, entry -> "repo:${entry.source.id}:${entry.ref.path}" }) { index, entry ->
                val entryKey = "${entry.source.id}:${entry.ref.path}"
                val imported = current.jailbreaks.isImported(entry.source, entry.ref)
                SettingCard(
                    icon = MaterialSymbols.Rounded.Download,
                    title = entry.ref.name,
                    modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
                    summary = listOf(entry.source.displayName, entry.ref.provider, entry.ref.path)
                        .filter { it.isNotBlank() }.distinct().joinToString(" / "),
                    summaryMaxLines = 2,
                    centerBadge = true,
                    shape = segmentShape(index, repoEntries.size),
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
                        when {
                            importingKey == entryKey -> CircularProgressIndicator(Modifier.size(18.dp))
                            imported -> Text(
                                stringResource(R.string.jailbreaks_repo_imported_mark),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun JailbreakCard(
    preset: JailbreakPreset,
    shape: Shape,
    recommended: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingCard(
        icon = MaterialSymbols.Rounded.Auto_awesome,
        title = preset.name,
        modifier = modifier,
        summary = preset.description.ifBlank { preset.prompt.take(120) }
            .replace("•", "").replace("·", ",").trim(),
        summaryMaxLines = 2,
        centerBadge = true,
        shape = shape,
        onClick = onClick,
        trailing = if (recommended) {
            {
                Text(
                    stringResource(R.string.jailbreaks_recommended),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
    )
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

    SettingsScaffold(stringResource(if (presetId == null) R.string.jailbreaks_add else R.string.jailbreaks_edit), onDone) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = settingsPagePadding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loaded && presetId != null && existing == null) {
                item(key = "missing") { SectionCaption(stringResource(R.string.jailbreaks_missing)) }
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
                        stringResource(R.string.jailbreaks_prompt) + " · " + draft.prompt.length,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { promptHidden = !hidePrompt }, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) {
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(stringResource(R.string.jailbreaks_apply_always), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.jailbreaks_apply_always_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = isGlobal,
                        onCheckedChange = { checked ->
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
                        },
                     modifier = Modifier.morphPress(restRadius = 16.dp, pressedRadius = 4.dp, pressedScale = 0.92f),)
                }
            }
            if (existing != null) {
                item(key = "duplicate") {
                    TextButton(onClick = {
                        draft = draft.copy(id = UUID.randomUUID().toString(), name = draft.name + " copy", builtIn = false)
                        promptHidden = true
                    }, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.jailbreaks_duplicate)) }
                }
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
                    Text(
                        stringResource(R.string.jailbreaks_save_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            item(key = "save") {
                TextButton(
                    onClick = {
                        if (saving) return@TextButton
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
                 modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),) { Text(stringResource(R.string.settings_save)) }
            }
            item(key = "delete") {
                if (existing != null) {
                    TextButton(
                        onClick = {
                            if (saving) return@TextButton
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
                     modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),) {
                        Text(stringResource(R.string.jailbreaks_delete), color = MaterialTheme.colorScheme.error)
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
