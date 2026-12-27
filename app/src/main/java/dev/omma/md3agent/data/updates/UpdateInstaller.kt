package dev.omma.md3agent.data.updates

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface UpdateInstallError {
    /** The release has no APK asset attached (checked via API and expanded_assets). */
    data object NoApkAsset : UpdateInstallError
    data class Http(val code: Int) : UpdateInstallError
    data class Network(val detail: String) : UpdateInstallError
    data class Storage(val detail: String) : UpdateInstallError

    /** Downloaded file is not an installable Spark APK. [detail] is the archive package or parse failure. */
    data class WrongPackage(val detail: String) : UpdateInstallError

    /** Archive version is not newer than the installed one; Android would refuse the downgrade. */
    data class NotNewer(val archiveVersion: String) : UpdateInstallError

    data object InstallerUnavailable : UpdateInstallError
}

sealed interface UpdateInstallState {
    data object Idle : UpdateInstallState
    data class Downloading(val version: String, val downloadedBytes: Long, val totalBytes: Long?) : UpdateInstallState
    data class Ready(val version: String) : UpdateInstallState
    data class NeedPermission(val version: String) : UpdateInstallState

    /**
     * System installer was launched. If the install succeeds Android kills
     * and replaces this process, so this state is only ever *seen* again
     * when the user cancelled/failed in the installer (or the launch was
     * blocked in background) — [UpdateInstallController.onResume] then
     * drops back to [Ready] so "Установить" can be tapped again. The
     * restart into the new version is the installer's own «Открыть» button;
     * an app cannot relaunch its UI after MY_PACKAGE_REPLACED.
     */
    data class Installing(val version: String) : UpdateInstallState
    data class Failed(val version: String, val error: UpdateInstallError) : UpdateInstallState
}

/**
 * Hot-update path: download the release APK with progress, validate it,
 * then hand it to the system installer. One instance lives in AppContainer,
 * so the About screen and the update prompt share a single download.
 */
class UpdateInstallController(
    context: Context,
    private val http: HttpClientProvider,
    private val checker: UpdateChecker,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val state: StateFlow<UpdateInstallState> = _state.asStateFlow()

    @Volatile private var offer: UpdateStatus.Available? = null
    @Volatile private var downloadedFile: File? = null
    private var downloadJob: Job? = null

    /** "Обновить": download (unless already downloaded), then go straight to the installer. */
    fun start(available: UpdateStatus.Available) {
        val current = _state.value
        if (current is UpdateInstallState.Downloading) return
        if ((current is UpdateInstallState.Ready || current is UpdateInstallState.NeedPermission ||
                current is UpdateInstallState.Installing) && currentVersion() == available.version &&
            downloadedFile?.exists() == true
        ) {
            offer = available
            install()
            return
        }
        offer = available
        downloadJob?.cancel()
        downloadJob = scope.launch { downloadAndInstall(available) }
    }

    fun retry() {
        val available = offer ?: return
        if (_state.value is UpdateInstallState.Downloading) return
        downloadJob?.cancel()
        downloadJob = scope.launch { downloadAndInstall(available) }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        if (_state.value is UpdateInstallState.Downloading) _state.value = UpdateInstallState.Idle
    }

    /** Launches the system installer for the downloaded APK, or parks in NeedPermission. */
    fun install() {
        val available = offer ?: return
        val file = downloadedFile
        if (file == null || !file.exists()) {
            start(available)
            return
        }
        if (!canInstallPackages()) {
            _state.value = UpdateInstallState.NeedPermission(available.version)
            return
        }
        try {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            appContext.startActivity(intent)
            _state.value = UpdateInstallState.Installing(available.version)
        } catch (e: ActivityNotFoundException) {
            _state.value = UpdateInstallState.Failed(available.version, UpdateInstallError.InstallerUnavailable)
        } catch (e: IllegalArgumentException) {
            // FileProvider path not configured for the download dir.
            _state.value = UpdateInstallState.Failed(
                available.version,
                UpdateInstallError.Storage(e.message ?: "FileProvider"),
            )
        }
    }

    fun openInstallPermissionSettings() {
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}")),
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${appContext.packageName}"),
            ),
        )
        for (intent in intents) {
            try {
                appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                // try the next, broader settings screen
            }
        }
    }

    /**
     * Call from ON_RESUME of any update UI: returning from the
     * unknown-sources settings continues the install automatically;
     * returning from the installer while this (old) process is still alive
     * means the install did not complete, so offer "Установить" again.
     */
    fun onResume() {
        when (val current = _state.value) {
            is UpdateInstallState.NeedPermission -> if (canInstallPackages()) install()
            is UpdateInstallState.Installing -> _state.value = UpdateInstallState.Ready(current.version)
            else -> Unit
        }
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || appContext.packageManager.canRequestPackageInstalls()

    private fun currentVersion(): String? = when (val current = _state.value) {
        is UpdateInstallState.Downloading -> current.version
        is UpdateInstallState.Ready -> current.version
        is UpdateInstallState.NeedPermission -> current.version
        is UpdateInstallState.Installing -> current.version
        is UpdateInstallState.Failed -> current.version
        UpdateInstallState.Idle -> null
    }

    private suspend fun downloadAndInstall(available: UpdateStatus.Available) {
        _state.value = UpdateInstallState.Downloading(available.version, 0, available.apkSizeBytes)
        try {
            val apkUrl = available.apkUrl ?: resolveApkUrl(available)
            val file = downloadWithRetry(available, apkUrl)
            validateArchive(available, file)
            downloadedFile = file
            _state.value = UpdateInstallState.Ready(available.version)
            install()
        } catch (e: CancellationException) {
            // A superseding start()/retry() may already own the state.
            if (downloadJob == currentCoroutineContext()[Job]) {
                _state.value = UpdateInstallState.Idle
            }
            throw e
        } catch (e: UpdateInstallException) {
            _state.value = UpdateInstallState.Failed(available.version, e.error)
        } catch (e: HttpStatusException) {
            _state.value = UpdateInstallState.Failed(available.version, UpdateInstallError.Http(e.code))
        } catch (e: IOException) {
            _state.value = UpdateInstallState.Failed(
                available.version,
                UpdateInstallError.Network(UpdateChecker.describe(e)),
            )
        } catch (e: Exception) {
            _state.value = UpdateInstallState.Failed(
                available.version,
                UpdateInstallError.Network(UpdateChecker.describe(e)),
            )
        }
    }

    private suspend fun resolveApkUrl(available: UpdateStatus.Available): String {
        val resolved = try {
            checker.resolveApkAsset(available.tag)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            throw UpdateInstallException(UpdateInstallError.Http(e.code))
        } catch (e: Exception) {
            throw UpdateInstallException(UpdateInstallError.Network(UpdateChecker.describe(e)))
        }
        return resolved?.first ?: throw UpdateInstallException(UpdateInstallError.NoApkAsset)
    }

    /** One automatic restart-from-scratch on a transient network failure; HTTP errors are final. */
    private suspend fun downloadWithRetry(available: UpdateStatus.Available, apkUrl: String): File {
        var lastError: IOException? = null
        repeat(DOWNLOAD_ATTEMPTS) { attempt ->
            try {
                return download(available, apkUrl)
            } catch (e: HttpStatusException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                if (attempt == DOWNLOAD_ATTEMPTS - 1) throw e
                _state.value = UpdateInstallState.Downloading(available.version, 0, available.apkSizeBytes)
            }
        }
        throw lastError ?: IOException("download failed")
    }

    private suspend fun download(available: UpdateStatus.Available, apkUrl: String): File {
        val dir = File(appContext.filesDir, UPDATES_DIR).apply { mkdirs() }
        // Drop APKs of older attempts/releases so they don't pile up.
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "Spark-${available.version}.apk")
        val part = File(dir, target.name + PART_SUFFIX)

        val request = Request.Builder()
            .url(apkUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", UpdateChecker.USER_AGENT)
            .build()

        try {
            streamToFile(request, part) { downloaded, total ->
                _state.value = UpdateInstallState.Downloading(
                    available.version,
                    downloaded,
                    total ?: available.apkSizeBytes,
                )
            }
        } catch (e: Exception) {
            part.delete()
            throw e
        }
        if (part.length() == 0L) {
            part.delete()
            throw IOException("empty APK download")
        }
        target.delete()
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
        return target
    }

    private suspend fun streamToFile(
        request: Request,
        part: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): Unit = suspendCancellableCoroutine { continuation ->
        val call = http.current().newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val outcome = runCatching {
                    response.use {
                        if (!it.isSuccessful) {
                            val excerpt = it.body.source().let { source ->
                                source.request(ERROR_EXCERPT_BYTES)
                                source.buffer.readUtf8(minOf(source.buffer.size, ERROR_EXCERPT_BYTES))
                            }
                            throw HttpStatusException(it.code, excerpt)
                        }
                        val total = it.body.contentLength().takeIf { length -> length > 0 }
                        if (total != null && total > MAX_APK_BYTES) {
                            throw IOException("APK is larger than $MAX_APK_BYTES bytes")
                        }
                        var downloaded = 0L
                        var lastEmitted = 0L
                        var lastEmitAt = 0L
                        val buffer = ByteArray(BUFFER_BYTES)
                        it.body.byteStream().use { input ->
                            FileOutputStream(part).use { output ->
                                while (true) {
                                    if (call.isCanceled()) throw IOException("download cancelled")
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    if (downloaded > MAX_APK_BYTES) {
                                        throw IOException("APK is larger than $MAX_APK_BYTES bytes")
                                    }
                                    val now = System.currentTimeMillis()
                                    if (downloaded - lastEmitted >= PROGRESS_STEP_BYTES ||
                                        now - lastEmitAt >= PROGRESS_STEP_MS
                                    ) {
                                        lastEmitted = downloaded
                                        lastEmitAt = now
                                        onProgress(downloaded, total)
                                    }
                                }
                            }
                        }
                        if (total != null && downloaded != total) {
                            throw IOException("download incomplete: $downloaded of $total bytes")
                        }
                        onProgress(downloaded, total)
                    }
                }
                if (!continuation.isActive) return
                outcome.fold(
                    onSuccess = { continuation.resume(Unit) },
                    onFailure = { continuation.resumeWithException(it) },
                )
            }
        })
    }

    /** Refuses anything that is not a newer Spark APK before the installer ever sees it. */
    private fun validateArchive(available: UpdateStatus.Available, file: File) {
        val info = archiveInfo(file)
            ?: throw UpdateInstallException(UpdateInstallError.WrongPackage("файл не читается как APK"))
        if (info.packageName != appContext.packageName) {
            throw UpdateInstallException(UpdateInstallError.WrongPackage(info.packageName ?: "unknown"))
        }
        val archiveVersion = info.versionName?.let(AppVersion::parse)
        val installedVersion = installedVersionName()?.let(AppVersion::parse)
        if (archiveVersion != null && installedVersion != null && archiveVersion <= installedVersion) {
            throw UpdateInstallException(UpdateInstallError.NotNewer(info.versionName ?: available.version))
        }
    }

    private fun archiveInfo(file: File): PackageInfo? {
        val pm = appContext.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(file.absolutePath, 0)
        }
    }

    private fun installedVersionName(): String? = try {
        val pm = appContext.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(appContext.packageName, PackageManager.PackageInfoFlags.of(0)).versionName
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(appContext.packageName, 0).versionName
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private class UpdateInstallException(val error: UpdateInstallError) : Exception()

    private companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
        const val UPDATES_DIR = "updates"
        const val PART_SUFFIX = ".part"
        const val DOWNLOAD_ATTEMPTS = 2
        const val BUFFER_BYTES = 64 * 1024
        const val PROGRESS_STEP_BYTES = 256L * 1024
        const val PROGRESS_STEP_MS = 150L
        const val ERROR_EXCERPT_BYTES = 4L * 1024
        const val MAX_APK_BYTES = 512L * 1024 * 1024
    }
}
