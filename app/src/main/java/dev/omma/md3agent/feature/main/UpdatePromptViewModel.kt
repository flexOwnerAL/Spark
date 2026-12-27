package dev.omma.md3agent.feature.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.data.updates.UpdateChecker
import dev.omma.md3agent.data.updates.UpdateInstallController
import dev.omma.md3agent.data.updates.UpdateInstallState
import dev.omma.md3agent.data.updates.UpdatePromptPolicy
import dev.omma.md3agent.data.updates.UpdateStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The quiet launch-time update check.
 *
 * Runs in the background when the main screen first appears, throttled by
 * [UpdatePromptPolicy] and switchable off in About. Up to date, offline or
 * unreachable all stay silent; a newer version surfaces as a dismissible
 * banner ([offer]) above the navigation, and only tapping it opens the
 * install dialog ([dialogOpen]) with the existing hot-update flow.
 */
class UpdatePromptViewModel(
    private val updates: UpdateChecker,
    private val settings: SettingsRepository,
    private val installer: UpdateInstallController,
) : ViewModel() {
    private val _offer = MutableStateFlow<UpdateStatus.Available?>(null)
    val offer: StateFlow<UpdateStatus.Available?> = _offer.asStateFlow()

    private val _dialogOpen = MutableStateFlow(false)
    val dialogOpen: StateFlow<Boolean> = _dialogOpen.asStateFlow()

    val installState: StateFlow<UpdateInstallState> = installer.state

    init {
        // Turning the setting off while the banner is up takes it down.
        viewModelScope.launch {
            settings.settings
                .map { it.ui.autoUpdateCheck }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (!enabled) {
                        _offer.value = null
                        _dialogOpen.value = false
                    }
                }
        }
        viewModelScope.launch {
            if (installer.state.value !is UpdateInstallState.Idle) return@launch
            val interfaceSettings = settings.current().ui
            val now = System.currentTimeMillis()
            val due = UpdatePromptPolicy.shouldCheck(
                now = now,
                lastCheckAt = interfaceSettings.lastUpdateCheckAt,
                lastFailedAt = interfaceSettings.lastUpdateCheckFailedAt,
                enabled = interfaceSettings.autoUpdateCheck,
            )
            if (!due) return@launch
            when (val status = updates.check()) {
                is UpdateStatus.Unreachable -> {
                    // Silent, and the failure time throttles the retry.
                    settings.updateInterface { it.copy(lastUpdateCheckFailedAt = now) }
                }
                else -> {
                    settings.updateInterface {
                        it.copy(lastUpdateCheckAt = now, lastUpdateCheckFailedAt = 0)
                    }
                    _offer.value = UpdatePromptPolicy.offerFor(status, interfaceSettings.dismissedUpdateVersion)
                }
            }
        }
    }

    /** Banner tapped: open the install dialog (download starts from there). */
    fun openDialog() {
        if (_offer.value != null) _dialogOpen.value = true
    }

    /** "Обновить": download the APK in-app and hand it to the system installer. */
    fun startUpdate() {
        _offer.value?.let(installer::start)
    }

    fun cancelDownload() = installer.cancelDownload()

    fun installDownloaded() = installer.install()

    fun grantInstallPermission() = installer.openInstallPermissionSettings()

    fun retryUpdate() = installer.retry()

    fun onResume() = installer.onResume()

    fun dismiss() {
        val version = _offer.value?.version ?: return
        // "Позже" mid-download stops the download; a finished download stays
        // installable from the About screen.
        if (installer.state.value is UpdateInstallState.Downloading) installer.cancelDownload()
        _offer.value = null
        _dialogOpen.value = false
        viewModelScope.launch { settings.updateInterface { it.copy(dismissedUpdateVersion = version) } }
    }
}
