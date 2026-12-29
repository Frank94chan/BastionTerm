package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import io.github.frank94chan.bastionterm.core.designsystem.security.rememberBiometricAuthenticator
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalIsAppLocked
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberParsedColor
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberSoftFolderAccent
import io.github.frank94chan.bastionterm.core.designsystem.components.bestContentColor
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorSchemes
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.MoshConfig
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.TelnetConfig
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import java.util.UUID
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors

/**
 * 全屏新增/编辑主机对话框（多标签页：主机参数、凭据库选择、自动化脚本、跳板机隧道、端口转发、终端偏好）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddOrEditHostDialog(
    host: Host?,
    identities: List<Identity>,
    availableKeyPairs: List<KeyPair> = emptyList(),
    availableSnippets: List<Snippet> = emptyList(),
    availableHosts: List<Host>,
    availableGroups: List<HostGroup>,
    availableHighlightGroups: List<String> = listOf("默认分组"),
    defaultSettings: AppSettings,
    onDismiss: () -> Unit,
    viewModel: AddOrEditHostViewModel = hiltViewModel()
) {
    val isEdit = host != null
    var selectedTab by remember { mutableIntStateOf(0) }
    val hostIdStable = remember(host?.id) { host?.id ?: UUID.randomUUID().toString() }
    val uiState by viewModel.uiState.collectAsState()
    val usbSerialDevices by viewModel.usbSerialDevices.collectAsState()

    LaunchedEffect(hostIdStable, isEdit) {
        viewModel.loadForHost(hostId = host?.id, isEditingExisting = isEdit)
    }

    var showRuleEditorDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<PortForwardRule?>(null) }
    var ruleValidationError by remember { mutableStateOf<String?>(null) }

    // Tab 1: 主机基础信息与分组
    var label by remember { mutableStateOf(host?.label ?: "") }
    var hostname by remember { mutableStateOf(host?.hostname ?: "") }
    var portText by remember { mutableStateOf(host?.port?.toString() ?: "22") }
    var protocol by remember { mutableStateOf(host?.protocol ?: ConnectionProtocol.SSH2) }
    var selectedGroupId by remember { mutableStateOf(host?.groupId) }
    var selectedColorTag by remember { mutableStateOf(host?.colorTagHex ?: "#3B82F6") }
    var hostNotes by remember { mutableStateOf(host?.notes ?: "") }
    var serialConfig by remember { mutableStateOf(host?.serialConfig ?: SerialConfig()) }
    var telnetConfig by remember { mutableStateOf(host?.telnetConfig ?: TelnetConfig()) }
    var moshConfig by remember { mutableStateOf(host?.moshConfig ?: MoshConfig()) }

    // Tab 2: 凭据与认证方式
    val initialIdentity = remember(host, identities) {
        identities.find { it.id == host?.identityId }
    }
    var selectedIdentityId by remember { mutableStateOf<String?>(host?.identityId) }
    var username by remember { mutableStateOf(initialIdentity?.username ?: "root") }
    var authType by remember { mutableStateOf(initialIdentity?.authType ?: AuthType.PASSWORD) }
    var password by remember { mutableStateOf(initialIdentity?.plainPassword ?: "") }
    var selectedKeyId by remember { mutableStateOf(initialIdentity?.keyId) }
    var showPassword by remember { mutableStateOf(false) }
    val hostEditContext = LocalContext.current
    val hostEditBiometricAuthenticator = rememberBiometricAuthenticator()
    val isAppLocked = LocalIsAppLocked.current
    LaunchedEffect(isAppLocked) {
        if (isAppLocked) {
            showPassword = false
        }
    }

    // Tab 3: 自动化与执行 (Post-Login Commands / Templates)
    var selectedSnippetId by remember { mutableStateOf(host?.snippetId) }
    var autoRunCommandsText by remember {
        mutableStateOf(host?.autoRunCommands?.joinToString("\n") ?: "")
    }
    var showSnippetPicker by remember { mutableStateOf(false) }
    var showSaveAsSnippetDialog by remember { mutableStateOf(false) }
    var showTemplatePickerModal by remember { mutableStateOf(false) }
    var pendingInsertSnippet by remember { mutableStateOf<Snippet?>(null) }
    var snippetSaveTitle by remember { mutableStateOf("") }
    var snippetSaveDescription by remember { mutableStateOf("") }
    var snippetSaveTag by remember { mutableStateOf("登录脚本") }
    var templateSearchQuery by remember { mutableStateOf("") }

    // Tab 4: 跳板机 (Jump Host / ProxyJump)
    var selectedJumpHostId by remember { mutableStateOf(host?.jumpHostId) }
    var jumpHostSearchQuery by remember { mutableStateOf("") }

    // Tab 5: 显示与终端定制 & 高级安全策略
    var customFont by remember { mutableStateOf(host?.customFont ?: defaultSettings.defaultFont) }
    var fontSizeSp by remember { mutableFloatStateOf(host?.fontSizeSp?.toFloat() ?: defaultSettings.defaultFontSizeSp.toFloat()) }
    var colorSchemeName by remember { mutableStateOf(host?.colorSchemeName ?: defaultSettings.defaultColorScheme) }
    var selectedHighlightGroup by remember { mutableStateOf(host?.highlightGroupName) }
    var keepAliveSeconds by remember { mutableIntStateOf(host?.keepAliveIntervalSeconds ?: defaultSettings.defaultKeepAliveSeconds) }
    var backspaceMode by remember { mutableStateOf(host?.backspaceMode ?: defaultSettings.defaultBackspaceMode) }
    var legacyAlgorithmsEnabled by remember { mutableStateOf(host?.legacyAlgorithmsEnabled ?: false) }
    var antiIdleModeOverride by remember { mutableStateOf(host?.antiIdleMode) }
    var antiIdleIntervalOverrideSeconds by remember { mutableStateOf(host?.antiIdleIntervalSeconds) }
    var antiIdleCustomStringOverride by remember { mutableStateOf(host?.antiIdleCustomString ?: "") }

    var isUsingSharedPool by remember {
        mutableStateOf(
            selectedIdentityId != null && identities.any {
                it.id == selectedIdentityId && it.title != "${label.ifBlank { hostname }} 凭据"
            }
        )
    }

    val tabs = listOf(
        "基本信息" to Icons.Default.Terminal,
        "认证凭据" to Icons.Default.Key,
        "自动化" to Icons.Default.Code,
        "跳板机" to Icons.AutoMirrored.Filled.AltRoute,
        "端口转发" to Icons.Default.Tune,
        "终端偏好" to Icons.Default.Palette
    )

    val colorOptions = listOf("#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#EC4899", "#64748B", "#14B8A6")

    fun triggerSave() {
        val isLocalOrSerial = protocol == ConnectionProtocol.SERIAL || protocol == ConnectionProtocol.LOCAL_SHELL
        if (!isLocalOrSerial && hostname.isBlank()) return
        val fallbackLabel = when (protocol) {
            ConnectionProtocol.SERIAL -> serialConfig.deviceDisplayName ?: "USB 串口终端"
            ConnectionProtocol.LOCAL_SHELL -> "本地 Shell"
            else -> hostname
        }
        val finalLabel = if (label.isNotBlank()) label else fallbackLabel
        val effectiveHostname = if (isLocalOrSerial && hostname.isBlank()) {
            if (protocol == ConnectionProtocol.SERIAL) "usb-serial" else "localhost"
        } else {
            hostname.trim()
        }
        val effectivePort = when {
            isLocalOrSerial -> 0
            portText.toIntOrNull() != null -> portText.toInt()
            protocol == ConnectionProtocol.TELNET && telnetConfig.useTls -> 992
            protocol == ConnectionProtocol.TELNET -> 23
            else -> 22
        }
        val commandsList = if (autoRunCommandsText.isEmpty()) emptyList() else autoRunCommandsText.split("\n").map { it.trimEnd('\r') }

        // 引用共享凭据池时，原样保留所选全局凭据不覆写其账号密码；本机专属模式下使用专属 UUID
        val sharedSelected = if (isUsingSharedPool && selectedIdentityId != null) {
            identities.find { it.id == selectedIdentityId }
        } else null

        val finalIdentity = if (sharedSelected != null) {
            sharedSelected
        } else {
            val isStillSharedTitle = identities.any {
                it.id == selectedIdentityId && it.id != host?.identityId
            }
            val dedicatedId = if (selectedIdentityId == null || isStillSharedTitle) {
                UUID.randomUUID().toString()
            } else {
                selectedIdentityId!!
            }
            Identity(
                id = dedicatedId,
                title = "${finalLabel} 凭据",
                username = username.trim(),
                authType = authType,
                plainPassword = if (authType == AuthType.PASSWORD) password else null,
                keyId = if (authType == AuthType.KEY) selectedKeyId else null
            )
        }

        val newHost = Host(
            id = hostIdStable,
            label = finalLabel,
            hostname = effectiveHostname,
            port = effectivePort,
            protocol = protocol,
            groupId = selectedGroupId,
            tags = host?.tags ?: emptyList(),
            colorTagHex = selectedColorTag,
            identityId = finalIdentity.id,
            snippetId = selectedSnippetId,
            autoRunCommands = commandsList,
            jumpHostId = if (protocol == ConnectionProtocol.SSH2) selectedJumpHostId else null,
            customFont = customFont,
            fontSizeSp = fontSizeSp.toInt(),
            colorSchemeName = colorSchemeName,
            highlightGroupName = selectedHighlightGroup,
            keepAliveIntervalSeconds = keepAliveSeconds,
            backspaceMode = backspaceMode,
            extraKeysProfileId = host?.extraKeysProfileId,
            notes = hostNotes.trim(),
            createdAtEpochMs = host?.createdAtEpochMs ?: System.currentTimeMillis(),
            legacyAlgorithmsEnabled = legacyAlgorithmsEnabled,
            serialConfig = if (protocol == ConnectionProtocol.SERIAL) serialConfig else null,
            telnetConfig = if (protocol == ConnectionProtocol.TELNET) telnetConfig else null,
            moshConfig = if (protocol == ConnectionProtocol.MOSH) moshConfig else null,
            antiIdleMode = antiIdleModeOverride,
            antiIdleIntervalSeconds = if (antiIdleModeOverride != null && antiIdleModeOverride != AntiIdleMode.PROTOCOL_ONLY) {
                antiIdleIntervalOverrideSeconds
            } else {
                null
            },
            antiIdleCustomString = if (antiIdleModeOverride == AntiIdleMode.CUSTOM_STRING && antiIdleCustomStringOverride.isNotEmpty()) {
                antiIdleCustomStringOverride
            } else {
                null
            }
        )

        viewModel.saveHostConfiguration(
            host = newHost,
            inlineIdentityToSave = finalIdentity,
            allExistingHosts = availableHosts,
            onSuccess = onDismiss
        )
    }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = if (isEdit) "编辑服务器: ${host.label}" else "新建服务器配置",
                    subtitle = if (hostname.isNotBlank()) "$username@$hostname:${portText}" else "配置连接参数与终端个性化",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = { triggerSave() },
                            enabled = hostname.isNotBlank() || protocol == ConnectionProtocol.SERIAL || protocol == ConnectionProtocol.LOCAL_SHELL,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                disabledContentColor = MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("保存主机", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Tab 切换栏：复用共享 CompactPillTabBar (3列×2行带边框图标按钮网格)
                CompactPillTabBar(
                    tabs = tabs,
                    selectedIndex = selectedTab,
                    columnsPerRow = 3,
                    onSelect = { selectedTab = it }
                )

                uiState.errorMessage?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = err,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            // 1. 主机显示名称
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("主机显示名称 (Label / 别名)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                OutlinedTextField(
                                    value = label,
                                    onValueChange = { label = it },
                                    placeholder = { Text("如: 生产服务器 / 测试集群", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // 2. 主机名与端口（USB 串口与 Local Shell 无需 IP/端口）
                            if (protocol != ConnectionProtocol.SERIAL && protocol != ConnectionProtocol.LOCAL_SHELL) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text("主机名或 IP 地址 *", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        OutlinedTextField(
                                            value = hostname,
                                            onValueChange = { hostname = it },
                                            placeholder = { Text("如: 192.168.1.100 或 server.com", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Ascii,
                                                capitalization = KeyboardCapitalization.None,
                                                autoCorrectEnabled = false
                                            ),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.width(96.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = if (protocol == ConnectionProtocol.MOSH) "SSH引导端口" else "端口 *",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        OutlinedTextField(
                                            value = portText,
                                            onValueChange = { portText = it.filter { c -> c.isDigit() } },
                                            placeholder = { Text("22", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            // 3. 所属分组
                            CompactSettingSubCard(title = "所属文件夹 (支持多级嵌套路径)") {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CompactOptionChip(
                                        selected = selectedGroupId == null,
                                        label = "未分组",
                                        onClick = { selectedGroupId = null }
                                    )
                                    availableGroups.forEach { group ->
                                        val fullPath = getGroupDisplayPath(group, availableGroups)
                                        CompactOptionChip(
                                            selected = selectedGroupId == group.id,
                                            label = fullPath,
                                            leadingIcon = Icons.Default.Folder,
                                            leadingIconTint = rememberSoftFolderAccent(group.colorHex, MaterialTheme.colorScheme.primary),
                                            onClick = { selectedGroupId = group.id }
                                        )
                                    }
                                }
                            }

                            // 4. 连接协议 (全协议已开放: SSH2 / MOSH / TELNET / SERIAL / LOCAL_SHELL)
                            CompactSettingSubCard(title = "连接协议") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ConnectionProtocol.entries.forEach { proto ->
                                        val displayLabel = when (proto) {
                                            ConnectionProtocol.SSH2 -> "SSH2"
                                            ConnectionProtocol.MOSH -> "MOSH"
                                            ConnectionProtocol.TELNET -> "TELNET"
                                            ConnectionProtocol.SERIAL -> "USB 串口"
                                            ConnectionProtocol.LOCAL_SHELL -> "LOCAL SHELL"
                                        }
                                        CompactOptionChip(
                                            selected = protocol == proto,
                                            label = displayLabel,
                                            onClick = {
                                                val prev = protocol
                                                protocol = proto
                                                if (portText in listOf("22", "23", "992", "0", "")) {
                                                    portText = when (proto) {
                                                        ConnectionProtocol.TELNET -> if (telnetConfig.useTls) "992" else "23"
                                                        ConnectionProtocol.SERIAL,
                                                        ConnectionProtocol.LOCAL_SHELL -> "0"
                                                        ConnectionProtocol.SSH2,
                                                        ConnectionProtocol.MOSH -> "22"
                                                    }
                                                }
                                                if (prev != proto && proto == ConnectionProtocol.SERIAL) {
                                                    viewModel.refreshUsbDevices()
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            when (protocol) {
                                ConnectionProtocol.SERIAL -> SerialProtocolConfigCard(
                                    config = serialConfig,
                                    usbDevices = usbSerialDevices,
                                    onConfigChange = { serialConfig = it },
                                    onRefreshUsb = { viewModel.refreshUsbDevices() },
                                    onRequestUsbPermission = { devId -> viewModel.requestUsbPermission(devId) }
                                )
                                ConnectionProtocol.TELNET -> TelnetProtocolConfigCard(
                                    config = telnetConfig,
                                    onConfigChange = { updated ->
                                        telnetConfig = updated
                                        if (portText in listOf("23", "992", "")) {
                                            portText = if (updated.useTls) "992" else "23"
                                        }
                                    }
                                )
                                ConnectionProtocol.MOSH -> MoshProtocolConfigCard(
                                    config = moshConfig,
                                    hasJumpHost = !selectedJumpHostId.isNullOrBlank(),
                                    onConfigChange = { moshConfig = it }
                                )
                                ConnectionProtocol.LOCAL_SHELL -> LocalShellInfoCard()
                                ConnectionProtocol.SSH2 -> {
                                    // 高级算法兼容开关 (默认禁用 SHA-1/CBC 弱算法，仅对老旧路由器/交换机单机按需开启)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = "兼容老旧设备弱算法 (SHA-1 / CBC)",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "默认禁用 SHA-1 KEX/HMAC 与 CBC 加密套件。仅在连接旧型号交换机/嵌入式设备失败时按需开启。",
                                                    fontSize = 11.sp,
                                                    color = if (legacyAlgorithmsEnabled) LocalSshColors.current.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    lineHeight = 15.sp
                                                )
                                            }
                                            Switch(
                                                checked = legacyAlgorithmsEnabled,
                                                onCheckedChange = { legacyAlgorithmsEnabled = it }
                                            )
                                        }
                                    }
                                }
                            }

                            // 5. 资产标识色彩
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("资产标识色彩", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    colorOptions.forEach { hex ->
                                        val isSelected = selectedColorTag.equals(hex, ignoreCase = true)
                                        val swatchColor = rememberParsedColor(hex, MaterialTheme.colorScheme.primary)
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .background(
                                                    color = swatchColor,
                                                    shape = CircleShape
                                                )
                                                .clickable { selectedColorTag = hex },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = swatchColor.bestContentColor(),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 6. 备注说明
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("备注说明 (Notes)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                OutlinedTextField(
                                    value = hostNotes,
                                    onValueChange = { hostNotes = it },
                                    placeholder = { Text("如: 机房位置、用途或维护联系人", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.outline) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        1 -> {
                            // 1. 认证凭据标题
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("服务器认证凭据与密码", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "支持密码认证与 SSH 密钥认证。对于从外部工具（如 SecureCRT）导入的会话，可在此处直接录入密码以实现一键登录。",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                            }

                            // 凭据模式选择 (专属凭据 vs 引用公共库)
                            var credentialSearchQuery by remember { mutableStateOf("") }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactOptionChip(
                                    selected = !isUsingSharedPool,
                                    label = "本机专属凭据",
                                    leadingIcon = if (!isUsingSharedPool) Icons.Default.Check else null,
                                    onClick = {
                                        if (isUsingSharedPool) {
                                            isUsingSharedPool = false
                                            val isSharedOwner = selectedIdentityId != null && identities.any {
                                                it.id == selectedIdentityId && it.title != "${label.ifBlank { hostname }} 凭据"
                                            }
                                            if (isSharedOwner) {
                                                // 切回专属凭据时分配全新 UUID，防止覆写公共库记录
                                                selectedIdentityId = UUID.randomUUID().toString()
                                            }
                                        }
                                    }
                                )
                                if (identities.isNotEmpty()) {
                                    CompactOptionChip(
                                        selected = isUsingSharedPool,
                                        label = "引用共享凭据库",
                                        leadingIcon = if (isUsingSharedPool) Icons.Default.Check else null,
                                        onClick = { isUsingSharedPool = true }
                                    )
                                }
                            }

                            if (isUsingSharedPool) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = LocalSshColors.current.infoContainer,
                                    border = BorderStroke(0.5.dp, LocalSshColors.current.info.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "当前关联共享凭据库（只读引用，不会覆写共享库账号密码）；如需单独定制请转为本机专属副本。",
                                            fontSize = 11.5.sp,
                                            color = LocalSshColors.current.onInfoContainer,
                                            lineHeight = 15.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                isUsingSharedPool = false
                                                selectedIdentityId = UUID.randomUUID().toString()
                                            }
                                        ) {
                                            Text("另存为专属", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }

                            if (isUsingSharedPool) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // 搜索与选择共享凭据
                                    OutlinedTextField(
                                        value = credentialSearchQuery,
                                        onValueChange = { credentialSearchQuery = it },
                                        placeholder = { Text("搜索已有凭据标题或用户名...", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                        leadingIcon = {
                                            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    val filteredIdentities = remember(identities, credentialSearchQuery) {
                                        if (credentialSearchQuery.isBlank()) identities
                                        else identities.filter {
                                            it.title.contains(credentialSearchQuery, ignoreCase = true) ||
                                                    it.username.contains(credentialSearchQuery, ignoreCase = true)
                                        }
                                    }

                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        filteredIdentities.forEach { ident ->
                                            val isSelected = selectedIdentityId == ident.id
                                            CompactOptionChip(
                                                selected = isSelected,
                                                label = "${ident.title} (${ident.username})",
                                                leadingIcon = if (ident.authType == AuthType.KEY) Icons.Default.Key else Icons.Default.Password,
                                                onClick = {
                                                    selectedIdentityId = ident.id
                                                    username = ident.username
                                                    authType = ident.authType
                                                    password = ident.plainPassword ?: ""
                                                    selectedKeyId = ident.keyId
                                                }
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                }
                            }

                            // 凭据核心编辑区 (当引用共享库时置为只读展示，防止误改公共池)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("登录用户名 (Username) *", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { if (!isUsingSharedPool) username = it },
                                    readOnly = isUsingSharedPool,
                                    placeholder = { Text("如: root, ubuntu, admin", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Ascii,
                                        capitalization = KeyboardCapitalization.None,
                                        autoCorrectEnabled = false
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // 认证机制
                            CompactSettingSubCard(title = "认证机制") {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CompactOptionChip(
                                        selected = authType == AuthType.PASSWORD,
                                        enabled = !isUsingSharedPool || authType == AuthType.PASSWORD,
                                        label = "密码认证",
                                        leadingIcon = Icons.Default.Password,
                                        onClick = { if (!isUsingSharedPool) authType = AuthType.PASSWORD }
                                    )
                                    CompactOptionChip(
                                        selected = authType == AuthType.KEY,
                                        enabled = !isUsingSharedPool || authType == AuthType.KEY,
                                        label = "SSH 密钥",
                                        leadingIcon = Icons.Default.Key,
                                        onClick = { if (!isUsingSharedPool) authType = AuthType.KEY }
                                    )
                                }
                            }

                            if (authType == AuthType.PASSWORD) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("登录密码 (Password)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    OutlinedTextField(
                                        value = password,
                                        onValueChange = { if (!isUsingSharedPool) password = it },
                                        readOnly = isUsingSharedPool,
                                        placeholder = { Text("请输入服务器 SSH 登录密码", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            autoCorrectEnabled = false
                                        ),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = {
                                                if (showPassword) {
                                                    showPassword = false
                                                } else if (defaultSettings.biometricProtectSecrets &&
                                                    password.isNotEmpty() &&
                                                    hostEditBiometricAuthenticator.canAuthenticate()
                                                ) {
                                                    hostEditBiometricAuthenticator.authenticate(
                                                        title = "查看主机登录密码",
                                                        subtitle = "查看已保存的明文密码需要验证身份",
                                                        onSuccess = { showPassword = true },
                                                        onError = { err ->
                                                            android.widget.Toast.makeText(
                                                                hostEditContext,
                                                                err,
                                                                android.widget.Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    )
                                                } else {
                                                    showPassword = true
                                                }
                                            }) {
                                                Icon(
                                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showPassword) "隐藏密码" else "查看密码"
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (password.isBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = LocalSshColors.current.warningContainer,
                                            border = BorderStroke(1.dp, LocalSshColors.current.warning.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Password,
                                                    contentDescription = null,
                                                    tint = LocalSshColors.current.warning,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "提示：从外部工具（如 SecureCRT）导入的主机通常未带明文密码。您可在此输入密码并点击右上角「保存主机」，下次点击将直接免密直连；若保持为空，连接时将动态弹窗要求输入密码。",
                                                    fontSize = 11.5.sp,
                                                    color = LocalSshColors.current.warning,
                                                    lineHeight = 16.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("选择绑定的 SSH 私钥", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    if (availableKeyPairs.isEmpty()) {
                                        Text("尚未在凭据中心创建或导入私钥，可在主页右上角菜单「凭据与私钥管理」中生成 Ed25519 密钥。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            availableKeyPairs.forEach { kp ->
                                                CompactOptionChip(
                                                    selected = selectedKeyId == kp.id,
                                                    enabled = !isUsingSharedPool || selectedKeyId == kp.id,
                                                    label = "${kp.alias} (${kp.keyType.name})",
                                                    leadingIcon = Icons.Default.Key,
                                                    onClick = { if (!isUsingSharedPool) selectedKeyId = kp.id }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // 自动化与执行 (Post-Login Commands / Templates)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("登录后自动执行命令 (Logon Script)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("SSH 会话建立后按序自动发送指令，支持绑定模板（动态同步）与独立自定义脚本", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            val boundSnippet = remember(availableSnippets, selectedSnippetId) {
                                availableSnippets.find { it.id == selectedSnippetId }
                            }

                            if (selectedSnippetId != null && boundSnippet != null) {
                                // 模式 A：已绑定 Snippet 模板（动态引用，全局实时同步）
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f, fill = false),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "已绑定脚本模板",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary)
                                            ) {
                                                Text(
                                                    text = "🔗 实时同步",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = boundSnippet.title,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = LocalSshColors.current.success,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (boundSnippet.description.isNotBlank()) {
                                                Text(
                                                    text = boundSnippet.description,
                                                    fontSize = 11.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (boundSnippet.tags.isNotEmpty()) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                                ) {
                                                    boundSnippet.tags.forEach { tag ->
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                                        ) {
                                                            Text(
                                                                text = tag,
                                                                fontSize = 10.sp,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(110.dp)
                                        ) {
                                            Text(
                                                text = boundSnippet.command,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.5.sp,
                                                color = LocalSshColors.current.success,
                                                modifier = Modifier
                                                    .padding(8.dp)
                                                    .verticalScroll(rememberScrollState())
                                            )
                                        }

                                        Text(
                                            text = "💡 说明：该主机已启用模板动态引用。修改模板代码后，所有引用此模板的主机会自动获取最新指令，无需在此重复保存。",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 15.sp
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    // 解绑并转为本地私有自定义脚本
                                                    autoRunCommandsText = boundSnippet.command
                                                    selectedSnippetId = null
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, LocalSshColors.current.warning),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = null, tint = LocalSshColors.current.warning, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("转为独立自定义", fontSize = 11.sp, color = LocalSshColors.current.warning)
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                TextButton(
                                                    onClick = { selectedSnippetId = null },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("解除绑定", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                                }

                                                Button(
                                                    onClick = { showTemplatePickerModal = true },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.primary,
                                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text("更换模板", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // 模式 B：未绑定模板 / 独立自定义命令模式
                                // 1. 脚本模板快捷绑定/调用栏
                                if (availableSnippets.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f, fill = false),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "快速绑定脚本模板 (实时同步)",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { showTemplatePickerModal = true },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "浏览全部 (${availableSnippets.size})",
                                                        fontSize = 11.5.sp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                availableSnippets.forEach { snip ->
                                                    CompactOptionChip(
                                                        selected = false,
                                                        label = "🔗 ${snip.title}",
                                                        onClick = { selectedSnippetId = snip.id }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 2. 宏控制快捷插入栏 (针对交换机/路由器分页与延时特别优化)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "快捷插入宏控制符号：",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MacroControlChipsRow { macro ->
                                        autoRunCommandsText = if (autoRunCommandsText.isEmpty()) {
                                            macro
                                        } else if (autoRunCommandsText.endsWith("\n")) {
                                            autoRunCommandsText + macro
                                        } else {
                                            "$autoRunCommandsText\n$macro"
                                        }
                                    }
                                }

                                // 3. 脚本命令编辑器
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = autoRunCommandsText,
                                        onValueChange = { autoRunCommandsText = it },
                                        placeholder = { Text("例如:\nsystem-view\ndisplay current-configuration\n[DELAY:1s]\n[SPACE]\n[ENTER]", color = MaterialTheme.colorScheme.outline) },
                                        textStyle = androidx.compose.ui.text.TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 13.sp,
                                            color = LocalSshColors.current.success
                                        ),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Ascii,
                                            capitalization = KeyboardCapitalization.None,
                                            autoCorrectEnabled = false
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                            focusedTextColor = LocalSshColors.current.success,
                                            unfocusedTextColor = LocalSshColors.current.success
                                        )
                                    )

                                    Text(
                                        text = "💡 交换机/路由技巧：支持直接输入空行（发送回车）或空格行（发送空格）；针对 --More-- 分页，可直接插入 [SPACE] 宏翻页，或配合 [DELAY:1s] 延时等待长命令生成。",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 15.sp
                                    )
                                }

                                // 4. 底部操作栏（另存为模板并绑定、清空）
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { autoRunCommandsText = "" },
                                        enabled = autoRunCommandsText.isNotEmpty(),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("清空脚本", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
                                    }

                                    Button(
                                        onClick = {
                                            snippetSaveTitle = if (label.isNotBlank()) "${label} 登录脚本" else "${hostname} 登录脚本"
                                            snippetSaveDescription = "自动登录执行脚本模板"
                                            snippetSaveTag = "登录脚本"
                                            showSaveAsSnippetDialog = true
                                        },
                                        enabled = autoRunCommandsText.isNotEmpty(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("保存为模板并绑定", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        3 -> {
                            // 跳板机与 ProxyJump 级联支持
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Jump Host / ProxyJump 堡垒机转发", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "通过现有已保存的 SSH 节点进行链式中继，轻松穿透内网、NAT 和私有集群。",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val currentJumpHost = remember(selectedJumpHostId, availableHosts) {
                                availableHosts.find { it.id == selectedJumpHostId }
                            }

                            // 搜索跳板机输入框
                            OutlinedTextField(
                                value = jumpHostSearchQuery,
                                onValueChange = { jumpHostSearchQuery = it },
                                placeholder = { Text("搜索跳板机别名、主机名或 IP...", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (jumpHostSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { jumpHostSearchQuery = "" },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "清空搜索",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            // 当前选中的跳板机提示条
                            if (currentJumpHost != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.AltRoute,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "已启用中继跳板: [${currentJumpHost.label}] ${currentJumpHost.hostname}:${currentJumpHost.port}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = { selectedJumpHostId = null },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text(
                                                text = "取消跳板",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.error,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            val safeJumpCandidates = remember(availableHosts, host?.id) {
                                val hostMap = availableHosts.associateBy { it.id }
                                val selfId = host?.id
                                availableHosts.filter { candidate ->
                                    if (selfId == null) return@filter true
                                    if (candidate.id == selfId) return@filter false
                                    // 沿着候选跳板机向上追踪链路，禁止形成任意长度环路 (A -> B -> A)
                                    val visited = mutableSetOf(selfId)
                                    var cursor: String? = candidate.id
                                    var cyclic = false
                                    while (cursor != null) {
                                        if (!visited.add(cursor)) {
                                            cyclic = true
                                            break
                                        }
                                        cursor = hostMap[cursor]?.jumpHostId
                                    }
                                    !cyclic
                                }
                            }

                            val filteredJumpHosts = remember(safeJumpCandidates, jumpHostSearchQuery) {
                                if (jumpHostSearchQuery.isBlank()) {
                                    safeJumpCandidates
                                } else {
                                    safeJumpCandidates.filter {
                                        it.label.contains(jumpHostSearchQuery, ignoreCase = true) ||
                                            it.hostname.contains(jumpHostSearchQuery, ignoreCase = true) ||
                                            it.tags.any { t -> t.contains(jumpHostSearchQuery, ignoreCase = true) }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CompactOptionChip(
                                    selected = selectedJumpHostId == null,
                                    label = "直连 (无跳板)",
                                    leadingIcon = if (selectedJumpHostId == null) Icons.Default.Check else null,
                                    onClick = { selectedJumpHostId = null }
                                )

                                filteredJumpHosts.forEach { jumpHost ->
                                    val isCurrentSelected = selectedJumpHostId == jumpHost.id
                                    CompactOptionChip(
                                        selected = isCurrentSelected,
                                        label = "${jumpHost.label} (${jumpHost.hostname}:${jumpHost.port})",
                                        leadingIcon = if (isCurrentSelected) Icons.Default.Check else null,
                                        leadingDotColor = if (!isCurrentSelected) {
                                            rememberParsedColor(jumpHost.colorTagHex, MaterialTheme.colorScheme.primary)
                                        } else null,
                                        onClick = { selectedJumpHostId = jumpHost.id }
                                    )
                                }
                            }

                            if (filteredJumpHosts.isEmpty() && availableHosts.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("未搜索到匹配的跳板机服务器", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        4 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SSH 端口转发与 SOCKS5 隧道",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "默认绑定 127.0.0.1 回环地址，支持开启「随会话自启」",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        editingRule = null
                                        ruleValidationError = null
                                        showRuleEditorDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("添加规则", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            }

                            if (uiState.draftPortForwards.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "暂无端口转发规则。点击右上角「添加规则」配置 Local (-L)、Remote (-R) 或 SOCKS5 (-D) 隧道。",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            } else {
                                uiState.draftPortForwards.forEach { rule ->
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = rule.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                SingleLineBadge(
                                                    text = when (rule.forwardType) {
                                                        ForwardType.LOCAL -> "LOCAL"
                                                        ForwardType.REMOTE -> "REMOTE"
                                                        ForwardType.DYNAMIC_SOCKS5 -> "SOCKS5"
                                                    },
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                if (rule.autoStart) {
                                                    SingleLineBadge(
                                                        text = "自启",
                                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            }
                                            Text(
                                                text = when (rule.forwardType) {
                                                    ForwardType.DYNAMIC_SOCKS5 -> "SOCKS5 代理 -> ${rule.bindAddress}:${if (rule.bindPort == 0) "自动" else rule.bindPort}"
                                                    ForwardType.LOCAL -> "${rule.bindAddress}:${if (rule.bindPort == 0) "自动" else rule.bindPort} -> ${rule.targetHost}:${rule.targetPort}"
                                                    ForwardType.REMOTE -> "远端 ${rule.bindAddress}:${if (rule.bindPort == 0) "自动" else rule.bindPort} -> 本地 ${rule.targetHost}:${rule.targetPort}"
                                                },
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Switch(
                                                        checked = rule.autoStart,
                                                        onCheckedChange = { checked ->
                                                            viewModel.toggleDraftAutoStart(rule.id, checked)
                                                        }
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("随连接自动开启", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Row {
                                                    IconButton(
                                                        onClick = {
                                                            editingRule = rule
                                                            ruleValidationError = null
                                                            showRuleEditorDialog = true
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Edit, contentDescription = "编辑规则", tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                    IconButton(
                                                        onClick = { viewModel.removeDraftPortForward(rule.id) }
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = "删除规则", tint = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        5 -> {
                            val density = LocalDensity.current
                            val windowSize = LocalWindowInfo.current.containerSize
                            val screenWidthDp = with(density) { windowSize.width.toDp().value }.coerceAtLeast(320f)
                            val availableFonts = uiState.availableFonts

                            // 换算公式 (基于等宽字体 0.6 字符宽高比与当前设备可用视口宽度)
                            fun calcColsFromSp(sp: Float): Int = (screenWidthDp / (sp.coerceIn(6f, 32f) * 0.6f)).toInt().coerceIn(20, 240)
                            fun calcSpFromCols(cols: Int): Float = (screenWidthDp / (cols.coerceIn(20, 240) * 0.6f)).coerceIn(6f, 32f)

                            var currentCols by remember(fontSizeSp) { mutableIntStateOf(calcColsFromSp(fontSizeSp)) }

                            // 1. 字体选择 (直接联动实有字体仓库，含系统等宽与用户导入自定义字体)
                            CompactSettingSubCard(title = "终端等宽字体") {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    availableFonts.forEach { fontItem ->
                                        CompactOptionChip(
                                            selected = customFont == fontItem.name,
                                            label = if (fontItem.isCustom) "${fontItem.name} (已导入)" else fontItem.name,
                                            onClick = { customFont = fontItem.name }
                                        )
                                    }
                                    if (!customFont.isNullOrBlank() && availableFonts.none { it.name == customFont }) {
                                        CompactOptionChip(
                                            selected = true,
                                            label = "$customFont (未安装)",
                                            onClick = { customFont = TerminalFontDefaults.SYSTEM_MONOSPACE }
                                        )
                                    }
                                }
                            }

                            // 2. 字号与列宽双向自动换算控制卡片
                            CompactSettingSubCard(
                                title = "字号与列宽双向自适应换算",
                                trailingBadge = {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                    ) {
                                        Text(
                                            text = "${fontSizeSp.toInt()} sp ⇄ ${currentCols} 列",
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(
                                        text = "视口基准 (${screenWidthDp.toInt()}dp) 自动双向联动字号与列宽",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    // 1. 字号控制
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("渲染字号 (Font Size)", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${fontSizeSp.toInt()} sp", fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = LocalSshColors.current.warning)
                                    }
                                    Slider(
                                        value = fontSizeSp,
                                        onValueChange = {
                                            fontSizeSp = it
                                            currentCols = calcColsFromSp(it)
                                        },
                                        valueRange = 7f..28f,
                                        steps = 20,
                                        modifier = Modifier.height(28.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        listOf(9 to "9sp (超紧凑)", 11 to "11sp (高密)", 14 to "14sp (标准)", 16 to "16sp (清晰)", 18 to "18sp (大字)").forEach { (spVal, label) ->
                                            CompactOptionChip(
                                                selected = fontSizeSp.toInt() == spVal,
                                                label = label,
                                                onClick = {
                                                    fontSizeSp = spVal.toFloat()
                                                    currentCols = calcColsFromSp(spVal.toFloat())
                                                }
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                    // 2. 列宽控制
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("目标视口列宽 (Columns)", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                        Text("$currentCols 列", fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = LocalSshColors.current.success)
                                    }
                                    Slider(
                                        value = currentCols.toFloat(),
                                        onValueChange = {
                                            val colsInt = it.toInt()
                                            currentCols = colsInt
                                            fontSizeSp = calcSpFromCols(colsInt)
                                        },
                                        valueRange = 30f..140f,
                                        steps = 21,
                                        modifier = Modifier.height(28.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        listOf(40 to "40 列", 60 to "60 列", 80 to "80 列 (标准)", 100 to "100 列", 120 to "120 列", 132 to "132 列 (宽屏)").forEach { (colVal, label) ->
                                            CompactOptionChip(
                                                selected = currentCols == colVal,
                                                label = label,
                                                onClick = {
                                                    currentCols = colVal
                                                    fontSizeSp = calcSpFromCols(colVal)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. 配色主题
                            CompactSettingSubCard(title = "终端配色主题方案") {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TerminalColorSchemes.allSchemes.forEach { scheme ->
                                        CompactOptionChip(
                                            selected = colorSchemeName == scheme.name,
                                            label = scheme.name,
                                            leadingDotColor = androidx.compose.ui.graphics.Color(scheme.accentArgb),
                                            onClick = { colorSchemeName = scheme.name }
                                        )
                                    }
                                }
                            }

                            // 实时终端模拟预览（与全局设置共用渲染引擎）
                            TerminalAppearanceSimulatorBox(
                                colorSchemeName = colorSchemeName,
                                fontName = customFont,
                                fontSizeSp = fontSizeSp,
                                selectionStyle = defaultSettings.selectionHighlightStyle,
                                selectionAlphaPercent = defaultSettings.selectionHighlightAlphaPercent
                            )

                            // 4. 关联高亮规则分组
                            CompactSettingSubCard(title = "关联高亮规则分组 (Highlight Group)") {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "指定该主机终端输出匹配的高亮规则分组；「默认/全部」将应用全部启用规则。",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        CompactOptionChip(
                                            selected = selectedHighlightGroup == null,
                                            label = "默认 / 全部高亮规则",
                                            onClick = { selectedHighlightGroup = null }
                                        )
                                        availableHighlightGroups.forEach { grp ->
                                            CompactOptionChip(
                                                selected = selectedHighlightGroup == grp,
                                                label = grp,
                                                onClick = { selectedHighlightGroup = grp }
                                            )
                                        }
                                    }
                                }
                            }

                            // 5 & 6. 退格模式 + Keep-Alive + Anti-Idle
                            CompactSettingSubCard(title = "键盘退格与连接保活") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("退格键删除模式 (Backspace)", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        CompactOptionChip(
                                            selected = backspaceMode == BackspaceMode.DEL_ASCII_127,
                                            label = "标准 DEL (^?)",
                                            onClick = { backspaceMode = BackspaceMode.DEL_ASCII_127 }
                                        )
                                        CompactOptionChip(
                                            selected = backspaceMode == BackspaceMode.CTRL_H_ASCII_8,
                                            label = "兼容 Ctrl+H (^H)",
                                            onClick = { backspaceMode = BackspaceMode.CTRL_H_ASCII_8 }
                                        )
                                        CompactOptionChip(
                                            selected = backspaceMode == BackspaceMode.AUTO_ADAPT,
                                            label = "智能自适应",
                                            onClick = { backspaceMode = BackspaceMode.AUTO_ADAPT }
                                        )
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Keep-Alive 心跳保活间隔", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${keepAliveSeconds} 秒", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = keepAliveSeconds.toFloat(),
                                        onValueChange = { keepAliveSeconds = it.toInt() },
                                        valueRange = 5f..60f,
                                        steps = 10,
                                        modifier = Modifier.height(28.dp)
                                    )

                                    if (protocol == ConnectionProtocol.SSH2) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        AntiIdleOverrideSelector(
                                            globalDefaultMode = defaultSettings.antiIdleMode,
                                            globalDefaultIntervalSeconds = defaultSettings.antiIdleIntervalSeconds,
                                            modeOverride = antiIdleModeOverride,
                                            onModeOverrideChange = { antiIdleModeOverride = it },
                                            intervalOverrideSeconds = antiIdleIntervalOverrideSeconds,
                                            onIntervalOverrideChange = { antiIdleIntervalOverrideSeconds = it },
                                            customStringOverride = antiIdleCustomStringOverride,
                                            onCustomStringOverrideChange = { antiIdleCustomStringOverride = it }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }

        // 对话框 1: 另存为登录脚本模板
        if (showSaveAsSnippetDialog) {
            AlertDialog(
                onDismissRequest = { showSaveAsSnippetDialog = false },
                modifier = Modifier.imePadding(),
                title = { Text("另存为登录脚本模板", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("将当前主机的自动登录脚本保存至全局模板库，方便其他服务器一键调用。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Text("模板名称 *", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedTextField(
                            value = snippetSaveTitle,
                            onValueChange = { snippetSaveTitle = it },
                            placeholder = { Text("如: 登录脚本 / 自动化巡检", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )

                        Text("功能描述 (可选)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedTextField(
                            value = snippetSaveDescription,
                            onValueChange = { snippetSaveDescription = it },
                            placeholder = { Text("简述脚本功能用途", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )

                        Text("标签分类 (可选)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedTextField(
                            value = snippetSaveTag,
                            onValueChange = { snippetSaveTag = it },
                            placeholder = { Text("如: 登录脚本 / 运维", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                        ) {
                            Text(
                                text = autoRunCommandsText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = LocalSshColors.current.success,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val newSnip = Snippet(
                                id = UUID.randomUUID().toString(),
                                title = snippetSaveTitle.trim().ifBlank { "登录自动执行脚本" },
                                command = autoRunCommandsText.trim(),
                                description = snippetSaveDescription.trim(),
                                tags = listOf(snippetSaveTag.trim().ifBlank { "登录脚本" }),
                                isMacro = false
                            )
                            viewModel.saveSnippet(newSnip)
                            selectedSnippetId = newSnip.id
                            showSaveAsSnippetDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                    ) {
                        Text("保存模板并绑定", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showSaveAsSnippetDialog = false }) {
                        Text("取消")
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        // 对话框 2: 选择应用模板方式（追加或替换）
        pendingInsertSnippet?.let { snip ->
            AlertDialog(
                onDismissRequest = { pendingInsertSnippet = null },
                modifier = Modifier.imePadding(),
                title = { Text("应用模板「${snip.title}」", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("当前编辑器中已有脚本，请选择如何应用该模板：", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                        ) {
                            Text(
                                text = snip.command,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = LocalSshColors.current.success,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            autoRunCommandsText = if (autoRunCommandsText.isBlank()) snip.command else "$autoRunCommandsText\n${snip.command}"
                            pendingInsertSnippet = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                    ) {
                        Text("追加到末尾")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { pendingInsertSnippet = null }) {
                            Text("取消")
                        }
                        Button(
                            onClick = {
                                autoRunCommandsText = snip.command
                                pendingInsertSnippet = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LocalSshColors.current.warning,
                                contentColor = LocalSshColors.current.onWarning
                            )
                        ) {
                            Text("覆盖现有内容")
                        }
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        // 对话框 3: 全屏脚本模板浏览与搜索弹窗
        if (showTemplatePickerModal) {
            val filteredTemplates = remember(availableSnippets, templateSearchQuery) {
                if (templateSearchQuery.isBlank()) availableSnippets
                else availableSnippets.filter {
                    it.title.contains(templateSearchQuery, ignoreCase = true) ||
                            it.command.contains(templateSearchQuery, ignoreCase = true) ||
                            it.tags.any { t -> t.contains(templateSearchQuery, ignoreCase = true) }
                }
            }

            FullScreenDialog(onDismissRequest = { showTemplatePickerModal = false }) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surface,
                    topBar = {
                        CompactDialogTopBar(
                            title = "选择登录脚本模板",
                            subtitle = "绑定模板可实现修改后所有主机自动同步最新指令",
                            onBack = { showTemplatePickerModal = false }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        OutlinedTextField(
                            value = templateSearchQuery,
                            onValueChange = { templateSearchQuery = it },
                            placeholder = { Text("搜索脚本标题、指令或标签...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (templateSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { templateSearchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "清空", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        if (filteredTemplates.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("没有找到匹配的脚本模板", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredTemplates, key = { it.id }) { snip ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, if (selectedSnippetId == snip.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = snip.title,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (selectedSnippetId == snip.id) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary)
                                                    ) {
                                                        Text(
                                                            text = "当前已绑定",
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                } else if (snip.tags.isNotEmpty()) {
                                                    Text(
                                                        text = snip.tags.joinToString(", "),
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (snip.description.isNotBlank()) {
                                                Text(snip.description, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = snip.command,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    color = LocalSshColors.current.success,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(6.dp)
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(
                                                    onClick = {
                                                        showTemplatePickerModal = false
                                                        if (autoRunCommandsText.isBlank()) {
                                                            autoRunCommandsText = snip.command
                                                        } else {
                                                            pendingInsertSnippet = snip
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text("仅复制内容", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Button(
                                                    onClick = {
                                                        selectedSnippetId = snip.id
                                                        showTemplatePickerModal = false
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text("🔗 绑定此模板", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRuleEditorDialog) {
            PortForwardRuleEditorDialog(
                hostId = hostIdStable,
                existingRule = editingRule,
                errorMessage = ruleValidationError,
                onDismiss = {
                    showRuleEditorDialog = false
                    ruleValidationError = null
                },
                onConfirm = { candidate ->
                    val err = viewModel.upsertDraftPortForward(candidate)
                    if (err == null) {
                        showRuleEditorDialog = false
                        ruleValidationError = null
                    } else {
                        ruleValidationError = err
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortForwardRuleEditorDialog(
    hostId: String,
    existingRule: PortForwardRule?,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (PortForwardRule) -> Unit
) {
    var name by remember(existingRule) { mutableStateOf(existingRule?.name ?: "") }
    var forwardType by remember(existingRule) { mutableStateOf(existingRule?.forwardType ?: ForwardType.LOCAL) }
    var bindAddress by remember(existingRule) { mutableStateOf(existingRule?.bindAddress ?: "127.0.0.1") }
    var bindPortText by remember(existingRule) { mutableStateOf((existingRule?.bindPort ?: 0).toString()) }
    var targetHost by remember(existingRule) { mutableStateOf(existingRule?.targetHost ?: "127.0.0.1") }
    var targetPortText by remember(existingRule) { mutableStateOf((existingRule?.targetPort ?: 8080).takeIf { it > 0 }?.toString() ?: "8080") }
    var autoStart by remember(existingRule) { mutableStateOf(existingRule?.autoStart ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = {
            Text(
                text = if (existingRule == null) "新建端口转发规则" else "编辑端口转发规则",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        ForwardType.LOCAL to "本地 (-L)",
                        ForwardType.REMOTE to "远端 (-R)",
                        ForwardType.DYNAMIC_SOCKS5 to "SOCKS5 (-D)"
                    ).forEach { (type, label) ->
                        CompactOptionChip(
                            selected = forwardType == type,
                            label = label,
                            onClick = { forwardType = type }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bindAddress,
                        onValueChange = { bindAddress = it },
                        label = { Text("监听地址") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = bindPortText,
                        onValueChange = { bindPortText = it.filter { c -> c.isDigit() } },
                        label = { Text("监听端口 (0=自动)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (forwardType != ForwardType.DYNAMIC_SOCKS5) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetHost,
                            onValueChange = { targetHost = it },
                            label = { Text(if (forwardType == ForwardType.LOCAL) "目标主机" else "本地映射主机") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = targetPortText,
                            onValueChange = { targetPortText = it.filter { c -> c.isDigit() } },
                            label = { Text("目标端口") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SSH 建立连接时自动启动",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = autoStart, onCheckedChange = { autoStart = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bPort = bindPortText.toIntOrNull() ?: -1
                    val tPort = if (forwardType == ForwardType.DYNAMIC_SOCKS5) 0 else (targetPortText.toIntOrNull() ?: -1)
                    onConfirm(
                        PortForwardRule(
                            id = existingRule?.id ?: UUID.randomUUID().toString(),
                            hostId = hostId,
                            name = name,
                            forwardType = forwardType,
                            bindAddress = bindAddress,
                            bindPort = bPort,
                            targetHost = targetHost,
                            targetPort = tPort,
                            autoStart = autoStart
                        )
                    )
                }
            ) {
                Text("确认", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}