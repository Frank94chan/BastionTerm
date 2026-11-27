package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SerialPortGateway
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveHostUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveSnippetUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ValidateAndSavePortForwardRuleUseCase
import io.github.frank94chan.bastionterm.core.model.FontOption
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddOrEditHostUiState(
    val hostId: String = "",
    val draftPortForwards: List<PortForwardRule> = emptyList(),
    val availableFonts: List<FontOption> = emptyList(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class AddOrEditHostViewModel @Inject constructor(
    private val portForwardRepository: PortForwardRepository,
    private val validateAndSavePortForwardRuleUseCase: ValidateAndSavePortForwardRuleUseCase,
    private val saveHostUseCase: SaveHostUseCase,
    private val saveSnippetUseCase: SaveSnippetUseCase,
    private val terminalFontGateway: TerminalFontGateway,
    private val serialPortGateway: SerialPortGateway
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddOrEditHostUiState())
    val uiState: StateFlow<AddOrEditHostUiState> = _uiState.asStateFlow()

    val usbSerialDevices: StateFlow<List<UsbSerialDeviceDescriptor>> = serialPortGateway.attachedDevicesFlow

    fun refreshUsbDevices() {
        serialPortGateway.refreshDevices()
    }

    fun requestUsbPermission(deviceId: Int) {
        viewModelScope.launch {
            runCatching { serialPortGateway.requestPermission(deviceId) }
        }
    }

    fun loadForHost(hostId: String?, isEditingExisting: Boolean) {
        val fonts = terminalFontGateway.getAvailableFonts()
        val effectiveHostId = hostId ?: ""
        _uiState.update {
            it.copy(
                hostId = effectiveHostId,
                availableFonts = fonts,
                errorMessage = null
            )
        }
        if (isEditingExisting && effectiveHostId.isNotBlank()) {
            viewModelScope.launch {
                val rules = runCatching {
                    portForwardRepository.getRulesForHostOnce(effectiveHostId)
                }.getOrDefault(emptyList())
                _uiState.update { it.copy(draftPortForwards = rules) }
            }
        } else {
            _uiState.update { it.copy(draftPortForwards = emptyList()) }
        }
    }

    fun upsertDraftPortForward(rule: PortForwardRule): String? {
        return try {
            val validated = validateAndSavePortForwardRuleUseCase.normalizeAndValidate(rule)
            _uiState.update { state ->
                val idx = state.draftPortForwards.indexOfFirst { it.id == validated.id }
                val next = if (idx >= 0) {
                    state.draftPortForwards.toMutableList().apply { this[idx] = validated }
                } else {
                    state.draftPortForwards + validated
                }
                state.copy(draftPortForwards = next, errorMessage = null)
            }
            null
        } catch (t: IllegalArgumentException) {
            t.message ?: "端口转发参数无效"
        }
    }

    fun removeDraftPortForward(ruleId: String) {
        _uiState.update { state ->
            state.copy(draftPortForwards = state.draftPortForwards.filterNot { it.id == ruleId })
        }
    }

    fun toggleDraftAutoStart(ruleId: String, autoStart: Boolean) {
        _uiState.update { state ->
            state.copy(
                draftPortForwards = state.draftPortForwards.map {
                    if (it.id == ruleId) it.copy(autoStart = autoStart) else it
                }
            )
        }
    }

    fun saveSnippet(snippet: Snippet) {
        viewModelScope.launch {
            runCatching { saveSnippetUseCase(snippet) }
        }
    }

    fun saveHostConfiguration(
        host: Host,
        inlineIdentityToSave: Identity?,
        allExistingHosts: List<Host>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                saveHostUseCase(
                    host = if (inlineIdentityToSave != null) host.copy(identityId = inlineIdentityToSave.id) else host,
                    inlineIdentityToSave = inlineIdentityToSave,
                    portForwards = _uiState.value.draftPortForwards,
                    allExistingHosts = allExistingHosts
                )
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, errorMessage = null) }
                onSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "保存主机失败"
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
