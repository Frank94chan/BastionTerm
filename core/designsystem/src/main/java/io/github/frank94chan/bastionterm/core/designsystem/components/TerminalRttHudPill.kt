package io.github.frank94chan.bastionterm.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry

/**
 * 终端 TopAppBar 紧凑单行协议与 RTT 状态 HUD（严格遵守 `maxLines = 1, softWrap = false` 防变形铁律）。
 */
@Composable
fun TerminalRttHudPill(
    telemetry: TerminalTransportTelemetry,
    isConnected: Boolean,
    isConnecting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sshColors = LocalSshColors.current
    val colorScheme = MaterialTheme.colorScheme

    val (containerColor, contentColor, dotColor) = when {
        !isConnected && !isConnecting -> Triple(
            colorScheme.surfaceContainerHigh,
            colorScheme.onSurfaceVariant,
            colorScheme.error
        )
        isConnecting -> Triple(
            sshColors.warningContainer,
            sshColors.onWarningContainer,
            sshColors.warning
        )
        telemetry.isCleartext || (telemetry.packetLossPercent ?: 0f) >= 2f -> Triple(
            sshColors.warningContainer,
            sshColors.onWarningContainer,
            sshColors.warning
        )
        else -> Triple(
            sshColors.successContainer,
            sshColors.onSuccessContainer,
            sshColors.success
        )
    }

    val hudText = formatCompactHudLabel(telemetry, isConnected, isConnecting)

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(0.5.dp, contentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = hudText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

fun formatCompactHudLabel(
    telemetry: TerminalTransportTelemetry,
    isConnected: Boolean,
    isConnecting: Boolean
): String {
    val protoPrefix = when (telemetry.protocol) {
        ConnectionProtocol.SSH2 -> "SSH"
        ConnectionProtocol.MOSH -> "MOSH"
        ConnectionProtocol.TELNET -> if (telemetry.isCleartext) "TELNET 明文" else "TELNET TLS"
        ConnectionProtocol.SERIAL -> "SER"
        ConnectionProtocol.LOCAL_SHELL -> "LOCAL"
    }
    if (!isConnected) {
        return if (isConnecting) "$protoPrefix · 连接中" else "$protoPrefix · 离线"
    }
    return when (telemetry.protocol) {
        ConnectionProtocol.SERIAL -> {
            val baud = telemetry.serialBaudRate
            if (baud != null && baud > 0) "$protoPrefix · $baud" else protoPrefix
        }
        ConnectionProtocol.LOCAL_SHELL -> "LOCAL SH"
        else -> {
            val rtt = telemetry.rttMs
            if (rtt != null) "$protoPrefix · ${rtt}ms" else protoPrefix
        }
    }
}

@Composable
fun TerminalTelemetryDetailDialog(
    telemetry: TerminalTransportTelemetry,
    subtitle: String,
    isConnected: Boolean,
    onDismiss: () -> Unit
) {
    val sshColors = LocalSshColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "连接通道与质量诊断",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SingleLineBadge(
                        text = telemetry.protocol.name,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (telemetry.isCleartext) {
                        SingleLineBadge(
                            text = "⚠️ 明文传输",
                            containerColor = sshColors.warningContainer,
                            contentColor = sshColors.onWarningContainer
                        )
                    }
                }
                Text(
                    text = "连接状态: ${if (isConnected) "已连接" else "未连接 / 断开"}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                telemetry.rttMs?.let { rtt ->
                    Text(
                        text = "实时往返延迟 (RTT): $rtt ms",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (telemetry.protocol == ConnectionProtocol.MOSH) {
                    Text(
                        text = "UDP 漫游重绑定次数: ${telemetry.roamingCount}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    telemetry.packetLossPercent?.let { loss ->
                        Text(
                            text = "链路重传 / 丢包估算: ${String.format("%.1f", loss)}%",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                telemetry.detailText?.takeIf { it.isNotBlank() }?.let { detail ->
                    Text(
                        text = "传输参数: $detail",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", maxLines = 1, softWrap = false)
            }
        }
    )
}
