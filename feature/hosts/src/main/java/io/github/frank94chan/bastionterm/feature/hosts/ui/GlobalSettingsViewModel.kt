package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.lifecycle.ViewModel
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.ExtraKeyDefaults
import io.github.frank94chan.bastionterm.core.model.FontOption
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class GlobalSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val terminalFontGateway: TerminalFontGateway,
    private val appLockRepository: AppLockRepository
) : ViewModel() {

    val settingsFlow: StateFlow<AppSettings> = settingsRepository.settingsFlow

    private val _availableFonts = MutableStateFlow(terminalFontGateway.getAvailableFonts())
    val availableFonts: StateFlow<List<FontOption>> = _availableFonts.asStateFlow()

    fun canUseBiometricOrDeviceCredential(): Boolean {
        return appLockRepository.isBiometricOrDeviceCredentialAvailable()
    }

    fun refreshFonts() {
        _availableFonts.value = terminalFontGateway.getAvailableFonts()
    }

    fun updateSettings(newSettings: AppSettings) {
        settingsRepository.saveSettings(newSettings)
        appLockRepository.evaluateAndSyncOnPolicyChange(newSettings.biometricLockEnabled)
    }

    fun resetExtraKeysToDefault() {
        val current = settingsRepository.getSettings()
        updateSettings(
            current.copy(
                extraKeysRow1 = ExtraKeyDefaults.defaultRow1,
                extraKeysRow2 = ExtraKeyDefaults.defaultRow2
            )
        )
    }

    fun prepareSafPicker() {
        appLockRepository.setSuppressNextBackgroundLock(true)
    }

    fun onSafPickerFinished() {
        appLockRepository.setSuppressNextBackgroundLock(false)
    }

    fun importCustomFont(uriString: String): Result<FontOption> {
        onSafPickerFinished()
        return runCatching {
            val name = terminalFontGateway.inferDisplayName(uriString)
            val imported = terminalFontGateway.importCustomFont(uriString, name)
            _availableFonts.value = terminalFontGateway.getAvailableFonts()
            val current = settingsRepository.getSettings()
            updateSettings(current.copy(defaultFont = imported.name))
            imported
        }
    }

    fun deleteCustomFont(fontName: String): Boolean {
        val deleted = terminalFontGateway.deleteCustomFont(fontName)
        if (deleted) {
            _availableFonts.value = terminalFontGateway.getAvailableFonts()
            val current = settingsRepository.getSettings()
            if (current.defaultFont == fontName) {
                updateSettings(current.copy(defaultFont = TerminalFontDefaults.SYSTEM_MONOSPACE))
            }
        }
        return deleted
    }
}
