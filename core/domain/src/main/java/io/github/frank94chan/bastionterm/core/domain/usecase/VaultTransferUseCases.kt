package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.IncomingImportPayload
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.VaultSyncRepository
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportResult
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import javax.inject.Inject

class ExportEncryptedVaultUseCase @Inject constructor(
    private val vaultSyncRepository: VaultSyncRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend fun exportBytes(masterPassword: CharArray): ByteArray {
        return vaultSyncRepository.exportVaultBytes(
            masterPassword = masterPassword,
            highlightRules = settingsRepository.getHighlightRules()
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
    private val settingsRepository: SettingsRepository
) {
    suspend fun inspectUri(uriString: String): IncomingImportPayload {
        return vaultSyncRepository.inspectIncomingUri(uriString)
    }

    suspend fun decryptAndRestoreVault(
        vaultBytes: ByteArray,
        masterPassword: CharArray
    ): ExportVaultPayload {
        val payload = vaultSyncRepository.decryptAndImportVault(vaultBytes, masterPassword)
        if (payload.highlightRules.isNotEmpty()) {
            val currentRules = settingsRepository.getHighlightRules().toMutableList()
            val existingPatterns = currentRules.mapTo(HashSet()) { it.pattern to it.groupName }
            var added = false
            for (rule in payload.highlightRules) {
                if ((rule.pattern to rule.groupName) !in existingPatterns) {
                    currentRules.add(rule)
                    added = true
                }
            }
            if (added) {
                settingsRepository.saveHighlightRules(currentRules)
            }
        }
        return payload
    }

    suspend fun importSecureCrt(
        items: List<ImportedSessionItem>,
        strategy: ImportConflictStrategy
    ): ImportResult {
        return vaultSyncRepository.importSecureCrtSessions(items, strategy)
    }
}
