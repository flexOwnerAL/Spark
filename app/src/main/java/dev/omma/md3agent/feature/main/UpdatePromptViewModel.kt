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
import kotlinx.coroutines.launch

class UpdatePromptViewModel(
    private val updates: UpdateChecker,
    private val settings: SettingsRepository,
    private val installer: UpdateInstallController,
) : ViewModel() {
    private val _offer = MutableStateFlow<UpdateStatus.Available?>(null)
    val offer: StateFlow<UpdateStatus.Available?> = _offer.asStateFlow()

    val installState: StateFlow<UpdateInstallState> = installer.state

    init {
        viewModelScope.launch {
            val interfaceSettings = settings.current().ui
            val now = System.currentTimeMillis()
            if (!UpdatePromptPolicy.shouldCheck(now, interfaceSettings.lastUpdateCheckAt)) return@launch
            val status = updates.check()
            if (status is UpdateStatus.Unreachable) return@launch
            settings.updateInterface { it.copy(lastUpdateCheckAt = now) }
            _offer.value = UpdatePromptPolicy.offerFor(status, interfaceSettings.dismissedUpdateVersion)
        }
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
        viewModelScope.launch { settings.updateInterface { it.copy(dismissedUpdateVersion = version) } }
    }
}
