package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.components.bestContentColor
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberParsedColor
import io.github.frank94chan.bastionterm.core.designsystem.components.resolveFolderBadgeColors
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity

/**
 * 紧凑型主机卡片项（点击直接连接、长按弹出操作提示框、上下高度紧凑）
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HostItemCard(
    host: Host,
    identity: Identity?,
    group: HostGroup? = null,
    groupDisplayPath: String? = null,
    customTag: String? = null,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val sshColors = LocalSshColors.current
    val accentBadgeColor = rememberParsedColor(host.colorTagHex, colorScheme.primaryContainer)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) colorScheme.secondaryContainer else colorScheme.surfaceContainerLow,
            contentColor = colorScheme.onSurface
        ),
        border = BorderStroke(0.5.dp, if (isSelected) colorScheme.primary else colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colorScheme.primary,
                        checkmarkColor = colorScheme.surface
                    ),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = accentBadgeColor,
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = null,
                    tint = accentBadgeColor.bestContentColor(),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = host.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (group != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val folderLabelText = groupDisplayPath?.takeIf { it.isNotBlank() } ?: group.name
                        val isDarkTheme = colorScheme.surface.luminance() < 0.5f
                        val rawGroupColor = rememberParsedColor(group.colorHex, colorScheme.primary)
                        val badgeColors = remember(rawGroupColor, colorScheme.surfaceContainerLow, isDarkTheme) {
                            resolveFolderBadgeColors(
                                rawAccent = rawGroupColor,
                                cardSurface = colorScheme.surfaceContainerLow,
                                isDarkTheme = isDarkTheme
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = badgeColors.containerColor,
                            border = BorderStroke(0.5.dp, badgeColors.borderColor),
                            modifier = Modifier.widthIn(max = 188.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = badgeColors.iconColor,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = folderLabelText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = badgeColors.textColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val fallbackTag = customTag ?: if (group == null) host.tags.firstOrNull() else null
                    if (!fallbackTag.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        SingleLineBadge(
                            text = fallbackTag,
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = colorScheme.primary,
                            modifier = Modifier.widthIn(max = 90.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val endpointSubtitle = when (host.protocol) {
                        ConnectionProtocol.SERIAL -> host.serialConfig?.let { "USB · ${it.formatSummary()}" } ?: "USB OTG 串口"
                        ConnectionProtocol.LOCAL_SHELL -> "Android 沙盒 /system/bin/sh"
                        ConnectionProtocol.TELNET -> "telnet://${host.hostname}:${host.port}"
                        ConnectionProtocol.MOSH -> "mosh://${identity?.username ?: "root"}@${host.hostname}:${host.port}"
                        ConnectionProtocol.SSH2 -> "${identity?.username ?: "root"}@${host.hostname}:${host.port}"
                    }
                    Text(
                        text = endpointSubtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (host.protocol != ConnectionProtocol.SSH2) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val isCleartextTelnet = host.protocol == ConnectionProtocol.TELNET && host.telnetConfig?.useTls != true
                        val (protoBg, protoFg) = if (isCleartextTelnet) {
                            sshColors.warningContainer to sshColors.onWarningContainer
                        } else {
                            sshColors.infoContainer to sshColors.onInfoContainer
                        }
                        val protoText = when (host.protocol) {
                            ConnectionProtocol.MOSH -> "MOSH"
                            ConnectionProtocol.SERIAL -> "串口"
                            ConnectionProtocol.TELNET -> if (isCleartextTelnet) "⚠️ TELNET明文" else "TELNET TLS"
                            ConnectionProtocol.LOCAL_SHELL -> "LOCAL"
                            ConnectionProtocol.SSH2 -> "SSH2"
                        }
                        SingleLineBadge(
                            text = protoText,
                            containerColor = protoBg,
                            contentColor = protoFg
                        )
                    }

                    // 认证微徽标
                    if (identity != null && host.protocol != ConnectionProtocol.SERIAL && host.protocol != ConnectionProtocol.LOCAL_SHELL) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val (authBg, authFg) = when (identity.authType) {
                            AuthType.KEY -> sshColors.successContainer to sshColors.onSuccessContainer
                            AuthType.HARDWARE_KEY -> sshColors.accentContainer to sshColors.onAccentContainer
                            else -> colorScheme.surfaceContainerHighest to colorScheme.onSurfaceVariant
                        }
                        SingleLineBadge(
                            text = when (identity.authType) {
                                AuthType.KEY -> "🔑 密钥"
                                AuthType.PASSWORD -> "🔒 密码"
                                AuthType.HARDWARE_KEY -> "🛡️ FIDO2"
                                AuthType.NONE -> "无凭据"
                            },
                            containerColor = authBg,
                            contentColor = authFg
                        )
                    }

                    // 跳板机微徽标
                    if (!host.jumpHostId.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        SingleLineBadge(
                            text = "🔀 跳板",
                            containerColor = sshColors.warningContainer,
                            contentColor = sshColors.onWarningContainer
                        )
                    }

                    // 登录自动执行脚本微徽标
                    if (host.autoRunCommands.isNotEmpty() || !host.snippetId.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        SingleLineBadge(
                            text = "⚡ 自动脚本",
                            containerColor = sshColors.infoContainer,
                            contentColor = sshColors.onInfoContainer
                        )
                    }
                }
            }

            // 右侧轻量前进箭头
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * 长按主机操作菜单提示框（运行、编辑、移动、多选、删除）
 */
@Composable
fun HostActionDialog(
    host: Host,
    onDismiss: () -> Unit,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onMoveToFolder: () -> Unit,
    onMultiSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val sshColors = LocalSshColors.current
    val accentBadgeColor = rememberParsedColor(host.colorTagHex, colorScheme.primaryContainer)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerLow,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(12.dp)
                        .background(
                            color = accentBadgeColor,
                            shape = CircleShape
                        )
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = host.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${host.hostname}:${host.port} (${host.protocol})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!host.jumpHostId.isNullOrEmpty() || host.autoRunCommands.isNotEmpty() || !host.snippetId.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!host.jumpHostId.isNullOrEmpty()) {
                                SingleLineBadge(
                                    text = "🔀 跳板",
                                    containerColor = sshColors.warningContainer,
                                    contentColor = sshColors.onWarningContainer
                                )
                            }
                            if (host.autoRunCommands.isNotEmpty() || !host.snippetId.isNullOrEmpty()) {
                                SingleLineBadge(
                                    text = "⚡ 自动脚本",
                                    containerColor = sshColors.infoContainer,
                                    contentColor = sshColors.onInfoContainer
                                )
                            }
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. 立即连接
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConnect() },
                    shape = RoundedCornerShape(8.dp),
                    color = colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("立即连接终端", fontSize = 14.sp, color = colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                }

                // 2. 修改配置
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEdit() },
                    shape = RoundedCornerShape(8.dp),
                    color = colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = sshColors.success, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("修改配置信息", fontSize = 14.sp, color = colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                }

                // 3. 移动至文件夹
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onMoveToFolder() },
                    shape = RoundedCornerShape(8.dp),
                    color = colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, tint = sshColors.warning, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("移动到文件夹", fontSize = 14.sp, color = colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                }

                // 4. 多选模式
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onMultiSelect() },
                    shape = RoundedCornerShape(8.dp),
                    color = colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SelectAll, contentDescription = null, tint = colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("批量多选", fontSize = 14.sp, color = colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                }

                // 5. 删除主机
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDelete() },
                    shape = RoundedCornerShape(8.dp),
                    color = colorScheme.errorContainer.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = colorScheme.error, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("删除服务器", fontSize = 14.sp, color = colorScheme.error, fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    )
}
