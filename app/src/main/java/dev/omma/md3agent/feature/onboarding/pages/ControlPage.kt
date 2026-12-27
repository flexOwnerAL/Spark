package dev.omma.md3agent.feature.onboarding.pages

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Data_usage
import com.composables.icons.materialsymbols.rounded.Extension
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Library_books
import com.composables.icons.materialsymbols.rounded.Neurology
import com.composables.icons.materialsymbols.rounded.Schedule
import com.composables.icons.materialsymbols.rounded.Settings
import com.composables.icons.materialsymbols.rounded.Speed
import dev.omma.md3agent.R
import dev.omma.md3agent.feature.onboarding.PageScaffold
import dev.omma.md3agent.feature.onboarding.reveal
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.theme.LayoutMotion

private enum class ControlCard(
    val icon: ImageVector,
    @StringRes val title: Int,
    @StringRes val body: Int,
) {
    STATS(MaterialSymbols.Rounded.Data_usage, R.string.onboarding_control_stats, R.string.onboarding_control_stats_body),
    SCHEDULE(MaterialSymbols.Rounded.Schedule, R.string.onboarding_control_schedule, R.string.onboarding_control_schedule_body),
    MEMORY(MaterialSymbols.Rounded.Neurology, R.string.onboarding_control_memory, R.string.onboarding_control_memory_body),
    PLUGINS(MaterialSymbols.Rounded.Extension, R.string.onboarding_control_plugins, R.string.onboarding_control_plugins_body),
}

/**
 * Tour of the dashboard tab («Пульт»): an interactive preview of what the
 * tab holds. Tapping a card expands it in place with the M3E morph; the
 * mock bottom bar underneath shows where the tab lives. Visual only —
 * no state is saved and nothing vibrates.
 */
@Composable
fun ControlPage() {
    var selected by remember { mutableStateOf(ControlCard.STATS) }
    PageScaffold(
        title = stringResource(R.string.onboarding_control_title),
        body = stringResource(R.string.onboarding_control_body),
        icon = MaterialSymbols.Rounded.Speed,
    ) {
        ControlCard.entries.forEachIndexed { index, card ->
            ControlCardRow(
                card = card,
                selected = card == selected,
                onSelect = { selected = card },
                modifier = Modifier.reveal(2 + index),
            )
        }
        BottomBarPreview(Modifier.reveal(2 + ControlCard.entries.size))
    }
}

@Composable
private fun ControlCardRow(card: ControlCard, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        animationSpec = LayoutMotion.settle(),
        label = "controlCardContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = LayoutMotion.settle(),
        label = "controlCardContent",
    )
    // Selected card corners tighten (rounded -> squarer), the same M3E
    // shape language as the held bottom-nav indicator.
    val corner by animateDpAsState(
        targetValue = if (selected) 16.dp else 28.dp,
        animationSpec = LayoutMotion.settle(),
        label = "controlCardCorner",
    )
    Surface(
        shape = RoundedCornerShape(corner),
        color = container,
        contentColor = content,
        modifier = modifier
            .fillMaxWidth()
            .morphPress(restRadius = 28.dp, pressedRadius = 12.dp)
            .clickable(role = Role.RadioButton, onClick = onSelect),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(if (selected) 12.dp else 16.dp),
                    color = if (selected) colors.primary else colors.surfaceContainerHighest,
                    contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(card.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
                Text(
                    stringResource(card.title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.weight(1f),
                )
            }
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(LayoutMotion.settle()) + expandVertically(LayoutMotion.settle()),
                exit = fadeOut(LayoutMotion.settle()) + shrinkVertically(LayoutMotion.settle()),
            ) {
                Text(
                    stringResource(card.body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = content.copy(alpha = 0.85f),
                )
            }
        }
    }
}

/** A miniature of the real bottom bar, with the new tab lit up. */
@Composable
private fun BottomBarPreview(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = colors.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewTab(MaterialSymbols.Rounded.Forum, R.string.home_title, selected = false)
                PreviewTab(MaterialSymbols.Rounded.Library_books, R.string.files_title, selected = false)
                PreviewTab(MaterialSymbols.Rounded.Speed, R.string.dashboard_title, selected = true)
                PreviewTab(MaterialSymbols.Rounded.Settings, R.string.settings_title, selected = false)
            }
        }
        Text(
            stringResource(R.string.onboarding_control_where),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
private fun PreviewTab(icon: ImageVector, @StringRes label: Int, selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(if (selected) 14.dp else 24.dp),
        color = if (selected) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
    ) {
        Row(
            Modifier.padding(horizontal = if (selected) 14.dp else 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            if (selected) {
                Text(stringResource(label), style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1)
            }
        }
    }
}
