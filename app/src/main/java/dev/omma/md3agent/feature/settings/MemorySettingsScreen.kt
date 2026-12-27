package dev.omma.md3agent.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.rounded.Search
import com.composables.icons.materialsymbols.rounded.Close
import dev.omma.md3agent.R
import dev.omma.md3agent.data.db.MemoryTier
import dev.omma.md3agent.data.memory.MemoryStore
import dev.omma.md3agent.data.settings.EmbeddingKind
import dev.omma.md3agent.ui.components.SaveAction
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.appViewModel

@Composable
fun MemorySettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { MemoryViewModel(it.settings, it.memories, it.modelCatalogClient) }
    val embedding by viewModel.embedding.collectAsStateWithLifecycle()
    val isDirty by viewModel.isDirty.collectAsStateWithLifecycle()
    val probe by viewModel.probe.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val memoryQuery by viewModel.query.collectAsStateWithLifecycle()
    var editing by rememberSaveable(stateSaver = MemoryDraft.Saver) { mutableStateOf<MemoryDraft?>(null) }
    var pickingModel by rememberSaveable { mutableStateOf(false) }

    val save = embedding?.let { current ->
        SaveAction(isDirty, canSave = current.embeddingKind == EmbeddingKind.OFF || current.embeddingsReady) { viewModel.save(onBack) }
    }

    SettingsScaffold(stringResource(R.string.settings_memory), onBack, save = save) { padding ->
        val current = embedding ?: return@SettingsScaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = settingsPagePadding(padding),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item { SectionHeader(stringResource(R.string.memory_section_search), topPadding = 8.dp) }
            item { SectionCaption(stringResource(R.string.memory_search_hint)) }
            item {
                CardGroup {
                    embeddingCards(
                        settings = current,
                        probe = probe,
                        onKind = viewModel::selectKind,
                        onEdit = viewModel::edit,
                        onPickModel = { pickingModel = true },
                        onProbe = viewModel::probeEmbeddings,
                    )
                }
            }
            item {
                androidx.compose.material3.OutlinedTextField(
                    value = memoryQuery,
                    onValueChange = viewModel::setQuery,
                    placeholder = { androidx.compose.material3.Text(stringResource(R.string.memory_search_hint_field)) },
                    leadingIcon = {
                        androidx.compose.material3.Icon(
                            com.composables.icons.materialsymbols.MaterialSymbols.Rounded.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = if (memoryQuery.isNotEmpty()) {
                        {
                            androidx.compose.material3.IconButton(onClick = { viewModel.setQuery("") }) {
                                androidx.compose.material3.Icon(
                                    com.composables.icons.materialsymbols.MaterialSymbols.Rounded.Close,
                                    contentDescription = stringResource(R.string.files_search_clear),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = androidx.compose.material3.MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (memoryQuery.isNotBlank() && lists.instant.isEmpty() && lists.longTerm.isEmpty()) {
                item { SectionCaption(stringResource(R.string.memory_search_empty)) }
            }
            memorySection(
                tier = MemoryTier.INSTANT,
                hint = { stringResource(R.string.memory_instant_hint, lists.instant.size, MemoryStore.MAX_INSTANT) },
                memories = lists.instant,
                onOpen = { editing = it },
            )
            memorySection(
                tier = MemoryTier.LONG_TERM,
                hint = { stringResource(R.string.memory_long_term_hint) },
                memories = lists.longTerm,
                onOpen = { editing = it },
            )
        }
        if (pickingModel) {
            LaunchedEffect(Unit) { viewModel.loadModels() }
            EmbeddingModelSheet(
                selectedId = current.model,
                models = models,
                onPick = { id -> viewModel.edit { it.copy(embeddingModel = id) } },
                onRefresh = { viewModel.loadModels(force = true) },
                onDismiss = { pickingModel = false },
            )
        }
    }

    editing?.let { draft ->
        MemoryEditorDialog(
            initial = draft,
            onSubmit = viewModel::submit,
            onDelete = draft.id?.let { id -> { viewModel.delete(id); editing = null } },
            onDismiss = { editing = null },
        )
    }
}
