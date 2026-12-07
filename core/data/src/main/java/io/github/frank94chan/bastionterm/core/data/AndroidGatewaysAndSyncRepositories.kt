package io.github.frank94chan.bastionterm.core.data

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.common.di.KnownHostsFile
import io.github.frank94chan.bastionterm.core.common.di.MonotonicClock
import io.github.frank94chan.bastionterm.core.designsystem.font.TerminalFontRepository
import io.github.frank94chan.bastionterm.core.domain.model.DecryptedVaultPackage
import io.github.frank94chan.bastionterm.core.domain.model.IncomingImportPayload
import io.github.frank94chan.bastionterm.core.domain.model.ParsedPrivateKeyInfo
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CryptoKeyGateway
import io.github.frank94chan.bastionterm.core.domain.repository.KnownHostsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.domain.repository.VaultSyncRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.EvaluateAppLockNeedUseCase
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.FontOption
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportResult
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.KnownHostEntry
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.model.VaultImportResolution
import io.github.frank94chan.bastionterm.core.network.ssh.KnownHostsManager
import io.github.frank94chan.bastionterm.core.security.crypto.KeyGeneratorHelper
import io.github.frank94chan.bastionterm.feature.sync.ShareDispatcher
import io.github.frank94chan.bastionterm.feature.sync.VaultSyncManager
import io.github.frank94chan.bastionterm.feature.sync.importer.SecureCrtXmlParser
import io.github.frank94chan.bastionterm.feature.sync.importer.SessionImportManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidCryptoKeyGateway @Inject constructor() : CryptoKeyGateway {
    override fun generateKeyPair(
        alias: String,
        keyType: KeyType,
        keySizeBits: Int,
        passphrase: String?
    ): KeyPair {
        return KeyGeneratorHelper.generateKeyPair(
            alias = alias,
            keyType = keyType,
            keySizeBits = keySizeBits,
            passphrase = passphrase
        )
    }

    override fun parsePrivateKey(
        privateKeyText: String,
        passphrase: String?,
        comment: String
    ): ParsedPrivateKeyInfo {
        val parsed = KeyGeneratorHelper.parsePrivateKey(
            privateKeyText = privateKeyText,
            passphrase = passphrase,
            comment = comment
        )
        return ParsedPrivateKeyInfo(
            publicKeyOpenSsh = parsed.publicKeyOpenSsh,
            fingerprintSha256 = parsed.fingerprintSha256,
            keyType = parsed.keyType
        )
    }
}

@Singleton
class AndroidKnownHostsRepository @Inject constructor(
    @KnownHostsFile private val knownHostsFile: File
) : KnownHostsRepository {

    private val _entriesFlow = MutableStateFlow(KnownHostsManager.listEntries(knownHostsFile))
    override val entriesFlow: StateFlow<List<KnownHostEntry>> = _entriesFlow.asStateFlow()

    override fun refresh() {
        _entriesFlow.value = KnownHostsManager.listEntries(knownHostsFile)
    }

    override fun removeEntry(host: String, type: String): Boolean {
        val removed = KnownHostsManager.removeEntry(knownHostsFile, host, type)
        refresh()
        return removed
    }
}

@Singleton
class AndroidTerminalFontGateway @Inject constructor(
    @ApplicationContext private val context: Context
) : TerminalFontGateway {
    override fun getAvailableFonts(): List<FontOption> {
        return TerminalFontRepository.getAvailableFonts(context).map {
            FontOption(name = it.name, isCustom = it.isCustom, filePath = it.filePath)
        }
    }

    override fun importCustomFont(uriString: String, customName: String): FontOption {
        val item = TerminalFontRepository.importCustomFont(context, uriString.toUri(), customName)
        return FontOption(name = item.name, isCustom = item.isCustom, filePath = item.filePath)
    }

    override fun deleteCustomFont(fontName: String): Boolean {
        return TerminalFontRepository.deleteCustomFont(context, fontName)
    }

    override fun inferDisplayName(uriString: String): String {
        return TerminalFontRepository.inferDisplayName(context, uriString.toUri())
    }
}

@Singleton
class AndroidVaultSyncRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val coordinator: EncryptedDatabaseCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : VaultSyncRepository {

    companion object {
        private const val MAX_IMPORT_VAULT_BYTES = 64 * 1024 * 1024
    }

    override suspend fun previewVaultExport(
        selection: VaultExportSelection,
        highlightRules: List<HighlightRule>,
        appSettings: AppSettings?
    ): VaultExportPlan = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        VaultSyncManager(db).buildExportPlan(
            selection = selection,
            highlightRules = highlightRules,
            appSettings = appSettings
        )
    }

    override suspend fun exportVaultBytes(
        masterPassword: CharArray,
        highlightRules: List<HighlightRule>,
        selection: VaultExportSelection,
        appSettings: AppSettings?
    ): ByteArray = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        VaultSyncManager(db).exportVaultWithMasterPassword(
            masterPassword = masterPassword,
            highlightRules = highlightRules,
            selection = selection,
            appSettings = appSettings
        )
    }

    override suspend fun packVaultPayload(
        payload: ExportVaultPayload,
        masterPassword: CharArray
    ): ByteArray = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        VaultSyncManager(db).packExportPayload(
            payload = payload,
            masterPassword = masterPassword
        )
    }

    override fun shareVaultBytes(vaultBytes: ByteArray, fileName: String) {
        ShareDispatcher.shareEncryptedVault(context, vaultBytes, fileName)
    }

    override suspend fun writeBytesToUri(uriString: String, bytes: ByteArray) = withContext(ioDispatcher) {
        val uri = uriString.toUri()
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(bytes)
        } ?: throw IllegalStateException("无法打开目标写入流")
    }

    override suspend fun inspectIncomingUri(uriString: String): IncomingImportPayload = withContext(ioDispatcher) {
        val uri = uriString.toUri()
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取所选文件")
        val bytes = inputStream.use { readBoundedBytes(it, MAX_IMPORT_VAULT_BYTES) }
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("所选文件内容为空")
        }

        val isBastionVault = bytes.size >= 4 &&
            bytes[0] == 0x42.toByte() &&
            bytes[1] == 0x54.toByte() &&
            bytes[2] == 0x56.toByte() &&
            bytes[3] == 0x54.toByte()

        if (isBastionVault) {
            val fileName = resolveDisplayName(uri) ?: "backup.btvault"
            return@withContext IncomingImportPayload.EncryptedVault(
                fileName = fileName,
                rawBytes = bytes
            )
        }

        require(bytes.size <= SecureCrtXmlParser.MAX_XML_SIZE) {
            "XML 导入文件超过 10MB 体积安全上限"
        }
        val parsed = SecureCrtXmlParser().parse(ByteArrayInputStream(bytes))
        if (parsed.isEmpty()) {
            throw IllegalArgumentException("未在所选文件中解析到有效配置 (仅支持 .btvault 或兼容 XML 会话文件)")
        }
        IncomingImportPayload.SecureCrtXml(parsed)
    }

    override suspend fun decryptAndPreviewVault(
        fileName: String,
        vaultBytes: ByteArray,
        masterPassword: CharArray,
        existingHighlightRules: List<HighlightRule>,
        canUseBiometricOrDeviceCredential: Boolean,
        availableFontNames: Set<String>
    ): DecryptedVaultPackage = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        val (payload, preview) = VaultSyncManager(db).inspectEncryptedVault(
            fileName = fileName,
            vaultBytes = vaultBytes,
            masterPassword = masterPassword,
            existingHighlightRules = existingHighlightRules,
            canUseBiometricOrDeviceCredential = canUseBiometricOrDeviceCredential,
            availableFontNames = availableFontNames
        )
        DecryptedVaultPackage(payload = payload, preview = preview)
    }

    override suspend fun commitVaultImport(
        payload: ExportVaultPayload,
        strategy: ImportConflictStrategy,
        existingHighlightRules: List<HighlightRule>
    ): VaultImportResolution = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        VaultSyncManager(db).importPreparedVault(
            payload = payload,
            strategy = strategy,
            existingHighlightRules = existingHighlightRules
        )
    }

    override suspend fun importSecureCrtSessions(
        items: List<ImportedSessionItem>,
        strategy: ImportConflictStrategy
    ): ImportResult = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        SessionImportManager(db).importSessions(items, strategy)
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val output = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            require(total <= maxBytes) { "导入文件超出最大体积上限 (${maxBytes / (1024 * 1024)} MB)" }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}

@Singleton
class AndroidAppLockRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val evaluateAppLockNeedUseCase: EvaluateAppLockNeedUseCase,
    private val monotonicClock: MonotonicClock
) : AppLockRepository {

    companion object {
        internal const val SAF_SUPPRESS_MAX_WINDOW_MS = 30_000L
        internal const val SAF_POST_PICK_GRACE_MS = 2_000L
    }

    private val _isLocked = MutableStateFlow(settingsRepository.getSettings().biometricLockEnabled)
    override val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    @Volatile
    private var lastBackgroundElapsedMs: Long = 0L

    @Volatile
    private var suppressUntilElapsedMs: Long = 0L

    override fun isBiometricOrDeviceCredentialAvailable(): Boolean {
        return try {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    override fun evaluateAndSyncOnPolicyChange(enabled: Boolean) {
        if (!enabled) {
            _isLocked.value = false
            lastBackgroundElapsedMs = 0L
            suppressUntilElapsedMs = 0L
        }
    }

    override fun onAppBackgrounded(nowElapsedRealtimeMs: Long) {
        if (settingsRepository.getSettings().biometricLockEnabled) {
            lastBackgroundElapsedMs = nowElapsedRealtimeMs
        }
    }

    override fun onAppForegrounded(nowElapsedRealtimeMs: Long) {
        val suppressDeadline = suppressUntilElapsedMs
        suppressUntilElapsedMs = 0L

        val settings = settingsRepository.getSettings()
        if (!settings.biometricLockEnabled) {
            _isLocked.value = false
            return
        }
        if (_isLocked.value) return

        // Only allow SAF / chooser roundtrip exemption within a bounded short time window.
        val backgroundDurationMs = if (lastBackgroundElapsedMs > 0L) {
            (nowElapsedRealtimeMs - lastBackgroundElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        if (suppressDeadline > 0L &&
            nowElapsedRealtimeMs <= suppressDeadline &&
            backgroundDurationMs <= SAF_SUPPRESS_MAX_WINDOW_MS
        ) {
            lastBackgroundElapsedMs = 0L
            return
        }

        val shouldLock = evaluateAppLockNeedUseCase(
            biometricLockEnabled = settings.biometricLockEnabled,
            biometricTimeoutSeconds = settings.biometricTimeoutSeconds,
            lastBackgroundEpochMs = lastBackgroundElapsedMs,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs
        )
        if (shouldLock) {
            _isLocked.value = true
        }
    }

    override fun markUnlocked(nowElapsedRealtimeMs: Long) {
        lastBackgroundElapsedMs = 0L
        suppressUntilElapsedMs = 0L
        _isLocked.value = false
    }

    override fun lockNow() {
        if (settingsRepository.getSettings().biometricLockEnabled) {
            _isLocked.value = true
        }
    }

    override fun setSuppressNextBackgroundLock(suppress: Boolean) {
        val now = monotonicClock.elapsedRealtimeMs()
        if (suppress) {
            suppressUntilElapsedMs = now + SAF_SUPPRESS_MAX_WINDOW_MS
        } else if (suppressUntilElapsedMs > 0L) {
            // Keep a brief grace period so onActivityResult firing before ProcessLifecycleOwner.onStart doesn't lock.
            suppressUntilElapsedMs = minOf(suppressUntilElapsedMs, now + SAF_POST_PICK_GRACE_MS)
        }
    }
}
