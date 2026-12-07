package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.SftpDirectorySortFilterUseCase
import io.github.frank94chan.bastionterm.core.model.RemoteFileItem
import io.github.frank94chan.bastionterm.core.model.SftpSortOrder
import io.github.frank94chan.bastionterm.core.model.SftpTransferDirection
import io.github.frank94chan.bastionterm.core.model.SftpTransferStatus
import io.github.frank94chan.bastionterm.core.model.SftpTransferTask
import io.github.frank94chan.bastionterm.core.network.sftp.SftpClientManager
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import io.github.frank94chan.bastionterm.feature.terminal.sftp.SftpStreamGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class SftpBrowserUiState(
    val sessionId: String = "",
    val hostTitle: String = "",
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val currentPath: String = "/",
    val breadcrumbs: List<Pair<String, String>> = listOf("/" to "/"),
    val rawItems: List<RemoteFileItem> = emptyList(),
    val visibleItems: List<RemoteFileItem> = emptyList(),
    val showHidden: Boolean = false,
    val sortOrder: SftpSortOrder = SftpSortOrder.NAME_ASC,
    val searchQuery: String = "",
    val transferTasks: List<SftpTransferTask> = emptyList(),
    val errorMessage: String? = null,
    val statusBanner: String? = null
)

@HiltViewModel
class SftpBrowserViewModel @Inject constructor(
    private val sessionManager: TerminalSessionManager,
    private val sortFilterUseCase: SftpDirectorySortFilterUseCase,
    private val sftpStreamGateway: SftpStreamGateway,
    private val appLockRepository: AppLockRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val _uiState = MutableStateFlow(SftpBrowserUiState())
    val uiState: StateFlow<SftpBrowserUiState> = _uiState.asStateFlow()

    private val cancelSignals = ConcurrentHashMap<String, AtomicBoolean>()

    fun bindSession(sessionId: String) {
        val session = findSession(sessionId) ?: return
        val isReady = session.connectionState is SshConnectionState.Connected &&
            session.sshSession?.isConnected == true
        val needInitialLoad = _uiState.value.sessionId != sessionId || _uiState.value.rawItems.isEmpty()

        _uiState.update {
            it.copy(
                sessionId = sessionId,
                hostTitle = session.displayTitle,
                isConnected = isReady,
                errorMessage = if (!isReady) "SSH 主会话尚未建立连接，无法打开 SFTP 通道" else null
            )
        }
        if (isReady && needInitialLoad) {
            loadInitialDirectory(session)
        }
    }

    private fun loadInitialDirectory(session: TerminalSession) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val manager = ensureSftpOpen(session)
                val initialPath = sortFilterUseCase.normalizeRemotePath(manager.pwd())
                val items = manager.listFiles(initialPath)
                initialPath to items
            }.onSuccess { (path, items) ->
                applyDirectoryItems(path, items)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "无法初始化 SFTP 会话目录"
                    )
                }
            }
        }
    }

    fun navigateTo(rawPath: String) {
        val targetPath = sortFilterUseCase.normalizeRemotePath(rawPath)
        val session = findSession(_uiState.value.sessionId) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val manager = ensureSftpOpen(session)
                val items = manager.listFiles(targetPath)
                targetPath to items
            }.onSuccess { (path, items) ->
                applyDirectoryItems(path, items)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "读取目录失败：$targetPath"
                    )
                }
            }
        }
    }

    fun navigateUp() {
        val current = _uiState.value.currentPath
        if (current == "/") return
        navigateTo(sortFilterUseCase.parentRemotePath(current))
    }

    fun refresh() {
        navigateTo(_uiState.value.currentPath)
    }

    fun toggleHiddenFiles() {
        _uiState.update { state ->
            val nextHidden = !state.showHidden
            state.copy(
                showHidden = nextHidden,
                visibleItems = sortFilterUseCase.sortAndFilter(
                    items = state.rawItems,
                    showHidden = nextHidden,
                    sortOrder = state.sortOrder,
                    searchQuery = state.searchQuery
                )
            )
        }
    }

    fun setSortOrder(order: SftpSortOrder) {
        _uiState.update { state ->
            state.copy(
                sortOrder = order,
                visibleItems = sortFilterUseCase.sortAndFilter(
                    items = state.rawItems,
                    showHidden = state.showHidden,
                    sortOrder = order,
                    searchQuery = state.searchQuery
                )
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                visibleItems = sortFilterUseCase.sortAndFilter(
                    items = state.rawItems,
                    showHidden = state.showHidden,
                    sortOrder = state.sortOrder,
                    searchQuery = query
                )
            )
        }
    }

    fun createDirectory(folderName: String) {
        val clean = folderName.trim().trim('/')
        if (clean.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "目录名称不能为空") }
            return
        }
        val session = findSession(_uiState.value.sessionId) ?: return
        val remoteTarget = runCatching {
            sortFilterUseCase.joinRemotePath(_uiState.value.currentPath, clean)
        }.getOrElse { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "目录名称非法") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val manager = ensureSftpOpen(session)
                manager.makeDirectory(remoteTarget)
                manager.listFiles(_uiState.value.currentPath)
            }.onSuccess { items ->
                applyDirectoryItems(_uiState.value.currentPath, items)
                _uiState.update { it.copy(statusBanner = "已创建目录: $clean") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "新建目录失败"
                    )
                }
            }
        }
    }

    fun renameItem(item: RemoteFileItem, newName: String) {
        val clean = newName.trim().trim('/')
        if (clean.isEmpty() || clean == item.name) return
        val session = findSession(_uiState.value.sessionId) ?: return
        val parentPath = sortFilterUseCase.parentRemotePath(item.path)
        val destinationPath = runCatching {
            sortFilterUseCase.joinRemotePath(parentPath, clean)
        }.getOrElse { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "重命名名称非法") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val manager = ensureSftpOpen(session)
                manager.rename(item.path, destinationPath)
                manager.listFiles(_uiState.value.currentPath)
            }.onSuccess { items ->
                applyDirectoryItems(_uiState.value.currentPath, items)
                _uiState.update { it.copy(statusBanner = "已重命名为: $clean") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "重命名失败"
                    )
                }
            }
        }
    }

    fun changePermissions(item: RemoteFileItem, octalString: String) {
        val sanitized = octalString.trim()
        val octalInt = sanitized.toIntOrNull(8)
        if (octalInt == null || sanitized.length !in 3..4 || octalInt < 0 || octalInt > 0b111_111_111_111) {
            _uiState.update { it.copy(errorMessage = "权限格式无效，请输入 3~4 位八进制权限（例如 755 或 644）") }
            return
        }
        val session = findSession(_uiState.value.sessionId) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val manager = ensureSftpOpen(session)
                manager.chmod(item.path, octalInt)
                manager.listFiles(_uiState.value.currentPath)
            }.onSuccess { items ->
                applyDirectoryItems(_uiState.value.currentPath, items)
                _uiState.update { it.copy(statusBanner = "已修改 ${item.name} 权限为 $sanitized") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "修改权限失败"
                    )
                }
            }
        }
    }

    fun deleteItem(item: RemoteFileItem) {
        val session = findSession(_uiState.value.sessionId) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val manager = ensureSftpOpen(session)
                manager.deleteFileOrDir(item.path, item.isDirectory && !item.isSymlink)
                manager.listFiles(_uiState.value.currentPath)
            }.onSuccess { items ->
                applyDirectoryItems(_uiState.value.currentPath, items)
                _uiState.update { it.copy(statusBanner = "已删除: ${item.name}") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: err.message ?: "删除失败"
                    )
                }
            }
        }
    }

    fun prepareSafPicker() {
        appLockRepository.setSuppressNextBackgroundLock(true)
    }

    fun onSafPickerFinished() {
        appLockRepository.setSuppressNextBackgroundLock(false)
    }

    fun enqueueUploads(uriStrings: List<String>) {
        onSafPickerFinished()
        if (uriStrings.isEmpty()) return
        val session = findSession(_uiState.value.sessionId) ?: return
        val targetDirectory = _uiState.value.currentPath

        for (uriString in uriStrings) {
            val meta = sftpStreamGateway.inspectLocalUri(uriString)
            val remotePath = sortFilterUseCase.joinRemotePath(targetDirectory, meta.displayName)
            val taskId = UUID.randomUUID().toString()
            val cancelSignal = AtomicBoolean(false)
            cancelSignals[taskId] = cancelSignal
            session.registerSftpCancelSignal(cancelSignal)

            val newTask = SftpTransferTask(
                taskId = taskId,
                fileName = meta.displayName,
                remotePath = remotePath,
                direction = SftpTransferDirection.UPLOAD,
                transferredBytes = 0L,
                totalBytes = meta.sizeBytes,
                status = SftpTransferStatus.QUEUED
            )
            _uiState.update { it.copy(transferTasks = listOf(newTask) + it.transferTasks) }

            viewModelScope.launch {
                updateTask(taskId) { it.copy(status = SftpTransferStatus.RUNNING) }
                try {
                    withContext(ioDispatcher) {
                        val manager = ensureSftpOpen(session)
                        val stream = sftpStreamGateway.openInputStream(uriString)
                            ?: throw IllegalStateException("无法打开本地文件读取流: ${meta.displayName}")
                        stream.use { input ->
                            manager.uploadFile(
                                inputStream = input,
                                remotePath = remotePath,
                                offset = 0L,
                                cancelSignal = cancelSignal,
                                onProgress = { transferred ->
                                    updateTask(taskId) { task ->
                                        task.copy(transferredBytes = transferred)
                                    }
                                }
                            )
                        }
                    }
                    if (cancelSignal.get()) {
                        updateTask(taskId) { it.copy(status = SftpTransferStatus.CANCELLED) }
                    } else {
                        updateTask(taskId) {
                            it.copy(
                                status = SftpTransferStatus.COMPLETED,
                                transferredBytes = if (it.totalBytes > 0) it.totalBytes else it.transferredBytes
                            )
                        }
                        if (_uiState.value.currentPath == targetDirectory) {
                            refreshDirectoryQuietly(session, targetDirectory)
                        }
                    }
                } catch (t: Throwable) {
                    if (cancelSignal.get()) {
                        updateTask(taskId) { it.copy(status = SftpTransferStatus.CANCELLED) }
                    } else {
                        updateTask(taskId) {
                            it.copy(
                                status = SftpTransferStatus.FAILED,
                                errorMessage = t.localizedMessage ?: t.message ?: "上传失败"
                            )
                        }
                    }
                } finally {
                    cancelSignals.remove(taskId)
                    session.unregisterSftpCancelSignal(cancelSignal)
                }
            }
        }
    }

    fun enqueueDownload(item: RemoteFileItem, targetUriString: String) {
        onSafPickerFinished()
        val session = findSession(_uiState.value.sessionId) ?: return
        val taskId = UUID.randomUUID().toString()
        val cancelSignal = AtomicBoolean(false)
        cancelSignals[taskId] = cancelSignal
        session.registerSftpCancelSignal(cancelSignal)

        val newTask = SftpTransferTask(
            taskId = taskId,
            fileName = item.name,
            remotePath = item.path,
            direction = SftpTransferDirection.DOWNLOAD,
            transferredBytes = 0L,
            totalBytes = item.sizeBytes,
            status = SftpTransferStatus.QUEUED
        )
        _uiState.update { it.copy(transferTasks = listOf(newTask) + it.transferTasks) }

        viewModelScope.launch {
            updateTask(taskId) { it.copy(status = SftpTransferStatus.RUNNING) }
            try {
                withContext(ioDispatcher) {
                    val manager = ensureSftpOpen(session)
                    val stream = sftpStreamGateway.openOutputStream(targetUriString)
                        ?: throw IllegalStateException("无法写入目标下载位置")
                    stream.use { output ->
                        manager.downloadFile(
                            remotePath = item.path,
                            outputStream = output,
                            offset = 0L,
                            cancelSignal = cancelSignal,
                            onProgress = { transferred ->
                                updateTask(taskId) { task ->
                                    task.copy(transferredBytes = transferred)
                                }
                            }
                        )
                    }
                }
                if (cancelSignal.get()) {
                    updateTask(taskId) { it.copy(status = SftpTransferStatus.CANCELLED) }
                } else {
                    updateTask(taskId) {
                        it.copy(
                            status = SftpTransferStatus.COMPLETED,
                            transferredBytes = if (item.sizeBytes > 0) item.sizeBytes else it.transferredBytes
                        )
                    }
                }
            } catch (t: Throwable) {
                if (cancelSignal.get()) {
                    updateTask(taskId) { it.copy(status = SftpTransferStatus.CANCELLED) }
                } else {
                    updateTask(taskId) {
                        it.copy(
                            status = SftpTransferStatus.FAILED,
                            errorMessage = t.localizedMessage ?: t.message ?: "下载失败"
                        )
                    }
                }
            } finally {
                cancelSignals.remove(taskId)
                session.unregisterSftpCancelSignal(cancelSignal)
            }
        }
    }

    fun cancelTransfer(taskId: String) {
        cancelSignals[taskId]?.set(true)
        updateTask(taskId) { task ->
            if (task.status == SftpTransferStatus.QUEUED || task.status == SftpTransferStatus.RUNNING) {
                task.copy(status = SftpTransferStatus.CANCELLED)
            } else {
                task
            }
        }
    }

    fun clearFinishedTransfers() {
        _uiState.update { state ->
            state.copy(
                transferTasks = state.transferTasks.filter {
                    it.status == SftpTransferStatus.QUEUED || it.status == SftpTransferStatus.RUNNING
                }
            )
        }
    }

    fun clearStatusMessages() {
        _uiState.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    private suspend fun refreshDirectoryQuietly(session: TerminalSession, directory: String) {
        runCatching {
            val manager = ensureSftpOpen(session)
            manager.listFiles(directory)
        }.onSuccess { items ->
            applyDirectoryItems(directory, items)
        }
    }

    private fun applyDirectoryItems(path: String, rawItems: List<RemoteFileItem>) {
        val normalized = sortFilterUseCase.normalizeRemotePath(path)
        val breadcrumbs = sortFilterUseCase.breadcrumbSegments(normalized)
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                currentPath = normalized,
                breadcrumbs = breadcrumbs,
                rawItems = rawItems,
                visibleItems = sortFilterUseCase.sortAndFilter(
                    items = rawItems,
                    showHidden = state.showHidden,
                    sortOrder = state.sortOrder,
                    searchQuery = state.searchQuery
                ),
                errorMessage = null
            )
        }
    }

    private fun updateTask(taskId: String, transform: (SftpTransferTask) -> SftpTransferTask) {
        _uiState.update { state ->
            state.copy(
                transferTasks = state.transferTasks.map { task ->
                    if (task.taskId == taskId) transform(task) else task
                }
            )
        }
    }

    private suspend fun ensureSftpOpen(session: TerminalSession): SftpClientManager {
        val manager = session.getOrCreateSftpManager()
            ?: throw IllegalStateException("SSH 会话未就绪，无法创建 SFTP 通道")
        if (!manager.isConnected) {
            manager.open()
        }
        return manager
    }

    private fun findSession(sessionId: String): TerminalSession? {
        return sessionManager.sessions.find { it.id == sessionId }
    }
}
