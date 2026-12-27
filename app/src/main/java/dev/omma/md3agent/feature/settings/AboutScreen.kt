package dev.omma.md3agent.feature.settings

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Code
import com.composables.icons.materialsymbols.rounded.Download
import com.composables.icons.materialsymbols.rounded.Face
import com.composables.icons.materialsymbols.rounded.Gavel
import com.composables.icons.materialsymbols.rounded.Open_in_new
import com.composables.icons.materialsymbols.rounded.Package_2
import dev.omma.md3agent.BuildConfig
import dev.omma.md3agent.R
import dev.omma.md3agent.data.updates.UpdateStatus
import dev.omma.md3agent.feature.updates.UpdateCard
import dev.omma.md3agent.feature.updates.UpdateCheckState
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.components.groupedListColors

@Composable
fun AboutScreen(onBack: () -> Unit, onSecret: () -> Unit) {
    val viewModel = appViewModel { AboutViewModel(it.updates, it.updateInstaller, it.settings) }
    val check by viewModel.check.collectAsStateWithLifecycle()
    val autoUpdateCheck by viewModel.autoUpdateCheck.collectAsStateWithLifecycle()
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val available = (check as? UpdateCheck.Done)?.status as? UpdateStatus.Available
    // Returning from the unknown-sources settings continues the install;
    // returning from the installer without a completed install re-offers it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    val links = listOf(
        AboutLink(MaterialSymbols.Rounded.Code, R.string.about_source, R.string.about_source_summary, SPARK_REPOSITORY_URL),
        AboutLink(MaterialSymbols.Rounded.Gavel, R.string.about_license, R.string.about_license_summary, "$SPARK_REPOSITORY_URL/blob/main/LICENSE"),
        AboutLink(MaterialSymbols.Rounded.Package_2, R.string.about_third_party, R.string.about_third_party_summary, "$SPARK_REPOSITORY_URL/blob/main/THIRD_PARTY.md"),
    )
    // Author row + link rows form the segmented group; the update card is
    // its own expressive surface above it, outside the group shapes.
    val total = links.size + 1

    SettingsScaffold(stringResource(R.string.settings_about), onBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            AppIdentity(onSecret, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp))
            // Hot update: its own expressive card (check / available /
            // downloading / installing / error), above the segmented group.
            // With root on the device the install itself is silent; the
            // controller falls back to the system installer on its own.
            UpdateCard(
                currentVersion = BuildConfig.VERSION_NAME,
                check = check.toCardState(),
                installState = installState,
                onCheck = viewModel::checkForUpdates,
                onUpdate = { available?.let(viewModel::startUpdate) },
                onCancelDownload = viewModel::cancelDownload,
                onInstall = viewModel::installDownloaded,
                onGrantPermission = viewModel::grantInstallPermission,
                onRetry = viewModel::retryUpdate,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            SwitchCard(
                icon = MaterialSymbols.Rounded.Download,
                title = stringResource(R.string.update_auto_check_title),
                summary = stringResource(R.string.update_auto_check_summary),
                checked = autoUpdateCheck,
                onCheckedChange = viewModel::setAutoUpdateCheck,
                shape = segmentShape(0, 1),
                modifier = Modifier.padding(bottom = 14.dp),
            )
            SegmentedListItem(
                onClick = {},
                shapes = ListItemDefaults.segmentedShapes(0, total),
                colors = groupedListColors(),
                leadingContent = { ShapeBadge(MaterialSymbols.Rounded.Face) },
                supportingContent = { Text(stringResource(R.string.about_author_summary)) },
            ) {
                Text(stringResource(R.string.about_author), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            links.forEachIndexed { index, link ->
                SegmentedListItem(
                    onClick = { context.openUrl(link.url) },
                    shapes = ListItemDefaults.segmentedShapes(index + 1, total),
                    colors = groupedListColors(),
                    leadingContent = { ShapeBadge(link.icon) },
                    supportingContent = { Text(stringResource(link.summary)) },
                    trailingContent = { Icon(MaterialSymbols.Rounded.Open_in_new, contentDescription = null) },
                ) { Text(stringResource(link.title), style = MaterialTheme.typography.titleMediumEmphasized) }
            }
        }
    }
}

@Composable
private fun AppIdentity(onSecret: () -> Unit, modifier: Modifier = Modifier) {
    val taps = rememberSecretTaps(onSecret)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = taps.squish.value
                    scaleY = taps.squish.value
                }
                .clickable(interactionSource = null, indication = null, onClick = taps::tap)
                .size(LOGO_SIZE)
                .clip(RoundedCornerShape(LOGO_CORNER_PERCENT))
                .background(colorResource(R.color.ic_launcher_background)),
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.requiredSize(LOGO_SIZE * ADAPTIVE_BLEED))
        }
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMediumEmphasized)
        Text(
            taps.remaining?.let { stringResource(R.string.about_logo_taps_left, it) }
                ?: stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun UpdateCheck.toCardState(): UpdateCheckState = when (this) {
    UpdateCheck.Idle -> UpdateCheckState.Idle
    UpdateCheck.Running -> UpdateCheckState.Running
    is UpdateCheck.Done -> when (val status = status) {
        is UpdateStatus.UpToDate -> UpdateCheckState.UpToDate(status.latest)
        is UpdateStatus.Available -> UpdateCheckState.Available(status.version, status.apkSizeBytes)
        UpdateStatus.NotPublished -> UpdateCheckState.NotPublished
        is UpdateStatus.Unreachable -> UpdateCheckState.Unreachable(status.reason)
    }
}

private data class AboutLink(val icon: ImageVector, @StringRes val title: Int, @StringRes val summary: Int, val url: String)

private fun Context.openUrl(url: String) = startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))

private const val SPARK_REPOSITORY_URL = "https://github.com/flexOwnerAL/Spark"

private val LOGO_SIZE = 96.dp
private const val LOGO_CORNER_PERCENT = 30
private const val ADAPTIVE_BLEED = 1.5f
