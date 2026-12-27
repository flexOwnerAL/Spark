package dev.omma.md3agent.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.omma.md3agent.R
import dev.omma.md3agent.data.chat.ChatTint
import dev.omma.md3agent.data.chat.FolderLook
import dev.omma.md3agent.data.chat.look
import dev.omma.md3agent.data.db.FolderEntity
import dev.omma.md3agent.data.db.ProjectEntity
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Edit_square
import com.composables.icons.materialsymbols.rounded.Library_books
import com.composables.icons.materialsymbols.rounded.Work
import dev.omma.md3agent.ui.components.appear
import dev.omma.md3agent.ui.components.boldColors
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.components.colors
import dev.omma.md3agent.ui.components.icon

@Composable
fun HomeFilters(
    onOpenChat: (String) -> Unit,
    onOpenMessage: (chatId: String, messageId: String) -> Unit,
    folders: List<FolderEntity>,
    projects: List<ProjectEntity> = emptyList(),
    filter: ChatFilter,
    onFilter: (ChatFilter) -> Unit,
    onFolderMenu: (FolderEntity) -> Unit,
    onProjectMenu: (ProjectEntity) -> Unit = {},
    onNewProject: () -> Unit = {},
    onNewChat: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    searchRequests: Int = 0,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        ChatSearch(onOpenChat, onOpenMessage, expandRequests = searchRequests)
        ProjectChips(projects, filter, onFilter, onProjectMenu, onNewProject, onNewChat, onOpenLibrary)
        if (folders.isNotEmpty()) FilterChips(folders, filter, onFilter, onFolderMenu)
    }
}

@Composable
private fun ProjectChips(
    projects: List<ProjectEntity>,
    selected: ChatFilter,
    onSelect: (ChatFilter) -> Unit,
    onMenu: (ProjectEntity) -> Unit,
    onNewProject: () -> Unit,
    onNewChat: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    // One row, one baseline: every chip is the same FolderChip height, so
    // «Новый чат» sits exactly level with «Новый проект» and «Библиотека».
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        projects.forEachIndexed { index, project ->
            val filter = ChatFilter.Project(project.id)
            FolderChip(
                label = project.name,
                look = project.look,
                fallbackIcon = MaterialSymbols.Rounded.Work,
                selected = selected == filter,
                onClick = { onSelect(filter) },
                onLongClick = { onMenu(project) },
                modifier = Modifier.appear(index * CHIP_STAGGER_MS),
            )
        }
        FolderChip(
            label = stringResource(R.string.home_new_chat),
            look = null,
            fallbackIcon = MaterialSymbols.Rounded.Edit_square,
            selected = false,
            onClick = onNewChat,
            accent = true,
            modifier = Modifier.appear(projects.size * CHIP_STAGGER_MS),
        )
        FolderChip(
            label = stringResource(R.string.home_project_new),
            look = null,
            fallbackIcon = MaterialSymbols.Rounded.Add,
            selected = false,
            onClick = onNewProject,
            accent = true,
            modifier = Modifier.appear((projects.size + 1) * CHIP_STAGGER_MS),
        )
        FolderChip(
            label = stringResource(R.string.files_title),
            look = null,
            fallbackIcon = MaterialSymbols.Rounded.Library_books,
            selected = false,
            onClick = onOpenLibrary,
            accent = true,
            modifier = Modifier.appear((projects.size + 2) * CHIP_STAGGER_MS),
        )
    }
}

@Composable
private fun FilterChips(folders: List<FolderEntity>, selected: ChatFilter, onSelect: (ChatFilter) -> Unit, onMenu: (FolderEntity) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FolderChip(
            stringResource(R.string.home_folder_all),
            look = null,
            selected = selected == ChatFilter.All,
            onClick = { onSelect(ChatFilter.All) },
            modifier = Modifier.appear(),
        )
        folders.forEachIndexed { index, folder ->
            val filter = ChatFilter.Folder(folder.id)
            FolderChip(
                label = folder.name,
                look = folder.look,
                selected = selected == filter,
                onClick = { onSelect(filter) },
                onLongClick = { onMenu(folder) },
                modifier = Modifier.appear((index + 1) * CHIP_STAGGER_MS),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(
    label: String,
    look: FolderLook?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tint = look?.tint ?: ChatTint.THEME
    val resting = tint.colors()
    val bold = tint.boldColors()
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            selected -> bold.container
            accent -> colors.primaryContainer
            else -> colors.surfaceContainerHigh
        },
        label = "chipContainer",
    )
    val content by animateColorAsState(
        when {
            selected -> bold.content
            accent -> colors.onPrimaryContainer
            else -> colors.onSurface
        },
        label = "chipContent",
    )
    val iconTint by animateColorAsState(
        when {
            selected -> bold.content
            accent -> colors.primary
            else -> resting.content
        },
        label = "chipIcon",
    )
    val corner by animateDpAsState(if (selected) SELECTED_CORNER else CHIP_HEIGHT / 2, label = "chipCorner")
    val shape = RoundedCornerShape(corner)
    val interactions = remember { MutableInteractionSource() }
    Surface(
        shape = shape,
        color = container,
        contentColor = content,
        // No border and no shadow: the chip is a flat tonal pill. The click
        // handling is clipped to the pill shape first, so the ripple/press
        // indication can never paint a grey rectangle around the chip.
        border = null,
        shadowElevation = 0.dp,
        modifier = modifier
            // Shape morph pill -> rounded square on press, no scale/zoom.
            .morphPress(restRadius = CHIP_HEIGHT / 2, pressedRadius = 6.dp)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactions,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClick?.let { stringResource(R.string.home_folder_edit) },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.heightIn(min = CHIP_HEIGHT).padding(horizontal = 18.dp),
        ) {
            val chipIcon = if (look?.glyph != null) look.icon else fallbackIcon ?: look?.icon
            chipIcon?.let { Icon(it, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp)) }
            Text(label, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1)
        }
    }
}

private val CHIP_HEIGHT = 40.dp
private val SELECTED_CORNER = 12.dp
private const val CHIP_STAGGER_MS = 35
