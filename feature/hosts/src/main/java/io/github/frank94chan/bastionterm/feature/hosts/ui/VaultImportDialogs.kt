package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ThemeMode
import io.github.frank94chan.bastionterm.core.model.VaultImportPreview

/**
 * 加密备份解密导入主密码对话框（第一步：输入主密码解密并生成冲突预览）
 */
@Composable
fun ImportVaultPasswordDialog(
    fileName: String = ".btvault 备份文件",
    isImporting: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirmImport: (masterPassword: String) -> Unit
) {
    var masterPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        modifier = Modifier.imePadding(),
        icon = { Icon(Icons.Default.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            ApplySecureDialogWindowPolicy(forceSecure = true)
            Text("解密备份文件", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "检测到加密资产备份 [$fileName]。请输入导出时设置的主密码，解密后可先核验冲突项与配置再确认写入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = masterPassword,
                    onValueChange = { masterPassword = it },
                    label = { Text("备份主密码 (Master Password)", fontSize = 12.sp) },
                    placeholder = { Text("请输入主密码", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    singleLine = true,
                    enabled = !isImporting,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码"
                            )
                        }
                    },
                    isError = errorMessage != null,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (isImporting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在进行 Argon2id 解密与冲突比对...", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmImport(masterPassword) },
                enabled = masterPassword.isNotEmpty() && !isImporting
            ) {
                Text("解密并预览", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isImporting
            ) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}

/**
 * `.btvault` 解密后的导入内容、UUID 冲突策略及 P4 `AppSettings` 确认弹窗（第二步）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportVaultPreviewDialog(
    preview: VaultImportPreview,
    isCommitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmImport: (strategy: ImportConflictStrategy, applyAppSettings: Boolean) -> Unit
) {
    val sshColors = LocalSshColors.current
    var selectedStrategy by remember(preview) { mutableStateOf(ImportConflictStrategy.SKIP) }
    var applyAppSettings by remember(preview) { mutableStateOf(preview.appSettingsSummary != null) }

    val strategyDescription = when (selectedStrategy) {
        ImportConflictStrategy.SKIP ->
            "保留本地已有条目不变；仅写入包内新增资产（新增主机可继续关联本地已存在凭据或分组）。"
        ImportConflictStrategy.KEEP_BOTH ->
            "对本地同 UUID 冲突条目生成新 UUID 副本并添加后缀 (1)，自动重映射包内凭据/密钥/跳板机外键。"
        ImportConflictStrategy.OVERWRITE ->
            "使用包内配置直接覆盖本地同 UUID 条目（谨慎选择，会替换本地对应修改）。"
    }

    AlertDialog(
        onDismissRequest = { if (!isCommitting) onDismiss() },
        modifier = Modifier.imePadding(),
        icon = {
            Icon(
                imageVector = if (preview.hasConflicts) Icons.Default.Warning else Icons.Default.LockOpen,
                contentDescription = null,
                tint = if (preview.hasConflicts) sshColors.warning else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            ApplySecureDialogWindowPolicy()
            Text("导入内容与冲突预览", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. 包内资产概览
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
                            text = "文件：${preview.fileName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SingleLineBadge(
                                text = "主机 ${preview.hostCount} 台",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (preview.groupCount > 0) {
                                SingleLineBadge(
                                    text = "分组 ${preview.groupCount} 个",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (preview.identityCount > 0) {
                                SingleLineBadge(
                                    text = "凭据 ${preview.identityCount} 个",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (preview.keyPairCount > 0) {
                                SingleLineBadge(
                                    text = "密钥 ${preview.keyPairCount} 个",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            if (preview.portForwardCount > 0) {
                                SingleLineBadge(
                                    text = "转发 ${preview.portForwardCount} 条",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (preview.snippetCount > 0) {
                                SingleLineBadge(
                                    text = "片段 ${preview.snippetCount} 个",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (preview.highlightRuleCount > 0) {
                                SingleLineBadge(
                                    text = "高亮 ${preview.highlightRuleCount} 条",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 2. 冲突明细或无冲突提示
                if (preview.hasConflicts) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = sshColors.warningContainer,
                        border = BorderStroke(1.dp, sshColors.warning.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "检测到本地 UUID 冲突",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = sshColors.onWarningContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                SingleLineBadge(
                                    text = "共 ${preview.totalConflictCount} 项",
                                    containerColor = sshColors.warning,
                                    contentColor = sshColors.onWarning
                                )
                            }
                            if (preview.conflictingHostCount > 0) {
                                Text(
                                    text = "冲突主机 (${preview.conflictingHostCount})：${preview.conflictingHostLabels.joinToString("、")}",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (preview.conflictingIdentityCount > 0) {
                                Text(
                                    text = "冲突凭据 (${preview.conflictingIdentityCount})：${preview.conflictingIdentityTitles.joinToString("、")}",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (preview.conflictingKeyPairCount > 0) {
                                Text(
                                    text = "冲突密钥 (${preview.conflictingKeyPairCount})：${preview.conflictingKeyAliases.joinToString("、")}",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (preview.conflictingGroupCount > 0) {
                                Text(
                                    text = "冲突分组 (${preview.conflictingGroupCount})：${preview.conflictingGroupNames.joinToString("、")}",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val otherConflicts = preview.conflictingPortForwardCount +
                                preview.conflictingSnippetCount +
                                preview.conflictingHighlightRuleCount
                            if (otherConflicts > 0) {
                                Text(
                                    text = "其余同 ID 冲突：转发 ${preview.conflictingPortForwardCount} 条 · 片段 ${preview.conflictingSnippetCount} 个 · 高亮 ${preview.conflictingHighlightRuleCount} 条",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer
                                )
                            }
                        }
                    }

                    // 3. 冲突处理策略
                    Text(
                        text = "选择冲突处理策略",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactOptionChip(
                            selected = selectedStrategy == ImportConflictStrategy.SKIP,
                            label = "跳过冲突",
                            enabled = !isCommitting,
                            onClick = { selectedStrategy = ImportConflictStrategy.SKIP }
                        )
                        CompactOptionChip(
                            selected = selectedStrategy == ImportConflictStrategy.KEEP_BOTH,
                            label = "保留两者",
                            enabled = !isCommitting,
                            accentBorderColor = if (selectedStrategy == ImportConflictStrategy.KEEP_BOTH) MaterialTheme.colorScheme.secondary else null,
                            accentTextColor = if (selectedStrategy == ImportConflictStrategy.KEEP_BOTH) MaterialTheme.colorScheme.secondary else null,
                            onClick = { selectedStrategy = ImportConflictStrategy.KEEP_BOTH }
                        )
                        CompactOptionChip(
                            selected = selectedStrategy == ImportConflictStrategy.OVERWRITE,
                            label = "覆盖已有",
                            enabled = !isCommitting,
                            accentBorderColor = if (selectedStrategy == ImportConflictStrategy.OVERWRITE) MaterialTheme.colorScheme.error else null,
                            accentTextColor = if (selectedStrategy == ImportConflictStrategy.OVERWRITE) MaterialTheme.colorScheme.error else null,
                            onClick = { selectedStrategy = ImportConflictStrategy.OVERWRITE }
                        )
                    }
                    Text(
                        text = strategyDescription,
                        fontSize = 11.5.sp,
                        color = if (selectedStrategy == ImportConflictStrategy.OVERWRITE) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        lineHeight = 16.sp
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = sshColors.successContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "未检测到本地 UUID 冲突，将直接新增全部资产入库。",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = sshColors.success,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 4. P4 全局偏好设置随包恢复卡片
                val settingsSummary = preview.appSettingsSummary
                if (settingsSummary != null) {
                    val themeLabel = when (settingsSummary.themeMode) {
                        ThemeMode.SYSTEM -> "跟随系统"
                        ThemeMode.LIGHT -> "浅色"
                        ThemeMode.DARK -> "深色"
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (applyAppSettings) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isCommitting) { applyAppSettings = !applyAppSettings }
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = applyAppSettings,
                                    onCheckedChange = if (!isCommitting) { checked -> applyAppSettings = checked } else null,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .scale(0.85f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "应用包内全局偏好设置",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                SingleLineBadge(
                                    text = "AppSettings",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    icon = Icons.Default.Settings
                                )
                            }
                            Text(
                                text = "主题: $themeLabel · 字体: ${settingsSummary.defaultFont} (${settingsSummary.defaultFontSizeSp}sp) · 额外按键: ${settingsSummary.extraKeysCount} 个 · 防空闲: ${settingsSummary.antiIdleMode.label}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp
                            )
                            if (applyAppSettings && (settingsSummary.fellBackBiometrics || settingsSummary.fellBackFontFrom != null)) {
                                val fallbackNotices = buildList {
                                    if (settingsSummary.fellBackBiometrics) {
                                        add("本机未录入生物识别/锁屏凭据，已自动关闭应用锁防锁死")
                                    }
                                    if (settingsSummary.fellBackFontFrom != null) {
                                        add("缺失字体「${settingsSummary.fellBackFontFrom}」，将回退系统等宽字体")
                                    }
                                }
                                Text(
                                    text = "设备兼容适配：${fallbackNotices.joinToString("；")}",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (isCommitting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在执行事务化合并写入...", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            val isDestructiveOverwrite = preview.hasConflicts && selectedStrategy == ImportConflictStrategy.OVERWRITE
            Button(
                onClick = { onConfirmImport(selectedStrategy, applyAppSettings) },
                enabled = !isCommitting,
                colors = if (isDestructiveOverwrite) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(
                    text = if (isDestructiveOverwrite) "确认覆盖导入" else "确认导入",
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCommitting) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}
