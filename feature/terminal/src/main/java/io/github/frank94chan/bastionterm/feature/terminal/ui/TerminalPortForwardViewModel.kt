package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.ValidateAndSavePortForwardRuleUseCase
import io.github.frank94chan.bastionterm.core.model.ActiveTunnelState
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

data class TerminalPortForwardUiState(
    val sessionId: String = "",
    val hostId: String = "",
    val hostLabel: String = "",
    val isSessionConnected: Boolean = false,
    val savedRules: List<PortForwardRule> = emptyList(),
    val adHocRules: List<PortForwardRule> = emptyList(),
    val activeTunnels: Map<String, ActiveTunnelState> = emptyMap(),
    val errorMessage: String? = null
)

@HiltViewModel
class TerminalPortForwardViewModel @Inject constructor(
    private val sessionManager: TerminalSessionManager,
    private val portForwardRepository: PortForwardRepository,
    private val validateAndSaveRuleUseCase: ValidateAndSavePortForwardRuleUseCase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val _uiState = MutableStateFlow(TerminalPortForwardUiState())
    val uiState: StateFlow<TerminalPortForwardUiState> = _uiState.asStateFlow()

    private var savedRulesJob: Job? = null
    private var tunnelStatesJob: Job? = null

    fun bindSession(sessionId: String) {
        val session = findSession(sessionId) ?: return
        val connected = session.connectionState is SshConnectionState.Connected &&
            session.sshSession?.isConnected == true

        val changedSession = _uiState.value.sessionId != sessionId
        _uiState.update {
            it.copy(
                sessionId = sessionId,
                hostId = session.host.id,
                hostLabel = session.displayTitle,
                isSessionConnected = connected,
                activeTunnels = session.tunnelStatesFlow.value,
                errorMessage = if (!connected) "当前 SSH 会话未连接，暂时无法启停端口转发隧道" else null
            )
        }
        if (!changedSession && savedRulesJob != null) return

        savedRulesJob?.cancel()
        savedRulesJob = viewModelScope.launch {
            portForwardRepository.observeRulesForHost(session.host.id).collect { rules ->
                _uiState.update { it.copy(savedRules = rules) }
            }
        }

        tunnelStatesJob?.cancel()
        tunnelStatesJob = viewModelScope.launch {
            session.tunnelStatesFlow.collect { map ->
                _uiState.update { state ->
                    val adHoc = map.values
                        .map { it.rule }
                        .filter { tunnelRule -> state.savedRules.none { it.id == tunnelRule.id } }
                    state.copy(
                        activeTunnels = map,
                        adHocRules = adHoc
                    )
                }
            }
        }
    }

    fun startRule(rule: PortForwardRule) {
        val session = findSession(_uiState.value.sessionId) ?: return
        val controller = session.sshSession?.getOrCreatePortForwardingController()
        if (controller == null || session.connectionState !is SshConnectionState.Connected) {
            _uiState.update { it.copy(errorMessage = "SSH 会话未就绪，请连接后再启动端口转发") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            runCatching {
                withContext(ioDispatcher) {
                    controller.startForward(rule)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: err.message ?: "启动端口转发失败")
                }
            }
        }
    }

    fun stopRule(rule: PortForwardRule) {
        val session = findSession(_uiState.value.sessionId) ?: return
        val controller = session.sshSession?.getOrCreatePortForwardingController() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            withContext(ioDispatcher) {
                controller.stopForward(rule)
            }
        }
    }

    fun createAndStartRule(
        name: String,
        forwardType: ForwardType,
        bindAddress: String,
        bindPortText: String,
        targetHost: String,
        targetPortText: String,
        saveToHost: Boolean
    ): Boolean {
        val session = findSession(_uiState.value.sessionId) ?: return false
        val bindPort = bindPortText.trim().ifEmpty { "0" }.toIntOrNull()
        if (bindPort == null) {
            _uiState.update { it.copy(errorMessage = "监听端口必须为数字 (0~65535)") }
            return false
        }
        val targetPort = if (forwardType == ForwardType.DYNAMIC_SOCKS5) {
            0
        } else {
            val parsed = targetPortText.trim().toIntOrNull()
            if (parsed == null) {
                _uiState.update { it.copy(errorMessage = "目标端口必须为有效数字 (1~65535)") }
                return false
            }
            parsed
        }

        val draft = PortForwardRule(
            id = UUID.randomUUID().toString(),
            hostId = session.host.id,
            name = name.trim(),
            forwardType = forwardType,
            bindAddress = bindAddress.trim().ifEmpty { "127.0.0.1" },
            bindPort = bindPort,
            targetHost = targetHost.trim(),
            targetPort = targetPort,
            autoStart = false
        )

        val validated = try {
            validateAndSaveRuleUseCase.normalizeAndValidate(draft)
        } catch (t: IllegalArgumentException) {
            _uiState.update { it.copy(errorMessage = t.message ?: "端口转发参数无效") }
            return false
        }

        val controller = session.sshSession?.getOrCreatePortForwardingController()
        if (controller == null) {
            _uiState.update { it.copy(errorMessage = "SSH 会话未连接，无法立即启动隧道") }
            return false
        }

        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            runCatching {
                if (saveToHost) {
                    validateAndSaveRuleUseCase.saveValidated(validated)
                } else {
                    _uiState.update {
                        it.copy(adHocRules = (it.adHocRules + validated).distinctBy { r -> r.id })
                    }
                }
                withContext(ioDispatcher) {
                    controller.startForward(validated)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: err.message ?: "建立隧道失败")
                }
            }
        }
        return true
    }

    fun deleteSavedRule(rule: PortForwardRule) {
        val session = findSession(_uiState.value.sessionId)
        viewModelScope.launch {
            runCatching {
                session?.sshSession?.getOrCreatePortForwardingController()?.let { controller ->
                    withContext(ioDispatcher) {
                        controller.stopForward(rule)
                    }
                }
                validateAndSaveRuleUseCase.deleteRule(rule)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: err.message ?: "删除规则失败")
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun findSession(sessionId: String): TerminalSession? {
        return sessionManager.sessions.find { it.id == sessionId }
    }
}
