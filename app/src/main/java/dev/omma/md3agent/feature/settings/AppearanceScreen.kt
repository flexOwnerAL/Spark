package dev.omma.md3agent.feature.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Auto_awesome
import com.composables.icons.materialsymbols.rounded.Edit_square
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Gradient
import com.composables.icons.materialsymbols.rounded.Line_weight
import com.composables.icons.materialsymbols.rounded.Menu
import com.composables.icons.materialsymbols.rounded.Palette
import com.composables.icons.materialsymbols.rounded.Text_fields
import com.composables.icons.materialsymbols.rounded.Swipe_left
import com.composables.icons.materialsymbols.rounded.Swipe_right
import com.composables.icons.materialsymbols.rounded.Translate
import com.composables.icons.materialsymbols.rounded.Tune
import com.composables.icons.materialsymbols.rounded.Vibration
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.InterfaceSettings
import dev.omma.md3agent.data.settings.MotionStyle
import dev.omma.md3agent.data.settings.NavLabelStyle
import dev.omma.md3agent.data.settings.NavPosition
import dev.omma.md3agent.data.settings.ThemePaletteStyle
import dev.omma.md3agent.data.settings.UiContrast
import dev.omma.md3agent.data.settings.UiFontFamily
import dev.omma.md3agent.data.settings.UiShapeStyle
import dev.omma.md3agent.ui.components.DropdownOption
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.appear
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.haptics.rememberHaptics
import dev.omma.md3agent.ui.locale.AppLanguage
import dev.omma.md3agent.ui.locale.AppLocale
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val swipes = swipeOptions()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val languages = remember { AppLanguage.entries.map { DropdownOption(it, it.nativeName) } }

    SettingsScaffold(stringResource(R.string.settings_appearance), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        Box(Modifier.fillMaxSize()) {
        Column(Modifier.settingsPage(padding)) {
            SectionHeader(stringResource(R.string.appearance_section_theme), topPadding = 8.dp, modifier = Modifier.appear(60))
            ThemeModePicker(
                selected = current.ui.effectiveThemeMode,
                onSelect = { mode -> viewModel.updateInterface { it.withThemeMode(mode) } },
            )
            SectionHeader(stringResource(R.string.appearance_section_accent), Modifier.appear(120))
            ThemeAccentPicker(
                selected = current.ui.themeAccent.takeIf { current.ui.activeCustomTheme == null },
                onSelect = { accent -> viewModel.updateInterface { it.withAccent(accent) } },
            )

            SectionHeader(stringResource(R.string.custom_theme_section), Modifier.appear(180))
            CustomThemesSection(
                ui = current.ui,
                onApply = { id -> viewModel.updateInterface { it.withCustomThemeApplied(id) } },
                onSave = { theme, apply -> viewModel.updateInterface { it.withCustomThemeSaved(theme, apply) } },
                onDelete = { id -> viewModel.updateInterface { it.withCustomThemeRemoved(id) } },
            )

            SectionHeader(stringResource(R.string.appearance_section_display), Modifier.appear(240))
            CardGroup(Modifier.appear(300)) {
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Palette,
                        title = stringResource(R.string.appearance_amoled),
                        summary = stringResource(R.string.appearance_amoled_summary),
                        checked = current.ui.amoledBlack,
                        onCheckedChange = { value -> viewModel.updateInterface { it.copy(amoledBlack = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SliderCard(
                        icon = MaterialSymbols.Rounded.Edit_square,
                        title = stringResource(R.string.appearance_corners),
                        summary = stringResource(R.string.appearance_corners_summary),
                        value = current.ui.cornerScale,
                        range = InterfaceSettings.MIN_CORNER_SCALE..InterfaceSettings.MAX_CORNER_SCALE,
                        steps = CORNER_STEPS,
                        valueLabel = { stringResource(R.string.appearance_percent_value, (it * PERCENT).roundToInt()) },
                        onCommit = { value -> viewModel.updateInterface { it.copy(cornerScale = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SliderCard(
                        icon = MaterialSymbols.Rounded.Text_fields,
                        title = stringResource(R.string.appearance_ui_text),
                        summary = stringResource(R.string.appearance_ui_text_summary),
                        value = current.ui.uiTextScale,
                        range = InterfaceSettings.MIN_UI_TEXT_SCALE..InterfaceSettings.MAX_UI_TEXT_SCALE,
                        steps = UI_TEXT_STEPS,
                        valueLabel = { stringResource(R.string.appearance_percent_value, (it * PERCENT).roundToInt()) },
                        onCommit = { value -> viewModel.updateInterface { it.copy(uiTextScale = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Auto_awesome,
                        title = stringResource(R.string.appearance_motion),
                        options = listOf(
                            DropdownOption(MotionStyle.EXPRESSIVE, stringResource(R.string.appearance_motion_expressive)),
                            DropdownOption(MotionStyle.STANDARD, stringResource(R.string.appearance_motion_standard)),
                        ),
                        selected = current.ui.motionStyle,
                        onSelect = { style -> viewModel.updateInterface { it.copy(motionStyle = style) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Edit_square,
                        title = stringResource(R.string.appearance_shape_style),
                        options = listOf(
                            DropdownOption(UiShapeStyle.ROUNDED, stringResource(R.string.chat_header_shape_rounded)),
                            DropdownOption(UiShapeStyle.PILL, stringResource(R.string.chat_header_shape_pill)),
                            DropdownOption(UiShapeStyle.SQUARE, stringResource(R.string.chat_header_shape_square)),
                        ),
                        selected = current.ui.uiShapeStyle,
                        onSelect = { style -> viewModel.updateInterface { it.copy(uiShapeStyle = style) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Palette,
                        title = stringResource(R.string.custom_theme_style),
                        options = ThemePaletteStyle.entries.map { DropdownOption(it, stringResource(it.labelRes())) },
                        selected = current.ui.paletteStyle,
                        onSelect = { style -> viewModel.updateInterface { it.copy(paletteStyle = style) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Tune,
                        title = stringResource(R.string.appearance_contrast),
                        options = listOf(
                            DropdownOption(UiContrast.STANDARD, stringResource(R.string.appearance_contrast_standard)),
                            DropdownOption(UiContrast.HIGH, stringResource(R.string.appearance_contrast_high)),
                            DropdownOption(UiContrast.SOFT, stringResource(R.string.appearance_contrast_soft)),
                        ),
                        selected = current.ui.uiContrast,
                        onSelect = { style -> viewModel.updateInterface { it.copy(uiContrast = style) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SliderCard(
                        icon = MaterialSymbols.Rounded.Gradient,
                        title = stringResource(R.string.appearance_background_tint),
                        summary = stringResource(R.string.appearance_background_tint_summary),
                        value = current.ui.backgroundTint,
                        range = InterfaceSettings.MIN_BACKGROUND_TINT..InterfaceSettings.MAX_BACKGROUND_TINT,
                        steps = TINT_STEPS,
                        valueLabel = { stringResource(R.string.appearance_percent_value, (it * PERCENT).roundToInt()) },
                        onCommit = { value -> viewModel.updateInterface { it.copy(backgroundTint = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Text_fields,
                        title = stringResource(R.string.appearance_ui_font),
                        options = listOf(
                            DropdownOption(UiFontFamily.DEFAULT, stringResource(R.string.chat_font_default)),
                            DropdownOption(UiFontFamily.SANS, stringResource(R.string.chat_font_sans)),
                            DropdownOption(UiFontFamily.SERIF, stringResource(R.string.chat_font_serif)),
                            DropdownOption(UiFontFamily.MONOSPACE, stringResource(R.string.chat_font_monospace)),
                            DropdownOption(UiFontFamily.CURSIVE, stringResource(R.string.chat_font_cursive)),
                        ),
                        selected = current.ui.uiFont,
                        onSelect = { font -> viewModel.updateInterface { it.copy(uiFont = font) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SliderCard(
                        icon = MaterialSymbols.Rounded.Line_weight,
                        title = stringResource(R.string.appearance_line_height),
                        value = current.ui.uiLineHeightScale,
                        range = InterfaceSettings.MIN_UI_LINE_HEIGHT_SCALE..InterfaceSettings.MAX_UI_LINE_HEIGHT_SCALE,
                        steps = LINE_HEIGHT_STEPS,
                        valueLabel = { stringResource(R.string.appearance_percent_value, (it * PERCENT).roundToInt()) },
                        onCommit = { value -> viewModel.updateInterface { it.copy(uiLineHeightScale = value) } },
                        shape = shape,
                    )
                }
            }

            SectionHeader(stringResource(R.string.appearance_section_navigation), Modifier.appear(330))
            CardGroup(Modifier.appear(360)) {
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Tune,
                        title = stringResource(R.string.appearance_nav_labels),
                        options = listOf(
                            DropdownOption(NavLabelStyle.SELECTED, stringResource(R.string.appearance_nav_selected)),
                            DropdownOption(NavLabelStyle.ALWAYS, stringResource(R.string.appearance_nav_always)),
                            DropdownOption(NavLabelStyle.NEVER, stringResource(R.string.appearance_nav_never)),
                        ),
                        selected = current.ui.navLabels,
                        onSelect = { style -> viewModel.updateInterface { it.copy(navLabels = style) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Menu,
                        title = stringResource(R.string.appearance_nav_position),
                        options = listOf(
                            DropdownOption(NavPosition.END, stringResource(R.string.chat_bubble_side_end)),
                            DropdownOption(NavPosition.CENTER, stringResource(R.string.chat_header_align_center)),
                            DropdownOption(NavPosition.START, stringResource(R.string.chat_bubble_side_start)),
                        ),
                        selected = current.ui.navPosition,
                        onSelect = { position -> viewModel.updateInterface { it.copy(navPosition = position) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SliderCard(
                        icon = MaterialSymbols.Rounded.Forum,
                        title = stringResource(R.string.appearance_nav_icon_size),
                        value = current.ui.navIconScale,
                        range = InterfaceSettings.MIN_NAV_ICON_SCALE..InterfaceSettings.MAX_NAV_ICON_SCALE,
                        steps = NAV_ICON_STEPS,
                        valueLabel = { stringResource(R.string.appearance_percent_value, (it * PERCENT).roundToInt()) },
                        onCommit = { value -> viewModel.updateInterface { it.copy(navIconScale = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Edit_square,
                        title = stringResource(R.string.appearance_nav_new_chat),
                        summary = stringResource(R.string.appearance_nav_new_chat_summary),
                        checked = current.ui.navShowNewChat,
                        onCheckedChange = { value -> viewModel.updateInterface { it.copy(navShowNewChat = value) } },
                        shape = shape,
                    )
                }
            }

            SectionHeader(stringResource(R.string.appearance_section_language), Modifier.appear(360))
            CardGroup(Modifier.appear(420)) {
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Translate,
                        title = stringResource(R.string.appearance_language),
                        options = languages,
                        selected = AppLocale.current(context),
                        onSelect = { language -> activity?.let { AppLocale.apply(it, language) } },
                        shape = shape,
                    )
                }
            }

            SectionHeader(stringResource(R.string.appearance_section_chat_list), Modifier.appear(480))
            CardGroup(Modifier.appear(540)) {
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Swipe_right,
                        title = stringResource(R.string.appearance_swipe_right),
                        options = swipes,
                        selected = current.ui.swipeRight,
                        onSelect = { action -> viewModel.updateInterface { it.copy(swipeRight = action) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Swipe_left,
                        title = stringResource(R.string.appearance_swipe_left),
                        options = swipes,
                        selected = current.ui.swipeLeft,
                        onSelect = { action -> viewModel.updateInterface { it.copy(swipeLeft = action) } },
                        shape = shape,
                    )
                }
            }

            SectionHeader(stringResource(R.string.appearance_section_feedback), Modifier.appear(600))
            CardGroup(Modifier.appear(660)) {
                card { shape ->
                    SwitchCard(
                        icon = MaterialSymbols.Rounded.Vibration,
                        title = stringResource(R.string.appearance_haptics),
                        summary = stringResource(R.string.appearance_haptics_summary),
                        checked = current.ui.haptics,
                        onCheckedChange = { value -> viewModel.updateInterface { it.copy(haptics = value) } },
                        shape = shape,
                    )
                }
                card { shape ->
                    SliderCard(
                        icon = MaterialSymbols.Rounded.Tune,
                        title = stringResource(R.string.appearance_haptic_strength),
                        value = current.ui.hapticStrength,
                        range = InterfaceSettings.MIN_HAPTIC_STRENGTH..1f,
                        steps = HAPTIC_STEPS,
                        enabled = current.ui.haptics,
                        valueLabel = { stringResource(R.string.appearance_haptic_strength_value, (it * PERCENT).roundToInt()) },
                        onDrag = { level -> haptics.preview(level) },
                        onCommit = { value -> viewModel.updateInterface { it.copy(hapticStrength = value) } },
                        shape = shape,
                    )
                }
            }
        }
        // Floating before → after mini-chat when the theme/accent changes.
        AppearanceChangePreview(
            ui = current.ui,
            chat = current.chat,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        )
        }
    }
}

private const val PERCENT = 100
private const val HAPTIC_STEPS = 7
private const val CORNER_STEPS = 11
private const val UI_TEXT_STEPS = 8
private const val TINT_STEPS = 9
private const val LINE_HEIGHT_STEPS = 9
private const val NAV_ICON_STEPS = 9
