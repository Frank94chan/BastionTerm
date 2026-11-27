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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberParsedColor
import io.github.frank94chan.bastionterm.core.designsystem.components.bestContentColor
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorSchemes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import java.util.UUID
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors

/**
 * 批量编辑全量数据载荷（支持修改除 IP、别名和端口外的全部 12+ 项属性）
 */
data class BatchEditParams(
    val updateProtocol: Boolean = false,
    val protocol: ConnectionProtocol = ConnectionProtocol.SSH2,
    val updateLegacyAlgorithms: Boolean = false,
    val legacyAlgorithmsEnabled: Boolean = false,
    val updateIdentity: Boolean = false,
    val identityId: String? = null,
    val updateColorTag: Boolean = false,
    val colorTagHex: String? = "#3B82F6",
    val updateGroup: Boolean = false,
    val groupId: String? = null,
    val updateHighlightGroup: Boolean = false,
    val highlightGroupName: String? = null,
    val updateSnippetBinding: Boolean = false,
    val snippetId: String? = null,
    val updateAutoRunCommands: Boolean = false,
    val autoRunCommands: List<String> = emptyList(),
    val updateJumpHost: Boolean = false,
    val jumpHostId: String? = null,
    val updateColorScheme: Boolean = false,
    val colorSchemeName: String = TerminalFontDefaults.DEFAULT_COLOR_SCHEME,
    val updateFont: Boolean = false,
    val customFont: String = TerminalFontDefaults.SYSTEM_MONOSPACE,
    val updateFontSize: Boolean = false,
    val fontSizeSp: Int = 14,
    val updateBackspaceMode: Boolean = false,
    val backspaceMode: BackspaceMode = BackspaceMode.DEL_ASCII_127,
    val updateKeepAlive: Boolean = false,
    val keepAliveSeconds: Int = 10,
    val updateAntiIdle: Boolean = false,
    val antiIdleMode: AntiIdleMode? = null,
    val antiIdleIntervalSeconds: Int? = null,
    val antiIdleCustomString: String? = null,
    val updateTags: Boolean = false,
    val tags: List<String> = emptyList(),
    val updateNotes: Boolean = false,
    val notes: String = ""
)

/**
 * 全屏批量编辑主机属性中心（支持修改除 Host IP、别名和端口外的全部属性）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchEditHostsDialog(
    selectedCount: Int,
    availableGroups: List<HostGroup>,
    availableHosts: List<Host>,
    availableIdentities: List<Identity> = emptyList(),
    availableSnippets: List<Snippet> = emptyList(),
    availableHighlightGroups: List<String> = listOf("默认分组"),
    onDismiss: () -> Unit,
    onApply: (BatchEditParams) -> Unit,
    viewModel: BatchEditHostsViewModel = hiltViewModel()
) {
    val availableFonts by viewModel.availableFonts.collectAsState()
    val defaultSettings by viewModel.settingsFlow.collectAsState()

    // 1. 协议与认证凭据
    var updateProtocol by remember { mutableStateOf(false) }
    var protocol by remember { mutableStateOf(ConnectionProtocol.SSH2) }
    var updateLegacyAlgorithms by remember { mutableStateOf(false) }
    var legacyAlgorithmsEnabled by remember { mutableStateOf(false) }

    var updateIdentity by remember { mutableStateOf(false) }
    var selectedIdentityId by remember { mutableStateOf<String?>(null) }

    // 2. 高亮规则分组与自动化命令
    var updateHighlightGroup by remember { mutableStateOf(false) }
    var selectedHighlightGroup by remember { mutableStateOf<String?>(null) }

    var updateSnippetBinding by remember { mutableStateOf(false) }
    var selectedSnippetId by remember { mutableStateOf<String?>(null) }

    var updateAutoRunCommands by remember { mutableStateOf(false) }
    var autoRunCommandsText by remember { mutableStateOf("") }

    // 脚本模板弹窗与插入确认状态
    var showTemplatePickerModal by remember { mutableStateOf(false) }
    var templateSearchQuery by remember { mutableStateOf("") }
    var pendingInsertSnippet by remember { mutableStateOf<Snippet?>(null) }
    var showSaveAsSnippetDialog by remember { mutableStateOf(false) }
    var snippetSaveTitle by remember { mutableStateOf("") }
    var snippetSaveDescription by remember { mutableStateOf("") }
    var snippetSaveTag by remember { mutableStateOf("登录脚本") }

    // 3. 文件夹与色彩标记
    var updateGroup by remember { mutableStateOf(false) }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }

    var updateColorTag by remember { mutableStateOf(false) }
    var selectedColorTag by remember { mutableStateOf("#3B82F6") }

    // 4. 跳板机
    var updateJumpHost by remember { mutableStateOf(false) }
    var selectedJumpHostId by remember { mutableStateOf<String?>(null) }

    // 5. 终端外观与字体
    var updateColorScheme by remember { mutableStateOf(false) }
    var colorSchemeName by remember { mutableStateOf(TerminalFontDefaults.DEFAULT_COLOR_SCHEME) }

    var updateFont by remember { mutableStateOf(false) }
    var customFont by remember { mutableStateOf(TerminalFontDefaults.SYSTEM_MONOSPACE) }

    var updateFontSize by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(14f) }

    // 6. 退格模式、心跳保活与备注
    var updateBackspaceMode by remember { mutableStateOf(false) }
    var backspaceMode by remember { mutableStateOf(BackspaceMode.DEL_ASCII_127) }

    var updateKeepAlive by remember { mutableStateOf(false) }
    var keepAliveSeconds by remember { mutableIntStateOf(defaultSettings.defaultKeepAliveSeconds) }

    var updateAntiIdle by remember { mutableStateOf(false) }
    var antiIdleModeOverride by remember { mutableStateOf<AntiIdleMode?>(null) }
    var antiIdleIntervalOverrideSeconds by remember { mutableStateOf<Int?>(null) }
    var antiIdleCustomStringOverride by remember { mutableStateOf("") }

    var updateNotes by remember { mutableStateOf(false) }
    var notesText by remember { mutableStateOf("") }

    val colorPresets = listOf(
        "#3B82F6", "#10B981", "#F59E0B", "#EF4444",
        "#8B5CF6", "#EC4899", "#64748B", "#14B8A6",
        "#06B6D4", "#F97316", "#84CC16", "#A855F7"
    )

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = "批量编辑 $selectedCount 台主机属性",
                    subtitle = "勾选需要统一变更的属性（不影响 IP/别名/端口）",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                onApply(
                                    BatchEditParams(
                                        updateProtocol = updateProtocol,
                                        protocol = protocol,
                                        updateLegacyAlgorithms = updateLegacyAlgorithms,
                                        legacyAlgorithmsEnabled = legacyAlgorithmsEnabled,
                                        updateIdentity = updateIdentity,
                                        identityId = selectedIdentityId,
                                        updateColorTag = updateColorTag,
                                        colorTagHex = selectedColorTag,
                                        updateGroup = updateGroup,
                                        groupId = selectedGroupId,
                                        updateHighlightGroup = updateHighlightGroup,
                                        highlightGroupName = selectedHighlightGroup,
                                        updateSnippetBinding = updateSnippetBinding,
                                        snippetId = selectedSnippetId,
                                        updateAutoRunCommands = updateAutoRunCommands,
                                        autoRunCommands = if (autoRunCommandsText.isEmpty()) emptyList() else autoRunCommandsText.split("\n").map { it.trimEnd('\r') },
                                        updateJumpHost = updateJumpHost,
                                        jumpHostId = selectedJumpHostId,
                                        updateColorScheme = updateColorScheme,
                                        colorSchemeName = colorSchemeName,
                                        updateFont = updateFont,
                                        customFont = customFont,
                                        updateFontSize = updateFontSize,
                                        fontSizeSp = fontSizeSp.toInt(),
                                        updateBackspaceMode = updateBackspaceMode,
                                        backspaceMode = backspaceMode,
                                        updateKeepAlive = updateKeepAlive,
                                        keepAliveSeconds = keepAliveSeconds,
                                        updateAntiIdle = updateAntiIdle,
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
                                        },
                                        updateNotes = updateNotes,
                                        notes = notesText
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("应用修改", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 卡片 1: 协议与凭据
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("1. 连接协议与认证凭据", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.5.sp)

                        // 协议
                        BatchToggleHeaderRow(
                            checked = updateProtocol,
                            onCheckedChange = { updateProtocol = it },
                            title = "统一连接协议"
                        )
                        if (updateProtocol) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ConnectionProtocol.entries.forEach { p ->
                                    val label = when (p) {
                                        ConnectionProtocol.SERIAL -> "USB 串口"
                                        ConnectionProtocol.LOCAL_SHELL -> "LOCAL SHELL"
                                        else -> p.name
                                    }
                                    CompactOptionChip(
                                        selected = protocol == p,
                                        label = label,
                                        onClick = { protocol = p }
                                    )
                                }
                            }
                        }

                        BatchToggleHeaderRow(
                            checked = updateLegacyAlgorithms,
                            onCheckedChange = { updateLegacyAlgorithms = it },
                            title = "统一兼容老旧 SSH 算法 (SHA-1/CBC)",
                            trailing = if (updateLegacyAlgorithms) {
                                {
                                    Switch(
                                        checked = legacyAlgorithmsEnabled,
                                        onCheckedChange = { legacyAlgorithmsEnabled = it },
                                        modifier = Modifier.scale(0.8f)
                                    )
                                }
                            } else null
                        )
                        if (updateLegacyAlgorithms) {
                            Text(
                                text = if (legacyAlgorithmsEnabled) "⚠️ 允许老旧设备的弱加密套件（降级风险）" else "仅允许现代强加密套件 (Curve25519 / AEAD)",
                                fontSize = 11.sp,
                                color = if (legacyAlgorithmsEnabled) LocalSshColors.current.warning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 关联凭据
                        BatchToggleHeaderRow(
                            checked = updateIdentity,
                            onCheckedChange = { updateIdentity = it },
                            title = "统一关联凭据 (Username / Password / Key)"
                        )
                        if (updateIdentity) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                CompactOptionChip(
                                    selected = selectedIdentityId == null,
                                    label = "不绑定凭据 (手动输入)",
                                    onClick = { selectedIdentityId = null }
                                )
                                availableIdentities.forEach { ident ->
                                    CompactOptionChip(
                                        selected = selectedIdentityId == ident.id,
                                        label = "${ident.title} (${ident.username})",
                                        onClick = { selectedIdentityId = ident.id }
                                    )
                                }
                            }
                        }
                    }
                }

                // 卡片 2: 高亮规则分组与自动化命令
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("2. 高亮规则分组与自动化执行", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.5.sp)

                        // 高亮规则分组
                        BatchToggleHeaderRow(
                            checked = updateHighlightGroup,
                            onCheckedChange = { updateHighlightGroup = it },
                            title = "统一高亮规则分组 (Highlight Group)"
                        )
                        if (updateHighlightGroup) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                CompactOptionChip(
                                    selected = selectedHighlightGroup == null,
                                    label = "默认/全部高亮规则",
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

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 1. 统一绑定脚本模板（全局动态同步）
                        BatchToggleHeaderRow(
                            checked = updateSnippetBinding,
                            onCheckedChange = { updateSnippetBinding = it },
                            title = "统一绑定脚本模板 (全局动态同步)"
                        )
                        if (updateSnippetBinding) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (selectedSnippetId == null) "选择绑定的模板（或设为无模板）：" else "当前选中：${availableSnippets.find { it.id == selectedSnippetId }?.title ?: "未知模板"}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selectedSnippetId != null) LocalSshColors.current.success else MaterialTheme.colorScheme.onSurface
                                        )
                                        TextButton(
                                            onClick = { showTemplatePickerModal = true },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("浏览全部 (${availableSnippets.size})", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        CompactOptionChip(
                                            selected = selectedSnippetId == null,
                                            label = "解除绑定 (无模板)",
                                            accentBorderColor = if (selectedSnippetId == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                                            accentTextColor = MaterialTheme.colorScheme.error,
                                            onClick = { selectedSnippetId = null }
                                        )

                                        availableSnippets.forEach { snip ->
                                            CompactOptionChip(
                                                selected = selectedSnippetId == snip.id,
                                                label = "🔗 ${snip.title}",
                                                onClick = { selectedSnippetId = snip.id }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 2. 统一独立自定义命令脚本
                        BatchToggleHeaderRow(
                            checked = updateAutoRunCommands,
                            onCheckedChange = { updateAutoRunCommands = it },
                            title = "统一自定义命令脚本 (独立文本覆盖)"
                        )
                        if (updateAutoRunCommands) {
                            // 1. 快捷脚本模板选择栏 (如果存在可用模板)
                            if (availableSnippets.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("快速调用脚本模板", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                            }
                                            TextButton(
                                                onClick = { showTemplatePickerModal = true },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text("浏览全部模板 (${availableSnippets.size})", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            availableSnippets.forEach { snip ->
                                                CompactOptionChip(
                                                    selected = false,
                                                    label = snip.title,
                                                    onClick = {
                                                        if (autoRunCommandsText.isBlank()) {
                                                            autoRunCommandsText = snip.command
                                                        } else {
                                                            pendingInsertSnippet = snip
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("自动执行命令 (每行一条)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    TextButton(
                                        onClick = { showTemplatePickerModal = true },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("浏览全部模板 (0)", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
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

                            // 3. 脚本编辑器
                            OutlinedTextField(
                                value = autoRunCommandsText,
                                onValueChange = { autoRunCommandsText = it },
                                placeholder = { Text("例如:\nsystem-view\ndisplay current-configuration\n[DELAY:1s]\n[SPACE]\n[ENTER]", color = MaterialTheme.colorScheme.outline) },
                                minLines = 2,
                                maxLines = 5,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                    color = LocalSshColors.current.success
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false
                                ),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedTextColor = LocalSshColors.current.success,
                                    unfocusedTextColor = LocalSshColors.current.success
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "💡 交换机/路由技巧：支持直接输入空行（发送回车）或空格行（发送空格）；针对 --More-- 分页，可直接插入 [SPACE] 宏翻页，或配合 [DELAY:1s] 延时等待长命令生成。",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp
                            )

                            // 3. 底部操作栏（清空、另存为模板）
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
                                        snippetSaveTitle = "批量运维自动化脚本"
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
                                    Text("另存为脚本模板", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 卡片 3: 所属文件夹与色彩标签
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("3. 文件夹与色彩标记", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.5.sp)

                        // 文件夹
                        BatchToggleHeaderRow(
                            checked = updateGroup,
                            onCheckedChange = { updateGroup = it },
                            title = "统一所属文件夹"
                        )
                        if (updateGroup) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                CompactOptionChip(
                                    selected = selectedGroupId == null,
                                    label = "未分组",
                                    onClick = { selectedGroupId = null }
                                )
                                availableGroups.forEach { g ->
                                    val path = getGroupDisplayPath(g, availableGroups)
                                    CompactOptionChip(
                                        selected = selectedGroupId == g.id,
                                        label = path,
                                        onClick = { selectedGroupId = g.id }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 色彩标签
                        BatchToggleHeaderRow(
                            checked = updateColorTag,
                            onCheckedChange = { updateColorTag = it },
                            title = "统一主机色彩标签"
                        )
                        if (updateColorTag) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                colorPresets.forEach { hex ->
                                    val isSelected = selectedColorTag.equals(hex, ignoreCase = true)
                                    val swatchColor = rememberParsedColor(hex, MaterialTheme.colorScheme.primary)
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .background(
                                                color = swatchColor,
                                                shape = CircleShape
                                            )
                                            .clickable { selectedColorTag = hex }
                                            .then(
                                                if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = swatchColor.bestContentColor(), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 卡片 4: 跳板机隧道
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("4. 跳板机隧道 (ProxyJump)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.5.sp)

                        BatchToggleHeaderRow(
                            checked = updateJumpHost,
                            onCheckedChange = { updateJumpHost = it },
                            title = "统一跳板机配置"
                        )
                        if (updateJumpHost) {
                            var batchJumpHostSearchQuery by remember { mutableStateOf("") }

                            OutlinedTextField(
                                value = batchJumpHostSearchQuery,
                                onValueChange = { batchJumpHostSearchQuery = it },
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
                                    if (batchJumpHostSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { batchJumpHostSearchQuery = "" },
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

                            val filteredJumpHosts = remember(availableHosts, batchJumpHostSearchQuery) {
                                if (batchJumpHostSearchQuery.isBlank()) {
                                    availableHosts
                                } else {
                                    availableHosts.filter {
                                        it.label.contains(batchJumpHostSearchQuery, ignoreCase = true) ||
                                                it.hostname.contains(batchJumpHostSearchQuery, ignoreCase = true) ||
                                                it.tags.any { t -> t.contains(batchJumpHostSearchQuery, ignoreCase = true) }
                                    }
                                }
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                        onClick = { selectedJumpHostId = jumpHost.id }
                                    )
                                }
                            }
                        }
                    }
                }

                // 卡片 5: 终端外观与字体
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("5. 终端配色与字体排版", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.5.sp)

                        // 配色主题
                        BatchToggleHeaderRow(
                            checked = updateColorScheme,
                            onCheckedChange = { updateColorScheme = it },
                            title = "统一配色主题"
                        )
                        if (updateColorScheme) {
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

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 字体
                        BatchToggleHeaderRow(
                            checked = updateFont,
                            onCheckedChange = { updateFont = it },
                            title = "统一等宽字体"
                        )
                        if (updateFont) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                availableFonts.forEach { f ->
                                    CompactOptionChip(
                                        selected = customFont == f.name,
                                        label = if (f.isCustom) "${f.name} (自定义)" else f.name,
                                        onClick = { customFont = f.name }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 字号与列宽双向换算
                        val density = LocalDensity.current
                        val containerWidthPx = LocalWindowInfo.current.containerSize.width
                        val screenWidthDp = with(density) { containerWidthPx.toDp().value }.coerceAtLeast(320f)
                        fun calcCols(sp: Float): Int = (screenWidthDp / (sp.coerceIn(6f, 32f) * 0.6f)).toInt().coerceIn(20, 240)
                        fun calcSp(cols: Int): Float = (screenWidthDp / (cols.coerceIn(20, 240) * 0.6f)).coerceIn(6f, 32f)

                        BatchToggleHeaderRow(
                            checked = updateFontSize,
                            onCheckedChange = { updateFontSize = it },
                            title = "统一字号与列宽",
                            trailing = if (updateFontSize) {
                                {
                                    Text(
                                        text = "${fontSizeSp.toInt()} sp ⇄ ${calcCols(fontSizeSp)} 列",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else null
                        )
                        if (updateFontSize) {
                            val currentCols = calcCols(fontSizeSp)
                            CompactSettingSubCard(title = "字号与列宽调节") {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                                        onValueChange = { fontSizeSp = it },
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
                                                onClick = { fontSizeSp = spVal.toFloat() }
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
                                        onValueChange = { fontSizeSp = calcSp(it.toInt()) },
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
                                                onClick = { fontSizeSp = calcSp(colVal) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 与全局设置一致的实时终端模拟预览
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "终端模拟预览 (随上方配色/字体/字号实时变化)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TerminalAppearanceSimulatorBox(
                                colorSchemeName = colorSchemeName,
                                fontName = customFont,
                                fontSizeSp = fontSizeSp,
                                selectionStyle = defaultSettings.selectionHighlightStyle,
                                selectionAlphaPercent = defaultSettings.selectionHighlightAlphaPercent
                            )
                        }
                    }
                }

                // 卡片 6: 退格模式、心跳保活与备注
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("6. 退格键、心跳保活与备注", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.5.sp)

                        // 退格模式
                        BatchToggleHeaderRow(
                            checked = updateBackspaceMode,
                            onCheckedChange = { updateBackspaceMode = it },
                            title = "统一退格键模式 (Backspace)"
                        )
                        if (updateBackspaceMode) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                CompactOptionChip(
                                    selected = backspaceMode == BackspaceMode.DEL_ASCII_127,
                                    label = "DEL (^?)",
                                    onClick = { backspaceMode = BackspaceMode.DEL_ASCII_127 }
                                )
                                CompactOptionChip(
                                    selected = backspaceMode == BackspaceMode.CTRL_H_ASCII_8,
                                    label = "Ctrl+H (^H)",
                                    onClick = { backspaceMode = BackspaceMode.CTRL_H_ASCII_8 }
                                )
                                CompactOptionChip(
                                    selected = backspaceMode == BackspaceMode.AUTO_ADAPT,
                                    label = "智能自适应",
                                    onClick = { backspaceMode = BackspaceMode.AUTO_ADAPT }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 心跳保活
                        BatchToggleHeaderRow(
                            checked = updateKeepAlive,
                            onCheckedChange = { updateKeepAlive = it },
                            title = "统一心跳保活间隔: ${keepAliveSeconds} 秒"
                        )
                        if (updateKeepAlive) {
                            Slider(
                                value = keepAliveSeconds.toFloat(),
                                onValueChange = { keepAliveSeconds = it.toInt() },
                                valueRange = 5f..60f,
                                steps = 10,
                                modifier = Modifier.height(28.dp)
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // VTY 防空闲踢线 (Anti-Idle)
                        BatchToggleHeaderRow(
                            checked = updateAntiIdle,
                            onCheckedChange = { updateAntiIdle = it },
                            title = "统一 VTY 防空闲踢线 (Anti-Idle)"
                        )
                        if (updateAntiIdle) {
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

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 备注
                        BatchToggleHeaderRow(
                            checked = updateNotes,
                            onCheckedChange = { updateNotes = it },
                            title = "统一配置备注说明"
                        )
                        if (updateNotes) {
                            Text("统一备注信息", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            OutlinedTextField(
                                value = notesText,
                                onValueChange = { notesText = it },
                                placeholder = { Text("输入统一备注信息", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // 弹窗 1: 另存为脚本模板弹窗
        if (showSaveAsSnippetDialog) {
            AlertDialog(
                onDismissRequest = { showSaveAsSnippetDialog = false },
                modifier = Modifier.imePadding(),
                title = { Text("另存为脚本模板", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("将当前输入的自动化脚本保存到常用代码片段库中，便于后续复用：", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = snippetSaveTitle,
                            onValueChange = { snippetSaveTitle = it },
                            label = { Text("模板名称", fontSize = 12.sp) },
                            placeholder = { Text("如: 常用巡检脚本", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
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
                        OutlinedTextField(
                            value = snippetSaveTag,
                            onValueChange = { snippetSaveTag = it },
                            label = { Text("分类标签", fontSize = 12.sp) },
                            placeholder = { Text("如: 登录脚本 / 运维", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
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
                                title = snippetSaveTitle.trim().ifBlank { "批量运维脚本模板" },
                                command = autoRunCommandsText.trim(),
                                description = snippetSaveDescription.trim(),
                                tags = listOf(snippetSaveTag.trim().ifBlank { "登录脚本" }),
                                isMacro = false
                            )
                            viewModel.saveSnippet(newSnip)
                            showSaveAsSnippetDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                    ) {
                        Text("保存模板", fontWeight = FontWeight.Bold)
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

        // 弹窗 2: 选择应用模板方式（追加或替换）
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

        // 弹窗 3: 全屏脚本模板浏览与搜索弹窗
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
                            subtitle = "从模板库中挑选并批量应用到所选主机",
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
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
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
                                                            text = "当前已选中",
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
                                                        updateAutoRunCommands = true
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
                                                        updateSnippetBinding = true
                                                        selectedSnippetId = snip.id
                                                        showTemplatePickerModal = false
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text("🔗 批量绑定此模板", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
    }
}
