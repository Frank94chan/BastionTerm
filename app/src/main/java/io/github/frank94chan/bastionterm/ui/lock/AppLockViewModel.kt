package io.github.frank94chan.bastionterm.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.common.di.MonotonicClock
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AppLockUiState(
    val isLocked: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val canAuthenticate: Boolean = false,
    val timeoutSeconds: Int = 30,
    val errorMessage: String? = null
)

@HiltViewModel
class AppLockViewModel @Inject constructor(
    private val appLockRepository: AppLockRepository,
    private val settingsRepository: SettingsRepository,
    private val monotonicClock: MonotonicClock
) : ViewModel() {

    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _canAuthenticate = MutableStateFlow(appLockRepository.isBiometricOrDeviceCredentialAvailable())

    val uiState: StateFlow<AppLockUiState> = combine(
        appLockRepository.isLocked,
        settingsRepository.settingsFlow,
        _canAuthenticate,
        _errorMessage
    ) { isLocked, settings, canAuth, err ->
        AppLockUiState(
            isLocked = isLocked,
            biometricLockEnabled = settings.biometricLockEnabled,
            canAuthenticate = canAuth,
            timeoutSeconds = settings.biometricTimeoutSeconds,
            errorMessage = if (isLocked) err else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppLockUiState(
            isLocked = appLockRepository.isLocked.value,
            biometricLockEnabled = settingsRepository.getSettings().biometricLockEnabled,
            canAuthenticate = _canAuthenticate.value,
            timeoutSeconds = settingsRepository.getSettings().biometricTimeoutSeconds
        )
    )

    fun refreshAvailability() {
        _canAuthenticate.value = appLockRepository.isBiometricOrDeviceCredentialAvailable()
    }

    fun onAuthenticationSucceeded() {
        appLockRepository.markUnlocked(monotonicClock.elapsedRealtimeMs())
        _errorMessage.value = null
    }

    fun onAuthenticationError(message: String) {
        _errorMessage.value = message
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun disableLockWhenHardwareRemoved() {
        if (!appLockRepository.isBiometricOrDeviceCredentialAvailable()) {
            appLockRepository.evaluateAndSyncOnPolicyChange(false)
            val current = settingsRepository.getSettings()
            settingsRepository.saveSettings(
                current.copy(
                    biometricLockEnabled = false,
                    biometricProtectSecrets = false
                )
            )
            _errorMessage.value = null
        }
    }
}
