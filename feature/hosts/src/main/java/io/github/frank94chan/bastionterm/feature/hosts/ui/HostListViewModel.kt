package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.common.SecurityUtils
import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import io.github.frank94chan.bastionterm.core.domain.model.HostsOverviewSnapshot
import io.github.frank94chan.bastionterm.core.domain.model.IncomingImportPayload
import io.github.frank94chan.bastionterm.core.domain.model.VaultImportSummary
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.BatchUpdateHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DuplicateHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ExportEncryptedVaultUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ImportVaultOrXmlUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ManageFolderUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.MoveHostsToFolderUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ObserveHostsOverviewUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ResolveConnectionRequestUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveSnippetUseCase
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.model.VaultImportPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class PendingExportDocument(
    val suggestedFileName: String,
    val bytes: ByteArray
)

enum class ExportTargetAction {
    SAVE_TO_FILE,
    SHARE
}

data class PendingVaultExportPreview(
    val plan: VaultExportPlan,
    val targetAction: ExportTargetAction
)

data class BatchPasswordProgress(
    val currentIndex: Int,
    val totalPrompts: Int,
    val hostLabel: String
)

data class HostListUiState(
    val searchQuery: String = "",
    val selectedGroupId: String? = null,
    val isMultiSelectMode: Boolean = false,
    val selectedHostIds: Set<String> = emptySet(),
    val pendingPasswordConnection: ConnectionResolution.NeedsPassword? = null,
    val batchPasswordProgress: BatchPasswordProgress? = null,
    val parsedImportItems: List<ImportedSessionItem>? = null,
    val pendingImportVault: IncomingImportPayload.EncryptedVault? = null,
    val pendingVaultImportPreview: VaultImportPreview? = null,
    val isImportingVault: Boolean = false,
    val importVaultErrorMessage: String? = null,
    val isExportingVault: Boolean = false,
    val pendingExportPreview: PendingVaultExportPreview? = null,
    val pendingExportDocument: PendingExportDocument? = null
)

@HiltViewModel
class HostListViewModel @Inject constructor(
    observeHostsOverviewUseCase: ObserveHostsOverviewUseCase,
    private val resolveConnectionRequestUseCase: ResolveConnectionRequestUseCase,
    private val batchUpdateHostsUseCase: BatchUpdateHostsUseCase,
    private val deleteHostsUseCase: DeleteHostsUseCase,
    private val moveHostsToFolderUseCase: MoveHostsToFolderUseCase,
    private val duplicateHostsUseCase: DuplicateHostsUseCase,
    private val manageFolderUseCase: ManageFolderUseCase,
    private val saveSnippetUseCase: SaveSnippetUseCase,
    private val exportEncryptedVaultUseCase: ExportEncryptedVaultUseCase,
    private val importVaultOrXmlUseCase: ImportVaultOrXmlUseCase,
    private val settingsRepository: SettingsRepository,
    private val appLockRepository: AppLockRepository
) : ViewModel() {

    val overview: StateFlow<HostsOverviewSnapshot> = observeHostsOverviewUseCase()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = HostsOverviewSnapshot()
        )

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
    val highlightRules: StateFlow<List<HighlightRule>> = settingsRepository.highlightRulesFlow

    private val _uiState = MutableStateFlow(HostListUiState())
    val uiState: StateFlow<HostListUiState> = _uiState.asStateFlow()

    private val _connectEvents = Channel<ConnectionResolution.Ready>(Channel.BUFFERED)
    val connectEvents = _connectEvents.receiveAsFlow()

    private val _batchConnectEvents = Channel<List<ConnectionResolution.Ready>>(Channel.BUFFERED)
    val batchConnectEvents = _batchConnectEvents.receiveAsFlow()

    private val _toastMessages = Channel<String>(Channel.BUFFERED)
    val toastMessages = _toastMessages.receiveAsFlow()

    private class BatchConnectQueue(
        val slots: MutableList<ConnectionResolution?>,
        val promptIndices: ArrayDeque<Int>,
        val totalPrompts: Int,
        var currentSlotIndex: Int = -1,
        var handledPrompts: Int = 0,
        var skippedCount: Int = 0
    )

    private sealed interface PasswordStepResult {
        data class NextPrompt(val resolution: ConnectionResolution.NeedsPassword) : PasswordStepResult
        data class Completed(val resolution: ConnectionResolution.Ready) : PasswordStepResult
    }

    private var activeBatchQueue: BatchConnectQueue? = null

    /**
     * 解密后的 .btvault 明文载荷仅暂存于 ViewModel 私有字段中，绝不放入公开 UI State；
     * 导入完成、取消预览或 ViewModel 销毁时立即置空释放。
     */
    private var pendingDecryptedVaultPayload: ExportVaultPayload? = null

    override fun onCleared() {
        pendingDecryptedVaultPayload = null
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectGroup(groupId: String?) {
        _uiState.update { it.copy(selectedGroupId = groupId) }
    }

    fun ensureSelectedGroupValid(groups: List<HostGroup>) {
        val current = _uiState.value.selectedGroupId
        if (!current.isNullOrEmpty() && groups.none { it.id == current }) {
            _uiState.update { it.copy(selectedGroupId = null) }
        }
    }

    fun setMultiSelectMode(enabled: Boolean) {
        _uiState.update {
            it.copy(
                isMultiSelectMode = enabled,
                selectedHostIds = if (enabled) it.selectedHostIds else emptySet()
            )
        }
    }

    fun toggleHostSelection(hostId: String) {
        _uiState.update { state ->
            val next = if (hostId in state.selectedHostIds) {
                state.selectedHostIds - hostId
            } else {
                state.selectedHostIds + hostId
            }
            state.copy(selectedHostIds = next)
        }
    }

    fun toggleSelectAll(filteredHostIds: List<String>) {
        _uiState.update { state ->
            val allSelected = filteredHostIds.isNotEmpty() && state.selectedHostIds.size == filteredHostIds.size
            state.copy(
                selectedHostIds = if (allSelected) emptySet() else filteredHostIds.toSet()
            )
        }
    }

    fun requestConnect(host: Host) {
        viewModelScope.launch {
            activeBatchQueue = null
            when (val resolution = resolveConnectionRequestUseCase(host)) {
                is ConnectionResolution.Ready -> _connectEvents.send(resolution)
                is ConnectionResolution.NeedsPassword -> _uiState.update {
                    it.copy(
                        pendingPasswordConnection = resolution,
                        batchPasswordProgress = null
                    )
                }
            }
        }
    }

    fun requestBatchConnect(hosts: List<Host>) {
        if (hosts.isEmpty()) return
        viewModelScope.launch {
            val resolvedSlots = hosts.map { host ->
                resolveConnectionRequestUseCase(host) as ConnectionResolution?
            }.toMutableList()
            val promptIndices = ArrayDeque<Int>()
            resolvedSlots.forEachIndexed { idx, res ->
                if (res is ConnectionResolution.NeedsPassword) {
                    promptIndices.addLast(idx)
                }
            }
            if (promptIndices.isEmpty()) {
                activeBatchQueue = null
                _uiState.update {
                    it.copy(
                        isMultiSelectMode = false,
                        selectedHostIds = emptySet(),
                        pendingPasswordConnection = null,
                        batchPasswordProgress = null
                    )
                }
                _batchConnectEvents.send(resolvedSlots.filterIsInstance<ConnectionResolution.Ready>())
            } else {
                activeBatchQueue = BatchConnectQueue(
                    slots = resolvedSlots,
                    promptIndices = promptIndices,
                    totalPrompts = promptIndices.size
                )
                advanceBatchQueue()
            }
        }
    }

    fun dismissPasswordPrompt() {
        activeBatchQueue = null
        _uiState.update {
            it.copy(
                pendingPasswordConnection = null,
                batchPasswordProgress = null
            )
        }
    }

    fun skipCurrentBatchPasswordPrompt() {
        val queue = activeBatchQueue ?: return
        if (queue.currentSlotIndex in queue.slots.indices) {
            queue.slots[queue.currentSlotIndex] = null
        }
        queue.handledPrompts++
        queue.skippedCount++
        viewModelScope.launch {
            advanceBatchQueue()
        }
    }

    fun submitPromptPassword(inputPassword: String, rememberPassword: Boolean) {
        val current = _uiState.value.pendingPasswordConnection ?: return
        viewModelScope.launch {
            val stepResult = resolvePasswordStep(current, inputPassword, rememberPassword)
            val batchQueue = activeBatchQueue
            if (batchQueue == null) {
                when (stepResult) {
                    is PasswordStepResult.NextPrompt -> _uiState.update {
                        it.copy(pendingPasswordConnection = stepResult.resolution)
                    }
                    is PasswordStepResult.Completed -> {
                        _uiState.update { it.copy(pendingPasswordConnection = null) }
                        _connectEvents.send(stepResult.resolution)
                    }
                }
            } else {
                when (stepResult) {
                    is PasswordStepResult.NextPrompt -> _uiState.update {
                        it.copy(pendingPasswordConnection = stepResult.resolution)
                    }
                    is PasswordStepResult.Completed -> {
                        if (batchQueue.currentSlotIndex in batchQueue.slots.indices) {
                            batchQueue.slots[batchQueue.currentSlotIndex] = stepResult.resolution
                        }
                        batchQueue.handledPrompts++
                        if (rememberPassword && batchQueue.promptIndices.isNotEmpty()) {
                            refreshQueuedPromptsWithSavedSecrets(batchQueue)
                        }
                        advanceBatchQueue()
                    }
                }
            }
        }
    }

    private suspend fun resolvePasswordStep(
        current: ConnectionResolution.NeedsPassword,
        inputPassword: String,
        rememberPassword: Boolean
    ): PasswordStepResult {
        val promptTargetHost = if (current.promptingForJumpHost) {
            current.jumpHostHost ?: current.host
        } else {
            current.host
        }
        val promptTargetIdentity = if (current.promptingForJumpHost) {
            current.jumpHostIdentity ?: current.identity
        } else {
            current.identity
        }
        val updatedIdentity = promptTargetIdentity.copy(plainPassword = inputPassword)

        if (rememberPassword) {
            runCatching {
                resolveConnectionRequestUseCase.rememberPasswordForHost(
                    targetHost = promptTargetHost,
                    updatedIdentity = updatedIdentity
                )
            }
        }

        return if (current.promptingForJumpHost) {
            val rebuiltChain = resolveConnectionRequestUseCase.buildJumpHostSpecChain(
                targetHost = current.host,
                firstHopHost = current.jumpHostHost,
                firstHopIdentity = updatedIdentity,
                firstHopKeyPair = current.jumpHostKeyPair
            )
            val stillNeedTarget = current.identity.authType == AuthType.PASSWORD &&
                current.identity.plainPassword.isNullOrBlank()
            if (stillNeedTarget) {
                PasswordStepResult.NextPrompt(
                    current.copy(
                        jumpHostIdentity = updatedIdentity,
                        jumpHostSpec = rebuiltChain,
                        promptingForJumpHost = false
                    )
                )
            } else {
                PasswordStepResult.Completed(
                    ConnectionResolution.Ready(
                        host = current.host,
                        identity = current.identity,
                        keyPair = current.keyPair,
                        jumpHostSpec = rebuiltChain,
                        autoStartForwards = current.autoStartForwards
                    )
                )
            }
        } else {
            PasswordStepResult.Completed(
                ConnectionResolution.Ready(
                    host = current.host,
                    identity = updatedIdentity,
                    keyPair = current.keyPair,
                    jumpHostSpec = current.jumpHostSpec,
                    autoStartForwards = current.autoStartForwards
                )
            )
        }
    }

    private suspend fun refreshQueuedPromptsWithSavedSecrets(queue: BatchConnectQueue) {
        val remaining = ArrayDeque<Int>()
        while (queue.promptIndices.isNotEmpty()) {
            val idx = queue.promptIndices.removeFirst()
            val pending = queue.slots[idx] as? ConnectionResolution.NeedsPassword ?: continue
            val refreshed = resolveConnectionRequestUseCase(pending.host)
            queue.slots[idx] = refreshed
            if (refreshed is ConnectionResolution.NeedsPassword) {
                remaining.addLast(idx)
            } else {
                queue.handledPrompts++
            }
        }
        queue.promptIndices.addAll(remaining)
    }

    private suspend fun advanceBatchQueue() {
        val queue = activeBatchQueue ?: return
        if (queue.promptIndices.isNotEmpty()) {
            val nextIdx = queue.promptIndices.removeFirst()
            val nextPrompt = queue.slots[nextIdx] as ConnectionResolution.NeedsPassword
            queue.currentSlotIndex = nextIdx
            _uiState.update {
                it.copy(
                    pendingPasswordConnection = nextPrompt,
                    batchPasswordProgress = BatchPasswordProgress(
                        currentIndex = (queue.handledPrompts + 1).coerceAtMost(queue.totalPrompts),
                        totalPrompts = queue.totalPrompts,
                        hostLabel = nextPrompt.host.label
                    )
                )
            }
            return
        }

        activeBatchQueue = null
        val readyList = queue.slots.filterIsInstance<ConnectionResolution.Ready>()
        if (readyList.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    isMultiSelectMode = false,
                    selectedHostIds = emptySet(),
                    pendingPasswordConnection = null,
                    batchPasswordProgress = null
                )
            }
            if (queue.skippedCount > 0) {
                _toastMessages.send("已跳过 ${queue.skippedCount} 台主机，正在打开其余 ${readyList.size} 台终端")
            }
            _batchConnectEvents.send(readyList)
        } else {
            _uiState.update {
                it.copy(
                    pendingPasswordConnection = null,
                    batchPasswordProgress = null
                )
            }
            _toastMessages.send("已取消批量打开")
        }
    }

    fun deleteSingleHost(host: Host) {
        viewModelScope.launch {
            deleteHostsUseCase(listOf(host))
        }
    }

    fun batchDuplicateSelected() {
        val selectedIds = _uiState.value.selectedHostIds
        val hostsToDuplicate = overview.value.hosts.filter { it.id in selectedIds }
        viewModelScope.launch {
            duplicateHostsUseCase(hostsToDuplicate)
            _uiState.update { it.copy(selectedHostIds = emptySet(), isMultiSelectMode = false) }
        }
    }

    fun batchDeleteSelected() {
        val selectedIds = _uiState.value.selectedHostIds
        val toDelete = overview.value.hosts.filter { it.id in selectedIds }
        viewModelScope.launch {
            deleteHostsUseCase(toDelete)
            _uiState.update { it.copy(selectedHostIds = emptySet(), isMultiSelectMode = false) }
        }
    }

    fun batchMoveSelected(targetGroupId: String?) {
        val selectedIds = _uiState.value.selectedHostIds
        val toMove = overview.value.hosts.filter { it.id in selectedIds }
        viewModelScope.launch {
            moveHostsToFolderUseCase(toMove, targetGroupId)
            _uiState.update { it.copy(selectedHostIds = emptySet(), isMultiSelectMode = false) }
        }
    }

    fun batchApplyUpdatedHosts(updatedHosts: List<Host>) {
        viewModelScope.launch {
            batchUpdateHostsUseCase(updatedHosts)
            _uiState.update { it.copy(selectedHostIds = emptySet(), isMultiSelectMode = false) }
        }
    }

    fun saveFolder(group: HostGroup, onSaved: () -> Unit) {
        viewModelScope.launch {
            runCatching {
                manageFolderUseCase.saveFolder(group)
            }.onSuccess {
                onSaved()
            }.onFailure { err ->
                _toastMessages.send(err.message ?: "保存文件夹失败")
            }
        }
    }

    fun deleteFolder(group: HostGroup) {
        viewModelScope.launch {
            val snap = overview.value
            manageFolderUseCase.deleteFolderWithRelink(
                groupToDelete = group,
                allGroups = snap.groups,
                allHosts = snap.hosts
            )
            if (_uiState.value.selectedGroupId == group.id) {
                _uiState.update { it.copy(selectedGroupId = null) }
            }
        }
    }

    fun saveSnippet(snippet: Snippet) {
        viewModelScope.launch {
            runCatching {
                saveSnippetUseCase(snippet)
            }.onFailure { err ->
                _toastMessages.send(err.message ?: "保存模板失败")
            }
        }
    }

    fun prepareSafPicker() {
        appLockRepository.setSuppressNextBackgroundLock(true)
    }

    fun onSafPickerFinished() {
        appLockRepository.setSuppressNextBackgroundLock(false)
    }

    fun inspectIncomingUri(uriString: String) {
        onSafPickerFinished()
        viewModelScope.launch {
            runCatching {
                importVaultOrXmlUseCase.inspectUri(uriString)
            }.onSuccess { payload ->
                when (payload) {
                    is IncomingImportPayload.EncryptedVault -> {
                        pendingDecryptedVaultPayload = null
                        _uiState.update {
                            it.copy(
                                pendingImportVault = payload,
                                pendingVaultImportPreview = null,
                                importVaultErrorMessage = null
                            )
                        }
                    }
                    is IncomingImportPayload.SecureCrtXml -> _uiState.update {
                        it.copy(parsedImportItems = payload.items)
                    }
                }
            }.onFailure { err ->
                _toastMessages.send("读取/解析文件失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }

    private fun buildExportFileName(selection: VaultExportSelection): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        val prefix = if (selection.exportAll) "bastionterm_backup_" else "bastionterm_subset_"
        return "${prefix}${sdf.format(Date())}.btvault"
    }

    private suspend fun <T> withWipedPassword(
        masterPassword: String,
        block: suspend (CharArray) -> T
    ): T {
        val chars = masterPassword.toCharArray()
        return try {
            block(chars)
        } finally {
            SecurityUtils.wipe(chars)
        }
    }

    fun requestSubsetExportPreview(
        selection: VaultExportSelection,
        targetAction: ExportTargetAction
    ) {
        if (selection.isSubsetSelectionEmpty) {
            viewModelScope.launch {
                _toastMessages.send("请至少选择一个导出分组或未分组主机")
            }
            return
        }
        viewModelScope.launch {
            runCatching {
                exportEncryptedVaultUseCase.previewExport(selection)
            }.onSuccess { plan ->
                _uiState.update {
                    it.copy(
                        pendingExportPreview = PendingVaultExportPreview(
                            plan = plan,
                            targetAction = targetAction
                        )
                    )
                }
            }.onFailure { err ->
                _toastMessages.send("解析导出依赖失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }

    fun dismissExportPreview() {
        if (_uiState.value.isExportingVault) return
        _uiState.update { it.copy(pendingExportPreview = null) }
    }

    fun confirmPreparedExport(
        masterPassword: String,
        onReadyForSave: () -> Unit,
        onShareDone: () -> Unit
    ) {
        val preview = _uiState.value.pendingExportPreview ?: return
        if (_uiState.value.isExportingVault) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingVault = true) }
            runCatching {
                val payload = preview.plan.payload.copy(exportedAt = System.currentTimeMillis())
                val bytes = withWipedPassword(masterPassword) { chars ->
                    exportEncryptedVaultUseCase.packPreparedPayload(payload, chars)
                }
                val fileName = buildExportFileName(preview.plan.selection)
                bytes to fileName
            }.onSuccess { (bytes, fileName) ->
                when (preview.targetAction) {
                    ExportTargetAction.SAVE_TO_FILE -> {
                        appLockRepository.setSuppressNextBackgroundLock(true)
                        _uiState.update {
                            it.copy(
                                isExportingVault = false,
                                pendingExportPreview = null,
                                pendingExportDocument = PendingExportDocument(
                                    suggestedFileName = fileName,
                                    bytes = bytes
                                )
                            )
                        }
                        onReadyForSave()
                    }
                    ExportTargetAction.SHARE -> {
                        exportEncryptedVaultUseCase.shareBytes(
                            vaultBytes = bytes,
                            fileName = fileName
                        )
                        _uiState.update {
                            it.copy(
                                isExportingVault = false,
                                pendingExportPreview = null
                            )
                        }
                        onShareDone()
                    }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isExportingVault = false) }
                _toastMessages.send("生成子集备份失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }

    fun exportVaultForSave(
        masterPassword: String,
        selection: VaultExportSelection = VaultExportSelection(),
        onReady: () -> Unit
    ) {
        if (_uiState.value.isExportingVault) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingVault = true) }
            runCatching {
                val bytes = withWipedPassword(masterPassword) { chars ->
                    exportEncryptedVaultUseCase.exportBytes(chars, selection)
                }
                PendingExportDocument(
                    suggestedFileName = buildExportFileName(selection),
                    bytes = bytes
                )
            }.onSuccess { doc ->
                appLockRepository.setSuppressNextBackgroundLock(true)
                _uiState.update {
                    it.copy(
                        isExportingVault = false,
                        pendingExportDocument = doc
                    )
                }
                onReady()
            }.onFailure { err ->
                _uiState.update { it.copy(isExportingVault = false) }
                _toastMessages.send("生成备份失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }

    fun completeExportToUri(uriString: String?) {
        onSafPickerFinished()
        val pending = _uiState.value.pendingExportDocument
        _uiState.update { it.copy(pendingExportDocument = null) }
        if (uriString == null || pending == null) return
        viewModelScope.launch {
            runCatching {
                exportEncryptedVaultUseCase.saveToUri(uriString, pending.bytes)
            }.onSuccess {
                _toastMessages.send("加密资产备份已成功保存到文件！")
            }.onFailure { err ->
                _toastMessages.send("保存文件失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }

    fun shareExportedVault(
        masterPassword: String,
        selection: VaultExportSelection = VaultExportSelection(),
        onDone: () -> Unit
    ) {
        if (_uiState.value.isExportingVault) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingVault = true) }
            runCatching {
                val bytes = withWipedPassword(masterPassword) { chars ->
                    exportEncryptedVaultUseCase.exportBytes(chars, selection)
                }
                exportEncryptedVaultUseCase.shareBytes(
                    vaultBytes = bytes,
                    fileName = buildExportFileName(selection)
                )
            }.onSuccess {
                _uiState.update { it.copy(isExportingVault = false) }
                onDone()
            }.onFailure { err ->
                _uiState.update { it.copy(isExportingVault = false) }
                _toastMessages.send("分享备份失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }

    fun dismissImportVaultDialog() {
        if (_uiState.value.isImportingVault) return
        _uiState.update {
            it.copy(
                pendingImportVault = null,
                importVaultErrorMessage = null
            )
        }
    }

    fun confirmImportVault(masterPassword: String) {
        val pending = _uiState.value.pendingImportVault ?: return
        if (_uiState.value.isImportingVault) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingVault = true, importVaultErrorMessage = null) }
            runCatching {
                withWipedPassword(masterPassword) { chars ->
                    importVaultOrXmlUseCase.decryptAndPreviewVault(
                        fileName = pending.fileName,
                        vaultBytes = pending.rawBytes,
                        masterPassword = chars
                    )
                }
            }.onSuccess { decrypted ->
                pendingDecryptedVaultPayload = decrypted.payload
                _uiState.update {
                    it.copy(
                        isImportingVault = false,
                        pendingImportVault = null,
                        importVaultErrorMessage = null,
                        pendingVaultImportPreview = decrypted.preview
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingVault = false,
                        importVaultErrorMessage = "解密失败：${err.localizedMessage ?: "主密码错误或数据包损坏"}"
                    )
                }
            }
        }
    }

    fun dismissImportVaultPreview() {
        if (_uiState.value.isImportingVault) return
        pendingDecryptedVaultPayload = null
        _uiState.update { it.copy(pendingVaultImportPreview = null) }
    }

    fun confirmCommitVaultImport(
        strategy: ImportConflictStrategy,
        applyAppSettings: Boolean
    ) {
        val payload = pendingDecryptedVaultPayload ?: return
        if (_uiState.value.isImportingVault) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingVault = true) }
            runCatching {
                importVaultOrXmlUseCase.commitVaultImport(
                    payload = payload,
                    strategy = strategy,
                    applyAppSettings = applyAppSettings
                )
            }.onSuccess { summary ->
                pendingDecryptedVaultPayload = null
                _uiState.update {
                    it.copy(
                        isImportingVault = false,
                        pendingVaultImportPreview = null
                    )
                }
                _toastMessages.send(formatImportSummaryMessage(summary))
            }.onFailure { err ->
                _uiState.update { it.copy(isImportingVault = false) }
                _toastMessages.send("导入失败：${err.localizedMessage ?: err.message}")
            }
        }
    }

    private fun formatImportSummaryMessage(summary: VaultImportSummary): String {
        val hostPart = buildList {
            if (summary.addedHostsCount > 0) add("新增 ${summary.addedHostsCount} 台")
            if (summary.overwrittenHostsCount > 0) add("覆盖 ${summary.overwrittenHostsCount} 台")
            if (summary.skippedHostsCount > 0) add("跳过 ${summary.skippedHostsCount} 台")
        }.ifEmpty { listOf("主机无变更") }.joinToString(" / ")

        val extras = buildList {
            val gCount = summary.addedGroupsCount + summary.overwrittenGroupsCount
            if (gCount > 0) add("${gCount} 个分组")
            val iCount = summary.addedIdentitiesCount + summary.overwrittenIdentitiesCount
            if (iCount > 0) add("${iCount} 个凭据")
            val kCount = summary.addedKeyPairsCount + summary.overwrittenKeyPairsCount
            if (kCount > 0) add("${kCount} 个密钥")
            if (summary.addedSnippetsCount > 0) add("${summary.addedSnippetsCount} 个片段")
            val rCount = summary.addedHighlightRulesCount + summary.overwrittenHighlightRulesCount
            if (rCount > 0) add("${rCount} 条高亮")
        }
        val extraText = if (extras.isNotEmpty()) "，并更新 ${extras.joinToString("、")}" else ""

        val settingsText = if (summary.appliedAppSettings) {
            val fallbacks = buildList {
                if (summary.fellBackBiometrics) add("未检测到生物识别，已关闭应用锁")
                if (summary.fellBackFontFrom != null) add("缺失字体已回退系统等宽")
            }
            if (fallbacks.isEmpty()) "；已应用全局偏好设置"
            else "；已应用全局偏好设置（${fallbacks.joinToString("，")}）"
        } else ""

        return "导入完成：主机 $hostPart$extraText$settingsText！"
    }

    fun dismissImportPreview() {
        _uiState.update { it.copy(parsedImportItems = null) }
    }

    fun confirmImportSecureCrt(items: List<ImportedSessionItem>, strategy: ImportConflictStrategy) {
        viewModelScope.launch {
            runCatching {
                importVaultOrXmlUseCase.importSecureCrt(items, strategy)
            }.onSuccess { result ->
                _uiState.update { it.copy(parsedImportItems = null) }
                val msg = "成功导入 ${result.importedHostsCount} 台主机" +
                    (if (result.createdGroupsCount > 0) "，${result.createdGroupsCount} 个文件夹" else "") +
                    (if (result.skippedCount > 0) " (跳过 ${result.skippedCount} 台重复主机)" else "")
                _toastMessages.send(msg)
            }.onFailure { err ->
                _toastMessages.send("导入失败: ${err.localizedMessage ?: err.message}")
            }
        }
    }
}
