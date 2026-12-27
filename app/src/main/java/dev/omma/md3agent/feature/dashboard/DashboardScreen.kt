package dev.omma.md3agent.feature.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.R
import dev.omma.md3agent.feature.main.MainNavBarClearance
import dev.omma.md3agent.feature.main.MainTab
import dev.omma.md3agent.feature.main.ScrollToTopOnReselect
import dev.omma.md3agent.llm.ProviderUsage
import dev.omma.md3agent.llm.ProviderUsageStatus
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.theme.LayoutMotion
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * «Статистика» — usage only: tokens, requests, messages, chats, models,
 * tools and reply times over a selectable period, plus the provider's own
 * usage report when it shares one. Nothing else lives on this tab, and no
 * vibration is added here.
 */
@Composable
fun DashboardScreen() {
    val viewModel = appViewModel { DashboardViewModel(it.settings, it.chats, it.providerUsage) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    var periodName by rememberSaveable { mutableStateOf(StatsPeriod.WEEK.name) }
    val period = StatsPeriod.entries.firstOrNull { it.name == periodName } ?: StatsPeriod.WEEK
    val topBarScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    ScrollToTopOnReselect(MainTab.DASHBOARD, listState)

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(R.string.dashboard_title)) },
                subtitle = { Text(stringResource(R.string.stats_subtitle)) },
                scrollBehavior = topBarScroll,
            )
        },
    ) { padding ->
        val current = state
        if (current == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        val stats = current.period(period)
        val provider = providerRows(usage)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = MainNavBarClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "period") {
                PeriodSelector(period, onSelect = { periodName = it.name }, modifier = Modifier.animateItem())
            }
            if (current.isEmpty) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.stats_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp),
                    )
                }
            } else {
                item(key = "overview") {
                    OverviewCard(current, stats, modifier = Modifier.animateItem())
                }

                item(key = "chart-header") { SectionHeader(stringResource(R.string.stats_section_chart)) }
                item(key = "chart") {
                    ChartCard(stats, period, modifier = Modifier.animateItem())
                }

                item(key = "models-header") { SectionHeader(stringResource(R.string.stats_section_models)) }
                item(key = "models") {
                    ModelsCard(stats, modifier = Modifier.animateItem())
                }

                item(key = "tools-header") { SectionHeader(stringResource(R.string.stats_section_tools)) }
                item(key = "tools") {
                    ToolsCard(stats, modifier = Modifier.animateItem())
                }

                item(key = "time-header") { SectionHeader(stringResource(R.string.stats_section_time)) }
                item(key = "time") {
                    ReplyTimeCard(stats, modifier = Modifier.animateItem())
                }

                item(key = "activity-header") { SectionHeader(stringResource(R.string.stats_section_activity)) }
                item(key = "activity") {
                    ActivityCard(current, stats, modifier = Modifier.animateItem())
                }
            }

            provider.takeIf { it.isNotEmpty() }?.let { rows ->
                item(key = "provider-header") { SectionHeader(stringResource(R.string.stats_section_provider)) }
                item(key = "provider") {
                    StatsCard(Modifier.animateItem()) {
                        rows.forEachIndexed { index, (label, value) ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailRow(label, value)
                        }
                    }
                }
            }

            item(key = "footnote") {
                Text(
                    stringResource(R.string.stats_footnote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun PeriodSelector(period: StatsPeriod, onSelect: (StatsPeriod) -> Unit, modifier: Modifier = Modifier) {
    val labels = listOf(
        StatsPeriod.DAY to R.string.stats_period_day,
        StatsPeriod.WEEK to R.string.stats_period_week,
        StatsPeriod.MONTH to R.string.stats_period_month,
        StatsPeriod.ALL to R.string.stats_period_all,
    )
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        labels.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == period,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                label = { Text(stringResource(label), maxLines = 1) },
            )
        }
    }
}

@Composable
private fun OverviewCard(state: StatsState, stats: PeriodStats, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AnimatedNumber(compact(stats.totalTokens), style = MaterialTheme.typography.displaySmallEmphasized)
                Text(
                    stringResource(R.string.stats_tokens_period) + " · " + exact(stats.totalTokens),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat(compact(stats.promptTokens), stringResource(R.string.stats_input), Modifier.weight(1f))
                MiniStat(compact(stats.completionTokens), stringResource(R.string.stats_output), Modifier.weight(1f))
                MiniStat(
                    compact(stats.cachedTokens) +
                        (stats.cachedSharePercent?.let { " · " + stringResource(R.string.stats_cached_share, it) } ?: ""),
                    stringResource(R.string.stats_cached),
                    Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = colors.onPrimaryContainer.copy(alpha = 0.2f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat(exact(stats.requests.toLong()), stringResource(R.string.stats_requests), Modifier.weight(1f))
                MiniStat(exact(stats.replies.toLong()), stringResource(R.string.stats_replies), Modifier.weight(1f))
                MiniStat(exact(stats.messages.toLong()), stringResource(R.string.stats_messages), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat(exact(stats.activeChats.toLong()), stringResource(R.string.stats_active_chats), Modifier.weight(1f))
                MiniStat(exact(stats.toolCalls.toLong()), stringResource(R.string.stats_tool_calls), Modifier.weight(1f))
                MiniStat(
                    stats.avgTokensPerRequest?.let { compact(it) } ?: "—",
                    stringResource(R.string.stats_avg_per_request),
                    Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = colors.onPrimaryContainer.copy(alpha = 0.2f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat(compact(state.tokensToday), stringResource(R.string.stats_tokens_today), Modifier.weight(1f))
                MiniStat(compact(state.tokensWeek), stringResource(R.string.stats_tokens_week), Modifier.weight(1f))
                MiniStat(compact(state.tokensAll), stringResource(R.string.stats_tokens_all), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AnimatedNumber(value, style = MaterialTheme.typography.titleLargeEmphasized)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AnimatedNumber(value: String, style: androidx.compose.ui.text.TextStyle) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            (fadeIn(LayoutMotion.settle()) + slideInVertically(LayoutMotion.settle()) { it / 2 })
                .togetherWith(fadeOut(LayoutMotion.settle()) + slideOutVertically(LayoutMotion.settle()) { -it / 2 })
        },
        label = "statsNumber",
    ) { text ->
        Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { content() }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.End)
    }
}

@Composable
private fun ChartCard(stats: PeriodStats, period: StatsPeriod, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.stats_chart_tokens),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                LegendDot(colors.primary, stringResource(R.string.stats_input))
                LegendDot(colors.tertiary, stringResource(R.string.stats_output))
            }
            val maxTokens = stats.buckets.maxOfOrNull { it.totalTokens } ?: 0
            Text(
                stringResource(R.string.stats_chart_max, compact(maxTokens)),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            TokenBars(stats.buckets, maxTokens, Modifier.fillMaxWidth().height(140.dp))
            HorizontalDivider(color = colors.outlineVariant)
            BucketLabels(stats.buckets, period)
            HorizontalDivider(color = colors.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.stats_chart_requests),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(
                        R.string.stats_chart_max,
                        exact((stats.buckets.maxOfOrNull { it.requests } ?: 0).toLong()),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            RequestBars(stats.buckets, Modifier.fillMaxWidth().height(64.dp))
            HorizontalDivider(color = colors.outlineVariant)
            BucketLabels(stats.buckets, period)
            if (stats.bucketsTruncated) {
                Text(
                    stringResource(R.string.stats_chart_truncated),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Stacked input/output token bars, drawn with plain Compose boxes. */
@Composable
private fun TokenBars(buckets: List<StatsBucket>, maxTokens: Long, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier) {
        val chartHeight = maxHeight
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            buckets.forEach { bucket ->
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    BarSegment(bucket.completionTokens, maxTokens, chartHeight, colors.tertiary, top = true)
                    BarSegment(bucket.promptTokens, maxTokens, chartHeight, colors.primary, top = false)
                }
            }
        }
    }
}

@Composable
private fun RequestBars(buckets: List<StatsBucket>, modifier: Modifier = Modifier) {
    val maxRequests = (buckets.maxOfOrNull { it.requests } ?: 0).toLong()
    BoxWithConstraints(modifier) {
        val chartHeight = maxHeight
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            buckets.forEach { bucket ->
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    BarSegment(
                        bucket.requests.toLong(), maxRequests, chartHeight,
                        MaterialTheme.colorScheme.secondary, top = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun BarSegment(value: Long, max: Long, chartHeight: Dp, color: Color, top: Boolean) {
    val fraction by animateFloatAsState(
        targetValue = if (max > 0) value.toFloat() / max else 0f,
        animationSpec = LayoutMotion.settle(),
        label = "statsBar",
    )
    if (value <= 0L) {
        // Keep an empty slot so the stack stays aligned with its neighbours.
        Box(Modifier.fillMaxWidth().height(0.dp))
        return
    }
    val shape = if (top) RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp) else RoundedCornerShape(0.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height((chartHeight * fraction).coerceAtLeast(2.dp))
            .clip(shape)
            .background(color),
    )
}

@Composable
private fun BucketLabels(buckets: List<StatsBucket>, period: StatsPeriod) {
    val locale = Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val labels = remember(buckets, period, locale) {
        buckets.mapIndexed { index, bucket ->
            val dateTime = Instant.ofEpochMilli(bucket.start).atZone(zone)
            when (period) {
                StatsPeriod.DAY ->
                    if (dateTime.hour % 3 == 0) "%02d".format(locale, dateTime.hour) else ""
                StatsPeriod.WEEK ->
                    DateTimeFormatter.ofPattern("EEE", locale).format(dateTime)
                StatsPeriod.MONTH ->
                    if (index % 5 == 0 || index == buckets.lastIndex) dateTime.dayOfMonth.toString() else ""
                StatsPeriod.ALL -> {
                    val step = when {
                        buckets.size <= 12 -> 1
                        buckets.size <= 18 -> 2
                        else -> 3
                    }
                    if (index % step == 0 || index == buckets.lastIndex) {
                        DateTimeFormatter.ofPattern("MMM", locale).format(dateTime)
                    } else {
                        ""
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEach { label ->
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ShareBar(fraction: Float, color: Color) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = LayoutMotion.settle(),
        label = "statsShare",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated.coerceAtLeast(0.01f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
    }
}

@Composable
private fun ModelsCard(stats: PeriodStats, modifier: Modifier = Modifier) {
    if (stats.models.isEmpty()) {
        EmptyCard(stringResource(R.string.stats_models_empty), modifier)
        return
    }
    val maxTokens = stats.models.maxOf { it.totalTokens }.coerceAtLeast(1)
    StatsCard(modifier) {
        stats.models.forEachIndexed { index, model ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        model.modelId ?: stringResource(R.string.stats_model_unknown),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(compact(model.totalTokens), style = MaterialTheme.typography.titleMediumEmphasized)
                }
                ShareBar(model.totalTokens.toFloat() / maxTokens, MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(
                        R.string.stats_model_detail,
                        exact(model.requests.toLong()),
                        compact(model.promptTokens),
                        compact(model.completionTokens),
                        compact(model.cachedTokens),
                    ) + (model.avgReplyMs?.let {
                        " · " + stringResource(R.string.stats_model_avg, duration(it))
                    } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ToolsCard(stats: PeriodStats, modifier: Modifier = Modifier) {
    if (stats.tools.isEmpty()) {
        EmptyCard(stringResource(R.string.stats_tools_empty), modifier)
        return
    }
    val maxCalls = stats.tools.maxOf { it.calls }.coerceAtLeast(1)
    StatsCard(modifier) {
        DetailRow(stringResource(R.string.stats_tools_total), exact(stats.toolCalls.toLong()))
        stats.tools.forEach { tool ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        tool.name,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(exact(tool.calls.toLong()), style = MaterialTheme.typography.titleMediumEmphasized)
                }
                ShareBar(tool.calls.toFloat() / maxCalls, MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
private fun ReplyTimeCard(stats: PeriodStats, modifier: Modifier = Modifier) {
    if (stats.timedReplies == 0) {
        EmptyCard(stringResource(R.string.stats_time_empty), modifier)
        return
    }
    StatsCard(modifier) {
        DetailRow(stringResource(R.string.stats_time_avg), stats.avgReplyMs?.let { duration(it) } ?: "—")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_time_median), stats.medianReplyMs?.let { duration(it) } ?: "—")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_time_p90), stats.p90ReplyMs?.let { duration(it) } ?: "—")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_time_max), stats.maxReplyMs?.let { duration(it) } ?: "—")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_time_total), duration(stats.totalReplyMs))
        Text(
            stringResource(R.string.stats_time_note, exact(stats.timedReplies.toLong())),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 10.dp),
        )
    }
}

@Composable
private fun ActivityCard(state: StatsState, stats: PeriodStats, modifier: Modifier = Modifier) {
    StatsCard(modifier) {
        DetailRow(stringResource(R.string.stats_user_messages), exact(stats.userMessages.toLong()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_assistant_messages), exact(stats.assistantMessages.toLong()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_tool_messages), exact(stats.toolMessages.toLong()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_attachments), exact(stats.attachments.toLong()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_errors), exact(stats.errors.toLong()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_cancelled), exact(stats.cancelled.toLong()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow(stringResource(R.string.stats_total_chats), exact(state.totalChats.toLong()))
        state.firstAt?.let {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailRow(stringResource(R.string.stats_first_activity), formatDate(it))
        }
        state.lastAt?.let {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailRow(stringResource(R.string.stats_last_activity), formatDate(it))
        }
    }
}

@Composable
private fun EmptyCard(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
    }
}

/** Provider-reported usage/balance rows; empty when the provider shared nothing. */
@Composable
private fun providerRows(usage: ProviderUsage?): List<Pair<String, String>> {
    if (usage == null || usage.status != ProviderUsageStatus.OK) return emptyList()
    val rows = mutableListOf<Pair<String, String>>()
    usage.balanceUsd?.let { rows += stringResource(R.string.stats_provider_balance) to money(it) }
    usage.remainingUsd?.let { rows += stringResource(R.string.stats_provider_remaining) to money(it) }
    usage.usedUsd?.let { rows += stringResource(R.string.stats_provider_used) to money(it) }
    usage.limitUsd?.let { rows += stringResource(R.string.stats_provider_limit) to money(it) }
    usage.estimatedCostIdr?.let {
        rows += stringResource(R.string.stats_provider_used) to "Rp " + exact(it.toLong())
    }
    val usedUnits = usage.usedUnits
    val limitUnits = usage.limitUnits
    if (usedUnits != null && limitUnits != null) {
        rows += stringResource(R.string.stats_provider_used) to
            "${compact(usedUnits)} / ${compact(limitUnits)}"
    }
    usage.requestsUsed?.let { rows += stringResource(R.string.stats_provider_requests) to exact(it) }
    usage.totalTokens?.let { rows += stringResource(R.string.stats_provider_tokens) to compact(it) }
    usage.usagePeriodDays?.let {
        rows += stringResource(R.string.stats_provider_period_label) to
            stringResource(R.string.stats_provider_period, it)
    }
    if (usage.freeTier == true) {
        rows += stringResource(R.string.stats_provider_tier) to stringResource(R.string.stats_provider_free)
    }
    return rows
}

@Composable
private fun formatDate(millis: Long): String {
    val format = remember {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
    }
    return remember(millis) { format.format(Date(millis)) }
}

/** 950 -> "950", 12_400 -> "12.4k", 3_200_000 -> "3.2M". */
private fun compact(value: Long): String {
    val magnitude = abs(value)
    fun scaled(divisor: Long, suffix: String): String {
        val scaled = value.toDouble() / divisor
        val text = if (abs(scaled) >= 100) "%.0f".format(Locale.US, scaled) else "%.1f".format(Locale.US, scaled)
        return text.removeSuffix(".0") + suffix
    }
    return when {
        magnitude < 1_000 -> value.toString()
        magnitude < 1_000_000 -> scaled(1_000, "k")
        magnitude < 1_000_000_000 -> scaled(1_000_000, "M")
        else -> scaled(1_000_000_000, "B")
    }
}

private fun exact(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)

private fun money(value: Double): String = "\$%.2f".format(Locale.US, value)

@Composable
private fun duration(millis: Long): String {
    val seconds = millis / 1000.0
    return when {
        millis < 1_000 -> stringResource(R.string.stats_duration_ms, exact(millis))
        millis < 60_000 -> stringResource(
            R.string.stats_duration_s,
            "%.1f".format(Locale.getDefault(), seconds).removeSuffix(".0"),
        )
        millis < 3_600_000 -> stringResource(
            R.string.stats_duration_m,
            (millis / 60_000).toInt(),
            ((millis % 60_000) / 1_000).toInt(),
        )
        else -> stringResource(
            R.string.stats_duration_h,
            (millis / 3_600_000).toInt(),
            ((millis % 3_600_000) / 60_000).toInt(),
        )
    }
}
