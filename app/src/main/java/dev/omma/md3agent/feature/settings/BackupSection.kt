package dev.omma.md3agent.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Download
import com.composables.icons.materialsymbols.rounded.Upload_file
import dev.omma.md3agent.App
import dev.omma.md3agent.data.backup.BackupData
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.morphPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Settings › Export › Full backup: everything (chats, themes, settings,
 * projects, plugins, presets, scheduled tasks) in one `.sparkbackup`
 * file — without API keys. Import merges by id and keeps the keys already
 * on this device.
 */
@Composable
internal fun BackupSection() {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as App).container }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<BackupData?>(null) }

    fun report(message: String, error: Boolean) {
        status = message
        isError = error
    }

    val saveBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            runCatching {
                val bytes = container.backup.export()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Не удалось записать файл")
                }
                bytes.size
            }.onSuccess { size ->
                report("Бэкап сохранён (${size / 1024} КБ), ключей API в файле нет", error = false)
            }.onFailure { failure ->
                report(failure.message ?: "Не удалось сделать бэкап", error = true)
            }
            busy = false
        }
    }

    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Не удалось прочитать файл")
                }
                container.backup.parse(bytes)
            }.onSuccess { data ->
                pendingImport = data
            }.onFailure { failure ->
                report(failure.message ?: "Не удалось прочитать бэкап", error = true)
            }
            busy = false
        }
    }

    SectionHeader("Полный бэкап")
    SectionCaption(
        "Чаты, темы, настройки, проекты, плагины, пресеты и задачи одним файлом .sparkbackup. " +
            "Ключи API в бэкап не попадают; при импорте ключи на этом устройстве сохранятся.",
    )
    status?.let { message ->
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        )
    }
    CardGroup {
        card("backup-export") { shape ->
            SettingCard(
                icon = MaterialSymbols.Rounded.Download,
                title = "Экспорт всего в файл",
                summary = "Один файл .sparkbackup без ключей API",
                shape = shape,
                onClick = if (busy) {
                    null
                } else {
                    { saveBackup.launch("spark-backup-${LocalDate.now()}${BackupData.FILE_EXTENSION}") }
                },
            )
        }
        card("backup-import") { shape ->
            SettingCard(
                icon = MaterialSymbols.Rounded.Upload_file,
                title = "Импорт из файла",
                summary = "Слияние по id: существующее с тем же id перезапишется, остальное останется",
                shape = shape,
                onClick = if (busy) null else ({ pickBackup.launch(arrayOf("*/*")) }),
            )
        }
    }

    pendingImport?.let { data ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Импортировать бэкап?") },
            text = {
                Text(
                    "В файле: ${data.summary()}. Настройки и темы заменятся значениями из бэкапа, " +
                        "чаты и проекты с теми же id перезапишутся. Ключи API на этом устройстве не тронутся.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImport = null
                        busy = true
                        scope.launch {
                            runCatching { container.backup.import(data) }
                                .onSuccess { report(it.describe(), error = false) }
                                .onFailure { failure ->
                                    report(failure.message ?: "Импорт не удался", error = true)
                                }
                            busy = false
                        }
                    },
                    modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text("Импортировать") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingImport = null },
                    modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text("Отмена") }
            },
        )
    }
}
