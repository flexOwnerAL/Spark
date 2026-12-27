package dev.omma.md3agent.feature.files

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.R
import dev.omma.md3agent.data.files.DeleteFailedException
import dev.omma.md3agent.data.files.DeletedFiles
import dev.omma.md3agent.data.files.FileSearchHit
import dev.omma.md3agent.data.files.DeleteReason
import dev.omma.md3agent.data.files.EntryKind
import dev.omma.md3agent.data.files.FileLibrary
import dev.omma.md3agent.data.files.InvalidFileNameException
import dev.omma.md3agent.data.files.LibraryEntry
import dev.omma.md3agent.data.files.LibraryLocation
import dev.omma.md3agent.data.files.ViewableFile
import dev.omma.md3agent.ui.text.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

class MediaViewModel(private val library: FileLibrary) : ViewModel() {
    private val _media = MutableStateFlow<List<ViewableFile>?>(null)
    val media: StateFlow<List<ViewableFile>?> = _media.asStateFlow()
    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()
    private val _errors = MutableStateFlow<UiText?>(null)
    val errors: StateFlow<UiText?> = _errors.asStateFlow()
    private val _deleted = MutableStateFlow<DeletedFiles?>(null)
    val deleted: StateFlow<DeletedFiles?> = _deleted.asStateFlow()
    private val range = RangeSelect()

    val selectedFiles: List<ViewableFile> get() = _media.value.orEmpty().filter { it.file.path in _selection.value }

    fun refresh() {
        viewModelScope.launch {
            val images = runCatching { library.media() }.getOrDefault(emptyList())
            _media.value = images
            _selection.update { selected -> selected.intersect(images.map { it.file.path }.toSet()) }
        }
    }

    fun toggle(image: ViewableFile) {
        val path = image.file.path
        _selection.update { if (path in it) it - path else it + path }
    }

    fun selectAll() {
        _selection.value = _media.value.orEmpty().map { it.file.path }.toSet()
    }

    fun selectRange(anchor: String, current: String) {
        val ordered = _media.value.orEmpty().map { it.file.path }
        _selection.update { range.extend(it, ordered, anchor, current) }
    }

    fun endRange() = range.end()

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun deleteSelected() {
        val doomed = selectedFiles
        clearSelection()
        viewModelScope.launch {
            try {
                _deleted.value = library.deleteMedia(doomed)
            } catch (e: DeleteFailedException) {
                _errors.value = e.toUiText()
            } catch (e: IOException) {
                _errors.value = UiText.Resource(R.string.files_error_delete)
            }
            refresh()
        }
    }

    fun consumeError() {
        _errors.value = null
    }

    fun undoDelete() {
        val deleted = _deleted.value ?: return
        _deleted.value = null
        viewModelScope.launch {
            runCatching { library.restore(deleted) }
            refresh()
        }
    }

    fun consumeDeleted() {
        _deleted.value = null
    }
}

/** Search across both library roots (name + text content), debounced. */
class FilesSearchViewModel(private val library: FileLibrary) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _hits = MutableStateFlow<List<FileSearchHit>?>(null)
    val hits: StateFlow<List<FileSearchHit>?> = _hits.asStateFlow()
    private var searchJob: kotlinx.coroutines.Job? = null

    fun setQuery(text: String) {
        _query.value = text
        searchJob?.cancel()
        if (text.isBlank()) {
            _hits.value = null
            return
        }
        searchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)
            _hits.value = runCatching { library.search(text) }.getOrDefault(emptyList())
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
    }
}

data class FolderUiState(
    val entries: List<LibraryEntry> = emptyList(),
    val selection: Set<String> = emptySet(),
    val isLoaded: Boolean = false,
) {
    val isSelecting: Boolean get() = selection.isNotEmpty()
    val selectedEntries: List<LibraryEntry> get() = entries.filter { it.key in selection }
    val selectableKeys: List<String> get() = entries.filter { it.kind != EntryKind.CHAT_FILES }.map { it.key }
    val canDelete: Boolean get() = isSelecting && selectedEntries.none { it.isReadOnly }
    val canRename: Boolean get() = selectedEntries.singleOrNull()?.isReadOnly == false
    val canShare: Boolean get() = isSelecting && selectedEntries.all { it.kind == EntryKind.FILE && it.file != null }
    val sharedFiles: List<ViewableFile> get() = selectedEntries.mapNotNull { it.file }
}

class FolderViewModel(private val library: FileLibrary, val location: LibraryLocation) : ViewModel() {
    private val _state = MutableStateFlow(FolderUiState())
    val state: StateFlow<FolderUiState> = _state.asStateFlow()
    private val _errors = MutableStateFlow<UiText?>(null)
    val errors: StateFlow<UiText?> = _errors.asStateFlow()
    private val _deleted = MutableStateFlow<DeletedFiles?>(null)
    val deleted: StateFlow<DeletedFiles?> = _deleted.asStateFlow()
    private val range = RangeSelect()

    fun refresh() {
        viewModelScope.launch {
            val entries = runCatching { library.list(location) }.getOrDefault(emptyList())
            _state.update { current -> current.copy(entries = entries, selection = current.selection.intersect(entries.map { it.key }.toSet()), isLoaded = true) }
        }
    }

    fun toggle(entry: LibraryEntry) {
        if (entry.kind == EntryKind.CHAT_FILES) return
        _state.update { it.copy(selection = if (entry.key in it.selection) it.selection - entry.key else it.selection + entry.key) }
    }

    fun selectAll() = _state.update { it.copy(selection = it.selectableKeys.toSet()) }

    fun selectRange(anchor: String, current: String) =
        _state.update { it.copy(selection = range.extend(it.selection, it.selectableKeys, anchor, current)) }

    fun endRange() = range.end()

    fun clearSelection() = _state.update { it.copy(selection = emptySet()) }

    fun upload(uris: List<Uri>) = change(R.string.files_error_upload) { uris.forEach { library.upload(it, location) } }

    fun createFolder(name: String) = change(R.string.files_error_folder) { library.createFolder(location, name) }

    fun rename(entry: LibraryEntry, name: String) = change(R.string.files_error_rename) { library.rename(location, entry, name) }

    fun deleteSelected() {
        val doomed = _state.value.selectedEntries
        clearSelection()
        change(R.string.files_error_delete) { _deleted.value = library.delete(location, doomed) }
    }

    fun undoDelete() {
        val deleted = _deleted.value ?: return
        _deleted.value = null
        change(R.string.files_error_delete) { library.restore(deleted) }
    }

    fun consumeDeleted() {
        _deleted.value = null
    }

    fun consumeError() {
        _errors.value = null
    }

    private fun change(failure: Int, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: InvalidFileNameException) {
                _errors.value = UiText.Resource(R.string.files_error_name)
            } catch (e: DeleteFailedException) {
                _errors.value = e.toUiText()
            } catch (e: IOException) {
                _errors.value = UiText.Resource(failure)
            }
            refresh()
        }
    }
}

private fun DeleteFailedException.toUiText(): UiText {
    val why = when (reason) {
        DeleteReason.PERMISSION_DENIED -> UiText.Resource(R.string.files_error_reason_permission)
        DeleteReason.NOT_EMPTY -> UiText.Resource(R.string.files_error_reason_not_empty)
        DeleteReason.OTHER -> detail?.let(UiText::Raw) ?: UiText.Resource(R.string.files_error_reason_unknown)
    }
    return UiText.Resource(R.string.files_error_delete_named, listOf(path, why))
}
