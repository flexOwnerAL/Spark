package dev.omma.md3agent.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Chat
import com.composables.icons.materialsymbols.rounded.Download
import com.composables.icons.materialsymbols.rounded.Edit_note
import com.composables.icons.materialsymbols.rounded.File_save
import com.composables.icons.materialsymbols.rounded.Touch_app
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.chat.ChatTranscript
import dev.omma.md3agent.data.db.ChatSummary
import dev.omma.md3agent.data.settings.ChatExportFormat
import dev.omma.md3agent.data.settings.MessageGestureAction
import dev.omma.md3agent.ui.components.DropdownOption
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.components.morphPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Settings › Chat › Gestures: what double-tap / long-press on messages do
 * (applied in MessageItems via LocalChatGestures).
 */
@Composable
fun GesturesSettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ownActions = MessageGestureAction.entries.map { DropdownOption(it, stringResource(it.labelRes())) }
    val replyActions = listOf(MessageGestureAction.NONE, MessageGestureAction.COPY)
        .map { DropdownOption(it, stringResource(it.labelRes())) }

    SettingsScaffold(stringResource(R.string.settings_gestures), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        val gestures = current.chat.gestures
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.settingsPage(padding)) {
                SectionHeader(stringResource(R.string.gestures_section_messages), topPadding = 8.dp)
                CardGroup {
                    card { shape ->
                        MenuCard(
                            icon = MaterialSymbols.Rounded.Touch_app,
                            title = stringResource(R.string.gestures_double_tap_own),
                            options = ownActions,
                            selected = gestures.doubleTapOwn,
                            onSelect = { action ->
                                viewModel.updateChat { it.copy(gestures = it.gestures.copy(doubleTapOwn = action)) }
                            },
                            shape = shape,
                        )
                    }
                    card { shape ->
                        MenuCard(
                            icon = MaterialSymbols.Rounded.Edit_note,
                            title = stringResource(R.string.gestures_long_press_own),
                            options = ownActions,
                            selected = gestures.longPressOwn,
                            onSelect = { action ->
                                viewModel.updateChat { it.copy(gestures = it.gestures.copy(longPressOwn = action)) }
                            },
                            shape = shape,
                        )
                    }
                    card { shape ->
                        MenuCard(
                            icon = MaterialSymbols.Rounded.Chat,
                            title = stringResource(R.string.gestures_double_tap_reply),
                            options = replyActions,
                            selected = gestures.doubleTapReply,
                            onSelect = { action ->
                                viewModel.updateChat { it.copy(gestures = it.gestures.copy(doubleTapReply = action)) }
                            },
                            shape = shape,
                        )
                    }
                }
                SectionCaption(stringResource(R.string.gestures_note))
            }
            ChatChangePreview(
                chat = current.chat,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}

private fun MessageGestureAction.labelRes(): Int = when (this) {
    MessageGestureAction.NONE -> R.string.gestures_action_none
    MessageGestureAction.COPY -> R.string.gestures_action_copy
    MessageGestureAction.EDIT -> R.string.gestures_action_edit
    MessageGestureAction.ACTIONS -> R.string.gestures_action_actions
}

/**
 * Settings › Chat › Export chats: pick a format (saved in ChatSettings),
 * then share any chat as text or save it to a file via the system picker.
 * The transcript is the real stored history, rendered by [ChatTranscript].
 */
@Composable
fun ExportSettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(it.settings) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val scope = rememberCoroutineScope()
    val summaries by remember(container) { container.chats.observeSummaries() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val chats = summaries.filter { it.trashedAt == null }.sortedByDescending { it.updatedAt }
    val formats = ChatExportFormat.entries.map { DropdownOption(it, stringResource(it.labelRes())) }

    // Content waiting for the save picker, per format (the contract's MIME
    // type is fixed when the launcher is created).
    var pendingSave by remember { mutableStateOf<String?>(null) }
    fun writePending(uri: android.net.Uri?) {
        val content = pendingSave ?: return
        pendingSave = null
        if (uri == null) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            }
        }
    }
    val saveMarkdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { writePending(it) }
    val savePlain = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { writePending(it) }
    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { writePending(it) }

    SettingsScaffold(stringResource(R.string.settings_export), onBack) { padding ->
        val current = settings ?: return@SettingsScaffold
        val format = current.chat.exportFormat
        Column(Modifier.settingsPage(padding)) {
            SectionHeader(stringResource(R.string.export_section_format), topPadding = 8.dp)
            CardGroup {
                card { shape ->
                    MenuCard(
                        icon = MaterialSymbols.Rounded.Download,
                        title = stringResource(R.string.export_section_format),
                        options = formats,
                        selected = format,
                        onSelect = { picked -> viewModel.updateChat { it.copy(exportFormat = picked) } },
                        shape = shape,
                    )
                }
            }
            SectionCaption(stringResource(R.string.export_hint))

            BackupSection()

            SectionHeader(stringResource(R.string.export_section_chats))
            if (chats.isEmpty()) {
                Text(
                    stringResource(R.string.export_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            } else {
                CardGroup {
                    chats.forEach { chat ->
                        card(chat.id) { shape ->
                            SettingCard(
                                icon = MaterialSymbols.Rounded.Chat,
                                title = chat.title.ifBlank { stringResource(R.string.home_new_chat) },
                                summary = chat.exportSummary(),
                                summaryMaxLines = 2,
                                shape = shape,
                                onClick = {
                                    scope.launch {
                                        val text = withContext(Dispatchers.IO) {
                                            ChatTranscript.render(format, chat.title, container.chats.history(chat.id))
                                        }
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, chat.title)
                                            putExtra(Intent.EXTRA_TEXT, text)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(send, chat.title))
                                        }.onFailure { if (it !is ActivityNotFoundException) throw it }
                                    }
                                },
                                trailing = {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                pendingSave = withContext(Dispatchers.IO) {
                                                    ChatTranscript.render(format, chat.title, container.chats.history(chat.id))
                                                }
                                                val fileName = chat.exportFileName(format)
                                                when (format) {
                                                    ChatExportFormat.MARKDOWN -> saveMarkdown.launch(fileName)
                                                    ChatExportFormat.PLAIN_TEXT -> savePlain.launch(fileName)
                                                    ChatExportFormat.JSON -> saveJson.launch(fileName)
                                                }
                                            }
                                        },
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.size(48.dp)
                                            .morphPress(restRadius = 24.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
                                    ) {
                                        Icon(
                                            MaterialSymbols.Rounded.File_save,
                                            contentDescription = stringResource(R.string.export_save),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ChatExportFormat.labelRes(): Int = when (this) {
    ChatExportFormat.MARKDOWN -> R.string.export_format_markdown
    ChatExportFormat.PLAIN_TEXT -> R.string.export_format_plain
    ChatExportFormat.JSON -> R.string.export_format_json
}

private fun ChatSummary.exportSummary(): String {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(updatedAt))
    val last = lastMessage?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()
    return if (last.isNullOrEmpty()) date else "$date · $last"
}

private fun ChatSummary.exportFileName(format: ChatExportFormat): String {
    val base = title.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(48).ifBlank { "chat" }
    return "$base.${format.extension}"
}
