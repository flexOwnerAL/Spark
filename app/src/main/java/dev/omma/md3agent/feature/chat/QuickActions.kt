package dev.omma.md3agent.feature.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Bolt
import com.composables.icons.materialsymbols.rounded.Edit_note
import com.composables.icons.materialsymbols.rounded.Lightbulb
import com.composables.icons.materialsymbols.rounded.Menu_book
import com.composables.icons.materialsymbols.rounded.Summarize
import com.composables.icons.materialsymbols.rounded.Translate
import dev.omma.md3agent.R
import dev.omma.md3agent.ui.components.pressMorphShape
import dev.omma.md3agent.ui.components.pressedScale

internal data class BuiltInQuickAction(val key: String, val icon: ImageVector, val labelRes: Int, val promptRes: Int)

/** Built-in quick actions; [BuiltInQuickAction.key] is what ChatSettings.hiddenBuiltInTemplates stores. */
internal val BUILT_IN_QUICK_ACTIONS: List<BuiltInQuickAction> = listOf(
    BuiltInQuickAction("summarize", MaterialSymbols.Rounded.Summarize, R.string.quick_action_summarize, R.string.quick_action_summarize_prompt),
    BuiltInQuickAction("translate", MaterialSymbols.Rounded.Translate, R.string.quick_action_translate, R.string.quick_action_translate_prompt),
    BuiltInQuickAction("explain", MaterialSymbols.Rounded.Menu_book, R.string.quick_action_explain, R.string.quick_action_explain_prompt),
    BuiltInQuickAction("fix", MaterialSymbols.Rounded.Edit_note, R.string.quick_action_fix, R.string.quick_action_fix_prompt),
    BuiltInQuickAction("plan", MaterialSymbols.Rounded.Bolt, R.string.quick_action_plan, R.string.quick_action_plan_prompt),
    BuiltInQuickAction("ideas", MaterialSymbols.Rounded.Lightbulb, R.string.quick_action_ideas, R.string.quick_action_ideas_prompt),
)

/**
 * Horizontally scrolling prompt-template chips above the composer. Tapping
 * one only fills the input (see [applyPromptTemplate]); nothing is sent
 * until the user presses send, so every template stays editable.
 */
@Composable
internal fun QuickActionsRow(
    customTemplates: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    hiddenBuiltIns: Set<String> = emptySet(),
) {
    val builtIns = BUILT_IN_QUICK_ACTIONS.filter { it.key !in hiddenBuiltIns }
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = ROW_BOTTOM_PADDING),
        horizontalArrangement = Arrangement.spacedBy(CHIP_GAP),
    ) {
        builtIns.forEach { action ->
            val prompt = stringResource(action.promptRes)
            val interactions = remember { MutableInteractionSource() }
            AssistChip(
                onClick = { onPick(prompt) },
                shape = pressMorphShape(interactions, restRadius = 20.dp, pressedRadius = 8.dp),
                interactionSource = interactions,
                modifier = Modifier.pressedScale(interactions, pressedScale = 0.96f),
                label = { Text(stringResource(action.labelRes)) },
                leadingIcon = {
                    Icon(action.icon, contentDescription = null, modifier = Modifier.padding(end = 2.dp))
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
        }
        customTemplates.filter { it.isNotBlank() }.forEach { template ->
            val interactions = remember { MutableInteractionSource() }
            AssistChip(
                onClick = { onPick(template) },
                shape = pressMorphShape(interactions, restRadius = 20.dp, pressedRadius = 8.dp),
                interactionSource = interactions,
                modifier = Modifier.pressedScale(interactions, pressedScale = 0.96f),
                label = { Text(promptTemplateLabel(template)) },
                leadingIcon = {
                    Icon(MaterialSymbols.Rounded.Auto_awesome, contentDescription = null, modifier = Modifier.padding(end = 2.dp))
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            )
        }
    }
}

private val CHIP_GAP = 8.dp
private val ROW_BOTTOM_PADDING = 8.dp
