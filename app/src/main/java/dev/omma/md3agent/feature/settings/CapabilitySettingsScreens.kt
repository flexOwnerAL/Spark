package dev.omma.md3agent.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Bolt
import com.composables.icons.materialsymbols.rounded.Shield_lock
import com.composables.icons.materialsymbols.rounded.Shield_question
import com.composables.icons.materialsymbols.rounded.Tune
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.feature.chat.BUILT_IN_QUICK_ACTIONS
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.components.morphPress

/**
 * Settings › Capabilities › Prompt templates: which built-in templates are
 * kept and the user's own templates. (The quick-action chips above the
 * composer were removed; the templates themselves stay.)
 */
@Composable
fun TemplatesSettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    SettingsScaffold(stringResource(R.string.settings_templates), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        Column(Modifier.settingsPage(padding)) {
            SectionHeader(stringResource(R.string.prompt_templates_title), topPadding = 8.dp)
            CardGroup {
                quickActionCards(current.chat, viewModel::updateChat)
            }

            SectionHeader(stringResource(R.string.templates_section_builtin))
            SectionCaption(stringResource(R.string.templates_builtin_summary))
            CardGroup {
                BUILT_IN_QUICK_ACTIONS.forEach { action ->
                    card(action.key) { shape ->
                        SwitchCard(
                            icon = action.icon,
                            title = stringResource(action.labelRes),
                            summary = stringResource(action.promptRes),
                            checked = action.key !in current.chat.hiddenBuiltInTemplates,
                            onCheckedChange = { shown ->
                                viewModel.updateChat { chat ->
                                    chat.copy(
                                        hiddenBuiltInTemplates = if (shown) {
                                            chat.hiddenBuiltInTemplates - action.key
                                        } else {
                                            chat.hiddenBuiltInTemplates + action.key
                                        },
                                    )
                                }
                            },
                            shape = shape,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Settings › Capabilities › Tool permission presets: set every tool's
 * permission in one tap instead of toggling them one by one in Tools.
 * A preset writes the same [ToolPermission] overrides the Tools page edits,
 * so the two stay in sync; "Defaults" clears the overrides entirely.
 */
@Composable
fun ToolPresetsSettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val registry = remember(context) { (context.applicationContext as App).container.tools }
    var confirmingAutoAll by remember { mutableStateOf(false) }
    var appliedTitle by remember { mutableStateOf<String?>(null) }

    SettingsScaffold(stringResource(R.string.settings_tool_presets), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        val tools = registry.all
        val counts = tools.groupingBy { registry.permission(it, current.tools) }.eachCount()
        fun apply(title: String, permissionOf: (ToolPermission) -> ToolPermission?) {
            val overrides = tools.mapNotNull { tool ->
                permissionOf(tool.defaultPermission)?.let { tool.spec.name to it }
            }.toMap()
            viewModel.updateTools { it.copy(permissions = overrides) }
            appliedTitle = title
        }
        val defaultTitle = stringResource(R.string.tool_preset_default)
        val askAllTitle = stringResource(R.string.tool_preset_ask_all)
        val safeTitle = stringResource(R.string.tool_preset_safe)
        val autoAllTitle = stringResource(R.string.tool_preset_auto_all)

        Column(Modifier.settingsPage(padding)) {
            SectionHeader(stringResource(R.string.tool_presets_section), topPadding = 8.dp)
            SectionCaption(
                stringResource(
                    R.string.tool_presets_current,
                    counts[ToolPermission.AUTO] ?: 0,
                    counts[ToolPermission.ASK] ?: 0,
                    counts[ToolPermission.OFF] ?: 0,
                ),
            )
            appliedTitle?.let { title ->
                Text(
                    text = "${stringResource(R.string.tool_preset_applied)}: $title",
                    style = androidx.compose.material3.MaterialTheme.typography.titleSmallEmphasized,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                )
            }
            CardGroup {
                card { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Tune,
                        title = defaultTitle,
                        summary = stringResource(R.string.tool_preset_default_summary),
                        shape = shape,
                        onClick = { apply(defaultTitle) { null } },
                    )
                }
                card { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Shield_question,
                        title = askAllTitle,
                        summary = stringResource(R.string.tool_preset_ask_all_summary),
                        shape = shape,
                        onClick = { apply(askAllTitle) { ToolPermission.ASK } },
                    )
                }
                card { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Shield_lock,
                        title = safeTitle,
                        summary = stringResource(R.string.tool_preset_safe_summary),
                        shape = shape,
                        onClick = { apply(safeTitle) { default ->
                            if (default == ToolPermission.AUTO) ToolPermission.AUTO else ToolPermission.OFF
                        } },
                    )
                }
                card { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Bolt,
                        title = autoAllTitle,
                        summary = stringResource(R.string.tool_preset_auto_all_summary),
                        shape = shape,
                        onClick = { confirmingAutoAll = true },
                    )
                }
            }
        }

        if (confirmingAutoAll) {
            AlertDialog(
                onDismissRequest = { confirmingAutoAll = false },
                title = { Text(stringResource(R.string.tool_preset_auto_all_confirm_title)) },
                text = { Text(stringResource(R.string.tool_preset_auto_all_confirm_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmingAutoAll = false
                            apply(autoAllTitle) { ToolPermission.AUTO }
                        },
                        modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                    ) { Text(autoAllTitle) }
                },
                dismissButton = {
                    TextButton(
                        onClick = { confirmingAutoAll = false },
                        modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                    ) { Text(stringResource(R.string.common_cancel)) }
                },
            )
        }
    }
}
