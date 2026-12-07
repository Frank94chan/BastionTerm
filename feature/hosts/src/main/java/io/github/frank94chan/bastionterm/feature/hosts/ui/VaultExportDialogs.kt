package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberSoftFolderAccent
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection

/**
 * 加密备份导出与子集分享对话框：
 * - 支持全量备份，或按主机分组（含可选未分组主机）导出团队资产子集
 * - 选择子集导出后进入 [ExportPreviewDialog] 进行外键依赖与共用凭据风控核验，再执行 Argon2id 打包
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportVaultDialog(
    groups: List<HostGroup>,
    hosts: List<Host>,
    pendingPreview: PendingVaultExportPreview? = null,
    isExporting: Boolean = false,
    onDismiss: () -> Unit,
    onExportAllToFile: (masterPassword: String, selection: VaultExportSelection) -> Unit,
    onShareAll: (masterPassword: String, selection: VaultExportSelection) -> Unit,
    onRequestSubsetPreview: (selection: VaultExportSelection, targetAction: ExportTargetAction) -> Unit,
    onDismissPreview: () -> Unit,
    onConfirmSubsetExport: (masterPassword: String) -> Unit
) {
    var exportAll by remember { mutableStateOf(true) }
    var includeAppSettings by remember { mutableStateOf(true) }
    var selectedGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var includeUngroupedHosts by remember { mutableStateOf(false) }
    var masterPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val selection = remember(exportAll, selectedGroupIds, includeUngroupedHosts, includeAppSettings) {
        if (exportAll) {
            VaultExportSelection(
                exportAll = true,
                includeAppSettings = includeAppSettings
            )
        } else {
            VaultExportSelection(
                exportAll = false,
                selectedGroupIds = selectedGroupIds,
                includeUngroupedHosts = includeUngroupedHosts,
                includeAppSettings = includeAppSettings
            )
        }
    }

    val isPasswordValid = masterPassword.isNotEmpty() && masterPassword == confirmPassword
    val canSubmit = isPasswordValid && !selection.isSubsetSelectionEmpty && !isExporting

    if (pendingPreview != null) {
        ExportPreviewDialog(
            plan = pendingPreview.plan,
            targetAction = pendingPreview.targetAction,
            isPacking = isExporting,
            onDismiss = onDismissPreview,
            onConfirmExport = { onConfirmSubsetExport(masterPassword) }
        )
        return
    }

    val flattenedGroups = remember(groups) { flattenGroupsHierarchically(groups) }
    val directHostCountByGroup = remember(hosts) {
        hosts.filter { !it.groupId.isNullOrBlank() }.groupingBy { it.groupId!! }.eachCount()
    }
    val ungroupedHostCount = remember(hosts) { hosts.count { it.groupId.isNullOrBlank() } }
    val selectedPrimaryHostCount = remember(hosts, exportAll, selectedGroupIds, includeUngroupedHosts) {
        if (exportAll) {
            hosts.size
        } else {
            hosts.count { host ->
                val gid = host.groupId?.takeIf { it.isNotBlank() }
                (gid != null && gid in selectedGroupIds) || (includeUngroupedHosts && gid == null)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        modifier = Modifier.imePadding(),
        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            ApplySecureDialogWindowPolicy(forceSecure = true)
            Text("加密备份与导出 (.btvault)", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (exportAll) {
                        "采用 Argon2id + AES-256-GCM 加密打包全库主机、分组、凭据、私钥、端口转发、代码片段与高亮规则。"
                    } else {
                        "按所选分组导出团队资产子集，并在打包前自动追踪跳板机链与共用凭据依赖弹窗确认。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 导出模式切换
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactOptionChip(
                        selected = exportAll,
                        label = "全量备份 (${hosts.size})",
                        enabled = !isExporting,
                        onClick = {
                            exportAll = true
                            includeAppSettings = true
                        }
                    )
                    CompactOptionChip(
                        selected = !exportAll,
                        label = "按分组子集导出",
                        enabled = !isExporting,
                        onClick = {
                            exportAll = false
                            includeAppSettings = false
                        }
                    )
                }

                // 按分组选择面板
                if (!exportAll) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "选择导出分组",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    selectedGroupIds = groups.map { it.id }.toSet()
                                    includeUngroupedHosts = ungroupedHostCount > 0
                                },
                                enabled = !isExporting && (groups.isNotEmpty() || ungroupedHostCount > 0),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("全选", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                            TextButton(
                                onClick = {
                                    selectedGroupIds = emptySet()
                                    includeUngroupedHosts = false
                                },
                                enabled = !isExporting && !selection.isSubsetSelectionEmpty,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("清空", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (flattenedGroups.isEmpty() && ungroupedHostCount == 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "暂无可供选择的主机或分组",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 190.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 4.dp)
                            ) {
                                flattenedGroups.forEach { node ->
                                    val isChecked = node.group.id in selectedGroupIds
                                    val directCount = directHostCountByGroup[node.group.id] ?: 0
                                    val toggleGroup = {
                                        val subtreeIds = getAllDescendantGroupIds(node.group.id, groups)
                                        selectedGroupIds = if (isChecked) {
                                            selectedGroupIds - subtreeIds
                                        } else {
                                            selectedGroupIds + subtreeIds
                                        }
                                    }
                                    GroupCheckRow(
                                        checked = isChecked,
                                        enabled = !isExporting,
                                        title = node.group.name,
                                        depth = node.depth,
                                        hostCount = directCount,
                                        dotColor = rememberSoftFolderAccent(
                                            node.group.colorHex,
                                            MaterialTheme.colorScheme.primary
                                        ),
                                        onToggle = toggleGroup
                                    )
                                }
                                if (ungroupedHostCount > 0) {
                                    if (flattenedGroups.isNotEmpty()) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    GroupCheckRow(
                                        checked = includeUngroupedHosts,
                                        enabled = !isExporting,
                                        title = "未分组主机",
                                        depth = 0,
                                        hostCount = ungroupedHostCount,
                                        dotColor = MaterialTheme.colorScheme.outline,
                                        onToggle = { includeUngroupedHosts = !includeUngroupedHosts }
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = if (selection.isSubsetSelectionEmpty) {
                            "请至少勾选一个分组（勾选父分组会联动子分组，可单独取消子分组）"
                        } else {
                            "已选 ${selectedGroupIds.size} 个分组${if (includeUngroupedHosts) " + 未分组" else ""} · 直接命中 $selectedPrimaryHostCount 台主机"
                        },
                        fontSize = 11.sp,
                        color = if (selection.isSubsetSelectionEmpty) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                OutlinedTextField(
                    value = masterPassword,
                    onValueChange = { masterPassword = it },
                    label = { Text("设置主密码 (Master Password)", fontSize = 12.sp) },
                    placeholder = { Text("请输入导出主密码", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    singleLine = true,
                    enabled = !isExporting,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("确认主密码", fontSize = 12.sp) },
                    placeholder = { Text("请再次输入主密码", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    singleLine = true,
                    enabled = !isExporting,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = confirmPassword.isNotEmpty() && masterPassword != confirmPassword,
                    modifier = Modifier.fillMaxWidth()
                )
                if (confirmPassword.isNotEmpty() && masterPassword != confirmPassword) {
                    Text("两次输入的密码不一致", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isExporting) { includeAppSettings = !includeAppSettings }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "随包备份全局偏好设置 (AppSettings)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "包含字体字号、主题、额外按键栏、防空闲与自动重连策略（全量默认开，子集默认关）",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = includeAppSettings,
                            onCheckedChange = if (!isExporting) { checked -> includeAppSettings = checked } else null,
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                }

                if (isExporting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在进行 Argon2id 加密打包...", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (exportAll) {
                            onExportAllToFile(masterPassword, selection)
                        } else {
                            onRequestSubsetPreview(selection, ExportTargetAction.SAVE_TO_FILE)
                        }
                    },
                    enabled = canSubmit
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (exportAll) "保存文件" else "核验并保存",
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Button(
                    onClick = {
                        if (exportAll) {
                            onShareAll(masterPassword, selection)
                        } else {
                            onRequestSubsetPreview(selection, ExportTargetAction.SHARE)
                        }
                    },
                    enabled = canSubmit
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (exportAll) "系统分享" else "核验并分享",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isExporting) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}

@Composable
private fun GroupCheckRow(
    checked: Boolean,
    enabled: Boolean,
    title: String,
    depth: Int,
    hostCount: Int,
    dotColor: androidx.compose.ui.graphics.Color,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(start = (6 + depth * 14).dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = if (enabled) { _ -> onToggle() } else null,
            modifier = Modifier
                .size(26.dp)
                .scale(0.85f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            fontSize = 12.5.sp,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(6.dp))
        SingleLineBadge(
            text = "$hostCount 台",
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 子集导出前的 FK 外键闭包与跨边界风控预览确认弹窗。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportPreviewDialog(
    plan: VaultExportPlan,
    targetAction: ExportTargetAction,
    isPacking: Boolean,
    onDismiss: () -> Unit,
    onConfirmExport: () -> Unit
) {
    val sshColors = LocalSshColors.current

    AlertDialog(
        onDismissRequest = { if (!isPacking) onDismiss() },
        modifier = Modifier.imePadding(),
        icon = {
            Icon(
                imageVector = if (plan.hasCrossBoundaryRisk) Icons.Default.Warning else Icons.Default.Folder,
                contentDescription = null,
                tint = if (plan.hasCrossBoundaryRisk) sshColors.warning else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            ApplySecureDialogWindowPolicy()
            Text("子集导出关联依赖确认", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. 导出内容概览卡片
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "导出范围：${plan.selectedGroupNames.joinToString("、")}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (plan.ancestorGroupOnlyNames.isNotEmpty()) {
                            Text(
                                text = "另含上级目录结构（不含其下主机）：${plan.ancestorGroupOnlyNames.joinToString("、")}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SingleLineBadge(
                                text = "主机 ${plan.payload.hosts.size} 台",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (plan.pulledJumpHostCount > 0) {
                                SingleLineBadge(
                                    text = "跨组跳板 ${plan.pulledJumpHostCount} 台",
                                    containerColor = sshColors.warningContainer,
                                    contentColor = sshColors.onWarningContainer,
                                    icon = Icons.Default.AltRoute
                                )
                            }
                            SingleLineBadge(
                                text = "凭据 ${plan.identityNotices.size} 个",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            SingleLineBadge(
                                text = "密钥 ${plan.keyPairNotices.size} 个",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            if (plan.payload.portForwards.isNotEmpty()) {
                                SingleLineBadge(
                                    text = "端口转发 ${plan.payload.portForwards.size} 条",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (plan.payload.snippets.isNotEmpty()) {
                                SingleLineBadge(
                                    text = "片段 ${plan.payload.snippets.size} 个",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (plan.payload.highlightRules.isNotEmpty()) {
                                SingleLineBadge(
                                    text = "高亮规则 ${plan.payload.highlightRules.size} 条",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (plan.includesAppSettings) {
                                SingleLineBadge(
                                    text = "含全局偏好设置",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                // 2. 跨边界风险预警横幅
                if (plan.hasCrossBoundaryRisk) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = sshColors.warningContainer,
                        border = BorderStroke(1.dp, sshColors.warning.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "检测到跨分组跳板机或共用凭据/密钥",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = sshColors.onWarningContainer
                            )
                            Text(
                                text = "以下关联资产会被一并加密打包进 .btvault 文件。请确认其中不包含你的私人主力凭据后再继续：",
                                fontSize = 11.5.sp,
                                color = sshColors.onWarningContainer,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // 3. 跨分组拖入的跳板机列表
                if (plan.pulledJumpHostNotices.isNotEmpty()) {
                    Text(
                        text = "跨分组拖入的跳板机 (${plan.pulledJumpHostNotices.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    plan.pulledJumpHostNotices.forEach { notice ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(0.5.dp, sshColors.warning.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = notice.host.label,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    SingleLineBadge(
                                        text = "跨组跳板",
                                        containerColor = sshColors.warningContainer,
                                        contentColor = sshColors.onWarningContainer,
                                        icon = Icons.Default.AltRoute
                                    )
                                }
                                Text(
                                    text = "${notice.host.hostname}:${notice.host.port} · 原分组: ${notice.sourceGroupPath}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "引用自: ${notice.referencedByHostLabels.joinToString("、")}（已自动剥离原分组、端口转发及个人备注/脚本）",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }

                // 4. 将随包导出的凭据明细
                if (plan.identityNotices.isNotEmpty()) {
                    Text(
                        text = "随包导出的凭据 (${plan.identityNotices.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    plan.identityNotices.forEach { notice ->
                        val authLabel = when (notice.identity.authType) {
                            AuthType.PASSWORD -> "密码"
                            AuthType.KEY -> "密钥"
                            AuthType.HARDWARE_KEY -> "硬件密钥"
                            AuthType.NONE -> "无认证"
                        }
                        val hasSecret = !notice.identity.plainPassword.isNullOrEmpty() ||
                            !notice.identity.passphrase.isNullOrEmpty()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(
                                0.5.dp,
                                if (notice.hasCrossBoundaryRisk) sshColors.warning.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = notice.identity.title,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    SingleLineBadge(
                                        text = authLabel,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        icon = Icons.Default.Password
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (notice.sharedWithUnselectedCount > 0) {
                                        SingleLineBadge(
                                            text = "与 ${notice.sharedWithUnselectedCount} 台未选主机共用",
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    if (notice.isPulledByJumpHostOnly) {
                                        SingleLineBadge(
                                            text = "仅由跨组跳板机引入",
                                            containerColor = sshColors.warningContainer,
                                            contentColor = sshColors.onWarningContainer
                                        )
                                    }
                                    if (hasSecret) {
                                        SingleLineBadge(
                                            text = "含口令明文",
                                            containerColor = sshColors.warningContainer,
                                            contentColor = sshColors.onWarningContainer
                                        )
                                    }
                                }
                                Text(
                                    text = "用户名: ${notice.identity.username} · 用于: ${notice.referencedByHostLabels.joinToString("、")}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 5. 将随包导出的私钥明细
                if (plan.keyPairNotices.isNotEmpty()) {
                    Text(
                        text = "随包导出的私钥 (${plan.keyPairNotices.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    plan.keyPairNotices.forEach { notice ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(
                                0.5.dp,
                                if (notice.hasCrossBoundaryRisk) sshColors.warning.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = notice.keyPair.alias,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    SingleLineBadge(
                                        text = notice.keyPair.keyType.name,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        icon = Icons.Default.Key
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (notice.sharedWithUnselectedCount > 0) {
                                        SingleLineBadge(
                                            text = "与 ${notice.sharedWithUnselectedCount} 台未选主机共用",
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    if (notice.sharedWithOtherIdentitiesCount > 0) {
                                        SingleLineBadge(
                                            text = "被其他 ${notice.sharedWithOtherIdentitiesCount} 个未导出凭据绑定",
                                            containerColor = sshColors.warningContainer,
                                            contentColor = sshColors.onWarningContainer
                                        )
                                    }
                                    if (notice.isPulledByJumpHostOnly) {
                                        SingleLineBadge(
                                            text = "仅由跨组跳板机引入",
                                            containerColor = sshColors.warningContainer,
                                            contentColor = sshColors.onWarningContainer
                                        )
                                    }
                                    if (!notice.keyPair.passphrase.isNullOrEmpty()) {
                                        SingleLineBadge(
                                            text = "含私钥口令",
                                            containerColor = sshColors.warningContainer,
                                            contentColor = sshColors.onWarningContainer
                                        )
                                    }
                                }
                                Text(
                                    text = "指纹: ${notice.keyPair.fingerprintSha256}",
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "绑定凭据: ${notice.referencedByIdentityTitles.joinToString("、")}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (plan.hasCrossBoundaryRisk) {
                    Text(
                        text = "提示：若上方列表中存在不想共享的个人凭据或私人跳板机，请点击「返回修改」并在主机配置中改绑团队专用凭据后再导出。",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }

                if (isPacking) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在进行 Argon2id 加密打包...", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmExport,
                enabled = !isPacking,
                colors = if (plan.hasCrossBoundaryRisk) {
                    ButtonDefaults.buttonColors(
                        containerColor = sshColors.warning,
                        contentColor = sshColors.onWarning
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(
                    text = if (targetAction == ExportTargetAction.SAVE_TO_FILE) "确认保存" else "确认分享",
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPacking) {
                Text("返回修改", maxLines = 1, softWrap = false)
            }
        }
    )
}
