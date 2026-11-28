package io.github.frank94chan.bastionterm.core.domain.repository

import io.github.frank94chan.bastionterm.core.domain.model.DatabaseSessionState
import io.github.frank94chan.bastionterm.core.domain.model.DecryptedVaultPackage
import io.github.frank94chan.bastionterm.core.domain.model.IncomingImportPayload
import io.github.frank94chan.bastionterm.core.domain.model.ParsedPrivateKeyInfo
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.FontOption
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportResult
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.KnownHostEntry
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.model.VaultImportResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface DatabaseStateRepository {
    val state: StateFlow<DatabaseSessionState>
    suspend fun initializeIfNeeded()
    suspend fun retryUnlock()
    suspend fun quarantineAndReset(resetMasterKey: Boolean)
}

interface HostRepository {
    fun observeAllHosts(): Flow<List<Host>>
    suspend fun getHostById(id: String): Host?
    suspend fun getAllHostsOnce(): List<Host>
    suspend fun upsertHost(host: Host)
    suspend fun updateHosts(hosts: List<Host>)
    suspend fun deleteHost(host: Host)
    suspend fun deleteHosts(hosts: List<Host>)
}

interface GroupRepository {
    fun observeAllGroups(): Flow<List<HostGroup>>
    suspend fun upsertGroup(group: HostGroup)
    suspend fun updateGroups(groups: List<HostGroup>)
    suspend fun deleteGroupWithCleanup(groupId: String, childGroups: List<HostGroup>, childHosts: List<Host>)
}

interface CredentialRepository {
    fun observeAllIdentities(): Flow<List<Identity>>
    fun observeAllKeyPairs(): Flow<List<KeyPair>>
    suspend fun getIdentityById(id: String): Identity?
    suspend fun getKeyPairById(id: String): KeyPair?
    suspend fun getAllIdentitiesOnce(): List<Identity>
    suspend fun getAllKeyPairsOnce(): List<KeyPair>
    suspend fun upsertIdentity(identity: Identity)
    suspend fun deleteIdentity(identity: Identity)
    suspend fun upsertKeyPair(keyPair: KeyPair)
    suspend fun deleteKeyPair(keyPair: KeyPair)
}

interface PortForwardRepository {
    fun observeAllRules(): Flow<List<PortForwardRule>>
    fun observeRulesForHost(hostId: String): Flow<List<PortForwardRule>>
    suspend fun getRulesForHostOnce(hostId: String): List<PortForwardRule>
    suspend fun upsertRule(rule: PortForwardRule)
    suspend fun replaceRulesForHost(hostId: String, rules: List<PortForwardRule>)
    suspend fun deleteRule(rule: PortForwardRule)
}

interface SnippetRepository {
    fun observeAllSnippets(): Flow<List<Snippet>>
    suspend fun getSnippetById(id: String): Snippet?
    suspend fun upsertSnippet(snippet: Snippet)
    suspend fun deleteSnippet(snippet: Snippet)
}

interface SettingsRepository {
    val settingsFlow: StateFlow<AppSettings>
    val highlightRulesFlow: StateFlow<List<HighlightRule>>
    fun getSettings(): AppSettings
    fun saveSettings(settings: AppSettings)
    fun resetExtraKeysToDefault()
    fun getHighlightRules(): List<HighlightRule>
    fun saveHighlightRules(rules: List<HighlightRule>)
}

interface KnownHostsRepository {
    val entriesFlow: StateFlow<List<KnownHostEntry>>
    fun refresh()
    fun removeEntry(host: String, type: String): Boolean
}

interface CryptoKeyGateway {
    fun generateKeyPair(
        alias: String,
        keyType: KeyType,
        keySizeBits: Int = 4096,
        passphrase: String? = null
    ): KeyPair

    fun parsePrivateKey(
        privateKeyText: String,
        passphrase: String? = null,
        comment: String = "imported"
    ): ParsedPrivateKeyInfo
}

interface TerminalFontGateway {
    fun getAvailableFonts(): List<FontOption>
    fun importCustomFont(uriString: String, customName: String): FontOption
    fun deleteCustomFont(fontName: String): Boolean
    fun inferDisplayName(uriString: String): String
}

interface VaultSyncRepository {
    suspend fun previewVaultExport(
        selection: VaultExportSelection,
        highlightRules: List<HighlightRule>,
        appSettings: AppSettings? = null
    ): VaultExportPlan

    suspend fun exportVaultBytes(
        masterPassword: CharArray,
        highlightRules: List<HighlightRule>,
        selection: VaultExportSelection = VaultExportSelection(),
        appSettings: AppSettings? = null
    ): ByteArray

    suspend fun packVaultPayload(
        payload: ExportVaultPayload,
        masterPassword: CharArray
    ): ByteArray

    fun shareVaultBytes(vaultBytes: ByteArray, fileName: String)
    suspend fun writeBytesToUri(uriString: String, bytes: ByteArray)
    suspend fun inspectIncomingUri(uriString: String): IncomingImportPayload

    suspend fun decryptAndPreviewVault(
        fileName: String,
        vaultBytes: ByteArray,
        masterPassword: CharArray,
        existingHighlightRules: List<HighlightRule>,
        canUseBiometricOrDeviceCredential: Boolean,
        availableFontNames: Set<String>
    ): DecryptedVaultPackage

    suspend fun commitVaultImport(
        payload: ExportVaultPayload,
        strategy: ImportConflictStrategy,
        existingHighlightRules: List<HighlightRule>
    ): VaultImportResolution

    suspend fun importSecureCrtSessions(
        items: List<ImportedSessionItem>,
        strategy: ImportConflictStrategy
    ): ImportResult
}

interface AppLockRepository {
    val isLocked: StateFlow<Boolean>
    fun isBiometricOrDeviceCredentialAvailable(): Boolean
    fun evaluateAndSyncOnPolicyChange(enabled: Boolean)
    fun onAppBackgrounded(nowElapsedRealtimeMs: Long)
    fun onAppForegrounded(nowElapsedRealtimeMs: Long)
    fun markUnlocked(nowElapsedRealtimeMs: Long)
    fun lockNow()
    fun setSuppressNextBackgroundLock(suppress: Boolean)
}
