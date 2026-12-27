package dev.omma.md3agent.feature.onboarding

import dev.omma.md3agent.ui.components.morphPress

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Arrow_back
import com.composables.icons.materialsymbols.rounded.Arrow_forward
import com.composables.icons.materialsymbols.rounded.Check
import com.composables.icons.materialsymbols.rounded.Translate
import dev.omma.md3agent.R
import dev.omma.md3agent.ui.locale.AppLanguage

enum class BarLeading { NONE, BACK, LANGUAGE }

@Composable
fun OnboardingBar(
    stepIndex: Int,
    stepCount: Int,
    leading: BarLeading,
    language: AppLanguage,
    pillLabel: String,
    onBack: () -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onPill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = OnboardingMotion.ContentPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepProgress(stepIndex = stepIndex, stepCount = stepCount)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            when (leading) {
                BarLeading.BACK -> RoundButton(onBack) { Icon(MaterialSymbols.Rounded.Arrow_back, contentDescription = stringResource(R.string.common_back)) }
                BarLeading.LANGUAGE -> LanguageButton(language, onLanguage)
                BarLeading.NONE -> Unit
            }
            Button(onClick = onPill, shape = CircleShape, modifier = Modifier.weight(1f).height(OnboardingMotion.BarHeight).morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) {
                AnimatedContent(pillLabel, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "pill-label") { label ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        Icon(MaterialSymbols.Rounded.Arrow_forward, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SkipButton(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onSkip, modifier = Modifier.morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.92f)) { Text(stringResource(R.string.onboarding_skip)) }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shape = CircleShape, modifier = Modifier.size(OnboardingMotion.BarHeight).morphPress(restRadius = 28.dp, pressedRadius = 4.dp, pressedScale = 0.90f)) { content() }
}

@Composable
private fun LanguageButton(language: AppLanguage, onLanguage: (AppLanguage) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundButton({ open = true }) { Icon(MaterialSymbols.Rounded.Translate, contentDescription = stringResource(R.string.onboarding_language)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppLanguage.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.nativeName) },
                    trailingIcon = if (option == language) {
                        { Icon(MaterialSymbols.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onLanguage(option)
                    },
                 modifier = Modifier.morphPress(restRadius = 12.dp, pressedRadius = 4.dp, pressedScale = 0.95f),)
            }
        }
    }
}

/**
 * Expressive segmented progress: one pill per step, the current one
 * stretches and fills with the accent, finished ones stay filled.
 * The "Step X of Y" label sits above so progress is never a mystery.
 */
@Composable
private fun StepProgress(stepIndex: Int, stepCount: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedContent(
            targetState = stepIndex,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "step-label",
        ) { index ->
            Text(
                stringResource(R.string.onboarding_step_of, index + 1, stepCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SEGMENT_GAP), modifier = Modifier.fillMaxWidth()) {
            repeat(stepCount) { index ->
                ProgressSegment(filled = index <= stepIndex, current = index == stepIndex)
            }
        }
    }
}

@Composable
private fun RowScope.ProgressSegment(filled: Boolean, current: Boolean) {
    val weight by animateFloatAsState(
        targetValue = if (current) CURRENT_SEGMENT_WEIGHT else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "segment-weight",
    )
    val color by animateColorAsState(
        targetValue = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "segment-color",
    )
    Box(
        Modifier
            .weight(weight)
            .height(SEGMENT_HEIGHT)
            .background(color, CircleShape),
    )
}

private val SEGMENT_HEIGHT = 6.dp
private val SEGMENT_GAP = 6.dp
private const val CURRENT_SEGMENT_WEIGHT = 2.2f
