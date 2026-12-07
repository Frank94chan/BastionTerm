package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.RemoteFileItem
import io.github.frank94chan.bastionterm.core.model.SftpSortOrder
import io.github.frank94chan.bastionterm.core.model.SftpTransferDirection
import io.github.frank94chan.bastionterm.core.model.SftpTransferStatus
import io.github.frank94chan.bastionterm.core.model.SftpTransferTask
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SftpFileManagerDialog(
    sessionId: String,
    onDismiss: () -> Unit,
    viewModel: SftpBrowserViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(sessionId) {
        viewModel.bindSession(sessionId)
    }

    var showSearchBar by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMkdirDialog by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<RemoteFileItem?>(null) }
    var itemToChmod by remember { mutableStateOf<RemoteFileItem?>(null) }
    var itemToDelete by remember { mutableStateOf<RemoteFileItem?>(null) }
    var pendingDownloadItem by remember { mutableStateOf<RemoteFileItem?>(null) }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) {
            viewModel.onSafPickerFinished()
        } else {
            viewModel.enqueueUploads(uris.map { it.toString() })
        }
    }

    val downloadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val item = pendingDownloadItem
        pendingDownloadItem = null
        if (uri == null || item == null) {
            viewModel.onSafPickerFinished()
        } else {
            viewModel.enqueueDownload(item, uri.toString())
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ApplySecureDialogWindowPolicy()
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        title = {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SFTP 文件管理",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    SingleLineBadge(
                                        text = if (uiState.isConnected) "已挂载" else "未连接",
                                        containerColor = if (uiState.isConnected) {
                                            LocalSshColors.current.successContainer
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                        contentColor = if (uiState.isConnected) {
                                            LocalSshColors.current.onSuccessContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        }
                                    )
                                }
                                Text(
                                    text = uiState.hostTitle.ifBlank { "SSH 会话" },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回终端")
                            }
                        },
                        actions = {
                            IconButton(onClick = { showSearchBar = !showSearchBar }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "过滤当前目录",
                                    tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.toggleHiddenFiles() }) {
                                Icon(
                                    imageVector = if (uiState.showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (uiState.showHidden) "隐藏点文件" else "显示隐藏文件",
                                    tint = if (uiState.showHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box {
                                IconButton(onClick = { showSortMenu = true }) {
                                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "排序方式")
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    listOf(
                                        SftpSortOrder.NAME_ASC to "按名称升序",
                                        SftpSortOrder.NAME_DESC to "按名称降序",
                                        SftpSortOrder.SIZE_DESC to "按体积降序",
                                        SftpSortOrder.MODIFIED_DESC to "按修改时间降序"
                                    ).forEach { (order, label) ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (uiState.sortOrder == order) "✓ $label" else label,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            onClick = {
                                                viewModel.setSortOrder(order)
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { showMkdirDialog = true },
                                enabled = uiState.isConnected
                            ) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = "新建目录")
                            }
                            IconButton(
                                onClick = {
                                    viewModel.prepareSafPicker()
                                    uploadLauncher.launch(arrayOf("*/*"))
                                },
                                enabled = uiState.isConnected
                            ) {
                                Icon(
                                    Icons.Default.UploadFile,
                                    contentDescription = "上传本地文件",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )

                    if (showSearchBar) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            placeholder = { Text("过滤当前目录文件名...", fontSize = 13.sp) },
                            singleLine = true,
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "清空")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    // 面包屑导航栏
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.navigateUp() },
                                enabled = uiState.currentPath != "/" && !uiState.isLoading,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "返回上级", modifier = Modifier.size(18.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                uiState.breadcrumbs.forEachIndexed { idx, (label, fullPath) ->
                                    val isLast = idx == uiState.breadcrumbs.lastIndex
                                    Surface(
                                        onClick = { viewModel.navigateTo(fullPath) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isLast) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isLast) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (!isLast && label != "/") {
                                        Text("/", color = MaterialTheme.colorScheme.outline, fontSize = 12.sp)
                                    }
                                }
                            }
                            IconButton(
                                onClick = { viewModel.refresh() },
                                enabled = uiState.isConnected && !uiState.isLoading,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                if (uiState.transferTasks.isNotEmpty()) {
                    SftpTransferQueueBar(
                        tasks = uiState.transferTasks,
                        onCancelTask = { viewModel.cancelTransfer(it) },
                        onClearFinished = { viewModel.clearFinishedTransfers() }
                    )
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                uiState.errorMessage?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                            Text(
                                text = err,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.clearStatusMessages() }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "关闭", tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                uiState.statusBanner?.let { banner ->
                    Surface(
                        color = LocalSshColors.current.successContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = banner,
                                fontSize = 12.sp,
                                color = LocalSshColors.current.onSuccessContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.clearStatusMessages() }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "关闭", tint = LocalSshColors.current.onSuccessContainer, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (uiState.isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "正在读取远端目录 ${uiState.currentPath}...",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (uiState.visibleItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (uiState.rawItems.isEmpty()) "当前目录为空" else "无匹配的文件或目录",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(uiState.visibleItems, key = { it.path }) { item ->
                            SftpFileRow(
                                item = item,
                                onClick = {
                                    if (item.isDirectory) {
                                        viewModel.navigateTo(item.path)
                                    } else {
                                        pendingDownloadItem = item
                                        viewModel.prepareSafPicker()
                                        downloadLauncher.launch(item.name)
                                    }
                                },
                                onDownload = {
                                    pendingDownloadItem = item
                                    viewModel.prepareSafPicker()
                                    downloadLauncher.launch(item.name)
                                },
                                onRename = { itemToRename = item },
                                onChmod = { itemToChmod = item },
                                onDelete = { itemToDelete = item }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMkdirDialog) {
        SingleInputPromptDialog(
            title = "新建远端目录",
            label = "目录名称",
            initialValue = "",
            confirmText = "创建",
            onConfirm = { name ->
                showMkdirDialog = false
                viewModel.createDirectory(name)
            },
            onDismiss = { showMkdirDialog = false }
        )
    }

    itemToRename?.let { item ->
        SingleInputPromptDialog(
            title = "重命名",
            label = "新名称",
            initialValue = item.name,
            confirmText = "保存",
            onConfirm = { newName ->
                itemToRename = null
                viewModel.renameItem(item, newName)
            },
            onDismiss = { itemToRename = null }
        )
    }

    itemToChmod?.let { item ->
        SingleInputPromptDialog(
            title = "修改权限 (chmod)",
            label = "八进制权限（如 755 / 644）",
            initialValue = inferOctalFromPermissions(item.permissions),
            confirmText = "应用",
            onConfirm = { octal ->
                itemToChmod = null
                viewModel.changePermissions(item, octal)
            },
            onDismiss = { itemToChmod = null }
        )
    }

    itemToDelete?.let { item ->
        val isDir = item.isDirectory && !item.isSymlink
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (isDir) "确认递归删除目录？" else "确认删除文件？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (isDir) {
                        "将永久删除目录「${item.name}」及其下全部子文件与子目录 (${item.path})，此操作不可撤销。"
                    } else {
                        "将永久删除远端文件「${item.name}」(${item.path})，此操作不可撤销。"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        itemToDelete = null
                        viewModel.deleteItem(item)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("确认删除", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text("取消", maxLines = 1, softWrap = false)
                }
            }
        )
    }
}

@Composable
private fun SftpFileRow(
    item: RemoteFileItem,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onChmod: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    item.isDirectory -> Icons.Default.Folder
                    item.isSymlink -> Icons.Default.Link
                    else -> Icons.Default.InsertDriveFile
                },
                contentDescription = null,
                tint = when {
                    item.isDirectory -> LocalSshColors.current.warning
                    item.isSymlink -> LocalSshColors.current.info
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SingleLineBadge(
                        text = item.permissions.ifBlank { "----------" },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!item.isDirectory) {
                        Text(
                            text = formatByteSize(item.sizeBytes),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (item.lastModifiedEpochSec > 0L) {
                        Text(
                            text = formatEpochSeconds(item.lastModifiedEpochSec),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            if (!item.isDirectory) {
                IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = "下载",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (!item.isDirectory) {
                        DropdownMenuItem(
                            text = { Text("下载到本地", maxLines = 1, softWrap = false) },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("重命名", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("权限设置 (chmod)", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Default.LockOpen, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onChmod()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "删除",
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SftpTransferQueueBar(
    tasks: List<SftpTransferTask>,
    onCancelTask: (String) -> Unit,
    onClearFinished: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "传输队列 (${tasks.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (tasks.any { it.status == SftpTransferStatus.COMPLETED || it.status == SftpTransferStatus.CANCELLED || it.status == SftpTransferStatus.FAILED }) {
                    TextButton(
                        onClick = onClearFinished,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("清理已完成", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(tasks, key = { it.taskId }) { task ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SingleLineBadge(
                                    text = if (task.direction == SftpTransferDirection.UPLOAD) "上传" else "下载",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = task.fileName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = when (task.status) {
                                        SftpTransferStatus.QUEUED -> "等待"
                                        SftpTransferStatus.RUNNING -> if (task.totalBytes > 0) {
                                            "${formatByteSize(task.transferredBytes)} / ${formatByteSize(task.totalBytes)}"
                                        } else {
                                            formatByteSize(task.transferredBytes)
                                        }
                                        SftpTransferStatus.COMPLETED -> "已完成"
                                        SftpTransferStatus.FAILED -> "失败"
                                        SftpTransferStatus.CANCELLED -> "已取消"
                                    },
                                    fontSize = 11.sp,
                                    color = when (task.status) {
                                        SftpTransferStatus.COMPLETED -> LocalSshColors.current.success
                                        SftpTransferStatus.FAILED -> MaterialTheme.colorScheme.error
                                        SftpTransferStatus.CANCELLED -> MaterialTheme.colorScheme.outline
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (task.status == SftpTransferStatus.QUEUED || task.status == SftpTransferStatus.RUNNING) {
                                    IconButton(
                                        onClick = { onCancelTask(task.taskId) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "取消", modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            if (task.status == SftpTransferStatus.RUNNING) {
                                Spacer(modifier = Modifier.height(4.dp))
                                if (task.totalBytes > 0L) {
                                    val progress = (task.transferredBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            } else {
                                val taskErr = task.errorMessage
                                if (task.status == SftpTransferStatus.FAILED && !taskErr.isNullOrBlank()) {
                                    Text(
                                        text = taskErr,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleInputPromptDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var inputText by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(inputText) },
                enabled = inputText.isNotBlank()
            ) {
                Text(confirmText, maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}

private fun formatByteSize(bytes: Long): String {
    if (bytes < 0L) return "-"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

private fun formatEpochSeconds(epochSec: Long): String {
    return runCatching {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochSec * 1000L))
    }.getOrDefault("")
}

private fun inferOctalFromPermissions(perms: String): String {
    if (perms.length < 10) return "644"
    fun triad(slice: String): Int {
        var v = 0
        if (slice.getOrNull(0) == 'r') v += 4
        if (slice.getOrNull(1) == 'w') v += 2
        if (slice.getOrNull(2).let { it == 'x' || it == 's' || it == 't' }) v += 1
        return v
    }
    val u = triad(perms.substring(1, 4))
    val g = triad(perms.substring(4, 7))
    val o = triad(perms.substring(7, 10))
    return "$u$g$o"
}
