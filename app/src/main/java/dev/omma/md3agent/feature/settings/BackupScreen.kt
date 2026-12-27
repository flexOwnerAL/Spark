package dev.omma.md3agent.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Folder_zip
import com.composables.icons.materialsymbols.rounded.Shield_person
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.backup.BackupData
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.haptics.clickHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full one-file backup (`.sparkbackup`): chats, settings, themes, projects,
 * plugins, presets and scheduled tasks. API keys and sign-in tokens are
 * never written to the file; import merges by id and keeps the keys already
 * on this device. There is no selective or secrets-including export.
 */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val backup = container.backup
    val exporter = rememberExporter()
    var pendingImport by remember { mutableStateOf<BackupData?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            exporter.run(
                {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Не удалось прочитать файл")
                    }
                    pendingImport = backup.parse(bytes)
                },
                null,
            )
        }
    }

    pendingImport?.let { data ->
        AlertDialog(
            modifier = Modifier.clickHaptics(),
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.backup_import_title)) },
            text = {
                Column {
                    Text("В файле: ${data.summary()}.")
                    Text(
                        "Настройки и темы заменятся значениями из бэкапа, чаты, проекты, плагины " +
                            "и задачи с теми же id перезапишутся, остальное останется. " +
                            "Ключи API на этом устройстве не тронутся.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImport = null
                        exporter.run({ status = backup.import(data).describe() }, null)
                    },
                ) { Text(stringResource(R.string.backup_import_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text(stringResource(R.string.backup_import_cancel))
                }
            },
        )
    }

    SettingsScaffold(stringResource(R.string.settings_backup), onBack) { padding ->
        Column(Modifier.settingsPage(padding)) {
            if (exporter.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
            status?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                )
            }
            CardGroup {
                card { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Folder_zip,
                        title = "Полный бэкап одним файлом",
                        summary = "Чаты, настройки, темы, проекты, плагины, пресеты и задачи по расписанию (.sparkbackup)",
                        shape = shape,
                    )
                }
                card { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Shield_person,
                        title = "Без ключей API",
                        summary = "Ключи и входы в файл не попадают; при импорте ключи на этом устройстве сохранятся",
                        shape = shape,
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { exporter.start() },
                    enabled = !exporter.busy,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.backup_export)) }
                FilledTonalButton(
                    onClick = { importer.launch(arrayOf("*/*")) },
                    enabled = !exporter.busy,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.backup_import)) }
            }
        }
    }
}
