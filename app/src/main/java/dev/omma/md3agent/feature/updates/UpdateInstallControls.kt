package dev.omma.md3agent.feature.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.omma.md3agent.R
import dev.omma.md3agent.data.updates.UpdateInstallError
import dev.omma.md3agent.data.updates.UpdateInstallState
import dev.omma.md3agent.ui.components.morphPress
import java.util.Locale

/**
 * Progress / permission / error block shared by the About screen and the
 * update prompt dialog. The dialog drives install/grant/retry from its
 * confirm button, so it passes [showActions] = false; cancelling a download
 * is always shown here.
 */
@Composable
fun UpdateInstallControls(
    state: UpdateInstallState,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onGrantPermission: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    showActions: Boolean = true,
) {
    when (state) {
        UpdateInstallState.Idle -> Unit
        is UpdateInstallState.Downloading -> Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val total = state.totalBytes
            if (total != null && total > 0) {
                LinearProgressIndicator(
                    progress = { (state.downloadedBytes.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(
                        R.string.update_downloading_percent,
                        (state.downloadedBytes * 100 / total).toInt().coerceIn(0, 100),
                        formatMb(state.downloadedBytes),
                        formatMb(total),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.update_downloading_unknown, formatMb(state.downloadedBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row {
                TextButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.common_cancel)) }
            }
        }
        is UpdateInstallState.Ready -> StatusWithAction(
            text = stringResource(R.string.update_ready, state.version),
            actionLabel = stringResource(R.string.update_install_now),
            onAction = onInstall,
            modifier = modifier,
            showAction = showActions,
        )
        is UpdateInstallState.NeedPermission -> StatusWithAction(
            text = stringResource(R.string.update_need_permission),
            actionLabel = stringResource(R.string.update_grant_permission),
            onAction = onGrantPermission,
            modifier = modifier,
            showAction = showActions,
        )
        is UpdateInstallState.Installing -> StatusWithAction(
            text = stringResource(R.string.update_installing),
            actionLabel = stringResource(R.string.update_install_now),
            onAction = onInstall,
            modifier = modifier,
            showAction = showActions,
        )
        is UpdateInstallState.Failed -> StatusWithAction(
            text = stringResource(R.string.update_failed, errorText(state.error)),
            actionLabel = stringResource(R.string.update_retry),
            onAction = onRetry,
            modifier = modifier,
            showAction = showActions,
        )
    }
}

@Composable
private fun StatusWithAction(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier,
    showAction: Boolean,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        if (showAction) {
            Row {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun errorText(error: UpdateInstallError): String = when (error) {
    UpdateInstallError.NoApkAsset -> stringResource(R.string.update_error_no_apk)
    is UpdateInstallError.Http -> stringResource(R.string.update_error_http, error.code)
    is UpdateInstallError.Network -> stringResource(R.string.update_error_network, error.detail)
    is UpdateInstallError.Storage -> stringResource(R.string.update_error_storage, error.detail)
    is UpdateInstallError.WrongPackage -> stringResource(R.string.update_error_wrong_package, error.detail)
    is UpdateInstallError.NotNewer -> stringResource(R.string.update_error_not_newer, error.archiveVersion)
    UpdateInstallError.InstallerUnavailable -> stringResource(R.string.update_error_no_installer)
}

@Composable
private fun formatMb(bytes: Long): String =
    stringResource(R.string.update_size_mb, String.format(Locale.getDefault(), "%.1f", bytes / 1_000_000.0))
