package io.github.frank94chan.bastionterm.feature.hosts

import app.cash.turbine.test
import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import io.github.frank94chan.bastionterm.core.domain.model.DecryptedVaultPackage
import io.github.frank94chan.bastionterm.core.domain.model.IncomingImportPayload
import io.github.frank94chan.bastionterm.core.domain.model.ParsedPrivateKeyInfo
import io.github.frank94chan.bastionterm.core.domain.repository.ActiveSerialHandle
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CryptoKeyGateway
import io.github.frank94chan.bastionterm.core.domain.repository.GroupRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.KnownHostsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SerialPortGateway
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.domain.repository.VaultSyncRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.BatchUpdateHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteIdentityUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteKeyPairUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DuplicateHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ExportEncryptedVaultUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.GenerateOrImportKeyPairUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ImportVaultOrXmlUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ManageFolderUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.MoveHostsToFolderUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ObserveHostsOverviewUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.RemoveKnownHostUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ResolveConnectionRequestUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveHostUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveIdentityUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveSnippetUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ValidateAndSavePortForwardRuleUseCase
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.FontOption
import io.github.frank94chan.bastionterm.core.model.ForwardType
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
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.model.VaultImportPreview
import io.github.frank94chan.bastionterm.core.model.VaultImportResolution
import io.github.frank94chan.bastionterm.core.model.VaultImportResolver
import io.github.frank94chan.bastionterm.core.model.AppSettingsTransferSanitizer
import io.github.frank94chan.bastionterm.core.model.LocalVaultSnapshot
import io.github.frank94chan.bastionterm.feature.hosts.ui.AddOrEditHostViewModel
import io.github.frank94chan.bastionterm.feature.hosts.ui.CredentialsManagementViewModel
import io.github.frank94chan.bastionterm.feature.hosts.ui.ExportTargetAction
import io.github.frank94chan.bastionterm.feature.hosts.ui.HostListViewModel
import io.github.frank94chan.bastionterm.feature.hosts.ui.flattenGroupsHierarchically
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HostsPhase3ViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeHostRepo(initial: List<Host> = emptyList()) : HostRepository {
        val state = MutableStateFlow(initial)
        override fun observeAllHosts(): Flow<List<Host>> = state
        override suspend fun getHostById(id: String): Host? = state.value.find { it.id == id }
        override suspend fun getAllHostsOnce(): List<Host> = state.value
        override suspend fun upsertHost(host: Host) {
            state.value = state.value.filterNot { it.id == host.id } + host
        }
        override suspend fun updateHosts(hosts: List<Host>) {
            val map = hosts.associateBy { it.id }
            state.value = state.value.map { map[it.id] ?: it }
        }
        override suspend fun deleteHost(host: Host) {
            state.value = state.value.filterNot { it.id == host.id }
        }
        override suspend fun deleteHosts(hosts: List<Host>) {
            val ids = hosts.map { it.id }.toSet()
            state.value = state.value.filterNot { it.id in ids }
        }
    }

    private class FakeGroupRepo(initial: List<HostGroup> = emptyList()) : GroupRepository {
        val state = MutableStateFlow(initial)
        override fun observeAllGroups(): Flow<List<HostGroup>> = state
        override suspend fun upsertGroup(group: HostGroup) {
            state.value = state.value.filterNot { it.id == group.id } + group
        }
        override suspend fun updateGroups(groups: List<HostGroup>) {
            val map = groups.associateBy { it.id }
            state.value = state.value.map { map[it.id] ?: it }
        }
        override suspend fun deleteGroupWithCleanup(groupId: String, childGroups: List<HostGroup>, childHosts: List<Host>) {
            state.value = state.value.filterNot { it.id == groupId }
        }
    }

    private class FakeCredentialRepo(
        initialIdentities: List<Identity> = emptyList(),
        initialKeys: List<KeyPair> = emptyList()
    ) : CredentialRepository {
        val identities = MutableStateFlow(initialIdentities)
        val keys = MutableStateFlow(initialKeys)
        override fun observeAllIdentities(): Flow<List<Identity>> = identities
        override fun observeAllKeyPairs(): Flow<List<KeyPair>> = keys
        override suspend fun getIdentityById(id: String) = identities.value.find { it.id == id }
        override suspend fun getKeyPairById(id: String) = keys.value.find { it.id == id }
        override suspend fun getAllIdentitiesOnce() = identities.value
        override suspend fun getAllKeyPairsOnce() = keys.value
        override suspend fun upsertIdentity(identity: Identity) {
            identities.value = identities.value.filterNot { it.id == identity.id } + identity
        }
        override suspend fun deleteIdentity(identity: Identity) {
            identities.value = identities.value.filterNot { it.id == identity.id }
        }
        override suspend fun upsertKeyPair(keyPair: KeyPair) {
            keys.value = keys.value.filterNot { it.id == keyPair.id } + keyPair
        }
        override suspend fun deleteKeyPair(keyPair: KeyPair) {
            keys.value = keys.value.filterNot { it.id == keyPair.id }
        }
    }

    private class FakePortForwardRepo(initial: List<PortForwardRule> = emptyList()) : PortForwardRepository {
        val state = MutableStateFlow(initial)
        override fun observeAllRules(): Flow<List<PortForwardRule>> = state
        override fun observeRulesForHost(hostId: String) = state.map { it.filter { r -> r.hostId == hostId } }
        override suspend fun getRulesForHostOnce(hostId: String) = state.value.filter { it.hostId == hostId }
        override suspend fun upsertRule(rule: PortForwardRule) {
            state.value = state.value.filterNot { it.id == rule.id } + rule
        }
        override suspend fun replaceRulesForHost(hostId: String, rules: List<PortForwardRule>) {
            state.value = state.value.filterNot { it.hostId == hostId } + rules
        }
        override suspend fun deleteRule(rule: PortForwardRule) {
            state.value = state.value.filterNot { it.id == rule.id }
        }
    }

    private class FakeSnippetRepo : SnippetRepository {
        val state = MutableStateFlow<List<Snippet>>(emptyList())
        override fun observeAllSnippets(): Flow<List<Snippet>> = state
        override suspend fun getSnippetById(id: String): Snippet? = state.value.find { it.id == id }
        override suspend fun upsertSnippet(snippet: Snippet) {
            state.value = state.value.filterNot { it.id == snippet.id } + snippet
        }
        override suspend fun deleteSnippet(snippet: Snippet) {
            state.value = state.value.filterNot { it.id == snippet.id }
        }
    }

    private class FakeSettingsRepo(initial: AppSettings = AppSettings()) : SettingsRepository {
        private val _settings = MutableStateFlow(initial)
        override val settingsFlow: StateFlow<AppSettings> = _settings.asStateFlow()
        private val _rules = MutableStateFlow<List<HighlightRule>>(emptyList())
        override val highlightRulesFlow: StateFlow<List<HighlightRule>> = _rules.asStateFlow()
        override fun getSettings() = _settings.value
        override fun saveSettings(settings: AppSettings) { _settings.value = settings }
        override fun resetExtraKeysToDefault() {}
        override fun getHighlightRules() = _rules.value
        override fun saveHighlightRules(rules: List<HighlightRule>) { _rules.value = rules }
    }

    private class FakeAppLockRepo(
        private val biometricAvailable: Boolean = true
    ) : AppLockRepository {
        private val _locked = MutableStateFlow(false)
        override val isLocked: StateFlow<Boolean> = _locked.asStateFlow()
        var suppressed = false
        var lastSyncedPolicy: Boolean? = null
        override fun isBiometricOrDeviceCredentialAvailable() = biometricAvailable
        override fun evaluateAndSyncOnPolicyChange(enabled: Boolean) {
            lastSyncedPolicy = enabled
        }
        override fun onAppBackgrounded(nowElapsedRealtimeMs: Long) {}
        override fun onAppForegrounded(nowElapsedRealtimeMs: Long) {}
        override fun markUnlocked(nowElapsedRealtimeMs: Long) { _locked.value = false }
        override fun lockNow() { _locked.value = true }
        override fun setSuppressNextBackgroundLock(suppress: Boolean) { suppressed = suppress }
    }

    private class FakeVaultSyncRepo(
        private val previewPlanProvider: ((VaultExportSelection) -> VaultExportPlan)? = null,
        private val incomingUriProvider: ((String) -> IncomingImportPayload)? = null,
        private val decryptedPayloadProvider: ((String, ByteArray, CharArray) -> ExportVaultPayload)? = null,
        private val localSnapshot: LocalVaultSnapshot = LocalVaultSnapshot()
    ) : VaultSyncRepository {
        var packedPayloadCount = 0
        var lastSharedFileName: String? = null
        var lastSelectionRequested: VaultExportSelection? = null
        var lastExportedAppSettings: AppSettings? = null
        var lastCommittedStrategy: ImportConflictStrategy? = null
        var lastCommittedPayload: ExportVaultPayload? = null

        override suspend fun previewVaultExport(
            selection: VaultExportSelection,
            highlightRules: List<HighlightRule>,
            appSettings: AppSettings?
        ): VaultExportPlan {
            lastSelectionRequested = selection
            lastExportedAppSettings = appSettings
            return previewPlanProvider?.invoke(selection) ?: VaultExportPlan(
                selection = selection,
                payload = ExportVaultPayload(
                    exportedAt = 1L,
                    hosts = listOf(Host(id = "h-sub", label = "SubHost", hostname = "10.0.1.5")),
                    appSettings = appSettings
                ),
                selectedGroupNames = listOf("Team"),
                primaryHostCount = 1
            )
        }

        override suspend fun exportVaultBytes(
            masterPassword: CharArray,
            highlightRules: List<HighlightRule>,
            selection: VaultExportSelection,
            appSettings: AppSettings?
        ): ByteArray {
            lastSelectionRequested = selection
            lastExportedAppSettings = appSettings
            return byteArrayOf(0x42, 0x54, 0x56, 0x54)
        }

        override suspend fun packVaultPayload(
            payload: ExportVaultPayload,
            masterPassword: CharArray
        ): ByteArray {
            packedPayloadCount++
            return byteArrayOf(0x42, 0x54, 0x56, 0x54)
        }

        override fun shareVaultBytes(vaultBytes: ByteArray, fileName: String) {
            lastSharedFileName = fileName
        }
        override suspend fun writeBytesToUri(uriString: String, bytes: ByteArray) {}
        override suspend fun inspectIncomingUri(uriString: String): IncomingImportPayload =
            incomingUriProvider?.invoke(uriString) ?: IncomingImportPayload.SecureCrtXml(emptyList())

        override suspend fun decryptAndPreviewVault(
            fileName: String,
            vaultBytes: ByteArray,
            masterPassword: CharArray,
            existingHighlightRules: List<HighlightRule>,
            canUseBiometricOrDeviceCredential: Boolean,
            availableFontNames: Set<String>
        ): DecryptedVaultPackage {
            val payload = decryptedPayloadProvider?.invoke(fileName, vaultBytes, masterPassword)
                ?: ExportVaultPayload(exportedAt = 1L)
            val preview = VaultImportResolver.preview(
                fileName = fileName,
                payload = payload,
                local = localSnapshot,
                canUseBiometricOrDeviceCredential = canUseBiometricOrDeviceCredential,
                availableFontNames = availableFontNames
            )
            return DecryptedVaultPackage(payload = payload, preview = preview)
        }

        override suspend fun commitVaultImport(
            payload: ExportVaultPayload,
            strategy: ImportConflictStrategy,
            existingHighlightRules: List<HighlightRule>
        ): VaultImportResolution {
            lastCommittedStrategy = strategy
            lastCommittedPayload = payload
            return VaultImportResolver.resolve(
                payload = payload,
                local = localSnapshot,
                existingHighlightRules = existingHighlightRules,
                strategy = strategy
            )
        }

        override suspend fun importSecureCrtSessions(items: List<ImportedSessionItem>, strategy: ImportConflictStrategy) =
            ImportResult(0, 0, 0, 0)
    }

    private class FakeFontGateway : TerminalFontGateway {
        override fun getAvailableFonts() = listOf(FontOption("系统等宽 (JetBrains Mono/Sans Mono)"))
        override fun importCustomFont(uriString: String, customName: String) = FontOption(customName, true, "/tmp/$customName.ttf")
        override fun deleteCustomFont(fontName: String) = false
        override fun inferDisplayName(uriString: String) = "Custom"
    }

    private class FakeKnownHostsRepo(initial: List<KnownHostEntry> = emptyList()) : KnownHostsRepository {
        private val _entries = MutableStateFlow(initial)
        override val entriesFlow: StateFlow<List<KnownHostEntry>> = _entries.asStateFlow()
        override fun refresh() {}
        override fun removeEntry(host: String, type: String): Boolean {
            val before = _entries.value.size
            _entries.value = _entries.value.filterNot { it.host == host && it.type == type }
            return _entries.value.size != before
        }
    }

    private class FakeCryptoKeyGateway : CryptoKeyGateway {
        override fun generateKeyPair(alias: String, keyType: KeyType, keySizeBits: Int, passphrase: String?) =
            KeyPair("kp-gen", alias, keyType, "PRIV", "PUB", "SHA256:gen", passphrase)
        override fun parsePrivateKey(privateKeyText: String, passphrase: String?, comment: String) =
            ParsedPrivateKeyInfo("PUB", "SHA256:imp", KeyType.ED25519)
    }

    private class FakeSerialPortGateway(
        private val devices: List<UsbSerialDeviceDescriptor> = emptyList()
    ) : SerialPortGateway {
        private val _devices = MutableStateFlow(devices)
        override val attachedDevicesFlow: StateFlow<List<UsbSerialDeviceDescriptor>> = _devices.asStateFlow()
        var lastRequestedDeviceId: Int? = null

        override fun refreshDevices(): List<UsbSerialDeviceDescriptor> {
            _devices.value = devices
            return devices
        }

        override suspend fun requestPermission(deviceId: Int): Boolean {
            lastRequestedDeviceId = deviceId
            return true
        }

        override suspend fun openConnection(
            descriptor: UsbSerialDeviceDescriptor,
            config: SerialConfig,
            onBytesReceived: (ByteArray, Int) -> Unit,
            onIoError: (Throwable) -> Unit
        ): ActiveSerialHandle = object : ActiveSerialHandle {
            override fun write(data: ByteArray) {}
            override fun setDtrRts(dtr: Boolean, rts: Boolean) {}
            override fun close() {}
        }
    }

    @Test
    fun `hostListViewModel prompts empty password then remembers and emits Ready event`() = runTest {
        val host = Host(id = "h1", label = "DB", hostname = "10.0.0.10", identityId = "i1")
        val ident = Identity(id = "i1", title = "DB", username = "admin", authType = AuthType.PASSWORD, plainPassword = "")
        val hostRepo = FakeHostRepo(listOf(host))
        val groupRepo = FakeGroupRepo()
        val credRepo = FakeCredentialRepo(listOf(ident))
        val pfRepo = FakePortForwardRepo()
        val snipRepo = FakeSnippetRepo()
        val appLock = FakeAppLockRepo()
        val settingsRepo = FakeSettingsRepo()
        val vaultRepo = FakeVaultSyncRepo()

        val resolveUseCase = ResolveConnectionRequestUseCase(hostRepo, credRepo, pfRepo)
        val vm = HostListViewModel(
            observeHostsOverviewUseCase = ObserveHostsOverviewUseCase(hostRepo, groupRepo, credRepo, snipRepo, pfRepo),
            resolveConnectionRequestUseCase = resolveUseCase,
            batchUpdateHostsUseCase = BatchUpdateHostsUseCase(hostRepo),
            deleteHostsUseCase = DeleteHostsUseCase(hostRepo),
            moveHostsToFolderUseCase = MoveHostsToFolderUseCase(hostRepo),
            duplicateHostsUseCase = DuplicateHostsUseCase(hostRepo),
            manageFolderUseCase = ManageFolderUseCase(groupRepo),
            saveSnippetUseCase = SaveSnippetUseCase(snipRepo),
            exportEncryptedVaultUseCase = ExportEncryptedVaultUseCase(vaultRepo, settingsRepo),
            importVaultOrXmlUseCase = ImportVaultOrXmlUseCase(vaultRepo, settingsRepo, FakeFontGateway(), appLock),
            settingsRepository = settingsRepo,
            appLockRepository = appLock
        )

        vm.connectEvents.test {
            vm.requestConnect(host)
            assertNotNull(vm.uiState.value.pendingPasswordConnection)

            vm.submitPromptPassword("secret-123", rememberPassword = true)
            val ready = awaitItem()
            assertEquals("secret-123", ready.identity.plainPassword)
            assertEquals("secret-123", credRepo.getIdentityById("i1")?.plainPassword)
            assertNull(vm.uiState.value.pendingPasswordConnection)
            cancelAndIgnoreRemainingEvents()
        }

        vm.exportVaultForSave("master") {}
        assertTrue(appLock.suppressed)
        vm.completeExportToUri(null)
        assertFalse(appLock.suppressed)
    }

    @Test
    fun `addOrEditHostViewModel validates port forwards, detects jump loop, and saves atomically`() = runTest {
        val h1 = Host(id = "h1", label = "One", hostname = "10.0.0.1", jumpHostId = "h2")
        val h2 = Host(id = "h2", label = "Two", hostname = "10.0.0.2")
        val hostRepo = FakeHostRepo(listOf(h1, h2))
        val credRepo = FakeCredentialRepo()
        val pfRepo = FakePortForwardRepo()
        val vm = AddOrEditHostViewModel(
            portForwardRepository = pfRepo,
            validateAndSavePortForwardRuleUseCase = ValidateAndSavePortForwardRuleUseCase(pfRepo),
            saveHostUseCase = SaveHostUseCase(hostRepo, credRepo, pfRepo),
            saveSnippetUseCase = SaveSnippetUseCase(FakeSnippetRepo()),
            terminalFontGateway = FakeFontGateway(),
            serialPortGateway = FakeSerialPortGateway()
        )

        vm.loadForHost("h2", isEditingExisting = true)
        val err = vm.upsertDraftPortForward(
            PortForwardRule(id = "bad", hostId = "h2", name = "", forwardType = ForwardType.LOCAL, bindPort = 8080, targetHost = "127.0.0.1", targetPort = 80)
        )
        assertNotNull(err)

        val ok = vm.upsertDraftPortForward(
            PortForwardRule(id = "good", hostId = "h2", name = "Socks", forwardType = ForwardType.DYNAMIC_SOCKS5, bindAddress = "0.0.0.0", bindPort = 0, targetPort = 0, autoStart = true)
        )
        assertNull(ok)
        assertEquals("127.0.0.1", vm.uiState.value.draftPortForwards.first().bindAddress)

        // Saving h2 -> h1 (cycle) must populate errorMessage instead of persisting
        var saved = false
        val id2 = Identity(id = "id2", title = "Two", username = "root", authType = AuthType.PASSWORD)
        vm.saveHostConfiguration(h2.copy(jumpHostId = "h1"), id2, listOf(h1, h2)) { saved = true }
        assertFalse(saved)
        assertNotNull(vm.uiState.value.errorMessage)

        // Saving valid h2 persists host + forwards
        vm.saveHostConfiguration(h2.copy(jumpHostId = null), id2, listOf(h1, h2)) { saved = true }
        assertTrue(saved)
        assertEquals(1, pfRepo.getRulesForHostOnce("h2").size)
    }

    @Test
    fun `credentialsManagementViewModel exposes biometric secret policy and clears reveals`() = runTest {
        val known = KnownHostEntry("[10.0.0.5]:22", "ssh-ed25519", "SHA256:xyz", "AAAA")
        val credRepo = FakeCredentialRepo()
        val khRepo = FakeKnownHostsRepo(listOf(known))
        val settingsRepo = FakeSettingsRepo(AppSettings(biometricProtectSecrets = true))
        val vm = CredentialsManagementViewModel(
            credentialRepository = credRepo,
            hostRepository = FakeHostRepo(),
            knownHostsRepository = khRepo,
            settingsRepository = settingsRepo,
            saveIdentityUseCase = SaveIdentityUseCase(credRepo),
            deleteIdentityUseCase = DeleteIdentityUseCase(credRepo),
            generateOrImportKeyPairUseCase = GenerateOrImportKeyPairUseCase(credRepo, FakeCryptoKeyGateway()),
            deleteKeyPairUseCase = DeleteKeyPairUseCase(credRepo),
            removeKnownHostUseCase = RemoveKnownHostUseCase(khRepo)
        )

        assertTrue(vm.biometricProtectSecrets.value)
        vm.setIdentityPasswordVisible("id-1", true)
        vm.setPrivateKeyVisible("kp-1", true)
        assertTrue("id-1" in vm.revealedIdentityIds.value)
        assertTrue("kp-1" in vm.revealedPrivateKeyIds.value)

        vm.clearSensitiveReveals()
        assertTrue(vm.revealedIdentityIds.value.isEmpty())
        assertTrue(vm.revealedPrivateKeyIds.value.isEmpty())

        vm.removeKnownHost("[10.0.0.5]:22", "ssh-ed25519")
        assertTrue(vm.knownHostEntries.value.isEmpty())
    }

    @Test
    fun `addOrEditHostViewModel refreshes USB serial devices and saves serial host cleanly`() = runTest {
        val cp210x = UsbSerialDeviceDescriptor(
            deviceId = 42,
            vendorId = 0x10C4,
            productId = 0xEA60,
            portIndex = 0,
            driverName = "Cp21xxSerialDriver",
            productName = "CP2102 USB to UART",
            serialNumber = "SER-001",
            hasPermission = false
        )
        val serialGateway = FakeSerialPortGateway(listOf(cp210x))
        val hostRepo = FakeHostRepo()
        val pfRepo = FakePortForwardRepo()
        val vm = AddOrEditHostViewModel(
            portForwardRepository = pfRepo,
            validateAndSavePortForwardRuleUseCase = ValidateAndSavePortForwardRuleUseCase(pfRepo),
            saveHostUseCase = SaveHostUseCase(hostRepo, FakeCredentialRepo(), pfRepo),
            saveSnippetUseCase = SaveSnippetUseCase(FakeSnippetRepo()),
            terminalFontGateway = FakeFontGateway(),
            serialPortGateway = serialGateway
        )

        vm.refreshUsbDevices()
        assertEquals(1, vm.usbSerialDevices.value.size)
        assertEquals("Cp21xxSerialDriver", vm.usbSerialDevices.value.first().driverName)

        vm.requestUsbPermission(42)
        assertEquals(42, serialGateway.lastRequestedDeviceId)

        var savedOk = false
        val serialHost = Host(
            id = "h-serial-1",
            label = "Router Console",
            hostname = "",
            port = 0,
            protocol = ConnectionProtocol.SERIAL,
            serialConfig = SerialConfig(baudRate = 115200, preferredVendorId = 0x10C4, preferredProductId = 0xEA60)
        )
        vm.saveHostConfiguration(serialHost, null, emptyList()) { savedOk = true }
        assertTrue(savedOk)
        assertEquals(ConnectionProtocol.SERIAL, hostRepo.getHostById("h-serial-1")?.protocol)
    }

    private fun createHostListVm(
        hosts: List<Host>,
        identities: List<Identity>
    ): Pair<HostListViewModel, FakeCredentialRepo> {
        val hostRepo = FakeHostRepo(hosts)
        val groupRepo = FakeGroupRepo()
        val credRepo = FakeCredentialRepo(identities)
        val pfRepo = FakePortForwardRepo()
        val snipRepo = FakeSnippetRepo()
        val appLock = FakeAppLockRepo()
        val settingsRepo = FakeSettingsRepo()
        val vaultRepo = FakeVaultSyncRepo()
        val resolveUseCase = ResolveConnectionRequestUseCase(hostRepo, credRepo, pfRepo)
        val vm = HostListViewModel(
            observeHostsOverviewUseCase = ObserveHostsOverviewUseCase(hostRepo, groupRepo, credRepo, snipRepo, pfRepo),
            resolveConnectionRequestUseCase = resolveUseCase,
            batchUpdateHostsUseCase = BatchUpdateHostsUseCase(hostRepo),
            deleteHostsUseCase = DeleteHostsUseCase(hostRepo),
            moveHostsToFolderUseCase = MoveHostsToFolderUseCase(hostRepo),
            duplicateHostsUseCase = DuplicateHostsUseCase(hostRepo),
            manageFolderUseCase = ManageFolderUseCase(groupRepo),
            saveSnippetUseCase = SaveSnippetUseCase(snipRepo),
            exportEncryptedVaultUseCase = ExportEncryptedVaultUseCase(vaultRepo, settingsRepo),
            importVaultOrXmlUseCase = ImportVaultOrXmlUseCase(vaultRepo, settingsRepo, FakeFontGateway(), appLock),
            settingsRepository = settingsRepo,
            appLockRepository = appLock
        )
        return vm to credRepo
    }

    @Test
    fun `requestBatchConnect emits ready list in order and clears multiSelect when all credentials ready`() = runTest {
        val h1 = Host(id = "h1", label = "Web-1", hostname = "10.0.0.1", identityId = "i1")
        val h2 = Host(id = "h2", label = "Web-2", hostname = "10.0.0.2", identityId = "i2")
        val i1 = Identity(id = "i1", title = "I1", username = "root", authType = AuthType.PASSWORD, plainPassword = "p1")
        val i2 = Identity(id = "i2", title = "I2", username = "root", authType = AuthType.PASSWORD, plainPassword = "p2")
        val (vm, _) = createHostListVm(listOf(h1, h2), listOf(i1, i2))

        vm.setMultiSelectMode(true)
        vm.toggleSelectAll(listOf("h1", "h2"))

        vm.batchConnectEvents.test {
            vm.requestBatchConnect(listOf(h1, h2))
            val batch = awaitItem()
            assertEquals(listOf("h1", "h2"), batch.map { it.host.id })
            assertFalse(vm.uiState.value.isMultiSelectMode)
            assertTrue(vm.uiState.value.selectedHostIds.isEmpty())
            assertNull(vm.uiState.value.batchPasswordProgress)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `requestBatchConnect prompts missing passwords sequentially and supports skip or shared remember`() = runTest {
        val h1 = Host(id = "h1", label = "ReadyHost", hostname = "10.0.0.1", identityId = "i1")
        val h2 = Host(id = "h2", label = "SkipHost", hostname = "10.0.0.2", identityId = "i2")
        val h3 = Host(id = "h3", label = "SharedA", hostname = "10.0.0.3", identityId = "i3")
        val h4 = Host(id = "h4", label = "SharedB", hostname = "10.0.0.4", identityId = "i3")

        val i1 = Identity(id = "i1", title = "I1", username = "root", authType = AuthType.PASSWORD, plainPassword = "p1")
        val i2 = Identity(id = "i2", title = "I2", username = "root", authType = AuthType.PASSWORD, plainPassword = "")
        val i3 = Identity(id = "i3", title = "Shared", username = "ops", authType = AuthType.PASSWORD, plainPassword = "")
        val (vm, credRepo) = createHostListVm(listOf(h1, h2, h3, h4), listOf(i1, i2, i3))

        vm.setMultiSelectMode(true)
        vm.toggleSelectAll(listOf("h1", "h2", "h3", "h4"))

        vm.batchConnectEvents.test {
            vm.requestBatchConnect(listOf(h1, h2, h3, h4))

            // 应首先弹出 h2 (总计 3 台缺密码)
            assertEquals("h2", vm.uiState.value.pendingPasswordConnection?.host?.id)
            assertEquals(1, vm.uiState.value.batchPasswordProgress?.currentIndex)
            assertEquals(3, vm.uiState.value.batchPasswordProgress?.totalPrompts)
            expectNoEvents()

            // 跳过 h2 -> 推进到 h3
            vm.skipCurrentBatchPasswordPrompt()
            assertEquals("h3", vm.uiState.value.pendingPasswordConnection?.host?.id)
            assertEquals(2, vm.uiState.value.batchPasswordProgress?.currentIndex)
            expectNoEvents()

            // 为 h3 输入并记住密码 -> h4 共用 i3 应自动就绪，不再重复弹窗，直接汇合打开 [h1, h3, h4]
            vm.submitPromptPassword("ops-pass", rememberPassword = true)
            assertEquals("ops-pass", credRepo.getIdentityById("i3")?.plainPassword)
            val batch = awaitItem()
            assertEquals(listOf("h1", "h3", "h4"), batch.map { it.host.id })
            assertEquals("ops-pass", batch[1].identity.plainPassword)
            assertEquals("ops-pass", batch[2].identity.plainPassword)
            assertNull(vm.uiState.value.pendingPasswordConnection)
            assertNull(vm.uiState.value.batchPasswordProgress)
            assertFalse(vm.uiState.value.isMultiSelectMode)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `requestBatchConnect dismissPasswordPrompt cancels entire batch and keeps selection`() = runTest {
        val h1 = Host(id = "h1", label = "NoPass1", hostname = "10.0.0.1", identityId = "i1")
        val h2 = Host(id = "h2", label = "Ready2", hostname = "10.0.0.2", identityId = "i2")
        val i1 = Identity(id = "i1", title = "I1", username = "root", authType = AuthType.PASSWORD, plainPassword = "")
        val i2 = Identity(id = "i2", title = "I2", username = "root", authType = AuthType.PASSWORD, plainPassword = "p2")
        val (vm, _) = createHostListVm(listOf(h1, h2), listOf(i1, i2))

        vm.setMultiSelectMode(true)
        vm.toggleSelectAll(listOf("h1", "h2"))

        vm.batchConnectEvents.test {
            vm.requestBatchConnect(listOf(h1, h2))
            assertNotNull(vm.uiState.value.pendingPasswordConnection)

            vm.dismissPasswordPrompt()
            assertNull(vm.uiState.value.pendingPasswordConnection)
            assertNull(vm.uiState.value.batchPasswordProgress)
            assertTrue(vm.uiState.value.isMultiSelectMode)
            assertEquals(setOf("h1", "h2"), vm.uiState.value.selectedHostIds)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hostListViewModel subset export preview flow validates selection, previews, packs and saves or shares`() = runTest {
        val hostRepo = FakeHostRepo()
        val groupRepo = FakeGroupRepo()
        val credRepo = FakeCredentialRepo()
        val pfRepo = FakePortForwardRepo()
        val snipRepo = FakeSnippetRepo()
        val appLock = FakeAppLockRepo()
        val settingsRepo = FakeSettingsRepo()
        val vaultRepo = FakeVaultSyncRepo()
        val vm = HostListViewModel(
            observeHostsOverviewUseCase = ObserveHostsOverviewUseCase(hostRepo, groupRepo, credRepo, snipRepo, pfRepo),
            resolveConnectionRequestUseCase = ResolveConnectionRequestUseCase(hostRepo, credRepo, pfRepo),
            batchUpdateHostsUseCase = BatchUpdateHostsUseCase(hostRepo),
            deleteHostsUseCase = DeleteHostsUseCase(hostRepo),
            moveHostsToFolderUseCase = MoveHostsToFolderUseCase(hostRepo),
            duplicateHostsUseCase = DuplicateHostsUseCase(hostRepo),
            manageFolderUseCase = ManageFolderUseCase(groupRepo),
            saveSnippetUseCase = SaveSnippetUseCase(snipRepo),
            exportEncryptedVaultUseCase = ExportEncryptedVaultUseCase(vaultRepo, settingsRepo),
            importVaultOrXmlUseCase = ImportVaultOrXmlUseCase(vaultRepo, settingsRepo, FakeFontGateway(), appLock),
            settingsRepository = settingsRepo,
            appLockRepository = appLock
        )

        // 空子集应拦截并提示
        vm.toastMessages.test {
            vm.requestSubsetExportPreview(VaultExportSelection(exportAll = false), ExportTargetAction.SAVE_TO_FILE)
            assertNull(vm.uiState.value.pendingExportPreview)
            assertTrue(awaitItem().contains("分组"))
            cancelAndIgnoreRemainingEvents()
        }

        // 有效子集 -> 生成预览 -> 取消 -> 再生成 -> 确认保存
        val sel = VaultExportSelection(exportAll = false, selectedGroupIds = setOf("g-team"))
        vm.requestSubsetExportPreview(sel, ExportTargetAction.SAVE_TO_FILE)
        assertNotNull(vm.uiState.value.pendingExportPreview)
        assertEquals(ExportTargetAction.SAVE_TO_FILE, vm.uiState.value.pendingExportPreview?.targetAction)

        vm.dismissExportPreview()
        assertNull(vm.uiState.value.pendingExportPreview)

        vm.requestSubsetExportPreview(sel, ExportTargetAction.SAVE_TO_FILE)
        var readyForSaveCalled = false
        vm.confirmPreparedExport(
            masterPassword = "team-password",
            onReadyForSave = { readyForSaveCalled = true },
            onShareDone = {}
        )
        assertTrue(readyForSaveCalled)
        assertEquals(1, vaultRepo.packedPayloadCount)
        assertTrue(vm.uiState.value.pendingExportDocument?.suggestedFileName?.startsWith("bastionterm_subset_") == true)
        assertTrue(appLock.suppressed)
        vm.completeExportToUri(null)
        assertFalse(appLock.suppressed)

        // 分享路径
        vm.requestSubsetExportPreview(sel, ExportTargetAction.SHARE)
        var shareDoneCalled = false
        vm.confirmPreparedExport(
            masterPassword = "team-password",
            onReadyForSave = {},
            onShareDone = { shareDoneCalled = true }
        )
        assertTrue(shareDoneCalled)
        assertEquals(2, vaultRepo.packedPayloadCount)
        assertTrue(vaultRepo.lastSharedFileName?.startsWith("bastionterm_subset_") == true)
    }

    @Test
    fun `flattenGroupsHierarchically orders parent before children and survives cycles`() {
        val rootTeam = HostGroup(id = "g-team", name = "Team", parentId = null)
        val subProd = HostGroup(id = "g-prod", name = "Prod", parentId = "g-team")
        val subBeta = HostGroup(id = "g-beta", name = "Alpha", parentId = "g-team")
        val cycA = HostGroup(id = "g-a", name = "CycA", parentId = "g-b")
        val cycB = HostGroup(id = "g-b", name = "CycB", parentId = "g-a")

        val nodes = flattenGroupsHierarchically(listOf(subProd, subBeta, rootTeam, cycA, cycB))
        assertEquals(listOf("g-team", "g-beta", "g-prod", "g-a", "g-b"), nodes.map { it.group.id })
        assertEquals(listOf(0, 1, 1, 0, 1), nodes.map { it.depth })
    }

    @Test
    fun `hostListViewModel exports optional appSettings per VaultExportSelection toggle`() = runTest {
        val hostRepo = FakeHostRepo()
        val groupRepo = FakeGroupRepo()
        val credRepo = FakeCredentialRepo()
        val pfRepo = FakePortForwardRepo()
        val snipRepo = FakeSnippetRepo()
        val appLock = FakeAppLockRepo()
        val customSettings = AppSettings(defaultFontSizeSp = 19)
        val settingsRepo = FakeSettingsRepo(customSettings)
        val vaultRepo = FakeVaultSyncRepo()
        val vm = HostListViewModel(
            observeHostsOverviewUseCase = ObserveHostsOverviewUseCase(hostRepo, groupRepo, credRepo, snipRepo, pfRepo),
            resolveConnectionRequestUseCase = ResolveConnectionRequestUseCase(hostRepo, credRepo, pfRepo),
            batchUpdateHostsUseCase = BatchUpdateHostsUseCase(hostRepo),
            deleteHostsUseCase = DeleteHostsUseCase(hostRepo),
            moveHostsToFolderUseCase = MoveHostsToFolderUseCase(hostRepo),
            duplicateHostsUseCase = DuplicateHostsUseCase(hostRepo),
            manageFolderUseCase = ManageFolderUseCase(groupRepo),
            saveSnippetUseCase = SaveSnippetUseCase(snipRepo),
            exportEncryptedVaultUseCase = ExportEncryptedVaultUseCase(vaultRepo, settingsRepo),
            importVaultOrXmlUseCase = ImportVaultOrXmlUseCase(vaultRepo, settingsRepo, FakeFontGateway(), appLock),
            settingsRepository = settingsRepo,
            appLockRepository = appLock
        )

        // 默认全量导出携带 AppSettings
        vm.exportVaultForSave("pwd", VaultExportSelection(exportAll = true, includeAppSettings = true)) {}
        assertEquals(customSettings, vaultRepo.lastExportedAppSettings)
        vm.completeExportToUri(null)

        // 全量关闭开关时不附带 AppSettings
        vm.exportVaultForSave("pwd", VaultExportSelection(exportAll = true, includeAppSettings = false)) {}
        assertNull(vaultRepo.lastExportedAppSettings)
        vm.completeExportToUri(null)

        // 子集手动勾选时附带 AppSettings
        vm.requestSubsetExportPreview(
            VaultExportSelection(exportAll = false, selectedGroupIds = setOf("g-team"), includeAppSettings = true),
            ExportTargetAction.SHARE
        )
        assertEquals(customSettings, vm.uiState.value.pendingExportPreview?.plan?.payload?.appSettings)
    }

    @Test
    fun `hostListViewModel two-step vault import previews conflicts, applies strategy, and sanitizes settings`() = runTest {
        val hostRepo = FakeHostRepo()
        val groupRepo = FakeGroupRepo()
        val credRepo = FakeCredentialRepo()
        val pfRepo = FakePortForwardRepo()
        val snipRepo = FakeSnippetRepo()
        val appLock = FakeAppLockRepo(biometricAvailable = false)
        val settingsRepo = FakeSettingsRepo(AppSettings(defaultFontSizeSp = 13))

        val incomingPayload = ExportVaultPayload(
            exportedAt = 999L,
            hosts = listOf(Host(id = "h-1", label = "Prod-Web", hostname = "10.0.0.10")),
            highlightRules = listOf(HighlightRule(id = "hr-1", name = "Err", pattern = "ERR")),
            appSettings = AppSettings(
                defaultFont = "CustomOfficeMono",
                defaultFontSizeSp = 18,
                biometricLockEnabled = true,
                biometricProtectSecrets = true
            )
        )
        val vaultRepo = FakeVaultSyncRepo(
            incomingUriProvider = { IncomingImportPayload.EncryptedVault("team.btvault", byteArrayOf(1, 2, 3, 4)) },
            decryptedPayloadProvider = { _, _, chars ->
                if (!chars.contentEquals("right-pass".toCharArray())) {
                    throw IllegalStateException("Bad password")
                }
                incomingPayload
            },
            localSnapshot = LocalVaultSnapshot(
                hostIds = setOf("h-1"),
                usedHostLabels = setOf("prod-web")
            )
        )
        val vm = HostListViewModel(
            observeHostsOverviewUseCase = ObserveHostsOverviewUseCase(hostRepo, groupRepo, credRepo, snipRepo, pfRepo),
            resolveConnectionRequestUseCase = ResolveConnectionRequestUseCase(hostRepo, credRepo, pfRepo),
            batchUpdateHostsUseCase = BatchUpdateHostsUseCase(hostRepo),
            deleteHostsUseCase = DeleteHostsUseCase(hostRepo),
            moveHostsToFolderUseCase = MoveHostsToFolderUseCase(hostRepo),
            duplicateHostsUseCase = DuplicateHostsUseCase(hostRepo),
            manageFolderUseCase = ManageFolderUseCase(groupRepo),
            saveSnippetUseCase = SaveSnippetUseCase(snipRepo),
            exportEncryptedVaultUseCase = ExportEncryptedVaultUseCase(vaultRepo, settingsRepo),
            importVaultOrXmlUseCase = ImportVaultOrXmlUseCase(vaultRepo, settingsRepo, FakeFontGateway(), appLock),
            settingsRepository = settingsRepo,
            appLockRepository = appLock
        )

        vm.inspectIncomingUri("content://vault/team.btvault")
        assertNotNull(vm.uiState.value.pendingImportVault)

        // 错密码保留密码弹窗并提示错误
        vm.confirmImportVault("wrong-pass")
        assertNotNull(vm.uiState.value.pendingImportVault)
        assertNotNull(vm.uiState.value.importVaultErrorMessage)
        assertNull(vm.uiState.value.pendingVaultImportPreview)

        // 正确密码后弹出预览并揭示兼容适配提示，且不暴露敏感载体到 UIState
        vm.confirmImportVault("right-pass")
        assertNull(vm.uiState.value.pendingImportVault)
        val preview = vm.uiState.value.pendingVaultImportPreview
        assertNotNull(preview)
        assertEquals(1, preview?.conflictingHostCount)
        assertTrue(preview?.appSettingsSummary?.fellBackBiometrics == true)
        assertEquals("CustomOfficeMono", preview?.appSettingsSummary?.fellBackFontFrom)

        // 取消预览再重新解密并提交 KEEP_BOTH + 应用设置
        vm.dismissImportVaultPreview()
        assertNull(vm.uiState.value.pendingVaultImportPreview)

        vm.inspectIncomingUri("content://vault/team.btvault")
        vm.confirmImportVault("right-pass")
        vm.toastMessages.test {
            vm.confirmCommitVaultImport(ImportConflictStrategy.KEEP_BOTH, applyAppSettings = true)
            assertNull(vm.uiState.value.pendingVaultImportPreview)
            assertEquals(ImportConflictStrategy.KEEP_BOTH, vaultRepo.lastCommittedStrategy)
            val savedSettings = settingsRepo.getSettings()
            assertEquals(18, savedSettings.defaultFontSizeSp)
            assertEquals(TerminalFontDefaults.SYSTEM_MONOSPACE, savedSettings.defaultFont)
            assertFalse(savedSettings.biometricLockEnabled)
            assertFalse(savedSettings.biometricProtectSecrets)
            assertEquals(false, appLock.lastSyncedPolicy)
            assertEquals(listOf("hr-1"), settingsRepo.getHighlightRules().map { it.id })
            val toast = awaitItem()
            assertTrue(toast.contains("已应用全局偏好设置"))
            assertTrue(toast.contains("已关闭应用锁"))
            cancelAndIgnoreRemainingEvents()
        }
    }
}
