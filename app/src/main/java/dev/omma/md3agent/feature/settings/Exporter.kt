package dev.omma.md3agent.feature.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.backup.BackupData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/**
 * Full-backup export helper: [start] asks for a destination file and writes
 * the one-file `.sparkbackup` (chats, settings, projects, plugins, scheduled
 * tasks — never API keys or sign-in tokens). There is no partial/selective
 * export; [run] executes import work with the same busy/error handling.
 */
internal class Exporter(
    val busy: Boolean,
    val start: () -> Unit,
    val run: (suspend () -> Unit, String?) -> Unit,
)

@Composable
internal fun rememberExporter(): Exporter {
    val context = LocalContext.current
    val backup = (context.applicationContext as App).container.backup
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    val run: (suspend () -> Unit, String?) -> Unit = { work, done ->
        scope.launch {
            busy = true
            try {
                work()
                done?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, context.getString(R.string.backup_failed, e.message.orEmpty()), Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    val saved = context.getString(R.string.backup_saved)
    val onPicked = { uri: Uri? ->
        if (uri != null) {
            run(
                {
                    val bytes = backup.export()
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Could not write the file")
                        stream.use { it.write(bytes) }
                    }
                },
                saved,
            )
        }
    }
    val documentExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
        onPicked,
    )

    val start: () -> Unit = {
        if (!busy) documentExporter.launch("spark-backup-${LocalDate.now()}${BackupData.FILE_EXTENSION}")
    }
    return Exporter(busy, start, run)
}
