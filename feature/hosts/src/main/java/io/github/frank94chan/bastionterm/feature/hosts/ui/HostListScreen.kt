package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileOpen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.security.rememberBiometricAuthenticator
import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import io.github.frank94chan.bastionterm.core.model.AppVersion
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberParsedColor
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberSoftFolderAccent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.Snippet
import java.util.UUID
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostListScreen(
    modifier: Modifier = Modifier,
    activeSessionsCount: Int = 0,
    activeSessionSummary: String? = null,
    isHostInActiveSession: ((hostId: String) -> Boolean)? = null,
    onReturnToTerminal: (() -> Unit)? = null,
    onConfirmExitAction: ((keepInBackground: Boolean) -> Unit)? = null,
    onConnectReady: (ConnectionResolution.Ready) -> Unit,
    onConnectBatchReady: (List<ConnectionResolution.Ready>) -> Unit = { readyList ->
        readyList.forEach(onConnectReady)
    },
    initialImportUri: String? = null,
    onOpenExtraKeysCustomization: (() -> Unit)? = null,
    viewModel: HostListViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val biometricAuthenticator = rememberBiometricAuthenticator()
    val overview by viewModel.overview.collectAsState()
    val currentSettings by viewModel.settings.collectAsState()
    val highlightRules by viewModel.highlightRules.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    val searchQuery = uiState.searchQuery
    val selectedGroupId = uiState.selectedGroupId
    val isMultiSelectMode = uiState.isMultiSelectMode
    val selectedHostIds = uiState.selectedHostIds

    LaunchedEffect(viewModel) {
        viewModel.connectEvents.collect { ready ->
            onConnectReady(ready)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.batchConnectEvents.collect { readyList ->
            onConnectBatchReady(readyList)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    var showGlobalSettingsDialog by remember { mutableStateOf(false) }
    var showAboutAppDialog by remember { mutableStateOf(false) }
    var showExitConfirmationDialog by remember { mutableStateOf(false) }
    var showSnippetsDialog by remember { mutableStateOf(false) }
    var showHighlightRulesDialog by remember { mutableStateOf(false) }
    var showCredentialsDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = isMultiSelectMode) {
        viewModel.setMultiSelectMode(false)
    }

    BackHandler(enabled = !isMultiSelectMode && activeSessionsCount > 0) {
        showExitConfirmationDialog = true
    }

    // 弹窗状态
    var showAddHostDialog by remember { mutableStateOf(false) }
    var editingHost by remember { mutableStateOf<Host?>(null) }
    var actionHost by remember { mutableStateOf<Host?>(null) }
    var hostToDelete by remember { mutableStateOf<Host?>(null) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<HostGroup?>(null) }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    var deletingGroup by remember { mutableStateOf<HostGroup?>(null) }
    var showMoveToFolderDialog by remember { mutableStateOf(false) }
    var showBatchEditDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    // 保存 .btvault 备份到本地存储
    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        viewModel.completeExportToUri(uri?.toString())
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.inspectIncomingUri(uri.toString())
        } else {
            viewModel.onSafPickerFinished()
        }
    }

    val launchImportFilePicker = {
        viewModel.prepareSafPicker()
        filePickerLauncher.launch("*/*")
    }

    fun launchProtectedExport() {
        if (currentSettings.biometricProtectSecrets && biometricAuthenticator.canAuthenticate()) {
            biometricAuthenticator.authenticate(
                title = "导出加密资产备份",
                subtitle = "导出 .btvault 加密备份包需要验证您的身份",
                onSuccess = { showExportDialog = true },
                onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() }
            )
        } else {
            showExportDialog = true
        }
    }

    LaunchedEffect(initialImportUri) {
        if (!initialImportUri.isNullOrBlank()) {
            viewModel.inspectIncomingUri(initialImportUri)
        }
    }

    val domainHosts = overview.hosts
    val domainGroups = overview.groups
    val domainIdentities = overview.identities
    val domainKeyPairs = overview.keyPairs
    val domainSnippets = overview.snippets
    val identityMap = remember(domainIdentities) { domainIdentities.associateBy { it.id } }
    val groupMap = remember(domainGroups) { domainGroups.associateBy { it.id } }
    val groupCompactPathMap = remember(domainGroups) {
        domainGroups.associate { g -> g.id to getGroupCompactPath(g, domainGroups) }
    }
    val groupPathNamesMap = remember(domainGroups) {
        domainGroups.associate { g ->
            g.id to getGroupPath(g.id, domainGroups).map { it.name.trim() }.toSet()
        }
    }

    // 安全自愈：若当前选中的分组已被删除或不存在，自动重置回全部
    LaunchedEffect(domainGroups, selectedGroupId) {
        viewModel.ensureSelectedGroupValid(domainGroups)
    }

    // 获取当前选中文件夹的所有子孙文件夹 ID 集合
    val activeGroupIds = remember(selectedGroupId, domainGroups) {
        if (selectedGroupId == null) null
        else if (selectedGroupId == "") emptySet()
        else getAllDescendantGroupIds(selectedGroupId, domainGroups)
    }

    // 根据分组与搜索过滤主机（通过 remember 避免滚动时重复计算）
    val filteredHosts = remember(domainHosts, selectedGroupId, activeGroupIds, searchQuery, groupCompactPathMap) {
        domainHosts.filter { host ->
            val matchesGroup = when {
                selectedGroupId == null -> true
                selectedGroupId == "" -> host.groupId.isNullOrEmpty()
                activeGroupIds != null -> host.groupId in activeGroupIds
                else -> host.groupId == selectedGroupId
            }
            val matchesSearch = if (searchQuery.isBlank()) true else {
                val groupPathText = host.groupId?.let { groupCompactPathMap[it] }
                host.label.contains(searchQuery, ignoreCase = true) ||
                    host.hostname.contains(searchQuery, ignoreCase = true) ||
                    (groupPathText?.contains(searchQuery, ignoreCase = true) == true) ||
                    host.tags.any { tag -> tag.contains(searchQuery, ignoreCase = true) }
            }
            matchesGroup && matchesSearch
        }
    }

    // 处理连接主机（经 ViewModel + ResolveConnectionRequestUseCase 解析跳板链、自启转发及密码询问）
    fun handleConnect(host: Host) {
        viewModel.requestConnect(host)
    }

    fun handleBatchDuplicate() {
        viewModel.batchDuplicateSelected()
    }

    fun handleBatchDelete() {
        viewModel.batchDeleteSelected()
        showBatchDeleteDialog = false
    }

    fun handleBatchMove(targetGroupId: String?) {
        viewModel.batchMoveSelected(targetGroupId)
        showMoveToFolderDialog = false
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            if (isMultiSelectMode) {
                TopAppBar(
                    title = {
                        Text(
                            text = "已选 ${selectedHostIds.size} 项",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            viewModel.setMultiSelectMode(false)
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "退出多选", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    },
                    actions = {
                        FilledTonalButton(
                            onClick = {
                                val visibleSelected = filteredHosts.filter { it.id in selectedHostIds }
                                val otherSelected = domainHosts.filter { host ->
                                    host.id in selectedHostIds && filteredHosts.none { it.id == host.id }
                                }
                                viewModel.requestBatchConnect(visibleSelected + otherSelected)
                            },
                            enabled = selectedHostIds.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .height(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "打开 (${selectedHostIds.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        IconButton(onClick = {
                            viewModel.toggleSelectAll(filteredHosts.map { it.id })
                        }) {
                            Icon(
                                imageVector = if (selectedHostIds.size == filteredHosts.size) Icons.Default.Deselect else Icons.Default.SelectAll,
                                contentDescription = "全选/反选"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = "SSH 终端工作站",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(onClick = { viewModel.setMultiSelectMode(true) }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "多选管理")
                        }
                        IconButton(onClick = { launchProtectedExport() }) {
                            Icon(Icons.Default.Share, contentDescription = "安全导出分享")
                        }
                        IconButton(onClick = { showMenu = !showMenu }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.widthIn(min = 196.dp, max = 256.dp)
                        ) {
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("新建文件夹 (分组)") },
                                leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    editingGroup = null
                                    showFolderDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("文件夹管理中心") },
                                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showManageFoldersDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("凭据与私钥管理中心") },
                                leadingIcon = { Icon(Icons.Default.Password, contentDescription = null, tint = LocalSshColors.current.accent) },
                                onClick = {
                                    showMenu = false
                                    showCredentialsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("代码片段管理 (Snippets)") },
                                leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, tint = LocalSshColors.current.success) },
                                onClick = {
                                    showMenu = false
                                    showSnippetsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("关键词/正则文本高亮") },
                                leadingIcon = { Icon(Icons.Default.Highlight, contentDescription = null, tint = LocalSshColors.current.warning) },
                                onClick = {
                                    showMenu = false
                                    showHighlightRulesDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("导入加密备份 (.btvault)") },
                                leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showMenu = false
                                    launchImportFilePicker()
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("导入 XML 会话 (SecureCRT)") },
                                leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null, tint = LocalSshColors.current.info) },
                                onClick = {
                                    showMenu = false
                                    launchImportFilePicker()
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("加密备份与导出 (.btvault)") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = LocalSshColors.current.warning) },
                                onClick = {
                                    showMenu = false
                                    launchProtectedExport()
                                }
                            )
                            DropdownMenuItem(
                                text = { MenuSingleLineLabel("全局偏好设置") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showGlobalSettingsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "关于软件与版本",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = LocalSshColors.current.successContainer
                                        ) {
                                            Text(
                                                text = "v${AppVersion.VERSION_NAME}",
                                                fontSize = 10.sp,
                                                color = LocalSshColors.current.success,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showMenu = false
                                    showAboutAppDialog = true
                                }
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        },
        floatingActionButton = {
            if (!isMultiSelectMode) {
                FloatingActionButton(
                    onClick = {
                        editingHost = null
                        showAddHostDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "新增主机")
                }
            }
        },
        bottomBar = {
            if (isMultiSelectMode && selectedHostIds.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 8.dp,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showMoveToFolderDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("移动", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { handleBatchDuplicate() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("复制", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { showBatchEditDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("批量编辑", fontSize = 12.sp)
                        }

                        Button(
                            onClick = { showBatchDeleteDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onError)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("删除", fontSize = 12.sp, color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (activeSessionsCount > 0 && onReturnToTerminal != null) {
                ActiveSessionsFloatingBanner(
                    activeSessionsCount = activeSessionsCount,
                    activeSessionSummary = activeSessionSummary,
                    onReturnToTerminal = onReturnToTerminal,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                // 搜索栏
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    placeholder = { Text("搜索主机、IP 地址或标签...", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "清空", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                // 0. 后台保活与省电策略温馨提醒条 (异步在 IO 执行 Binder IPC 查询，避免在重组主线程同步阻塞)
                val keepAliveContext = androidx.compose.ui.platform.LocalContext.current
                var isIgnoringBattery by remember { mutableStateOf(true) }
                LaunchedEffect(keepAliveContext) {
                    isIgnoringBattery = withContext(Dispatchers.IO) {
                        io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper
                            .isIgnoringBatteryOptimizations(keepAliveContext)
                    }
                }
                var keepAliveBannerDismissed by remember { mutableStateOf(false) }

                if (!isIgnoringBattery && !keepAliveBannerDismissed) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, LocalSshColors.current.warning.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = LocalSshColors.current.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "建议开启后台无限制保活",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "避免切换应用或熄屏时 SSH 会话被系统休眠杀死",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.requestIgnoreBatteryOptimizations(keepAliveContext)
                                    isIgnoringBattery = io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.isIgnoringBatteryOptimizations(keepAliveContext)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LocalSshColors.current.warning,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("去开启", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { keepAliveBannerDismissed = true },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "关闭提示",
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // 1. 面包屑路径导航栏 (Breadcrumbs Bar - 当处于子文件夹或未分组时展示)
                val breadcrumbPath = remember(selectedGroupId, domainGroups) {
                    if (!selectedGroupId.isNullOrEmpty()) getGroupPath(selectedGroupId, domainGroups) else emptyList()
                }

                if (breadcrumbPath.isNotEmpty() || selectedGroupId == "") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { viewModel.selectGroup(null) }
                        ) {
                            Text(
                                text = "根目录 (全部)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        if (selectedGroupId == "") {
                            Text(" / ", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 2.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Text(
                                    text = "未分组",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            breadcrumbPath.forEachIndexed { index, crumb ->
                                Text(" / ", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 2.dp))
                                val isCurrent = index == breadcrumbPath.lastIndex
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.5.dp, if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable { viewModel.selectGroup(crumb.id) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        val crumbColor = rememberSoftFolderAccent(crumb.colorHex, MaterialTheme.colorScheme.primary)
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(crumbColor, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = crumb.name,
                                            fontSize = 11.sp,
                                            color = if (isCurrent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 文件夹/分组标签栏 (Folder Tabs Bar)
                val visibleGroups = remember(selectedGroupId, domainGroups) {
                    if (selectedGroupId.isNullOrEmpty()) {
                        // 根层级：展示所有顶级文件夹 (parentId 为空)
                        domainGroups.filter { it.parentId.isNullOrEmpty() }
                    } else {
                        // 子层级：展示当前文件夹下的直接子文件夹
                        domainGroups.filter { it.parentId == selectedGroupId }
                    }
                }

                // 修复 MED-U03: 使用 remember 缓存文件夹递归主机计数，杜绝每次微小重组时递归全树计算
                val groupCounts = remember(domainGroups, domainHosts) {
                    domainGroups.associate { group ->
                        val descendantIds = getAllDescendantGroupIds(group.id, domainGroups)
                        group.id to domainHosts.count { it.groupId in descendantIds }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 全部
                    CompactOptionChip(
                        selected = selectedGroupId == null,
                        label = "全部 (${domainHosts.size})",
                        onClick = { viewModel.selectGroup(null) }
                    )

                    // 未分组 (仅在有未分组主机时展示)
                    val ungroupedCount = remember(domainHosts) { domainHosts.count { it.groupId.isNullOrEmpty() } }
                    if (ungroupedCount > 0) {
                        CompactOptionChip(
                            selected = selectedGroupId == "",
                            label = "未分组 ($ungroupedCount)",
                            onClick = { viewModel.selectGroup(if (selectedGroupId == "") null else "") }
                        )
                    }

                    // 展示当前层级的文件夹 (根层级显示顶级文件夹，进入子文件夹后显示直接子文件夹)
                    visibleGroups.forEach { group ->
                        val count = groupCounts[group.id] ?: 0
                        val isSelected = selectedGroupId == group.id
                        var showGroupMenu by remember { mutableStateOf(false) }
                        val groupColor = rememberSoftFolderAccent(group.colorHex, MaterialTheme.colorScheme.primary)

                        Box {
                            CompactOptionChip(
                                selected = isSelected,
                                label = "${group.name} ($count)",
                                leadingDotColor = groupColor,
                                leadingIcon = Icons.Default.Folder,
                                leadingIconTint = groupColor,
                                trailingIcon = Icons.Default.MoreVert,
                                trailingContentDescription = "文件夹选项",
                                onTrailingClick = { showGroupMenu = true },
                                onClick = {
                                    // 点击进入该文件夹层级
                                    viewModel.selectGroup(group.id)
                                }
                            )

                            DropdownMenu(
                                expanded = showGroupMenu,
                                onDismissRequest = { showGroupMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("新建子文件夹") },
                                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                    onClick = {
                                        showGroupMenu = false
                                        editingGroup = HostGroup(id = UUID.randomUUID().toString(), name = "", parentId = group.id)
                                        showFolderDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("重命名 / 改颜色 / 改层级") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showGroupMenu = false
                                        editingGroup = group
                                        showFolderDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除文件夹", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showGroupMenu = false
                                        deletingGroup = group
                                    }
                                )
                            }
                        }
                    }

                    // + 新建文件夹按钮 (如果在子层级则默认新建子文件夹)
                    OutlinedButton(
                        onClick = {
                            editingGroup = if (!selectedGroupId.isNullOrEmpty()) {
                                HostGroup(id = UUID.randomUUID().toString(), name = "", parentId = selectedGroupId)
                            } else null
                            showFolderDialog = true
                        },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (!selectedGroupId.isNullOrEmpty()) "新建子文件夹" else "新建", fontSize = 12.sp)
                    }

                    // 文件夹管理中心按钮
                    OutlinedButton(
                        onClick = {
                            showManageFoldersDialog = true
                        },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("管理", fontSize = 12.sp)
                    }
                }

                // 主机列表
                if (filteredHosts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Terminal,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (searchQuery.isNotEmpty()) "未找到匹配的主机" else "当前文件夹暂无主机",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (searchQuery.isNotEmpty()) "可尝试更换搜索关键词或检查大小写" else "添加您的第一台远程 Linux/Unix 服务器，开启极速 SSH 会话",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (searchQuery.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { viewModel.onSearchQueryChange("") },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("清空搜索词", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            editingHost = null
                                            showAddHostDialog = true
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("新建主机", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { launchImportFilePicker() },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("导入配置", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredHosts, key = { it.id }, contentType = { "host_card" }) { host ->
                            val isSelected = host.id in selectedHostIds
                            val identity = identityMap[host.identityId]
                            val hostGroup = host.groupId?.let { groupMap[it] }
                            val hostGroupPath = host.groupId?.let { groupCompactPathMap[it] }
                            val pathNames = host.groupId?.let { groupPathNamesMap[it] }.orEmpty()
                            val customTag = host.tags.firstOrNull { it.trim() !in pathNames }

                            HostItemCard(
                                host = host,
                                identity = identity,
                                group = hostGroup,
                                groupDisplayPath = hostGroupPath,
                                customTag = customTag,
                                isMultiSelectMode = isMultiSelectMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (isMultiSelectMode) {
                                        viewModel.toggleHostSelection(host.id)
                                    } else {
                                        handleConnect(host)
                                    }
                                },
                                onLongClick = {
                                    if (isMultiSelectMode) {
                                        viewModel.toggleHostSelection(host.id)
                                    } else {
                                        actionHost = host
                                    }
                                }
                            )
                        }
                    }
                }
            }
    }

    // 长按主机操作菜单提示框
    if (actionHost != null) {
        val targetHost = actionHost!!
        HostActionDialog(
            host = targetHost,
            onDismiss = { actionHost = null },
            onConnect = {
                val host = targetHost
                actionHost = null
                handleConnect(host)
            },
            onEdit = {
                editingHost = targetHost
                actionHost = null
                showAddHostDialog = true
            },
            onMoveToFolder = {
                viewModel.setMultiSelectMode(true)
                viewModel.toggleSelectAll(listOf(targetHost.id))
                actionHost = null
                showMoveToFolderDialog = true
            },
            onMultiSelect = {
                viewModel.setMultiSelectMode(true)
                viewModel.toggleSelectAll(listOf(targetHost.id))
                actionHost = null
            },
            onDelete = {
                hostToDelete = targetHost
                actionHost = null
            }
        )
    }

    // 单个主机删除确认对话框 (集成活跃连接防误触拦截)
    if (hostToDelete != null) {
        val host = hostToDelete!!
        val isHostActive = isHostInActiveSession?.invoke(host.id) == true
        AlertDialog(
            onDismissRequest = { hostToDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isHostActive) MaterialTheme.colorScheme.error else LocalSshColors.current.warning,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHostActive) "高危操作：删除在连服务器" else "删除服务器",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要删除服务器「${host.label}」吗？此操作无法恢复。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (isHostActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚠️ 该服务器当前正处于活跃或连接中终端会话！直接删除主机资产将从列表清除配置，建议先断开网络会话。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.error,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSingleHost(host)
                        hostToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = if (isHostActive) "强行删除" else "确定删除",
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { hostToDelete = null }) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    // 全局设置与偏好对话框
    if (showGlobalSettingsDialog) {
        GlobalSettingsDialog(
            onDismiss = { showGlobalSettingsDialog = false },
            onOpenExtraKeysCustomization = onOpenExtraKeysCustomization
        )
    }

    // 新增/编辑主机对话框
    if (showAddHostDialog) {
        AddOrEditHostDialog(
            host = editingHost,
            identities = domainIdentities,
            availableKeyPairs = domainKeyPairs,
            availableSnippets = domainSnippets,
            availableHosts = domainHosts.filter { it.id != editingHost?.id },
            availableGroups = domainGroups,
            availableHighlightGroups = highlightRules.map { it.groupName.ifBlank { "默认分组" } }.distinct(),
            defaultSettings = currentSettings,
            onDismiss = {
                showAddHostDialog = false
                editingHost = null
            }
        )
    }

    // 新建/编辑文件夹对话框
    if (showFolderDialog) {
        FolderDialog(
            group = editingGroup,
            availableGroups = domainGroups,
            onDismiss = {
                showFolderDialog = false
                editingGroup = null
            },
            onSave = { savedGroup ->
                viewModel.saveFolder(savedGroup) {
                    showFolderDialog = false
                    editingGroup = null
                }
            },
            onDelete = if (editingGroup != null) {
                {
                    val g = editingGroup
                    showFolderDialog = false
                    editingGroup = null
                    deletingGroup = g
                }
            } else null
        )
    }

    // 代码片段管理对话框
    if (showSnippetsDialog) {
        SnippetsManagementDialog(
            snippets = domainSnippets,
            onDismiss = { showSnippetsDialog = false }
        )
    }

    // 关键词与正则高亮规则对话框
    if (showHighlightRulesDialog) {
        HighlightRulesDialog(
            onDismiss = { showHighlightRulesDialog = false }
        )
    }

    // 统一凭据与私钥管理中心对话框
    if (showCredentialsDialog) {
        CredentialsManagementDialog(
            onDismiss = { showCredentialsDialog = false }
        )
    }

    // 文件夹管理中心对话框
    if (showManageFoldersDialog) {
        ManageFoldersDialog(
            groups = domainGroups,
            hosts = domainHosts,
            onDismiss = { showManageFoldersDialog = false },
            onCreateFolder = {
                showManageFoldersDialog = false
                editingGroup = null
                showFolderDialog = true
            },
            onEditFolder = { group ->
                showManageFoldersDialog = false
                editingGroup = group
                showFolderDialog = true
            },
            onDeleteFolder = { group ->
                showManageFoldersDialog = false
                deletingGroup = group
            }
        )
    }

    // 删除文件夹二次确认弹窗
    if (deletingGroup != null) {
        val groupToDelete = deletingGroup!!
        val count = domainHosts.count { it.groupId == groupToDelete.id }
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("删除文件夹「${groupToDelete.name}」") },
            text = {
                Text("确定要删除此文件夹吗？\n\n该文件夹下的 $count 台主机将转为「未分组」，主机数据不会被删除。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteFolder(groupToDelete)
                        deletingGroup = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) {
                    Text("取消")
                }
            }
        )
    }

    // 批量移动到文件夹对话框
    if (showMoveToFolderDialog) {
        MoveToFolderDialog(
            groups = domainGroups,
            selectedCount = selectedHostIds.size,
            onDismiss = { showMoveToFolderDialog = false },
            onSelectFolder = { targetGroupId ->
                handleBatchMove(targetGroupId)
            }
        )
    }

    // 批量编辑对话框
    if (showBatchEditDialog) {
        BatchEditHostsDialog(
            selectedCount = selectedHostIds.size,
            availableGroups = domainGroups,
            availableHosts = domainHosts.filter { it.id !in selectedHostIds },
            availableIdentities = domainIdentities,
            availableSnippets = domainSnippets,
            availableHighlightGroups = highlightRules.map { it.groupName.ifBlank { "默认分组" } }.distinct(),
            onDismiss = { showBatchEditDialog = false },
            onApply = { params ->
                val toUpdate = domainHosts.filter { it.id in selectedHostIds }.map { orig ->
                    var h = orig
                    if (params.updateProtocol) h = h.copy(protocol = params.protocol)
                    if (params.updateLegacyAlgorithms) h = h.copy(legacyAlgorithmsEnabled = params.legacyAlgorithmsEnabled)
                    if (params.updateIdentity) h = h.copy(identityId = params.identityId)
                    if (params.updateColorTag) h = h.copy(colorTagHex = params.colorTagHex)
                    if (params.updateGroup) h = h.copy(groupId = params.groupId)
                    if (params.updateHighlightGroup) h = h.copy(highlightGroupName = params.highlightGroupName)
                    if (params.updateSnippetBinding) h = h.copy(snippetId = params.snippetId)
                    if (params.updateAutoRunCommands) h = h.copy(autoRunCommands = params.autoRunCommands)
                    if (params.updateJumpHost) h = h.copy(jumpHostId = params.jumpHostId)
                    if (params.updateColorScheme) h = h.copy(colorSchemeName = params.colorSchemeName)
                    if (params.updateFont) h = h.copy(customFont = params.customFont)
                    if (params.updateFontSize) h = h.copy(fontSizeSp = params.fontSizeSp)
                    if (params.updateKeepAlive) h = h.copy(keepAliveIntervalSeconds = params.keepAliveSeconds)
                    if (params.updateAntiIdle) {
                        h = h.copy(
                            antiIdleMode = params.antiIdleMode,
                            antiIdleIntervalSeconds = params.antiIdleIntervalSeconds,
                            antiIdleCustomString = params.antiIdleCustomString
                        )
                    }
                    if (params.updateBackspaceMode) h = h.copy(backspaceMode = params.backspaceMode)
                    if (params.updateTags) h = h.copy(tags = params.tags)
                    if (params.updateNotes) h = h.copy(notes = params.notes)
                    h
                }
                viewModel.batchApplyUpdatedHosts(toUpdate)
                showBatchEditDialog = false
            }
        )
    }

    // 批量删除确认对话框 (集成活跃连接防误触拦截)
    if (showBatchDeleteDialog) {
        val activeDeletingCount = remember(selectedHostIds) {
            selectedHostIds.count { isHostInActiveSession?.invoke(it) == true }
        }
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    text = if (activeDeletingCount > 0) "高危：批量删除主机资产" else "批量删除主机",
                    maxLines = 1,
                    softWrap = false
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要删除选中的 ${selectedHostIds.size} 台主机配置吗？此操作不可恢复。")
                    if (activeDeletingCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚠️ 选中的主机中有 $activeDeletingCount 台当前存在活跃的 SSH 终端会话！建议先在终端管理抽屉中关闭相关会话后再执行删除。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.error,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { handleBatchDelete() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        text = if (activeDeletingCount > 0) "仍然强制删除" else "确认删除",
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) { Text("取消") }
            }
        )
    }

    // 安全加密导出与分享对话框
    if (showExportDialog) {
        ExportVaultDialog(
            groups = domainGroups,
            hosts = domainHosts,
            pendingPreview = uiState.pendingExportPreview,
            isExporting = uiState.isExportingVault,
            onDismiss = {
                viewModel.dismissExportPreview()
                showExportDialog = false
            },
            onExportAllToFile = { masterPassword, selection ->
                viewModel.exportVaultForSave(masterPassword, selection) {
                    showExportDialog = false
                    val fileName = viewModel.uiState.value.pendingExportDocument?.suggestedFileName
                        ?: "bastionterm_backup.btvault"
                    exportDocLauncher.launch(fileName)
                }
            },
            onShareAll = { masterPassword, selection ->
                viewModel.shareExportedVault(masterPassword, selection) {
                    showExportDialog = false
                }
            },
            onRequestSubsetPreview = { selection, targetAction ->
                viewModel.requestSubsetExportPreview(selection, targetAction)
            },
            onDismissPreview = { viewModel.dismissExportPreview() },
            onConfirmSubsetExport = { masterPassword ->
                viewModel.confirmPreparedExport(
                    masterPassword = masterPassword,
                    onReadyForSave = {
                        showExportDialog = false
                        val fileName = viewModel.uiState.value.pendingExportDocument?.suggestedFileName
                            ?: "bastionterm_subset.btvault"
                        exportDocLauncher.launch(fileName)
                    },
                    onShareDone = {
                        showExportDialog = false
                    }
                )
            }
        )
    }

    // 加密备份解密导入对话框（第一步：输密解密并生成冲突预览）
    val pendingVault = uiState.pendingImportVault
    if (pendingVault != null) {
        ImportVaultPasswordDialog(
            fileName = pendingVault.fileName,
            isImporting = uiState.isImportingVault,
            errorMessage = uiState.importVaultErrorMessage,
            onDismiss = { viewModel.dismissImportVaultDialog() },
            onConfirmImport = { masterPassword ->
                viewModel.confirmImportVault(masterPassword)
            }
        )
    }

    // 加密备份冲突核验与全局偏好设置确认对话框（第二步）
    val vaultImportPreview = uiState.pendingVaultImportPreview
    if (vaultImportPreview != null) {
        ImportVaultPreviewDialog(
            preview = vaultImportPreview,
            isCommitting = uiState.isImportingVault,
            onDismiss = { viewModel.dismissImportVaultPreview() },
            onConfirmImport = { strategy, applyAppSettings ->
                viewModel.confirmCommitVaultImport(strategy, applyAppSettings)
            }
        )
    }

    // SecureCRT XML 会话导入预览对话框
    val importPreviewItems = uiState.parsedImportItems
    if (importPreviewItems != null) {
        ImportPreviewDialog(
            initialItems = importPreviewItems,
            onDismiss = { viewModel.dismissImportPreview() },
            onConfirmImport = { itemsToImport, strategy ->
                viewModel.confirmImportSecureCrt(itemsToImport, strategy)
            }
        )
    }

    // 缺少密码提示对话框
    val pendingPassConn = uiState.pendingPasswordConnection
    val batchPassProgress = uiState.batchPasswordProgress
    if (pendingPassConn != null) {
        val promptTargetHost = if (pendingPassConn.promptingForJumpHost) {
            pendingPassConn.jumpHostHost ?: pendingPassConn.host
        } else {
            pendingPassConn.host
        }
        val promptTargetIdentity = if (pendingPassConn.promptingForJumpHost) {
            pendingPassConn.jumpHostIdentity ?: pendingPassConn.identity
        } else {
            pendingPassConn.identity
        }
        androidx.compose.runtime.key(
            pendingPassConn.promptingForJumpHost,
            promptTargetHost.id,
            batchPassProgress?.currentIndex
        ) {
            PromptPasswordDialog(
                host = promptTargetHost,
                identity = promptTargetIdentity,
                isJumpHost = pendingPassConn.promptingForJumpHost,
                batchProgress = batchPassProgress,
                onSkipHost = if (batchPassProgress != null) {
                    { viewModel.skipCurrentBatchPasswordPrompt() }
                } else {
                    null
                },
                onDismiss = { viewModel.dismissPasswordPrompt() },
                onConfirm = { inputPassword, rememberPassword ->
                    viewModel.submitPromptPassword(inputPassword, rememberPassword)
                }
            )
        }
    }

    if (showExitConfirmationDialog) {
        AppExitConfirmationDialog(
            activeSessionsCount = activeSessionsCount,
            onKeepInBackground = {
                showExitConfirmationDialog = false
                onConfirmExitAction?.invoke(true)
            },
            onDisconnectAndExit = {
                showExitConfirmationDialog = false
                onConfirmExitAction?.invoke(false)
            },
            onDismiss = { showExitConfirmationDialog = false }
        )
    }

    if (showAboutAppDialog) {
        AboutAppDialog(onDismiss = { showAboutAppDialog = false })
    }
}

@Composable
private fun MenuSingleLineLabel(text: String) {
    Text(
        text = text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}