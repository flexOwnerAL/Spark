package dev.omma.md3agent.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.R
import dev.omma.md3agent.data.db.MemoryEntity
import dev.omma.md3agent.data.db.MemoryTier
import dev.omma.md3agent.data.memory.MemoryStore
import dev.omma.md3agent.data.settings.EmbeddingKind
import dev.omma.md3agent.data.settings.MemorySettings
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.llm.ModelCatalogClient
import dev.omma.md3agent.llm.models.ModelInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MemoryLists(
    val instant: List<MemoryEntity> = emptyList(),
    val longTerm: List<MemoryEntity> = emptyList(),
)

data class MemoryDraft(
    val id: String? = null,
    val tier: MemoryTier = MemoryTier.LONG_TERM,
    val title: String = "",
    val content: String = "",
) {
    val canSubmit: Boolean get() = title.isNotBlank() && content.isNotBlank()

    companion object {
        /** Survives process death while the editor dialog is open. */
        val Saver = androidx.compose.runtime.saveable.listSaver<MemoryDraft?, Any>(
            save = { draft ->
                if (draft == null) emptyList() else listOf(draft.id ?: "", draft.tier.name, draft.title, draft.content)
            },
            restore = { saved ->
                if (saved.isEmpty()) {
                    null
                } else {
                    MemoryDraft(
                        id = (saved[0] as String).ifEmpty { null },
                        tier = MemoryTier.valueOf(saved[1] as String),
                        title = saved[2] as String,
                        content = saved[3] as String,
                    )
                }
            },
        )
    }
}

sealed interface EmbeddingProbe {
    data object Idle : EmbeddingProbe
    data object Running : EmbeddingProbe
    data class Ready(val dimensions: Int) : EmbeddingProbe
    data class Failed(val message: String) : EmbeddingProbe
}

class MemoryViewModel(
    private val settings: SettingsRepository,
    private val memories: MemoryStore,
    private val catalog: ModelCatalogClient,
) : ViewModel() {
    private val draft = FormDraft<MemorySettings>(viewModelScope)
    private val modelLoader = CatalogLoader(viewModelScope, R.string.provider_models_fetch_failed) { catalog.listModelInfo(it, withDetails = true) }
    private val _probe = MutableStateFlow<EmbeddingProbe>(EmbeddingProbe.Idle)
    private var probeJob: Job? = null

    val embedding: StateFlow<MemorySettings?> = draft.value
    val isDirty: StateFlow<Boolean> = draft.isDirty
    val probe: StateFlow<EmbeddingProbe> = _probe.asStateFlow()
    val models: StateFlow<Loaded<ModelInfo>> = modelLoader.state

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun setQuery(text: String) {
        _query.value = text
    }

    val lists: StateFlow<MemoryLists> = kotlinx.coroutines.flow.combine(memories.all, _query) { all, query ->
        val needle = query.trim()
        val shown = if (needle.isEmpty()) {
            all
        } else {
            all.filter { it.title.contains(needle, ignoreCase = true) || it.content.contains(needle, ignoreCase = true) }
        }
        MemoryLists(
            instant = shown.filter { it.tier == MemoryTier.INSTANT }.sortedBy { it.createdAt },
            longTerm = shown.filter { it.tier == MemoryTier.LONG_TERM },
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoryLists())

    init {
        viewModelScope.launch { draft.load(settings.current().tools.memory) }
    }

    fun edit(transform: (MemorySettings) -> MemorySettings) {
        draft.edit(transform)
        probeJob?.cancel()
        _probe.value = EmbeddingProbe.Idle
    }

    fun selectKind(kind: EmbeddingKind) = edit { it.copy(embeddingKind = kind) }

    fun loadModels(force: Boolean = false) {
        val current = draft.current?.trimmed()?.takeIf { it.canListModels } ?: return
        modelLoader.load(current.asEndpointProfile(), force)
    }

    fun probeEmbeddings() {
        val current = draft.current?.trimmed()?.takeIf { it.embeddingsReady } ?: return
        probeJob?.cancel()
        _probe.value = EmbeddingProbe.Running
        probeJob = viewModelScope.launch {
            _probe.value = try {
                EmbeddingProbe.Ready(memories.probeEmbeddings(current))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EmbeddingProbe.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun save(onSaved: () -> Unit) {
        val current = draft.current?.trimmed() ?: return
        viewModelScope.launch {
            settings.updateTools { it.copy(memory = current) }
            draft.markSaved()
            onSaved()
        }
    }

    fun submit(memory: MemoryDraft, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val error = runCatching {
                if (memory.id == null) {
                    memories.save(memory.tier, memory.title, memory.content)
                } else {
                    memories.update(memory.id, memory.title, memory.content, memory.tier)
                }
            }.exceptionOrNull()
            if (error is CancellationException) throw error
            onResult(error?.let { it.message ?: it.javaClass.simpleName })
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { memories.delete(id) }
    }

    private fun MemorySettings.trimmed() = copy(
        embeddingBaseUrl = embeddingBaseUrl.trim(),
        embeddingApiKey = embeddingApiKey.trim(),
        embeddingModel = embeddingModel.trim(),
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
