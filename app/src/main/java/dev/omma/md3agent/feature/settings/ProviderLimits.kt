package dev.omma.md3agent.feature.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Data_usage
import com.composables.icons.materialsymbols.rounded.Refresh
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.llm.ProviderUsage
import dev.omma.md3agent.llm.ProviderUsageClient
import dev.omma.md3agent.llm.ProviderUsageStatus
import dev.omma.md3agent.ui.components.ItemFadeSpec
import dev.omma.md3agent.ui.components.ShapeBadge
import dev.omma.md3agent.ui.components.pressedScale
import dev.omma.md3agent.ui.components.groupedListColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

data class ProviderLimitsState(
    val usage: Map<String, ProviderUsage> = emptyMap(),
    val refreshing: Set<String> = emptySet(),
)

/**
 * Balance/usage for every provider. Cached values show instantly; missing or
 * stale ones refresh on open, the buttons force a refresh. Failures land in
 * the card as text, never as a crash.
 */
class ProviderLimitsViewModel(
    private val settings: SettingsRepository,
    private val client: ProviderUsageClient,
) : ViewModel() {
    private val _state = MutableStateFlow(ProviderLimitsState())
    val state: StateFlow<ProviderLimitsState> = _state.asStateFlow()
    private var providers: List<ProviderProfile> = emptyList()

    init {
        viewModelScope.launch {
            settings.settings.map { it.providers }.distinctUntilChanged().collect { current ->
                providers = current
                current.forEach { provider ->
                    val known = _state.value.usage[provider.id] ?: client.cached(provider)
                    if (known != null) {
                        _state.update { it.copy(usage = it.usage + (provider.id to known)) }
                    }
                    if ((known == null || known.isStale) && provider.id !in _state.value.refreshing) {
                        refresh(provider)
                    }
                }
            }
        }
    }

    fun refreshAll() = providers.forEach(::refresh)

    fun refresh(provider: ProviderProfile) {
        if (provider.id in _state.value.refreshing) return
        _state.update { it.copy(refreshing = it.refreshing + provider.id) }
        viewModelScope.launch {
            val usage = client.fetch(provider)
            _state.update {
                it.copy(
                    usage = it.usage + (provider.id to usage),
                    refreshing = it.refreshing - provider.id,
                )
            }
        }
    }
}

/** The limits section of the providers screen, one card per provider. */
fun LazyListScope.providerLimitsItems(
    providers: List<ProviderProfile>,
    viewModel: ProviderLimitsViewModel,
) {
    item(key = "limits-header") {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val refreshingAny = state.refreshing.isNotEmpty()
        val interactions = remember { MutableInteractionSource() }
        // Title and button share one centred row: the header's own top/bottom
        // padding wraps the whole row, so the button sits on the title's
        // centre line instead of floating above it.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = HEADER_TOP_PADDING, bottom = HEADER_BOTTOM_PADDING)
                .animateItem(fadeInSpec = ItemFadeSpec),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.provider_limits_title),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).padding(start = HEADER_TITLE_INSET),
            )
            TextButton(
                onClick = viewModel::refreshAll,
                interactionSource = interactions,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(HEADER_BUTTON_HEIGHT).pressedScale(interactions),
            ) {
                if (refreshingAny) {
                    LoadingIndicator(Modifier.size(18.dp))
                } else {
                    Icon(MaterialSymbols.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Text(stringResource(R.string.provider_limits_refresh_all), Modifier.padding(start = 6.dp), maxLines = 1)
            }
        }
    }
    itemsIndexed(providers, key = { _, provider -> "limit-${provider.id}" }) { index, provider ->
        ProviderLimitCard(
            provider,
            viewModel,
            index,
            providers.size,
            modifier = Modifier.animateItem(fadeInSpec = ItemFadeSpec),
        )
    }
}

@Composable
private fun ProviderLimitCard(
    provider: ProviderProfile,
    viewModel: ProviderLimitsViewModel,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val refreshInteractions = remember { MutableInteractionSource() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val usage = state.usage[provider.id]
    val refreshing = provider.id in state.refreshing
    SegmentedListItem(
        onClick = {},
        modifier = modifier,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = groupedListColors(),
        leadingContent = { ShapeBadge(MaterialSymbols.Rounded.Data_usage) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                usageLines(usage).forEach { line -> Text(line) }
                if (usage != null && usage.fetchedAt > 0 && usage.status == ProviderUsageStatus.OK) {
                    Text(
                        stringResource(
                            R.string.provider_limits_updated,
                            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(usage.fetchedAt)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        trailingContent = {
            if (refreshing) {
                LoadingIndicator(Modifier.size(28.dp))
            } else {
                IconButton(
                    onClick = { viewModel.refresh(provider) },
                    interactionSource = refreshInteractions,
                    modifier = Modifier.pressedScale(refreshInteractions, pressedScale = 0.88f),
                ) {
                    Icon(
                        MaterialSymbols.Rounded.Refresh,
                        contentDescription = stringResource(R.string.provider_limits_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    ) { Text(provider.name, style = MaterialTheme.typography.titleMediumEmphasized) }
}

@Composable
private fun usageLines(usage: ProviderUsage?): List<String> {
    if (usage == null) return listOf(stringResource(R.string.provider_limits_loading))
    return when (usage.status) {
        ProviderUsageStatus.FREE_POOL -> listOf(
            stringResource(R.string.provider_limits_zen_free),
            stringResource(R.string.provider_limits_zen_pool),
        ) + listOfNotNull(
            if (usage.note == "zen_key_set") stringResource(R.string.provider_limits_zen_key_set) else null,
        )
        ProviderUsageStatus.NO_KEY -> listOf(stringResource(R.string.provider_limits_no_key))
        ProviderUsageStatus.UNSUPPORTED -> listOf(
            stringResource(
                if (usage.note == "openai_key") R.string.provider_limits_openai_unsupported
                else R.string.provider_limits_unsupported,
            ),
        )
        ProviderUsageStatus.ERROR -> listOf(
            stringResource(R.string.provider_limits_error, usage.error.orEmpty()),
        )
        ProviderUsageStatus.OK -> buildList {
            usage.balanceUsd?.let { add(stringResource(R.string.provider_limits_balance, money(it))) }
            usage.remainingUsd?.takeIf { it != usage.balanceUsd }
                ?.let { add(stringResource(R.string.provider_limits_remaining, money(it))) }
            usage.usedUsd?.let { used ->
                val limit = usage.limitUsd
                add(
                    if (limit != null) stringResource(R.string.provider_limits_used_of, money(used), money(limit))
                    else stringResource(R.string.provider_limits_used, money(used)),
                )
            } ?: usage.limitUsd?.let { add(stringResource(R.string.provider_limits_limit, money(it))) }
            usage.usedUnits?.let { used ->
                val limit = usage.limitUnits
                add(
                    if (limit != null) stringResource(R.string.provider_limits_units_of, grouped(used), grouped(limit))
                    else stringResource(R.string.provider_limits_units, grouped(used)),
                )
            }
            if (usage.requestsUsed != null || usage.totalTokens != null) {
                val requests = grouped(usage.requestsUsed ?: 0)
                val tokens = grouped(usage.totalTokens ?: 0)
                val days = usage.usagePeriodDays
                add(
                    if (days != null) stringResource(R.string.provider_limits_usage_period, days, requests, tokens)
                    else stringResource(R.string.provider_limits_usage, requests, tokens),
                )
            }
            usage.estimatedCostIdr?.let { add(stringResource(R.string.provider_limits_estimated_cost_idr, groupedMoney(it))) }
            if (usage.freeTier == true) add(stringResource(R.string.provider_limits_free_tier))
            usage.note?.let { note ->
                when {
                    note.startsWith("rate:") -> add(stringResource(R.string.provider_limits_rate, note.removePrefix("rate:")))
                    note.startsWith("tier:") -> add(stringResource(R.string.provider_limits_tier, note.removePrefix("tier:")))
                    note == "no_balance" -> add(stringResource(R.string.provider_limits_no_balance))
                }
            }
            if (isEmpty()) add(stringResource(R.string.provider_limits_unsupported))
        }
    }
}

private fun money(value: Double): String = String.format(Locale.US, "$%.2f", value)

private fun groupedMoney(value: Double): String = String.format(Locale.US, "%,.2f", value)

private fun grouped(value: Long): String = String.format(Locale.US, "%,d", value)

private val HEADER_TOP_PADDING = 24.dp
private val HEADER_BOTTOM_PADDING = 8.dp
private val HEADER_TITLE_INSET = 12.dp
private val HEADER_BUTTON_HEIGHT = 36.dp
