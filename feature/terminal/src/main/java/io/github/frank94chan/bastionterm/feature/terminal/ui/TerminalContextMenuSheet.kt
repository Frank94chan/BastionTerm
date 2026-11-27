package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import androidx.compose.material3.MaterialTheme

/**
 * 终端长按与快捷操作底部菜单 (Terminal Context Action Menu)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalContextMenuSheet(
    hasSelection: Boolean,
    supportsSftp: Boolean = true,
    supportsPortForwarding: Boolean = true,
    onOpenSftp: () -> Unit,
    onOpenPortForward: () -> Unit,
    onCopy: () -> Unit,
    onOpenFullBufferEditor: () -> Unit,
    onPaste: () -> Unit,
    onSendCtrlC: () -> Unit,
    onClearScreen: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSnippets: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "终端快捷操作",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            // 第 0 组：SFTP 文件管理与端口转发隧道
            if (supportsSftp || supportsPortForwarding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ContextMenuItemCard(
                        icon = Icons.Default.FolderOpen,
                        title = "SFTP 文件传输",
                        subtitle = if (supportsSftp) "浏览目录、上传与下载文件" else "仅 SSH2 会话可用",
                        tint = if (supportsSftp) LocalSshColors.current.warning else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (supportsSftp) {
                                onDismiss()
                                onOpenSftp()
                            }
                        }
                    )

                    ContextMenuItemCard(
                        icon = Icons.AutoMirrored.Filled.AltRoute,
                        title = "端口转发隧道",
                        subtitle = if (supportsPortForwarding) "管理 Local / Remote / SOCKS5" else "仅 SSH2 会话可用",
                        tint = if (supportsPortForwarding) LocalSshColors.current.info else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (supportsPortForwarding) {
                                onDismiss()
                                onOpenPortForward()
                            }
                        }
                    )
                }
            }

            // 第 1 组：文本选取与编辑器
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContextMenuItemCard(
                    icon = Icons.Default.ContentCopy,
                    title = if (hasSelection) "复制所选" else "复制全部",
                    subtitle = if (hasSelection) "复制已高亮选取的文本" else "复制当前终端所有内容",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCopy()
                        onDismiss()
                    }
                )

                ContextMenuItemCard(
                    icon = Icons.Default.EditNote,
                    title = "全量编辑器",
                    subtitle = "提取全部历史进文本编辑器",
                    tint = LocalSshColors.current.success,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenFullBufferEditor()
                    }
                )
            }

            // 第 2 组：粘贴与中断
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContextMenuItemCard(
                    icon = Icons.Default.ContentPaste,
                    title = "粘贴",
                    subtitle = "粘贴剪贴板至当前终端",
                    tint = LocalSshColors.current.warning,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onPaste()
                        onDismiss()
                    }
                )

                ContextMenuItemCard(
                    icon = Icons.Default.Cancel,
                    title = "发送 Ctrl+C",
                    subtitle = "终止当前前台正在执行的任务",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onSendCtrlC()
                        onDismiss()
                    }
                )
            }

            // 第 3 组：清屏、搜索、代码片段与设置
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContextMenuItemCard(
                    icon = Icons.Default.DeleteSweep,
                    title = "清空屏幕",
                    subtitle = "清空当前终端视口",
                    tint = LocalSshColors.current.accent,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onClearScreen()
                        onDismiss()
                    }
                )

                ContextMenuItemCard(
                    icon = Icons.Default.Search,
                    title = "查找文本",
                    subtitle = "搜索历史与屏幕输出",
                    tint = LocalSshColors.current.warning,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenSearch()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContextMenuItemCard(
                    icon = Icons.Default.Code,
                    title = "代码片段",
                    subtitle = "常用脚本与命令库",
                    tint = LocalSshColors.current.info,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenSnippets()
                    }
                )

                ContextMenuItemCard(
                    icon = Icons.Default.Tune,
                    title = "显示设置",
                    subtitle = "字号、配色与排版调整",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ContextMenuItemCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tint.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
