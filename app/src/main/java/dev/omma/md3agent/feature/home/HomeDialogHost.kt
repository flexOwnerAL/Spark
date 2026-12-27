package dev.omma.md3agent.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.R

sealed interface HomeDialog {
    companion object {
        /** Open dialog survives process death (ids only; content re-reads from state). */
        val Saver = androidx.compose.runtime.saveable.listSaver<HomeDialog?, Any>(
            save = { dialog ->
                when (dialog) {
                    null -> emptyList()
                    is Trashed -> listOf("trashed", dialog.chatId)
                    is RenameChat -> listOf("rename", dialog.chatId)
                    is Move -> listOf("move") + dialog.chatIds
                    is NewFolder -> listOf("newFolder") + dialog.moving
                    is FolderMenu -> listOf("folderMenu", dialog.folderId)
                    is EditFolder -> listOf("editFolder", dialog.folderId)
                    is NewProject -> listOf("newProject") + dialog.moving
                    is ProjectMenu -> listOf("projectMenu", dialog.projectId)
                    is EditProject -> listOf("editProject", dialog.projectId)
                    is DeleteForever -> listOf("deleteForever") + dialog.chatIds
                    EmptyTrash -> listOf("emptyTrash")
                }
            },
            restore = { saved ->
                val ids = saved.drop(1).map { it as String }.toSet()
                when (saved.firstOrNull() as String?) {
                    "trashed" -> ids.firstOrNull()?.let(::Trashed)
                    "rename" -> ids.firstOrNull()?.let(::RenameChat)
                    "move" -> Move(ids)
                    "newFolder" -> NewFolder(ids)
                    "folderMenu" -> ids.firstOrNull()?.let(::FolderMenu)
                    "editFolder" -> ids.firstOrNull()?.let(::EditFolder)
                    "newProject" -> NewProject(ids)
                    "projectMenu" -> ids.firstOrNull()?.let(::ProjectMenu)
                    "editProject" -> ids.firstOrNull()?.let(::EditProject)
                    "deleteForever" -> DeleteForever(ids)
                    "emptyTrash" -> EmptyTrash
                    else -> null
                }
            },
        )
    }

    data class Trashed(val chatId: String) : HomeDialog
    data class RenameChat(val chatId: String) : HomeDialog
    data class Move(val chatIds: Set<String>) : HomeDialog
    data class NewFolder(val moving: Set<String> = emptySet()) : HomeDialog
    data class FolderMenu(val folderId: String) : HomeDialog
    data class EditFolder(val folderId: String) : HomeDialog
    data class NewProject(val moving: Set<String> = emptySet()) : HomeDialog
    data class ProjectMenu(val projectId: String) : HomeDialog
    data class EditProject(val projectId: String) : HomeDialog
    data class DeleteForever(val chatIds: Set<String>) : HomeDialog
    data object EmptyTrash : HomeDialog
}

@Composable
fun HomeDialogHost(dialog: HomeDialog?, state: HomeUiState, viewModel: HomeViewModel, onChange: (HomeDialog?) -> Unit, onOpenChat: (String?) -> Unit = {}) {
    val dismiss = { onChange(null) }
    val chatTitle = { id: String -> state.groups.firstNotNullOfOrNull { group -> group.chats.firstOrNull { it.id == id } }?.chat?.title }
    val folder = { id: String -> state.folders.firstOrNull { it.id == id } }
    val project = { id: String -> state.projects.firstOrNull { it.id == id } }
    when (dialog) {
        null -> Unit
        is HomeDialog.Trashed -> TrashedChatSheet(
            title = chatTitle(dialog.chatId).orEmpty(),
            onSelect = { viewModel.toggleSelection(dialog.chatId); dismiss() },
            onAction = { action -> onChange(viewModel.perform(action, setOf(dialog.chatId))) },
            onDismiss = dismiss,
        )
        is HomeDialog.RenameChat -> NameDialog(
            title = stringResource(R.string.home_rename_title),
            label = stringResource(R.string.home_chat_name),
            initial = chatTitle(dialog.chatId).orEmpty(),
            confirmLabel = stringResource(R.string.settings_save),
            onConfirm = { viewModel.rename(dialog.chatId, it); dismiss() },
            onDismiss = dismiss,
        )
        is HomeDialog.Move -> MoveToFolderSheet(
            folders = state.folders,
            onMove = { viewModel.move(dialog.chatIds, it); dismiss() },
            onNewFolder = { onChange(HomeDialog.NewFolder(dialog.chatIds)) },
            onDismiss = dismiss,
            projects = state.projects,
            onMoveToProject = { viewModel.moveToProject(dialog.chatIds, it); dismiss() },
            onNewProject = { onChange(HomeDialog.NewProject(dialog.chatIds)) },
        )
        is HomeDialog.NewFolder -> FolderEditorSheet(
            folder = null,
            onSave = { name, look -> viewModel.createFolder(name, look, dialog.moving); dismiss() },
            onDismiss = dismiss,
        )
        is HomeDialog.FolderMenu -> folder(dialog.folderId)?.let { target ->
            FolderActionsSheet(
                folder = target,
                onEdit = { onChange(HomeDialog.EditFolder(target.id)) },
                onDelete = { viewModel.deleteFolder(target.id); dismiss() },
                onDismiss = dismiss,
            )
        }
        is HomeDialog.EditFolder -> folder(dialog.folderId)?.let { target ->
            FolderEditorSheet(
                folder = target,
                onSave = { name, look -> viewModel.updateFolder(target.id, name, look); dismiss() },
                onDismiss = dismiss,
            )
        }
        is HomeDialog.NewProject -> ProjectEditorSheet(
            project = null,
            existingFiles = emptyList(),
            onSave = { name, instructions, look, files ->
                viewModel.createProject(name, instructions, look, files, dialog.moving)
                dismiss()
            },
            onAddFile = { _, _ -> },
            onDeleteFile = {},
            onDismiss = dismiss,
        )
        is HomeDialog.ProjectMenu -> project(dialog.projectId)?.let { target ->
            ProjectActionsSheet(
                project = target,
                onEdit = { onChange(HomeDialog.EditProject(target.id)) },
                onNewChat = {
                    viewModel.expectNewChatInProject(target.id)
                    dismiss()
                    onOpenChat(null)
                },
                onDelete = { viewModel.deleteProject(target.id); dismiss() },
                onDismiss = dismiss,
            )
        }
        is HomeDialog.EditProject -> project(dialog.projectId)?.let { target ->
            val files by remember(target.id) { viewModel.observeProjectFiles(target.id) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            ProjectEditorSheet(
                project = target,
                existingFiles = files,
                onSave = { name, instructions, look, _ ->
                    viewModel.updateProject(target.id, name, instructions, look)
                    dismiss()
                },
                onAddFile = { fileName, content -> viewModel.addProjectFile(target.id, fileName, content) },
                onDeleteFile = viewModel::deleteProjectFile,
                onDismiss = dismiss,
                onRestoreFile = viewModel::restoreProjectFile,
            )
        }
        is HomeDialog.DeleteForever -> DeleteChatsDialog(
            count = dialog.chatIds.size,
            onConfirm = { viewModel.deleteForever(dialog.chatIds); dismiss() },
            onDismiss = dismiss,
        )
        HomeDialog.EmptyTrash -> DeleteChatsDialog(
            count = state.visibleIds.size,
            onConfirm = { viewModel.emptyTrash(); dismiss() },
            onDismiss = dismiss,
        )
    }
}

fun HomeViewModel.perform(action: RowAction, chatIds: Set<String>): HomeDialog? {
    when (action) {
        RowAction.MOVE -> return HomeDialog.Move(chatIds)
        RowAction.DELETE_FOREVER -> return HomeDialog.DeleteForever(chatIds)
        RowAction.TRASH -> trash(chatIds)
        RowAction.ARCHIVE -> archive(chatIds)
        RowAction.UNARCHIVE -> unarchive(chatIds)
        RowAction.RESTORE -> restore(chatIds)
    }
    return null
}
