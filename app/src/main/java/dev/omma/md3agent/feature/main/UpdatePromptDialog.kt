package dev.omma.md3agent.feature.main

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.R
import dev.omma.md3agent.data.updates.UpdateInstallState
import dev.omma.md3agent.data.updates.UpdateStatus
import dev.omma.md3agent.feature.updates.UpdateInstallControls
import dev.omma.md3agent.ui.components.morphPress

@Composable
fun UpdatePromptDialog(offer: UpdateStatus.Available, viewModel: UpdatePromptViewModel) {
    val context = LocalContext.current
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    // Returning from the unknown-sources settings continues the install;
    // returning from the installer without a completed install re-offers it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    val confirmLabel = when (installState) {
        is UpdateInstallState.Ready, is UpdateInstallState.Installing ->
            stringResource(R.string.update_install_now)
        is UpdateInstallState.NeedPermission -> stringResource(R.string.update_grant_permission)
        is UpdateInstallState.InstallingRoot -> stringResource(R.string.update_card_installing_title)
        is UpdateInstallState.Failed -> stringResource(R.string.update_retry)
        else -> stringResource(R.string.update_prompt_install)
    }
    val onConfirm = {
        when (installState) {
            is UpdateInstallState.Ready, is UpdateInstallState.Installing -> viewModel.installDownloaded()
            is UpdateInstallState.NeedPermission -> viewModel.grantInstallPermission()
            is UpdateInstallState.Failed -> viewModel.retryUpdate()
            is UpdateInstallState.Downloading, is UpdateInstallState.InstallingRoot -> Unit
            UpdateInstallState.Idle -> viewModel.startUpdate()
        }
    }

    AlertDialog(
        onDismissRequest = viewModel::dismiss,
        title = { Text(stringResource(R.string.update_prompt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.update_prompt_body, offer.version))
                UpdateInstallControls(
                    state = installState,
                    onCancelDownload = viewModel::cancelDownload,
                    onInstall = viewModel::installDownloaded,
                    onGrantPermission = viewModel::grantInstallPermission,
                    onRetry = viewModel::retryUpdate,
                    showActions = false,
                )
                TextButton(
                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, offer.pageUrl.toUri())) },
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.update_prompt_changelog)) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = installState !is UpdateInstallState.Downloading &&
                    installState !is UpdateInstallState.InstallingRoot,
                modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(
                onClick = viewModel::dismiss,
                // Mid root-install "Позже" would not stop anything; the app
                // is about to be replaced and restarted by the install.
                enabled = installState !is UpdateInstallState.InstallingRoot,
                modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
            ) { Text(stringResource(R.string.update_prompt_later)) }
        },
    )
}
