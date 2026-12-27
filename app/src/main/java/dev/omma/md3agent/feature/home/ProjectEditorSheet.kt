package dev.omma.md3agent.feature.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Attach_file
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Description
import com.composables.icons.materialsymbols.rounded.Edit_note
import dev.omma.md3agent.R
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.chat.FolderLook
import dev.omma.md3agent.data.chat.look
import dev.omma.md3agent.data.db.ProjectEntity
import dev.omma.md3agent.data.db.ProjectFileEntity
import dev.omma.md3agent.ui.components.AppBottomSheet
import dev.omma.md3agent.ui.components.FolderBadge
import dev.omma.md3agent.ui.components.GlyphGrid
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.TintGrid
import dev.omma.md3agent.ui.components.appear
import dev.omma.md3agent.ui.components.pressedScale
import dev.omma.md3agent.ui.components.icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Create/edit a chat project: name, instructions (the project's system prompt),
 * look, and text files/notes mixed into every project chat's context.
 *
 * For a new project, picked files are staged and handed to [onSave]; for an
 * existing one they are stored right away through [onAddFile]/[onDeleteFile].
 */
@Composable
fun ProjectEditorSheet(
    project: ProjectEntity?,
    existingFiles: List<ProjectFileEntity>,
    onSave: (name: String, instructions: String, look: FolderLook, stagedFiles: List<Pair<String, String>>) -> Unit,
    onAddFile: (name: String, content: String) -> Unit,
    onDeleteFile: (ProjectFileEntity) -> Unit,
    onDismiss: () -> Unit,
    onRestoreFile: (ProjectFileEntity) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(project?.id) { mutableStateOf(project?.name.orEmpty()) }
    var instructions by rememberSaveable(project?.id) { mutableStateOf(project?.instructions.orEmpty()) }
    var glyphKey by rememberSaveable(project?.id) { mutableStateOf(project?.look?.glyph?.key) }
    var tintKey by rememberSaveable(project?.id) { mutableStateOf((project?.look ?: FolderLook.Default).tint.key) }
    val look = FolderLook.of(glyphKey, tintKey)
    var staged by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var noteName by rememberSaveable(project?.id) { mutableStateOf("") }
    var noteText by rememberSaveable(project?.id) { mutableStateOf("") }
    var addingNote by rememberSaveable(project?.id) { mutableStateOf(false) }
    var lastDeletedFile by remember { mutableStateOf<ProjectFileEntity?>(null) }
    var lastDeletedStaged by remember { mutableStateOf<Pair<String, String>?>(null) }
    var fileError by remember { mutableStateOf(false) }
    val addFileInteractions = remember { MutableInteractionSource() }
    val addNoteInteractions = remember { MutableInteractionSource() }
    val confirmNoteInteractions = remember { MutableInteractionSource() }
    val saveInteractions = remember { MutableInteractionSource() }
    val noteIconTilt by animateFloatAsState(
        targetValue = if (addingNote) NOTE_ICON_TILT else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "noteIconTilt",
    )

    fun accept(fileName: String, content: String) {
        if (project == null) staged = staged + (fileName to content) else onAddFile(fileName, content)
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val read = withContext(Dispatchers.IO) { uris.map { context.readProjectFile(it) } }
            fileError = read.any { it == null }
            read.filterNotNull().forEach { (fileName, content) -> accept(fileName, content) }
        }
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(
                stringResource(if (project == null) R.string.home_project_new else R.string.home_project_edit),
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                FolderBadge(look, size = PREVIEW_SIZE)
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.home_project_name)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            SectionHeader(stringResource(R.string.home_project_instructions))
            Text(
                stringResource(R.string.home_project_instructions_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                placeholder = { Text(stringResource(R.string.home_project_instructions_placeholder)) },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            )
            SectionHeader(stringResource(R.string.home_project_files))
            Text(
                stringResource(R.string.home_project_files_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            existingFiles.forEach { file ->
                ProjectFileRow(file.name, file.content.length) {
                    lastDeletedFile = file
                    onDeleteFile(file)
                }
            }
            staged.forEachIndexed { index, (fileName, content) ->
                ProjectFileRow(fileName, content.length) {
                    lastDeletedStaged = fileName to content
                    staged = staged.filterIndexed { i, _ -> i != index }
                }
            }
            (lastDeletedFile?.name ?: lastDeletedStaged?.first)?.let { deletedName ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.home_project_file_deleted, deletedName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        lastDeletedFile?.let(onRestoreFile)
                        lastDeletedStaged?.let { staged = staged + it }
                        lastDeletedFile = null
                        lastDeletedStaged = null
                    }) { Text(stringResource(R.string.home_undo)) }
                }
            }
            if (fileError) {
                Text(
                    stringResource(R.string.home_project_file_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                FilledTonalButton(
                    onClick = { pickFiles.launch(arrayOf("text/*", "application/json")) },
                    interactionSource = addFileInteractions,
                    modifier = Modifier.appear().pressedScale(addFileInteractions),
                ) {
                    Icon(MaterialSymbols.Rounded.Attach_file, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.home_project_add_file), Modifier.padding(start = 8.dp))
                }
                TextButton(
                    onClick = { addingNote = !addingNote },
                    interactionSource = addNoteInteractions,
                    modifier = Modifier.appear(NOTE_BUTTON_DELAY_MS).pressedScale(addNoteInteractions, pressedScale = NOTE_PRESSED_SCALE),
                ) {
                    Icon(
                        MaterialSymbols.Rounded.Edit_note,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = noteIconTilt },
                    )
                    Text(stringResource(R.string.home_project_add_note), Modifier.padding(start = 8.dp))
                }
            }
            AnimatedVisibility(
                visible = addingNote,
                enter = fadeIn() + expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    expandFrom = Alignment.Top,
                ),
                exit = fadeOut() + shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    shrinkTowards = Alignment.Top,
                ),
            ) {
                Column {
                    OutlinedTextField(
                        value = noteName,
                        onValueChange = { noteName = it },
                        label = { Text(stringResource(R.string.home_project_note_name)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(stringResource(R.string.home_project_note_text)) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 96.dp),
                    )
                    FilledTonalButton(
                        onClick = {
                            accept(noteName.trim().ifEmpty { "note" }, noteText)
                            noteName = ""
                            noteText = ""
                            addingNote = false
                        },
                        enabled = noteText.isNotBlank(),
                        interactionSource = confirmNoteInteractions,
                        modifier = Modifier.padding(top = 8.dp).pressedScale(confirmNoteInteractions),
                    ) { Text(stringResource(R.string.home_project_note_add)) }
                }
            }
            SectionHeader(stringResource(R.string.chat_look_icon))
            GlyphGrid(look.glyph) { glyphKey = it?.key }
            SectionHeader(stringResource(R.string.chat_look_color))
            TintGrid(look.tint, look.icon) { tintKey = it.key }
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim(), instructions.trim(), look, staged) },
                enabled = name.isNotBlank(),
                interactionSource = saveInteractions,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 24.dp)
                    .pressedScale(saveInteractions, pressedScale = SAVE_PRESSED_SCALE),
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = PaddingValues(vertical = 16.dp),
            ) { Text(stringResource(if (project == null) R.string.home_folder_create else R.string.settings_save)) }
        }
    }
}

@Composable
private fun ProjectFileRow(name: String, chars: Int, onDelete: () -> Unit) {
    val deleteInteractions = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp).appear(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            MaterialSymbols.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.home_project_file_chars, chars),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onDelete,
            interactionSource = deleteInteractions,
            modifier = Modifier.pressedScale(deleteInteractions, pressedScale = NOTE_PRESSED_SCALE),
        ) {
            Icon(
                MaterialSymbols.Rounded.Delete,
                contentDescription = stringResource(R.string.home_project_file_delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Reads a picked text file (capped); null for unreadable or binary content. */
private fun Context.readProjectFile(uri: Uri): Pair<String, String>? = runCatching {
    val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment ?: "file"
    val bytes = contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(ChatRepository.MAX_PROJECT_FILE_CHARS + 1)
        var read = 0
        while (read < buffer.size) {
            val chunk = input.read(buffer, read, buffer.size - read)
            if (chunk < 0) break
            read += chunk
        }
        buffer.copyOf(read)
    } ?: return null
    if (bytes.any { it == 0.toByte() }) return null
    name to String(bytes, Charsets.UTF_8).take(ChatRepository.MAX_PROJECT_FILE_CHARS)
}.getOrNull()

private val PREVIEW_SIZE = 72.dp
private const val NOTE_ICON_TILT = -14f
private const val NOTE_PRESSED_SCALE = 0.92f
private const val SAVE_PRESSED_SCALE = 0.98f
private const val NOTE_BUTTON_DELAY_MS = 60
