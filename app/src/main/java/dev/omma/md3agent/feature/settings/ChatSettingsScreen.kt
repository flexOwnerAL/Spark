package dev.omma.md3agent.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Autorenew
import com.composables.icons.materialsymbols.rounded.Data_usage
import com.composables.icons.materialsymbols.rounded.Numbers
import com.composables.icons.materialsymbols.rounded.Pie_chart
import com.composables.icons.materialsymbols.rounded.Web_asset
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.ContextDisplay
import dev.omma.md3agent.ui.components.DropdownOption
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.appViewModel

/**
 * Settings › Chat opens on the full-screen visual editor (the chat itself,
 * tap an element to change it); «Все настройки» in the editor opens this
 * full list, and back from the list returns to the editor.
 */
@Composable
fun ChatSettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showAllSettings by rememberSaveable { mutableStateOf(false) }
    val current = settings
    BackHandler(enabled = showAllSettings) { showAllSettings = false }
    // Editor <-> full list slides/fades instead of cutting, both ways.
    AnimatedContent(
        targetState = showAllSettings,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(tween(SETTINGS_SWITCH_MS)) { it / SETTINGS_SWITCH_DIVISOR } +
                    fadeIn(tween(SETTINGS_SWITCH_MS))) togetherWith
                    (slideOutHorizontally(tween(SETTINGS_SWITCH_MS)) { -it / SETTINGS_SWITCH_DIVISOR } +
                        fadeOut(tween(SETTINGS_SWITCH_MS)))
            } else {
                (slideInHorizontally(tween(SETTINGS_SWITCH_MS)) { -it / SETTINGS_SWITCH_DIVISOR } +
                    fadeIn(tween(SETTINGS_SWITCH_MS))) togetherWith
                    (slideOutHorizontally(tween(SETTINGS_SWITCH_MS)) { it / SETTINGS_SWITCH_DIVISOR } +
                        fadeOut(tween(SETTINGS_SWITCH_MS)))
            }
        },
        label = "chat-settings-switch",
    ) { allSettings ->
        if (!allSettings) {
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                ChatVisualEditor(
                    chat = current.chat,
                    update = viewModel::updateChat,
                    onBack = onBack,
                    onAllSettings = { showAllSettings = true },
                )
            }
        } else {
            ChatSettingsList(viewModel, settings, onBack = { showAllSettings = false })
        }
    }
}

@Composable
private fun ChatSettingsList(
    viewModel: SettingsViewModel,
    settings: dev.omma.md3agent.data.settings.AppSettings?,
    onBack: () -> Unit,
) {
    val headerStyles = ChatHeaderStyle.entries.map { DropdownOption(it, stringResource(it.label)) }
    val contextDisplays = ContextDisplay.entries.map { DropdownOption(it, stringResource(it.label)) }

    SettingsScaffold(stringResource(R.string.settings_chat), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        Box(Modifier.fillMaxSize()) {
        Column(Modifier.settingsPage(padding)) {
            SectionHeader(stringResource(R.string.chat_settings_section_header), topPadding = 8.dp)
            ChatHeaderPreview(current.chat, Modifier.padding(bottom = 12.dp))
            CardGroup {
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Web_asset,
                        title = stringResource(R.string.chat_settings_header_style),
                        options = headerStyles,
                        selected = current.chat.header,
                        onSelect = { style -> viewModel.updateChat { it.copy(header = style) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Pie_chart,
                        title = stringResource(R.string.chat_settings_context_display),
                        options = contextDisplays,
                        selected = current.chat.contextDisplay,
                        onSelect = { display -> viewModel.updateChat { it.copy(contextDisplay = display) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Data_usage,
                        title = stringResource(R.string.chat_settings_show_context),
                        summary = stringResource(R.string.chat_settings_show_context_summary),
                        checked = current.chat.showContext,
                        onCheckedChange = { value -> viewModel.updateChat { it.copy(showContext = value) } },
                        shape = shape,
                    )
                }
                headerOptionCards(current.chat, viewModel::updateChat)
            }

            SectionHeader(stringResource(R.string.layout_section))
            CardGroup {
                layoutCards(current.chat.layout) { layout ->
                    viewModel.updateChat { it.copy(layout = layout) }
                }
            }

            SectionHeader(stringResource(R.string.chat_settings_section_replies))
            CardGroup {
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Numbers,
                        title = stringResource(R.string.chat_settings_show_tokens),
                        summary = stringResource(R.string.chat_settings_show_tokens_summary),
                        checked = current.chat.showTokenUsage,
                        onCheckedChange = { value -> viewModel.updateChat { it.copy(showTokenUsage = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Auto_awesome,
                        title = stringResource(R.string.chat_settings_auto_title),
                        summary = stringResource(R.string.chat_settings_auto_title_summary),
                        checked = current.chat.autoTitle,
                        onCheckedChange = { value -> viewModel.updateChat { it.copy(autoTitle = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Autorenew,
                        title = stringResource(R.string.chat_settings_auto_retry),
                        summary = stringResource(R.string.chat_settings_auto_retry_summary),
                        checked = current.chat.autoRetry,
                        onCheckedChange = { value -> viewModel.updateChat { it.copy(autoRetry = value) } },
                        shape = shape,
                    )
                }
            }

            SectionHeader(stringResource(R.string.chat_settings_section_input))
            ComposerCards(current.chat, viewModel::updateChat)

            SectionHeader(stringResource(R.string.chat_settings_section_typing))
            CardGroup { typingCards(current.chat.typing) { style -> viewModel.updateChat { it.copy(typing = style) } } }

            SectionHeader(stringResource(R.string.chat_appearance_section_preview))
            ChatAppearancePreview(current.chat, Modifier.padding(bottom = 4.dp))
            ChatAppearanceSections(current.chat.appearance) { appearance ->
                viewModel.updateChat { it.copy(appearance = appearance) }
            }
        }
        // Floating before → after mini-chat on every chat-look change.
        ChatChangePreview(
            chat = current.chat,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        )
        }
    }
}

@get:StringRes
internal val ContextDisplay.label: Int
    get() = when (this) {
        ContextDisplay.NUMBERS -> R.string.chat_context_display_numbers
        ContextDisplay.RING -> R.string.chat_context_display_ring
        ContextDisplay.MENU -> R.string.chat_context_display_menu
    }

private const val SETTINGS_SWITCH_MS = 320
private const val SETTINGS_SWITCH_DIVISOR = 6
