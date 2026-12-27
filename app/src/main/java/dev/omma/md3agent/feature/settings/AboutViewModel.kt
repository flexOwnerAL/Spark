package dev.omma.md3agent.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.data.updates.UpdateChecker
import dev.omma.md3agent.data.updates.UpdateInstallController
import dev.omma.md3agent.data.updates.UpdateInstallState
import dev.omma.md3agent.data.updates.UpdateStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UpdateCheck {
    data object Idle : UpdateCheck
    data object Running : UpdateCheck
    data class Done(val status: UpdateStatus) : UpdateCheck
}

class AboutViewModel(
    private val updates: UpdateChecker,
    private val installer: UpdateInstallController,
) : ViewModel() {
    private val _check = MutableStateFlow<UpdateCheck>(UpdateCheck.Idle)
    val check: StateFlow<UpdateCheck> = _check.asStateFlow()

    val installState: StateFlow<UpdateInstallState> = installer.state

    fun checkForUpdates() {
        if (_check.value == UpdateCheck.Running) return
        _check.value = UpdateCheck.Running
        viewModelScope.launch { _check.value = UpdateCheck.Done(updates.check()) }
    }

    fun startUpdate(available: UpdateStatus.Available) = installer.start(available)

    fun cancelDownload() = installer.cancelDownload()

    fun installDownloaded() = installer.install()

    fun grantInstallPermission() = installer.openInstallPermissionSettings()

    fun retryUpdate() = installer.retry()

    fun onResume() = installer.onResume()
}
