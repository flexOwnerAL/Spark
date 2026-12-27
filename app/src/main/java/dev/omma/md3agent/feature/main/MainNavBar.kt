package dev.omma.md3agent.feature.main

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Edit_square
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Library_books
import com.composables.icons.materialsymbols.rounded.Settings
import com.composables.icons.materialsymbols.rounded.Bar_chart
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.NavLabelStyle
import dev.omma.md3agent.ui.theme.LayoutMotion

enum class MainTab(@StringRes val label: Int, val icon: ImageVector) {
    CHATS(R.string.home_title, MaterialSymbols.Rounded.Forum),
    FILES(R.string.files_title, MaterialSymbols.Rounded.Library_books),
    // Usage statistics, right after Library; Settings stays last.
    DASHBOARD(R.string.dashboard_title, MaterialSymbols.Rounded.Bar_chart),
    SETTINGS(R.string.settings_title, MaterialSymbols.Rounded.Settings),
}

val MainNavBarClearance = 112.dp

/**
 * Floating tab pill + the round new-chat button.
 *
 * Deliberately NOT [androidx.compose.material3.HorizontalFloatingToolbar]:
 * that layout sizes itself from the content's *max intrinsic* width and
 * places its FAB from that unclamped total. A tab label inside
 * [AnimatedVisibility] still reports its full intrinsic width while it is
 * shrinking away, so on a tab switch the old and the new label both count
 * at full width, the intrinsic total jumps past the screen width, the
 * reported size is coerced to the screen — and the FAB, placed from the
 * uncoerced total, lands off the right edge until the exit animation ends
 * (permanently, with always-on labels or large text/icon scales).
 *
 * Here the pill is a weighted child of a plain [Row]: the FAB is measured
 * first and always keeps its space on screen, the pill gets whatever width
 * is left, and the tab buttons share that width and ellipsize their labels
 * instead of pushing anything out. Anchored to the end (the default), the
 * FAB's right edge never moves while labels or the collapse animation run.
 */
@Composable
fun MainNavBar(
    selected: MainTab,
    expanded: Boolean,
    navLabels: NavLabelStyle = NavLabelStyle.SELECTED,
    showNewChat: Boolean = true,
    iconScale: Float = 1f,
    onSelect: (MainTab) -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandHorizontally(LayoutMotion.settle(), expandFrom = Alignment.End),
            exit = fadeOut() + shrinkHorizontally(LayoutMotion.settle(), shrinkTowards = Alignment.End),
            // Weighted so the pill can never take the FAB's space: it is
            // capped at the width left over after the FAB is measured.
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = colors.toolbarContainerColor,
                    contentColor = colors.toolbarContentColor,
                    shadowElevation = 6.dp,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    TabPillRow(modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                        MainTab.entries.forEach { tab ->
                            TabButton(
                                tab,
                                checked = tab == selected,
                                showLabel = when (navLabels) {
                                    NavLabelStyle.SELECTED -> tab == selected
                                    NavLabelStyle.ALWAYS -> true
                                    NavLabelStyle.NEVER -> false
                                },
                                iconScale = iconScale,
                                onClick = { onSelect(tab) },
                            )
                        }
                    }
                }
                if (showNewChat) Spacer(Modifier.width(8.dp))
            }
        }
        if (showNewChat) {
            // Explicit size is load-bearing: VibrantFloatingActionButton
            // applies fillMaxSize() internally, expecting the floating
            // toolbar to hand it a tight slot. In this plain Row the
            // constraints are loose (the whole screen), so without a size
            // the button expands to fill the display.
            FloatingToolbarDefaults.VibrantFloatingActionButton(
                onClick = onNewChat,
                modifier = Modifier.size(NEW_CHAT_BUTTON_SIZE),
            ) {
                Icon(
                    MaterialSymbols.Rounded.Edit_square,
                    contentDescription = stringResource(R.string.home_new_chat),
                    modifier = Modifier.size(ButtonDefaults.IconSize * iconScale.coerceIn(MIN_ICON_SCALE, MAX_ICON_SCALE)),
                )
            }
        }
    }
}

/**
 * The tab buttons in a row that never exceeds the width it is given.
 *
 * Buttons keep their intrinsic width while everything fits. When it does
 * not (always-on labels, large text/icon scales, a narrow screen, or the
 * brief moment mid tab-switch when the leaving and entering labels both
 * count at full intrinsic width), the buttons that need more than an equal
 * share are capped and their labels ellipsize; narrow buttons keep their
 * full width and the freed space goes to the wide ones. Nothing is ever
 * placed past the pill's right edge, so the new-chat button beside it
 * stays on screen.
 */
@Composable
private fun TabPillRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = TAB_GAP.roundToPx()
        val intrinsicHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
        val intrinsic = measurables.map { it.maxIntrinsicWidth(intrinsicHeight) }
        val available = (constraints.maxWidth - gap * (measurables.size - 1)).coerceAtLeast(0)
        val caps = cappedWidths(intrinsic, available)
        val placeables = measurables.mapIndexed { index, measurable ->
            measurable.measure(
                Constraints(
                    minWidth = 0,
                    maxWidth = caps[index].coerceAtLeast(0),
                    minHeight = 0,
                    maxHeight = constraints.maxHeight,
                ),
            )
        }
        val width = (placeables.sumOf { it.width } + gap * (placeables.size - 1))
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (placeables.maxOfOrNull { it.height } ?: 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x, (height - placeable.height) / 2)
                x += placeable.width + gap
            }
        }
    }
}

/** Intrinsic widths unchanged if they fit; otherwise water-filled caps summing to [available]. */
private fun cappedWidths(intrinsic: List<Int>, available: Int): List<Int> {
    if (intrinsic.sum() <= available) return intrinsic
    val caps = IntArray(intrinsic.size)
    var remaining = available
    var undecided = intrinsic.indices.toList()
    while (undecided.isNotEmpty()) {
        val share = remaining / undecided.size
        val narrow = undecided.filter { intrinsic[it] <= share }
        if (narrow.isEmpty()) {
            // Everyone left wants more than an equal share: split evenly,
            // handing the rounding remainder to the first buttons.
            var extra = remaining - share * undecided.size
            undecided.forEach { index ->
                caps[index] = share + if (extra > 0) 1 else 0
                if (extra > 0) extra--
            }
            break
        }
        narrow.forEach { index ->
            caps[index] = intrinsic[index]
            remaining -= intrinsic[index]
        }
        undecided = undecided - narrow.toSet()
    }
    return caps.toList()
}

@Composable
private fun TabButton(
    tab: MainTab,
    checked: Boolean,
    showLabel: Boolean,
    iconScale: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    ToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        colors = ToggleButtonDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = colors.onPrimaryContainer,
            checkedContainerColor = colors.primary,
            checkedContentColor = colors.onPrimary,
        ),
        modifier = modifier,
    ) {
        Icon(tab.icon, contentDescription = stringResource(tab.label), modifier = Modifier.size(ButtonDefaults.IconSize * iconScale.coerceIn(MIN_ICON_SCALE, MAX_ICON_SCALE)))
        // No horizontal expand/shrink: while the label's width animates it
        // is clipped to a few dp and ellipsizes to "..." before the name
        // appears. The label takes its full width immediately and only
        // fades, so switching tabs shows the name at once.
        AnimatedVisibility(
            visible = showLabel,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Text(
                stringResource(tab.label),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
            )
        }
    }
}

private val TAB_GAP = 4.dp

/** Matches the tab pill's height (12.dp padding around a ~40.dp button). */
private val NEW_CHAT_BUTTON_SIZE = 64.dp

private const val MIN_ICON_SCALE = 0.8f
private const val MAX_ICON_SCALE = 1.3f
