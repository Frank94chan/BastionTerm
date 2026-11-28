package io.github.frank94chan.bastionterm

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import io.github.frank94chan.bastionterm.core.domain.model.DatabaseSessionState
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.DatabaseStateRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.ResolveConnectionRequestUseCase
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import io.github.frank94chan.bastionterm.feature.terminal.model.ActiveHostKeyPrompt
import io.github.frank94chan.bastionterm.feature.terminal.model.ActiveSerialSelectionPrompt
import io.github.frank94chan.bastionterm.feature.terminal.model.HostKeyVerificationCoordinator
import io.github.frank94chan.bastionterm.feature.terminal.model.JumpHostConfig
import io.github.frank94chan.bastionterm.feature.terminal.model.SerialDeviceSelectionCoordinator
import io.github.frank94chan.bastionterm.feature.terminal.model.SessionRecoveryStore
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import io.github.frank94chan.bastionterm.feature.terminal.model.toJumpHostConfig
import io.github.frank94chan.bastionterm.service.TerminalSessionService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val databaseStateRepository: DatabaseStateRepository,
    private val hostRepository: HostRepository,
    private val credentialRepository: CredentialRepository,
    private val portForwardRepository: PortForwardRepository,
    private val settingsRepository: SettingsRepository,
    private val appLockRepository: AppLockRepository,
    private val resolveConnectionRequestUseCase: ResolveConnectionRequestUseCase,
    private val hostKeyVerificationCoordinator: HostKeyVerificationCoordinator,
    private val serialDeviceSelectionCoordinator: SerialDeviceSelectionCoordinator,
    val sessionManager: TerminalSessionManager
) : ViewModel() {

    val databaseState: StateFlow<DatabaseSessionState> = databaseStateRepository.state
    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
    val activeHostKeyPrompt: StateFlow<ActiveHostKeyPrompt?> = hostKeyVerificationCoordinator.pendingHostKeyPrompt
    val activeSerialSelectionPrompt: StateFlow<ActiveSerialSelectionPrompt?> = serialDeviceSelectionCoordinator.pendingPrompt

    private val _incomingUri = MutableStateFlow<String?>(null)
    val incomingUri: StateFlow<String?> = _incomingUri.asStateFlow()

    private val _isInTerminalView = MutableStateFlow(false)
    val isInTerminalView: StateFlow<Boolean> = _isInTerminalView.asStateFlow()

    private val _showGlobalExtraKeysSheet = MutableStateFlow(false)
    val showGlobalExtraKeysSheet: StateFlow<Boolean> = _showGlobalExtraKeysSheet.asStateFlow()

    private var hasAttemptedColdRecovery = false

    init {
        viewModelScope.launch {
            databaseStateRepository.initializeIfNeeded()
        }
    }

    fun setIncomingUri(uriString: String?) {
        _incomingUri.value = uriString
    }

    fun setInTerminalView(inTerminal: Boolean) {
        _isInTerminalView.value = inTerminal
    }

    fun returnFromTerminalToHostList() {
        sessionManager.closeActiveSessionIfError()
        _isInTerminalView.value = false
    }

    fun setShowGlobalExtraKeysSheet(show: Boolean) {
        _showGlobalExtraKeysSheet.value = show
    }

    fun retryDatabaseUnlock() {
        viewModelScope.launch {
            databaseStateRepository.retryUnlock()
        }
    }

    fun quarantineAndResetDatabase(resetMasterKey: Boolean) {
        viewModelScope.launch {
            databaseStateRepository.quarantineAndReset(resetMasterKey)
        }
    }

    fun respondToHostKeyPrompt(trust: Boolean) {
        hostKeyVerificationCoordinator.respond(trust)
    }

    fun respondToSerialSelection(device: UsbSerialDeviceDescriptor?) {
        serialDeviceSelectionCoordinator.select(device)
    }

    fun saveExtraKeys(row1: List<String>, row2: List<String>) {
        val current = settingsRepository.getSettings()
        val updated = current.copy(
            extraKeysRow1 = row1,
            extraKeysRow2 = row2
        )
        settingsRepository.saveSettings(updated)
        appLockRepository.evaluateAndSyncOnPolicyChange(updated.biometricLockEnabled)
    }

    fun closeAllSessionsAndStopService() {
        sessionManager.closeAllSessions()
        TerminalSessionService.stop(appContext)
    }

    fun restoreColdSnapshotsIfNeeded() {
        if (hasAttemptedColdRecovery || sessionManager.sessions.isNotEmpty()) return
        hasAttemptedColdRecovery = true
        viewModelScope.launch {
            val loaded = withContext(ioDispatcher) {
                val snapshots = SessionRecoveryStore.loadSnapshots(appContext)
                if (snapshots.isEmpty()) return@withContext null
                val hostsById = hostRepository.getAllHostsOnce().associateBy { it.id }
                val identitiesById = credentialRepository.getAllIdentitiesOnce().associateBy { it.id }
                val keyPairsById = credentialRepository.getAllKeyPairsOnce().associateBy { it.id }
                val forwardsByHostId = portForwardRepository.observeAllRules()
                    .first()
                    .filter { it.autoStart }
                    .groupBy { it.hostId }
                SnapshotBundle(
                    snapshots = snapshots,
                    hostsById = hostsById,
                    identitiesById = identitiesById,
                    keyPairsById = keyPairsById,
                    autoForwardsByHostId = forwardsByHostId
                )
            } ?: return@launch

            if (sessionManager.sessions.isEmpty()) {
                val count = sessionManager.restoreFromSnapshots(
                    snapshots = loaded.snapshots,
                    resolveHost = { id -> loaded.hostsById[id] },
                    resolveIdentity = { id -> id?.let { loaded.identitiesById[it] } },
                    resolveKeyPair = { id -> id?.let { loaded.keyPairsById[it] } },
                    resolveJumpHostConfig = { host ->
                        resolveJumpChainFromMaps(
                            targetHost = host,
                            hostsById = loaded.hostsById,
                            identitiesById = loaded.identitiesById,
                            keyPairsById = loaded.keyPairsById
                        )
                    },
                    resolveAutoForwards = { host -> loaded.autoForwardsByHostId[host.id].orEmpty() }
                )
                if (count > 0 && _incomingUri.value == null) {
                    _isInTerminalView.value = true
                }
            }
        }
    }

    fun connectResolved(resolution: ConnectionResolution.Ready) {
        connectResolvedBatch(listOf(resolution))
    }

    fun connectResolvedBatch(resolutions: List<ConnectionResolution.Ready>) {
        if (resolutions.isEmpty()) return
        sessionManager.openSessions(
            specs = resolutions.map { resolution ->
                TerminalSessionManager.SessionOpenSpec(
                    host = resolution.host,
                    identity = resolution.identity,
                    keyPair = resolution.keyPair,
                    jumpHostConfig = resolution.jumpHostSpec?.toJumpHostConfig(),
                    autoStartForwards = resolution.autoStartForwards
                )
            }
        )
        _isInTerminalView.value = true
    }

    private fun resolveJumpChainFromMaps(
        targetHost: Host,
        hostsById: Map<String, Host>,
        identitiesById: Map<String, Identity>,
        keyPairsById: Map<String, KeyPair>
    ): JumpHostConfig? {
        val visited = HashSet<String>().apply { add(targetHost.id) }
        val maxHops = 5

        fun resolveFromMap(hopId: String?, depth: Int): JumpHostConfig? {
            if (hopId.isNullOrBlank() || depth >= maxHops || !visited.add(hopId)) return null
            val hop = hostsById[hopId] ?: return null
            val identity = hop.identityId?.let { identitiesById[it] } ?: Identity(
                id = "jump-restored-${hop.id}",
                title = "${hop.label} 凭据",
                username = "root",
                authType = AuthType.PASSWORD
            )
            val keyPair = if (identity.authType == AuthType.KEY && !identity.keyId.isNullOrBlank()) {
                keyPairsById[identity.keyId]
            } else null
            return JumpHostConfig(
                host = hop,
                identity = identity,
                keyPair = keyPair,
                nextHop = resolveFromMap(hop.jumpHostId, depth + 1)
            )
        }

        return resolveFromMap(targetHost.jumpHostId, depth = 0)
    }

    private data class SnapshotBundle(
        val snapshots: List<SessionRecoveryStore.RecoverableSnapshot>,
        val hostsById: Map<String, Host>,
        val identitiesById: Map<String, Identity>,
        val keyPairsById: Map<String, KeyPair>,
        val autoForwardsByHostId: Map<String, List<PortForwardRule>>
    )
}
