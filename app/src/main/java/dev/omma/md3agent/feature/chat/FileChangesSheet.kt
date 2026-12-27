package dev.omma.md3agent.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.changes.ChangeDirection
import dev.omma.md3agent.data.changes.ChangeOutcome
import dev.omma.md3agent.data.changes.ChangePlan
import dev.omma.md3agent.data.changes.ChangeVerdict
import dev.omma.md3agent.data.changes.DiffKind
import dev.omma.md3agent.data.changes.DiffLine
import dev.omma.md3agent.data.changes.FileChange
import dev.omma.md3agent.ui.components.AppBottomSheet
import dev.omma.md3agent.ui.components.morphPress
import kotlinx.coroutines.launch
import java.io.File

/**
 * History of files the agent changed in this chat (recorded by the
 * file-writing tool), with a per-file diff and rollback / re-apply.
 * Rollback goes through [dev.omma.md3agent.data.changes.ChangeRollback]:
 * if the file changed since, the user confirms the overwrite first.
 */
@Composable
fun FileChangesSheet(chatId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as App).container }
    val revisions by remember(chatId) { container.fileHistory.observe(chatId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var changes by remember(chatId) { mutableStateOf<List<FileChange>>(emptyList()) }
    var loaded by remember(chatId) { mutableStateOf(false) }
    var diffOf by remember { mutableStateOf<Pair<FileChange, List<DiffLine>?>?>(null) }
    var confirmOverwrite by remember { mutableStateOf<ChangePlan?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val doneText = stringResource(R.string.chat_file_change_done, "%s")
    val failedText = stringResource(R.string.chat_file_change_failed, "%s")

    LaunchedEffect(revisions) {
        changes = container.fileHistory.chatChanges(revisions)
        loaded = true
    }

    fun apply(change: FileChange, direction: ChangeDirection, overwrite: Boolean) {
        scope.launch {
            val fileScope = container.settings.current().tools.access.files
            val plan = container.changeRollback.plan(listOf(change), direction, fileScope).single()
            if (plan.verdict == ChangeVerdict.CHANGED_SINCE && !overwrite) {
                confirmOverwrite = plan
                return@launch
            }
            val outcome = container.changeRollback
                .apply(listOf(plan), if (overwrite) setOf(change.path) else emptySet(), direction, fileScope)
                .single()
            notice = when (outcome) {
                is ChangeOutcome.Done -> doneText.format(File(outcome.path).name)
                is ChangeOutcome.Failed -> failedText.format(File(outcome.path).name) +
                    (outcome.detail?.let { ": $it" } ?: "")
                is ChangeOutcome.Skipped -> null
            }
        }
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.chat_file_changes),
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            notice?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (loaded && changes.isEmpty()) {
                Text(
                    stringResource(R.string.chat_file_changes_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            changes.forEach { change ->
                FileChangeRow(
                    change = change,
                    onDiff = {
                        scope.launch { diffOf = change to container.fileHistory.diff(change) }
                    },
                    onRollback = { apply(change, ChangeDirection.UNDO, overwrite = false) },
                    onRedo = { apply(change, ChangeDirection.REDO, overwrite = false) },
                )
            }
        }
    }

    confirmOverwrite?.let { plan ->
        AlertDialog(
            onDismissRequest = { confirmOverwrite = null },
            title = { Text(File(plan.change.path).name) },
            text = { Text(stringResource(R.string.chat_file_change_changed_since)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val direction = if (plan.change.rolledBack) ChangeDirection.REDO else ChangeDirection.UNDO
                        confirmOverwrite = null
                        apply(plan.change, direction, overwrite = true)
                    },
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.chat_file_change_rollback)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmOverwrite = null },
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.home_delete_chat_cancel)) }
            },
        )
    }

    diffOf?.let { (change, lines) ->
        AlertDialog(
            onDismissRequest = { diffOf = null },
            title = { Text(File(change.path).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (lines.isNullOrEmpty()) {
                        Text(stringResource(R.string.chat_file_change_unavailable))
                    } else {
                        lines.forEach { line ->
                            val (prefix, color) = when (line.kind) {
                                DiffKind.ADDED -> "+ " to MaterialTheme.colorScheme.primary
                                DiffKind.REMOVED -> "− " to MaterialTheme.colorScheme.error
                                DiffKind.SAME -> "  " to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                prefix + line.text,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = color,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { diffOf = null },
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.chat_search_close)) }
            },
        )
    }
}

@Composable
private fun FileChangeRow(change: FileChange, onDiff: () -> Unit, onRollback: () -> Unit, onRedo: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            File(change.path).name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            change.path,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when {
                change.rolledBack -> stringResource(R.string.chat_file_change_rolled_back)
                !change.diffable -> stringResource(R.string.chat_file_change_unavailable)
                change.created -> stringResource(R.string.chat_file_change_created, change.counts.added)
                else -> stringResource(R.string.chat_file_change_modified, change.counts.added, change.counts.removed)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (change.diffable) {
                TextButton(onClick = onDiff, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) {
                    Text(stringResource(R.string.chat_file_change_diff))
                }
                if (change.rolledBack) {
                    TextButton(onClick = onRedo, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) {
                        Text(stringResource(R.string.chat_file_change_redo))
                    }
                } else {
                    TextButton(onClick = onRollback, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) {
                        Text(stringResource(R.string.chat_file_change_rollback))
                    }
                }
            }
        }
    }
}
