package dev.omma.md3agent.feature.updates

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_forward
import com.composables.icons.materialsymbols.rounded.Check_circle
import com.composables.icons.materialsymbols.rounded.Close
import com.composables.icons.materialsymbols.rounded.Download
import com.composables.icons.materialsymbols.rounded.Error
import com.composables.icons.materialsymbols.rounded.Install_mobile
import com.composables.icons.materialsymbols.rounded.Refresh
import com.composables.icons.materialsymbols.rounded.Shield_lock
import com.composables.icons.materialsymbols.rounded.System_update
import dev.omma.md3agent.R
import dev.omma.md3agent.data.updates.UpdateInstallError
import dev.omma.md3agent.data.updates.UpdateInstallState
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.theme.LayoutMotion
import java.util.Locale

/** Update-check outcome as the About card renders it (mapped from the ViewModel state). */
sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Running : UpdateCheckState
    data class UpToDate(val latest: String) : UpdateCheckState
    data class Available(val version: String, val apkSizeBytes: Long?) : UpdateCheckState
    data object NotPublished : UpdateCheckState
    data class Unreachable(val reason: String) : UpdateCheckState
}

/**
 * The «Обновить» card on the About screen. One expressive surface for every
 * hot-update state — check, available, downloading, installing (silent
 * root or system installer), permission, error — with the version route
 * (current → new), a wavy M3E progress with percent and size, and real
 * filled/tonal/outlined buttons. Visual only, never haptics.
 */
@Composable
fun UpdateCard(
    currentVersion: String,
    check: UpdateCheckState,
    installState: UpdateInstallState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onGrantPermission: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = cardContent(check, installState, onCheck, onUpdate, onInstall, onGrantPermission, onRetry)
    val containerColor by animateColorAsState(content.containerColor, label = "updateCardContainer")
    val contentColor by animateColorAsState(content.contentColor, label = "updateCardContent")
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(20.dp).animateContentSize(LayoutMotion.settle()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ShapeBadge(
                    icon = content.icon,
                    size = BADGE_SIZE,
                    containerColor = content.badgeContainerColor,
                    contentColor = content.badgeContentColor,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(content.title, style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        content.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = SUBTITLE_ALPHA),
                    )
                }
                if (content.busy) LoadingIndicator(Modifier.size(BUSY_SIZE))
            }

            content.targetVersion?.let { target ->
                VersionRoute(currentVersion = currentVersion, targetVersion = target, contentColor = contentColor)
            }

            if (installState is UpdateInstallState.Downloading) {
                DownloadProgress(installState, contentColor)
            }

            when {
                installState is UpdateInstallState.Downloading -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onCancelDownload,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.heightIn(min = BUTTON_HEIGHT)
                            .morphPress(restRadius = 28.dp, pressedRadius = 4.dp),
                    ) {
                        Icon(MaterialSymbols.Rounded.Close, contentDescription = null, modifier = Modifier.size(BUTTON_ICON_SIZE))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.common_cancel), style = MaterialTheme.typography.labelLarge)
                    }
                }
                else -> content.primaryAction?.let { action ->
                    if (action.tonal) {
                        FilledTonalButton(
                            onClick = action.onClick,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)
                                .morphPress(restRadius = 28.dp, pressedRadius = 4.dp),
                        ) { ActionLabel(action) }
                    } else {
                        Button(
                            onClick = action.onClick,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)
                                .morphPress(restRadius = 28.dp, pressedRadius = 4.dp),
                        ) { ActionLabel(action) }
                    }
                }
            }
        }
    }
}

private data class CardAction(
    val label: String,
    val icon: ImageVector,
    val tonal: Boolean = false,
    val onClick: () -> Unit,
)

private data class CardContent(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val targetVersion: String?,
    val containerColor: Color,
    val contentColor: Color,
    val badgeContainerColor: Color,
    val badgeContentColor: Color,
    val busy: Boolean = false,
    val primaryAction: CardAction? = null,
)

@Composable
private fun cardContent(
    check: UpdateCheckState,
    installState: UpdateInstallState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
    onGrantPermission: () -> Unit,
    onRetry: () -> Unit,
): CardContent {
    val colors = MaterialTheme.colorScheme
    // Install progress wins over the check result: once a download/install
    // is running, the card is about that, not about the last check.
    return when (installState) {
        is UpdateInstallState.Downloading -> CardContent(
            icon = MaterialSymbols.Rounded.Download,
            title = stringResource(R.string.update_card_downloading_title),
            subtitle = stringResource(R.string.update_card_available_subtitle),
            targetVersion = installState.version,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            badgeContainerColor = colors.primary,
            badgeContentColor = colors.onPrimary,
        )
        is UpdateInstallState.Ready -> CardContent(
            icon = MaterialSymbols.Rounded.Install_mobile,
            title = stringResource(R.string.update_card_ready_title),
            subtitle = stringResource(R.string.update_card_ready_subtitle),
            targetVersion = installState.version,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            badgeContainerColor = colors.primary,
            badgeContentColor = colors.onPrimary,
            primaryAction = CardAction(
                label = stringResource(R.string.update_install_now),
                icon = MaterialSymbols.Rounded.Install_mobile,
                onClick = onInstall,
            ),
        )
        is UpdateInstallState.NeedPermission -> CardContent(
            icon = MaterialSymbols.Rounded.Shield_lock,
            title = stringResource(R.string.update_card_permission_title),
            subtitle = stringResource(R.string.update_need_permission),
            targetVersion = installState.version,
            containerColor = colors.tertiaryContainer,
            contentColor = colors.onTertiaryContainer,
            badgeContainerColor = colors.tertiary,
            badgeContentColor = colors.onTertiary,
            primaryAction = CardAction(
                label = stringResource(R.string.update_grant_permission),
                icon = MaterialSymbols.Rounded.Shield_lock,
                onClick = onGrantPermission,
            ),
        )
        is UpdateInstallState.InstallingRoot -> CardContent(
            icon = MaterialSymbols.Rounded.System_update,
            title = stringResource(R.string.update_card_installing_title),
            subtitle = stringResource(R.string.update_installing_root),
            targetVersion = installState.version,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            badgeContainerColor = colors.primary,
            badgeContentColor = colors.onPrimary,
            busy = true,
        )
        is UpdateInstallState.Installing -> CardContent(
            icon = MaterialSymbols.Rounded.System_update,
            title = stringResource(R.string.update_card_installing_title),
            subtitle = stringResource(R.string.update_installing),
            targetVersion = installState.version,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            badgeContainerColor = colors.primary,
            badgeContentColor = colors.onPrimary,
            primaryAction = CardAction(
                label = stringResource(R.string.update_install_now),
                icon = MaterialSymbols.Rounded.Install_mobile,
                onClick = onInstall,
            ),
        )
        is UpdateInstallState.Failed -> CardContent(
            icon = MaterialSymbols.Rounded.Error,
            title = stringResource(R.string.update_card_failed_title),
            subtitle = errorText(installState.error),
            targetVersion = installState.version,
            containerColor = colors.errorContainer,
            contentColor = colors.onErrorContainer,
            badgeContainerColor = colors.error,
            badgeContentColor = colors.onError,
            primaryAction = CardAction(
                label = stringResource(R.string.update_retry),
                icon = MaterialSymbols.Rounded.Refresh,
                onClick = onRetry,
            ),
        )
        UpdateInstallState.Idle -> when (check) {
            UpdateCheckState.Idle -> CardContent(
                icon = MaterialSymbols.Rounded.System_update,
                title = stringResource(R.string.about_check_updates),
                subtitle = stringResource(R.string.about_update_idle),
                targetVersion = null,
                containerColor = colors.surfaceContainer,
                contentColor = colors.onSurface,
                badgeContainerColor = colors.primaryContainer,
                badgeContentColor = colors.onPrimaryContainer,
                primaryAction = CardAction(
                    label = stringResource(R.string.update_check_now),
                    icon = MaterialSymbols.Rounded.Refresh,
                    tonal = true,
                    onClick = onCheck,
                ),
            )
            UpdateCheckState.Running -> CardContent(
                icon = MaterialSymbols.Rounded.System_update,
                title = stringResource(R.string.about_update_running),
                subtitle = stringResource(R.string.about_update_idle),
                targetVersion = null,
                containerColor = colors.surfaceContainer,
                contentColor = colors.onSurface,
                badgeContainerColor = colors.primaryContainer,
                badgeContentColor = colors.onPrimaryContainer,
                busy = true,
            )
            is UpdateCheckState.UpToDate -> CardContent(
                icon = MaterialSymbols.Rounded.Check_circle,
                title = stringResource(R.string.update_card_uptodate_title),
                subtitle = stringResource(R.string.about_update_latest, check.latest),
                targetVersion = null,
                containerColor = colors.surfaceContainer,
                contentColor = colors.onSurface,
                badgeContainerColor = colors.primaryContainer,
                badgeContentColor = colors.onPrimaryContainer,
                primaryAction = CardAction(
                    label = stringResource(R.string.update_check_again),
                    icon = MaterialSymbols.Rounded.Refresh,
                    tonal = true,
                    onClick = onCheck,
                ),
            )
            is UpdateCheckState.Available -> CardContent(
                icon = MaterialSymbols.Rounded.System_update,
                title = stringResource(R.string.update_prompt_title),
                subtitle = check.apkSizeBytes?.let { size ->
                    stringResource(R.string.update_card_available_subtitle_size, formatMb(size))
                } ?: stringResource(R.string.update_card_available_subtitle),
                targetVersion = check.version,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                badgeContainerColor = colors.primary,
                badgeContentColor = colors.onPrimary,
                primaryAction = CardAction(
                    label = stringResource(R.string.update_prompt_install),
                    icon = MaterialSymbols.Rounded.Download,
                    onClick = onUpdate,
                ),
            )
            UpdateCheckState.NotPublished -> CardContent(
                icon = MaterialSymbols.Rounded.System_update,
                title = stringResource(R.string.about_check_updates),
                subtitle = stringResource(R.string.about_update_not_published),
                targetVersion = null,
                containerColor = colors.surfaceContainer,
                contentColor = colors.onSurface,
                badgeContainerColor = colors.primaryContainer,
                badgeContentColor = colors.onPrimaryContainer,
                primaryAction = CardAction(
                    label = stringResource(R.string.update_check_again),
                    icon = MaterialSymbols.Rounded.Refresh,
                    tonal = true,
                    onClick = onCheck,
                ),
            )
            is UpdateCheckState.Unreachable -> CardContent(
                icon = MaterialSymbols.Rounded.Error,
                title = stringResource(R.string.update_card_check_failed_title),
                subtitle = stringResource(R.string.about_update_unreachable, check.reason),
                targetVersion = null,
                containerColor = colors.errorContainer,
                contentColor = colors.onErrorContainer,
                badgeContainerColor = colors.error,
                badgeContentColor = colors.onError,
                primaryAction = CardAction(
                    label = stringResource(R.string.update_retry),
                    icon = MaterialSymbols.Rounded.Refresh,
                    onClick = onCheck,
                ),
            )
        }
    }
}

@Composable
private fun ActionLabel(action: CardAction) {
    Icon(action.icon, contentDescription = null, modifier = Modifier.size(BUTTON_ICON_SIZE))
    Spacer(Modifier.width(8.dp))
    Text(action.label, style = MaterialTheme.typography.labelLarge)
}

/** Current version chip → new version chip. */
@Composable
private fun VersionRoute(currentVersion: String, targetVersion: String, contentColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VersionChip(
            text = currentVersion,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            MaterialSymbols.Rounded.Arrow_forward,
            contentDescription = null,
            tint = contentColor.copy(alpha = SUBTITLE_ALPHA),
            modifier = Modifier.size(20.dp),
        )
        VersionChip(
            text = targetVersion,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = MaterialSymbols.Rounded.System_update,
        )
    }
}

@Composable
private fun VersionChip(text: String, containerColor: Color, contentColor: Color, icon: ImageVector? = null) {
    Surface(shape = RoundedCornerShape(percent = 50), color = containerColor, contentColor = contentColor) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Wavy M3E progress with a big percent and the downloaded/total size. */
@Composable
private fun DownloadProgress(state: UpdateInstallState.Downloading, contentColor: Color) {
    val total = state.totalBytes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (total != null && total > 0) {
            val fraction = (state.downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
                label = "updateDownloadProgress",
            )
            LinearWavyProgressIndicator(
                progress = { animatedFraction },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = contentColor.copy(alpha = TRACK_ALPHA),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${(state.downloadedBytes * 100 / total).toInt().coerceIn(0, 100)}%",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(
                        R.string.update_progress_size,
                        formatMb(state.downloadedBytes),
                        formatMb(total),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor.copy(alpha = SUBTITLE_ALPHA),
                )
            }
        } else {
            LinearWavyProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = contentColor.copy(alpha = TRACK_ALPHA),
            )
            Text(
                stringResource(R.string.update_downloaded_size, formatMb(state.downloadedBytes)),
                style = MaterialTheme.typography.labelLarge,
                color = contentColor.copy(alpha = SUBTITLE_ALPHA),
            )
        }
    }
}

/**
 * Progress / permission / error block for the update prompt dialog. The
 * dialog drives install/grant/retry from its confirm button, so it passes
 * [showActions] = false; cancelling a download is always shown here.
 * The About screen uses the full [UpdateCard] instead.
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
    val contentColor = MaterialTheme.colorScheme.onSurface
    when (state) {
        UpdateInstallState.Idle -> Unit
        is UpdateInstallState.Downloading -> Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DownloadProgress(state, contentColor)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onCancelDownload,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp),
                ) {
                    Icon(MaterialSymbols.Rounded.Close, contentDescription = null, modifier = Modifier.size(BUTTON_ICON_SIZE))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
        is UpdateInstallState.Ready -> StatusWithAction(
            text = stringResource(R.string.update_card_ready_subtitle),
            actionLabel = stringResource(R.string.update_install_now),
            actionIcon = MaterialSymbols.Rounded.Install_mobile,
            onAction = onInstall,
            modifier = modifier,
            showAction = showActions,
        )
        is UpdateInstallState.NeedPermission -> StatusWithAction(
            text = stringResource(R.string.update_need_permission),
            actionLabel = stringResource(R.string.update_grant_permission),
            actionIcon = MaterialSymbols.Rounded.Shield_lock,
            onAction = onGrantPermission,
            modifier = modifier,
            showAction = showActions,
        )
        is UpdateInstallState.InstallingRoot -> Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LoadingIndicator(Modifier.size(BUSY_SIZE))
            Text(stringResource(R.string.update_installing_root), style = MaterialTheme.typography.bodyMedium)
        }
        is UpdateInstallState.Installing -> StatusWithAction(
            text = stringResource(R.string.update_installing),
            actionLabel = stringResource(R.string.update_install_now),
            actionIcon = MaterialSymbols.Rounded.Install_mobile,
            onAction = onInstall,
            modifier = modifier,
            showAction = showActions,
        )
        is UpdateInstallState.Failed -> StatusWithAction(
            text = errorText(state.error),
            actionLabel = stringResource(R.string.update_retry),
            actionIcon = MaterialSymbols.Rounded.Refresh,
            onAction = onRetry,
            modifier = modifier,
            showAction = showActions,
            isError = true,
        )
    }
}

@Composable
private fun StatusWithAction(
    text: String,
    actionLabel: String,
    actionIcon: ImageVector,
    onAction: () -> Unit,
    modifier: Modifier,
    showAction: Boolean,
    isError: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isError) {
                Icon(
                    MaterialSymbols.Rounded.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (showAction) {
            FilledTonalButton(
                onClick = onAction,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp),
            ) {
                Icon(actionIcon, contentDescription = null, modifier = Modifier.size(BUTTON_ICON_SIZE))
                Spacer(Modifier.width(8.dp))
                Text(actionLabel)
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

private val BADGE_SIZE = 48.dp
private val BUSY_SIZE = 36.dp
private val BUTTON_HEIGHT = 52.dp
private val BUTTON_ICON_SIZE = 20.dp
private const val SUBTITLE_ALPHA = 0.75f
private const val TRACK_ALPHA = 0.18f
