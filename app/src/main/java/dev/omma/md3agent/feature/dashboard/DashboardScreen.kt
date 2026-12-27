package dev.omma.md3agent.feature.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Bolt
import com.composables.icons.materialsymbols.rounded.Chevron_right
import com.composables.icons.materialsymbols.rounded.Data_usage
import com.composables.icons.materialsymbols.rounded.Edit_square
import com.composables.icons.materialsymbols.rounded.Extension
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Handyman
import com.composables.icons.materialsymbols.rounded.Hub
import com.composables.icons.materialsymbols.rounded.Library_books
import com.composables.icons.materialsymbols.rounded.Neurology
import com.composables.icons.materialsymbols.rounded.Notifications_active
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Refresh
import com.composables.icons.materialsymbols.rounded.Schedule
import com.composables.icons.materialsymbols.rounded.Smart_toy
import com.composables.icons.materialsymbols.rounded.System_update
import dev.omma.md3agent.BuildConfig
import dev.omma.md3agent.R
import dev.omma.md3agent.data.updates.UpdateStatus
import dev.omma.md3agent.feature.main.MainNavBarClearance
import dev.omma.md3agent.feature.main.MainTab
import dev.omma.md3agent.feature.main.ScrollToTopOnReselect
import dev.omma.md3agent.feature.settings.SettingsDestinations
import dev.omma.md3agent.feature.settings.UpdateCheck
import dev.omma.md3agent.llm.ProviderUsage
import dev.omma.md3agent.llm.ProviderUsageStatus
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.components.groupedListColors
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.theme.LayoutMotion
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * «Пульт» — the agent dashboard tab, right after Library. A read-only
 * overview assembled from existing data (usage/tokens, scheduled tasks,
 * reminders, memory, plugins, tools, updates, recent chats); every card
 * navigates to the real screen behind it. No vibration is added here.
 */
@Composable
fun DashboardScreen(
    destinations: SettingsDestinations,
    onNewChat: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenChat: (chatId: String) -> Unit,
) {
    val viewModel = appViewModel {
        DashboardViewModel(
            it.settings, it.chats, it.scheduled, it.reminders, it.memories,
            it.plugins, it.conversations, it.tools, it.providerUsage, it.updates,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val topBarScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    ScrollToTopOnReselect(MainTab.DASHBOARD, listState)

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(R.string.dashboard_title)) },
                subtitle = { Text(stringResource(R.string.dashboard_subtitle)) },
                scrollBehavior = topBarScroll,
            )
        },
    ) { padding ->
        val current = state ?: return@Scaffold
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = MainNavBarClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "hero") {
                HeroCard(current, usage, onClick = destinations.models, modifier = Modifier.animateItem())
            }

            item(key = "usage-header") { SectionHeader(stringResource(R.string.dashboard_section_usage)) }
            item(key = "usage") { UsageCard(current, modifier = Modifier.animateItem()) }

            item(key = "next-header") { SectionHeader(stringResource(R.string.dashboard_section_next)) }
            item(key = "scheduled") {
                val next = current.scheduled.firstOrNull { it.enabled }
                NavRow(
                    icon = MaterialSymbols.Rounded.Schedule,
                    title = stringResource(R.string.dashboard_scheduled),
                    summary = when {
                        current.scheduled.isEmpty() -> stringResource(R.string.dashboard_scheduled_none)
                        next != null -> stringResource(
                            R.string.dashboard_scheduled_next,
                            next.title.ifBlank { next.describe() },
                            formatAt(next.nextRunAt),
                        ) + " · " + stringResource(
                            R.string.dashboard_scheduled_count,
                            current.scheduled.count { it.enabled }, current.scheduled.size,
                        )
                        else -> stringResource(
                            R.string.dashboard_scheduled_count,
                            0, current.scheduled.size,
                        )
                    },
                    onClick = destinations.scheduled,
                    modifier = Modifier.animateItem(),
                )
            }
            item(key = "reminders") {
                val next = current.reminders.firstOrNull()
                NavRow(
                    icon = MaterialSymbols.Rounded.Notifications_active,
                    title = stringResource(R.string.settings_reminders),
                    summary = if (next == null) {
                        stringResource(R.string.dashboard_reminders_none)
                    } else {
                        stringResource(R.string.dashboard_reminders_next, next.text, formatAt(next.triggerAt))
                    },
                    onClick = destinations.reminders,
                    modifier = Modifier.animateItem(),
                )
            }

            item(key = "agent-header") { SectionHeader(stringResource(R.string.dashboard_section_agent)) }
            item(key = "memory") {
                NavRow(
                    icon = MaterialSymbols.Rounded.Neurology,
                    title = stringResource(R.string.settings_memory),
                    summary = if (current.memories == 0) {
                        stringResource(R.string.dashboard_memory_none)
                    } else {
                        stringResource(R.string.dashboard_memory_count, current.memories, current.instantMemories)
                    },
                    onClick = destinations.memory,
                    modifier = Modifier.animateItem(),
                )
            }
            item(key = "plugins") {
                NavRow(
                    icon = MaterialSymbols.Rounded.Extension,
                    title = stringResource(R.string.settings_plugins),
                    summary = if (current.plugins.isEmpty()) {
                        stringResource(R.string.dashboard_plugins_none)
                    } else {
                        stringResource(
                            R.string.dashboard_plugins_count,
                            current.plugins.count { it.enabled }, current.plugins.size,
                        )
                    },
                    onClick = destinations.plugins,
                    modifier = Modifier.animateItem(),
                )
            }
            item(key = "tools") {
                NavRow(
                    icon = MaterialSymbols.Rounded.Handyman,
                    title = stringResource(R.string.settings_tools),
                    summary = stringResource(R.string.dashboard_tools_count, current.toolsEnabled, current.toolsTotal),
                    onClick = destinations.tools,
                    modifier = Modifier.animateItem(),
                )
            }

            item(key = "recent-header") { SectionHeader(stringResource(R.string.dashboard_section_recent)) }
            if (current.recentChats.isEmpty()) {
                item(key = "recent-empty") {
                    Text(
                        stringResource(R.string.dashboard_recent_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            } else {
                items(current.recentChats, key = { "chat-${it.id}" }) { chat ->
                    NavRow(
                        icon = MaterialSymbols.Rounded.Forum,
                        title = chat.title.ifBlank { stringResource(R.string.home_title) },
                        summary = chat.lastMessage?.lineSequence()?.firstOrNull().orEmpty(),
                        onClick = { onOpenChat(chat.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            item(key = "quick-header") { SectionHeader(stringResource(R.string.dashboard_section_quick)) }
            item(key = "quick") {
                QuickActions(
                    onNewChat = onNewChat,
                    onOpenLibrary = onOpenLibrary,
                    onAppearance = destinations.appearance,
                    onModels = destinations.models,
                    modifier = Modifier.animateItem(),
                )
            }

            item(key = "updates-header") { SectionHeader(stringResource(R.string.dashboard_section_updates)) }
            item(key = "updates") {
                UpdatesCard(
                    check = updateCheck,
                    onCheck = viewModel::checkForUpdates,
                    onOpen = destinations.about,
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun HeroCard(state: DashboardState, usage: ProviderUsage?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .morphPress(restRadius = 28.dp, pressedRadius = 12.dp)
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ShapeBadge(
                    MaterialSymbols.Rounded.Smart_toy,
                    size = 56.dp,
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        state.agentName.ifBlank { stringResource(R.string.dashboard_title) },
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (state.modelId != null) {
                            stringResource(
                                R.string.dashboard_agent_model,
                                state.providerName.orEmpty(),
                                state.modelId,
                            )
                        } else {
                            stringResource(R.string.dashboard_no_model)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(MaterialSymbols.Rounded.Chevron_right, contentDescription = null)
            }
            val status = when {
                state.needsInput > 0 -> stringResource(R.string.dashboard_needs_input, state.needsInput)
                state.working > 0 -> stringResource(R.string.dashboard_working, state.working)
                else -> stringResource(R.string.dashboard_idle)
            }
            AnimatedContent(
                targetState = status,
                transitionSpec = {
                    (fadeIn(LayoutMotion.settle()) + slideInVertically(LayoutMotion.settle()) { it / 2 })
                        .togetherWith(fadeOut(LayoutMotion.settle()) + slideOutVertically(LayoutMotion.settle()) { -it / 2 })
                },
                label = "dashboardStatus",
            ) { text ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(MaterialSymbols.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(text, style = MaterialTheme.typography.titleMediumEmphasized)
                }
            }
            usageLine(usage)?.let { line ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(MaterialSymbols.Rounded.Data_usage, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Provider balance/usage, only when the provider actually reported numbers. */
@Composable
private fun usageLine(usage: ProviderUsage?): String? {
    if (usage == null || usage.status != ProviderUsageStatus.OK) return null
    return when {
        usage.requestsUsed != null && usage.totalTokens != null -> stringResource(
            R.string.dashboard_provider_requests,
            compact(usage.requestsUsed), compact(usage.totalTokens),
        )
        usage.balanceUsd != null -> stringResource(R.string.dashboard_balance, money(usage.balanceUsd))
        usage.remainingUsd != null -> stringResource(R.string.dashboard_balance, money(usage.remainingUsd))
        usage.usedUsd != null -> stringResource(R.string.dashboard_used, money(usage.usedUsd))
        usage.usedUnits != null && usage.limitUnits != null ->
            "${compact(usage.usedUnits)} / ${compact(usage.limitUnits)}"
        else -> null
    }
}

@Composable
private fun UsageCard(state: DashboardState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BigStat(
                    value = compact(state.tokens.today),
                    label = stringResource(R.string.dashboard_tokens_today),
                    modifier = Modifier.weight(1f),
                )
                BigStat(
                    value = compact(state.tokens.total),
                    label = stringResource(R.string.dashboard_tokens_total),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                stringResource(
                    R.string.dashboard_tokens_detail,
                    compact(state.tokens.prompt), compact(state.tokens.completion), compact(state.tokens.cached),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SmallStat(state.chats.toString(), stringResource(R.string.dashboard_chats), Modifier.weight(1f))
                SmallStat(compact(state.tokens.replies), stringResource(R.string.dashboard_replies), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BigStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (fadeIn(LayoutMotion.settle()) + slideInVertically(LayoutMotion.settle()) { it / 2 })
                    .togetherWith(fadeOut(LayoutMotion.settle()) + slideOutVertically(LayoutMotion.settle()) { -it / 2 })
            },
            label = "dashboardBigStat",
        ) { text ->
            Text(text, style = MaterialTheme.typography.displaySmallEmphasized, maxLines = 1)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SmallStat(value: String, label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(value, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NavRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(0, 1),
        colors = groupedListColors(),
        leadingContent = { ShapeBadge(icon) },
        trailingContent = {
            Icon(
                MaterialSymbols.Rounded.Chevron_right,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        supportingContent = if (summary.isBlank()) null else {
            { Text(summary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        },
        modifier = modifier.morphPress(restRadius = 16.dp, pressedRadius = 6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActions(
    onNewChat: () -> Unit,
    onOpenLibrary: () -> Unit,
    onAppearance: () -> Unit,
    onModels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(onClick = onNewChat, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 10.dp)) {
            Icon(MaterialSymbols.Rounded.Edit_square, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.home_new_chat), modifier = Modifier.padding(start = 8.dp))
        }
        FilledTonalButton(onClick = onOpenLibrary, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 10.dp)) {
            Icon(MaterialSymbols.Rounded.Library_books, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.dashboard_quick_library), modifier = Modifier.padding(start = 8.dp))
        }
        FilledTonalButton(onClick = onAppearance, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 10.dp)) {
            Icon(MaterialSymbols.Rounded.Palette, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.dashboard_quick_appearance), modifier = Modifier.padding(start = 8.dp))
        }
        FilledTonalButton(onClick = onModels, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 10.dp)) {
            Icon(MaterialSymbols.Rounded.Hub, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.dashboard_quick_models), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun UpdatesCard(
    check: UpdateCheck,
    onCheck: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val available = (check as? UpdateCheck.Done)?.status as? UpdateStatus.Available
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (available != null) colors.tertiaryContainer else colors.surfaceContainer,
        contentColor = if (available != null) colors.onTertiaryContainer else colors.onSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ShapeBadge(
                    MaterialSymbols.Rounded.System_update,
                    containerColor = if (available != null) colors.tertiary else colors.primaryContainer,
                    contentColor = if (available != null) colors.onTertiary else colors.onPrimaryContainer,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.dashboard_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                    val statusText = when (check) {
                        UpdateCheck.Idle -> null
                        UpdateCheck.Running -> stringResource(R.string.dashboard_update_checking)
                        is UpdateCheck.Done -> when (val status = check.status) {
                            is UpdateStatus.Available ->
                                stringResource(R.string.dashboard_update_available, status.version)
                            is UpdateStatus.UpToDate -> stringResource(R.string.dashboard_update_latest)
                            UpdateStatus.NotPublished -> stringResource(R.string.dashboard_update_latest)
                            is UpdateStatus.Unreachable -> stringResource(R.string.dashboard_update_unreachable)
                        }
                    }
                    AnimatedContent(
                        targetState = statusText,
                        transitionSpec = { fadeIn(LayoutMotion.settle()).togetherWith(fadeOut(LayoutMotion.settle())) },
                        label = "dashboardUpdateStatus",
                    ) { text ->
                        if (text != null) {
                            Text(text, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Box(Modifier.size(0.dp))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (available != null) {
                    Button(onClick = onOpen, modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 10.dp)) {
                        Text(stringResource(R.string.dashboard_update_open))
                    }
                }
                FilledTonalButton(
                    onClick = onCheck,
                    enabled = check != UpdateCheck.Running,
                    modifier = Modifier.morphPress(restRadius = 24.dp, pressedRadius = 10.dp),
                ) {
                    Icon(MaterialSymbols.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.dashboard_update_check), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun formatAt(millis: Long?): String {
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault()) }
    return remember(millis) { millis?.let { format.format(Date(it)) } ?: "—" }
}

/** 950 -> "950", 12_400 -> "12.4k", 3_200_000 -> "3.2M". */
private fun compact(value: Long): String {
    val abs = abs(value)
    fun scaled(divisor: Long, suffix: String): String {
        val scaled = value.toDouble() / divisor
        val text = if (abs(scaled) >= 100) "%.0f".format(Locale.US, scaled) else "%.1f".format(Locale.US, scaled)
        return text.removeSuffix(".0") + suffix
    }
    return when {
        abs < 1_000 -> value.toString()
        abs < 1_000_000 -> scaled(1_000, "k")
        abs < 1_000_000_000 -> scaled(1_000_000, "M")
        else -> scaled(1_000_000_000, "B")
    }
}

private fun money(value: Double): String = "\$%.2f".format(Locale.US, value)
