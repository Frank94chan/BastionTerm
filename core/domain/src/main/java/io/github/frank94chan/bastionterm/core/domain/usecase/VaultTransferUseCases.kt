package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.DecryptedVaultPackage
import io.github.frank94chan.bastionterm.core.domain.model.IncomingImportPayload
import io.github.frank94chan.bastionterm.core.domain.model.VaultImportSummary
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.domain.repository.VaultSyncRepository
import io.github.frank94chan.bastionterm.core.model.AppSettingsTransferSanitizer
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportResult
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import javax.inject.Inject

class ExportEncryptedVaultUseCase @Inject constructor(
    private val vaultSyncRepository: VaultSyncRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend fun previewExport(selection: VaultExportSelection): VaultExportPlan {
        val appSettings = if (selection.includeAppSettings) settingsRepository.getSettings() else null
        return vaultSyncRepository.previewVaultExport(
            selection = selection,
            highlightRules = settingsRepository.getHighlightRules(),
            appSettings = appSettings
        )
    }

    suspend fun exportBytes(
        masterPassword: CharArray,
        selection: VaultExportSelection = VaultExportSelection()
    ): ByteArray {
        val appSettings = if (selection.includeAppSettings) settingsRepository.getSettings() else null
        return vaultSyncRepository.exportVaultBytes(
            masterPassword = masterPassword,
            highlightRules = settingsRepository.getHighlightRules(),
            selection = selection,
            appSettings = appSettings
        )
    }

    suspend fun packPreparedPayload(
        payload: ExportVaultPayload,
        masterPassword: CharArray
    ): ByteArray {
        return vaultSyncRepository.packVaultPayload(
            payload = payload,
            masterPassword = masterPassword
        )
    }

    fun shareBytes(vaultBytes: ByteArray, fileName: String) {
        vaultSyncRepository.shareVaultBytes(vaultBytes, fileName)
    }

    suspend fun saveToUri(uriString: String, vaultBytes: ByteArray) {
        vaultSyncRepository.writeBytesToUri(uriString, vaultBytes)
    }
}

class ImportVaultOrXmlUseCase @Inject constructor(
    private val vaultSyncRepository: VaultSyncRepository,
    private val settingsRepository: SettingsRepository,
    private val terminalFontGateway: TerminalFontGateway,
    private val appLockRepository: AppLockRepository
) {
    suspend fun inspectUri(uriString: String): IncomingImportPayload {
        return vaultSyncRepository.inspectIncomingUri(uriString)
    }

    suspend fun decryptAndPreviewVault(
        fileName: String,
        vaultBytes: ByteArray,
        masterPassword: CharArray
    ): DecryptedVaultPackage {
        val availableFonts = terminalFontGateway.getAvailableFonts().mapTo(HashSet()) { it.name }
        return vaultSyncRepository.decryptAndPreviewVault(
            fileName = fileName,
            vaultBytes = vaultBytes,
            masterPassword = masterPassword,
            existingHighlightRules = settingsRepository.getHighlightRules(),
            canUseBiometricOrDeviceCredential = appLockRepository.isBiometricOrDeviceCredentialAvailable(),
            availableFontNames = availableFonts
        )
    }

    suspend fun commitVaultImport(
        payload: ExportVaultPayload,
        strategy: ImportConflictStrategy,
        applyAppSettings: Boolean
    ): VaultImportSummary {
        val existingRules = settingsRepository.getHighlightRules()
        val resolution = vaultSyncRepository.commitVaultImport(
            payload = payload,
            strategy = strategy,
            existingHighlightRules = existingRules
        )
        if (resolution.addedHighlightRulesCount > 0 || resolution.overwrittenHighlightRulesCount > 0) {
            settingsRepository.saveHighlightRules(resolution.mergedHighlightRules)
        }

        var appliedSettings = false
        var fellBackBiometrics = false
        var fellBackFontFrom: String? = null
        val importedSettings = payload.appSettings
        if (applyAppSettings && importedSettings != null) {
            val availableFonts = terminalFontGateway.getAvailableFonts().mapTo(HashSet()) { it.name }
            val sanitized = AppSettingsTransferSanitizer.sanitizeForDevice(
                imported = importedSettings,
                canUseBiometricOrDeviceCredential = appLockRepository.isBiometricOrDeviceCredentialAvailable(),
                availableFontNames = availableFonts
            )
            settingsRepository.saveSettings(sanitized.settings)
            appLockRepository.evaluateAndSyncOnPolicyChange(sanitized.settings.biometricLockEnabled)
            appliedSettings = true
            fellBackBiometrics = sanitized.fellBackBiometrics
            fellBackFontFrom = sanitized.fellBackFontFrom
        }

        return VaultImportSummary(
            strategy = strategy,
            addedHostsCount = resolution.addedHostsCount,
            overwrittenHostsCount = resolution.overwrittenHostsCount,
            skippedHostsCount = resolution.skippedHostsCount,
            addedGroupsCount = resolution.addedGroupsCount,
            overwrittenGroupsCount = resolution.overwrittenGroupsCount,
            addedIdentitiesCount = resolution.addedIdentitiesCount,
            overwrittenIdentitiesCount = resolution.overwrittenIdentitiesCount,
            addedKeyPairsCount = resolution.addedKeyPairsCount,
            overwrittenKeyPairsCount = resolution.overwrittenKeyPairsCount,
            addedSnippetsCount = resolution.addedSnippetsCount,
            addedPortForwardsCount = resolution.addedPortForwardsCount,
            addedHighlightRulesCount = resolution.addedHighlightRulesCount,
            overwrittenHighlightRulesCount = resolution.overwrittenHighlightRulesCount,
            appliedAppSettings = appliedSettings,
            fellBackBiometrics = fellBackBiometrics,
            fellBackFontFrom = fellBackFontFrom
        )
    }

    suspend fun importSecureCrt(
        items: List<ImportedSessionItem>,
        strategy: ImportConflictStrategy
    ): ImportResult {
        return vaultSyncRepository.importSecureCrtSessions(items, strategy)
    }
}
