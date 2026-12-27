package dev.omma.md3agent.feature.files
import androidx.compose.ui.unit.dp

import dev.omma.md3agent.ui.components.morphPress

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.R
import dev.omma.md3agent.ui.haptics.clickHaptics
import dev.omma.md3agent.ui.text.resolve

@Composable
internal fun MediaErrorToasts(viewModel: MediaViewModel) {
    val error by viewModel.errors.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(error) {
        error?.let {
            Toast.makeText(context, it.resolve(context), Toast.LENGTH_LONG).show()
            viewModel.consumeError()
        }
    }
}

@Composable
internal fun MediaDeleteDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        modifier = Modifier.clickHaptics(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_delete_title, count)) },
        text = { Text(stringResource(R.string.files_media_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.files_delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.home_delete_chat_cancel)) } },
    )
}

/** "Deleted N items — Undo" snackbar driven by a [dev.omma.md3agent.data.files.DeletedFiles] token. */
@Composable
internal fun UndoDeleteEffect(
    deleted: dev.omma.md3agent.data.files.DeletedFiles?,
    host: androidx.compose.material3.SnackbarHostState,
    onUndo: () -> Unit,
    onConsume: () -> Unit,
) {
    val message = deleted?.let { stringResource(R.string.files_deleted_notice, it.count) }
    val undoLabel = stringResource(R.string.home_undo)
    LaunchedEffect(deleted) {
        if (deleted == null || message == null) return@LaunchedEffect
        val result = host.showSnackbar(
            message,
            actionLabel = undoLabel,
            duration = androidx.compose.material3.SnackbarDuration.Long,
        )
        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo() else onConsume()
    }
}
