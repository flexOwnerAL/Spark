package dev.omma.md3agent.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Extension
import com.composables.icons.materialsymbols.rounded.Public
import com.composables.icons.materialsymbols.rounded.Upload_file
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.plugins.InstalledPlugin
import dev.omma.md3agent.ui.components.FormField
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.morphPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings › Capabilities › Plugins: installable `.plugin` tool packs
 * (legacy `.sparkplugin` files install too).
 * A plugin is a JSON manifest with http/prompt tools — no code runs — and
 * enabled plugins register their tools with the model. See PluginManifest
 * for the format and sandbox rules.
 */
@Composable
fun PluginsSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as App).container }
    val plugins by container.plugins.plugins.collectAsStateWithLifecycle()
    val loadErrors by container.plugins.loadErrors.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var urlDialog by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<InstalledPlugin?>(null) }

    val installedText = stringResource(R.string.plugins_installed)
    fun report(message: String, error: Boolean) {
        status = message
        isError = error
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read the file")
                }
                container.plugins.install(bytes, source = uri.lastPathSegment ?: "file")
            }.onSuccess { plugin -> report("$installedText: ${plugin.manifest.name}", error = false) }
                .onFailure { failure -> report(failure.message ?: failure.javaClass.simpleName, error = true) }
            busy = false
        }
    }

    SettingsScaffold(stringResource(R.string.settings_plugins), onBack) { padding ->
        Column(Modifier.settingsPage(padding)) {
            SectionHeader(stringResource(R.string.plugins_section_installed), topPadding = 8.dp)
            SectionCaption(stringResource(R.string.plugins_hint))
            loadErrors.forEach { error ->
                Text(
                    text = stringResource(R.string.plugins_broken, error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                )
            }
            status?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                )
            }
            CardGroup {
                plugins.forEach { plugin ->
                    card(plugin.manifest.id) { shape ->
                        SwitchCard(
                            icon = MaterialSymbols.Rounded.Extension,
                            title = plugin.manifest.name,
                            summary = pluginSummary(plugin),
                            checked = plugin.enabled,
                            onCheckedChange = { enabled ->
                                scope.launch { container.plugins.setEnabled(plugin.manifest.id, enabled) }
                            },
                            shape = shape,
                        )
                    }
                }
            }

            SectionHeader(stringResource(R.string.plugins_section_install))
            CardGroup {
                card("install-file") { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Upload_file,
                        title = stringResource(R.string.plugins_install_file),
                        summary = stringResource(R.string.plugins_install_file_summary),
                        shape = shape,
                        onClick = if (busy) null else ({ pickFile.launch(arrayOf("*/*")) }),
                    )
                }
                card("install-url") { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Public,
                        title = stringResource(R.string.plugins_install_url),
                        summary = stringResource(R.string.plugins_install_url_summary),
                        shape = shape,
                        onClick = if (busy) null else ({ urlDialog = true }),
                    )
                }
                plugins.filter { !it.builtIn }.forEach { plugin ->
                    card("remove-${plugin.manifest.id}") { shape ->
                        SettingCard(
                            icon = MaterialSymbols.Rounded.Delete,
                            title = stringResource(R.string.plugins_remove, plugin.manifest.name),
                            summary = plugin.source,
                            shape = shape,
                            onClick = { removing = plugin },
                        )
                    }
                }
            }
            SectionCaption(stringResource(R.string.plugins_format_hint))
            SectionCaption("Формат файла: .plugin (старые .sparkplugin тоже устанавливаются)")
        }
    }

    if (urlDialog) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { urlDialog = false },
            title = { Text(stringResource(R.string.plugins_install_url)) },
            text = {
                FormField(
                    value = url,
                    onValueChange = { url = it },
                    label = stringResource(R.string.plugins_url_label),
                    placeholder = "https://example.com/plugin.plugin",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        urlDialog = false
                        busy = true
                        scope.launch {
                            runCatching { container.plugins.installFromUrl(url) }
                                .onSuccess { plugin -> report("$installedText: ${plugin.manifest.name}", error = false) }
                                .onFailure { failure -> report(failure.message ?: failure.javaClass.simpleName, error = true) }
                            busy = false
                        }
                    },
                    enabled = url.isNotBlank(),
                    modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.plugins_install)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { urlDialog = false },
                    modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    removing?.let { plugin ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.plugins_remove, plugin.manifest.name)) },
            text = { Text(stringResource(R.string.plugins_remove_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        removing = null
                        scope.launch {
                            runCatching { container.plugins.uninstall(plugin.manifest.id) }
                                .onFailure { failure -> report(failure.message ?: failure.javaClass.simpleName, error = true) }
                        }
                    },
                    modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.plugins_remove_confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { removing = null },
                    modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
                ) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun pluginSummary(plugin: InstalledPlugin): String {
    val manifest = plugin.manifest
    val tools = manifest.tools.joinToString(", ") { it.name }
    val permissions = if (manifest.needsNetwork) {
        stringResource(R.string.plugins_permission_network)
    } else {
        stringResource(R.string.plugins_permission_none)
    }
    val origin = if (plugin.builtIn) stringResource(R.string.plugins_built_in) else manifest.id
    val postNote = manifest.tools
        .takeIf { tools -> tools.any { it.isHttp && it.method.equals("POST", ignoreCase = true) } }
        ?.let { stringResource(R.string.plugins_post_asks) }
    return listOf(
        manifest.description.takeIf { it.isNotBlank() },
        "v${manifest.version} · $origin · $permissions",
        stringResource(R.string.plugins_tools, tools),
        postNote,
    ).filterNotNull().joinToString("\n")
}
