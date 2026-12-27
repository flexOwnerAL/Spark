package dev.omma.md3agent.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.omma.md3agent.feature.chat.readableContentColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Check
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ThemeAccent
import dev.omma.md3agent.data.settings.ThemeMode
import dev.omma.md3agent.ui.components.appear
import dev.omma.md3agent.ui.components.morphPress
import dev.omma.md3agent.ui.components.pressedScale
import dev.omma.md3agent.ui.theme.AccentColors

@Composable
fun ThemeModePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ThemeMode.entries.forEachIndexed { index, mode ->
            ThemePreviewCard(
                mode = mode,
                selected = mode == selected,
                modifier = Modifier.weight(1f).appear(index * PREVIEW_STAGGER_MS),
                onClick = { onSelect(mode) },
            )
        }
    }
}

@Composable
private fun ThemePreviewCard(
    mode: ThemeMode,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val surface = if (dark) Color(0xFF1C1B1F) else Color(0xFFFEF7FF)
    val bar = if (dark) Color(0xFF49454F) else Color(0xFFE7E0EC)
    val accent = MaterialTheme.colorScheme.primary
    val borderWidth by animateDpAsState(if (selected) 2.dp else 1.dp, label = "theme-border")
    val borderColor by animateColorAsState(
        if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
        label = "theme-border-color",
    )
    val label = stringResource(
        when (mode) {
            ThemeMode.SYSTEM -> R.string.appearance_theme_system
            ThemeMode.LIGHT -> R.string.appearance_theme_light
            ThemeMode.DARK -> R.string.appearance_theme_dark
        },
    )
    val interactions = remember { MutableInteractionSource() }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            interactionSource = interactions,
            shape = RoundedCornerShape(20.dp),
            color = surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .pressedScale(interactions, pressedScale = 0.97f)
                .border(borderWidth, borderColor, RoundedCornerShape(20.dp)),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.85f)
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(bar),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.6f)
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(bar),
                )
                Box(
                    Modifier
                        .width(44.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.35f)),
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected) {
                Icon(
                    MaterialSymbols.Rounded.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Preset accents; [selected] is null while a custom theme is active.
 * Fixed 4-column grid filling the container edge to edge: every square
 * fills its cell exactly and every label gets the full cell width over
 * two lines, so nothing is ellipsised ("Spark AMOLED", "Динамический",
 * "Тёмно-синий" all fit).
 */
@Composable
fun ThemeAccentPicker(selected: ThemeAccent?, onSelect: (ThemeAccent) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ThemeAccent.entries.chunked(SWATCH_COLUMNS).forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEachIndexed { columnIndex, accent ->
                    AccentSwatch(
                        accent = accent,
                        isSelected = accent == selected,
                        modifier = Modifier
                            .weight(1f)
                            .appear((rowIndex * SWATCH_COLUMNS + columnIndex) * SWATCH_STAGGER_MS),
                        onClick = { onSelect(accent) },
                    )
                }
                repeat(SWATCH_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    AnimatedContent(
        targetState = selected,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "accentName",
    ) { current ->
        if (current != null) {
            Text(
                stringResource(accentLabel(current)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/**
 * One accent: a rounded square filling its grid cell edge to edge, with no
 * outline at rest. The shape never changes radius on selection — one fixed
 * [SWATCH_CORNER] drives the fill clip, the press morph and the selected
 * ring, so nothing can clip the ring's corners crooked. The ring is an
 * inset border concentric with the square (radius shrinks by the inset),
 * and the check sits dead centre. Pressing morphs the outline; no
 * scale/zoom. The label wraps over two reserved lines at a slightly
 * smaller size with no letter spacing, so long names fit whole instead
 * of ellipsising.
 */
@Composable
private fun AccentSwatch(
    accent: ThemeAccent,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val ringWidth by animateDpAsState(
        targetValue = if (isSelected) SWATCH_RING_WIDTH else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "accentRing",
    )
    val labelColor by animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "accentLabelColor",
    )
    val shape = RoundedCornerShape(SWATCH_CORNER)
    val accentName = stringResource(accentLabel(accent))
    val ringShape = RoundedCornerShape(SWATCH_CORNER - SWATCH_RING_INSET)
    val labelStyle = if (isSelected) {
        MaterialTheme.typography.labelSmallEmphasized
    } else {
        MaterialTheme.typography.labelSmall
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .morphPress(restRadius = SWATCH_CORNER, pressedRadius = 6.dp)
                .clip(shape)
                .semantics {
                    contentDescription = accentName
                    role = Role.RadioButton
                    selected = isSelected
                }
                .clickable(interactionSource = interactions, indication = null) { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            // Fill reaches the cell edge exactly, selected or not.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AccentColors.swatch(accent)),
            )
            // Selected ring: inset border exactly concentric with the
            // square — same corner family, radius reduced by the inset,
            // so it follows the rounded corners instead of crossing them.
            if (ringWidth > 0.dp) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(SWATCH_RING_INSET)
                        .border(ringWidth, MaterialTheme.colorScheme.primary, ringShape),
                )
            }
            // Check dead centre of the square, above fill and ring.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = fadeIn() + scaleIn(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    ),
                    exit = fadeOut() + scaleOut(),
                ) {
                    Icon(
                        MaterialSymbols.Rounded.Check,
                        contentDescription = null,
                        // Black or white by real contrast: white vanished on
                        // light accents (lime, amber, peach).
                        tint = readableContentColor(AccentColors.swatch(accent)),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Text(
            stringResource(accentShortLabel(accent)),
            style = labelStyle.copy(fontSize = SWATCH_LABEL_SIZE, letterSpacing = 0.sp),
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(SWATCH_LABEL_HEIGHT),
        )
    }
}

private fun accentLabel(accent: ThemeAccent): Int = when (accent) {
    ThemeAccent.DYNAMIC -> R.string.appearance_accent_dynamic
    else -> accentShortLabel(accent)
}

private fun accentShortLabel(accent: ThemeAccent): Int = when (accent) {
    ThemeAccent.SPARK -> R.string.appearance_accent_spark
    ThemeAccent.DYNAMIC -> R.string.appearance_accent_dynamic_short
    ThemeAccent.BLUE -> R.string.appearance_accent_blue
    ThemeAccent.VIOLET -> R.string.appearance_accent_violet
    ThemeAccent.PINK -> R.string.appearance_accent_pink
    ThemeAccent.GREEN -> R.string.appearance_accent_green
    ThemeAccent.ORANGE -> R.string.appearance_accent_orange
    ThemeAccent.TEAL -> R.string.appearance_accent_teal
    ThemeAccent.RED -> R.string.appearance_accent_red
    ThemeAccent.CORAL -> R.string.appearance_accent_coral
    ThemeAccent.AMBER -> R.string.appearance_accent_amber
    ThemeAccent.LIME -> R.string.appearance_accent_lime
    ThemeAccent.MINT -> R.string.appearance_accent_mint
    ThemeAccent.CYAN -> R.string.appearance_accent_cyan
    ThemeAccent.INDIGO -> R.string.appearance_accent_indigo
    ThemeAccent.FUCHSIA -> R.string.appearance_accent_fuchsia
    ThemeAccent.BROWN -> R.string.appearance_accent_brown
    ThemeAccent.SLATE -> R.string.appearance_accent_slate
    ThemeAccent.LAVENDER -> R.string.appearance_accent_lavender
    ThemeAccent.PEACH -> R.string.appearance_accent_peach
    ThemeAccent.OLIVE -> R.string.appearance_accent_olive
    ThemeAccent.NAVY -> R.string.appearance_accent_navy
    ThemeAccent.ROSE -> R.string.appearance_accent_rose
    ThemeAccent.GOLD -> R.string.appearance_accent_gold
}

private const val SWATCH_COLUMNS = 4
private val SWATCH_CORNER = 20.dp
private val SWATCH_RING_INSET = 3.dp
private val SWATCH_RING_WIDTH = 2.5.dp
private val SWATCH_LABEL_SIZE = 10.5.sp
private val SWATCH_LABEL_HEIGHT = 30.dp
private const val SWATCH_STAGGER_MS = 25
private const val PREVIEW_STAGGER_MS = 50
