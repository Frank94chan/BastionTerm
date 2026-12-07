package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.MoshConfig
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.SerialFlowControl
import io.github.frank94chan.bastionterm.core.model.SerialParity
import io.github.frank94chan.bastionterm.core.model.SerialStopBits
import io.github.frank94chan.bastionterm.core.model.TelnetConfig
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SerialProtocolConfigCard(
    config: SerialConfig,
    usbDevices: List<UsbSerialDeviceDescriptor>,
    onConfigChange: (SerialConfig) -> Unit,
    onRefreshUsb: () -> Unit,
    onRequestUsbPermission: (Int) -> Unit
) {
    val sshColors = LocalSshColors.current
    var customBaudText by remember(config.baudRate) { mutableStateOf(config.baudRate.toString()) }
    val baudPresets = listOf(9600, 19200, 38400, 57600, 115200, 921600)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "USB OTG 串口参数 (${config.formatSummary()})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = onRefreshUsb,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("扫描 USB", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }
            }

            Text("波特率 (Baud Rate)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                baudPresets.forEach { baud ->
                    CompactOptionChip(
                        selected = config.baudRate == baud,
                        label = "$baud",
                        onClick = { onConfigChange(config.copy(baudRate = baud)) }
                    )
                }
            }

            OutlinedTextField(
                value = customBaudText,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }
                    customBaudText = filtered
                    filtered.toIntOrNull()?.takeIf { it in 300..3_000_000 }?.let { b ->
                        onConfigChange(config.copy(baudRate = b))
                    }
                },
                label = { Text("自定义波特率") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Text("数据位 / 校验 / 停止位", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(5, 6, 7, 8).forEach { bits ->
                    CompactOptionChip(
                        selected = config.dataBits == bits,
                        label = "${bits}位",
                        onClick = { onConfigChange(config.copy(dataBits = bits)) }
                    )
                }
                SerialParity.entries.forEach { p ->
                    CompactOptionChip(
                        selected = config.parity == p,
                        label = p.name,
                        onClick = { onConfigChange(config.copy(parity = p)) }
                    )
                }
                listOf(
                    SerialStopBits.ONE to "1 停止位",
                    SerialStopBits.ONE_POINT_FIVE to "1.5 停止位",
                    SerialStopBits.TWO to "2 停止位"
                ).forEach { (sb, label) ->
                    CompactOptionChip(
                        selected = config.stopBits == sb,
                        label = label,
                        onClick = { onConfigChange(config.copy(stopBits = sb)) }
                    )
                }
            }

            Text("硬件流控 (Flow Control)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SerialFlowControl.entries.forEach { fc ->
                    CompactOptionChip(
                        selected = config.flowControl == fc,
                        label = fc.name,
                        onClick = { onConfigChange(config.copy(flowControl = fc)) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("本地回显 (Local Echo)", fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = config.localEcho,
                    onCheckedChange = { onConfigChange(config.copy(localEcho = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("回车附带换行 (CR -> CRLF)", fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = config.sendCrLf,
                    onCheckedChange = { onConfigChange(config.copy(sendCrLf = it)) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("可选绑定 USB 串口设备 (未插线时连接将动态弹出选择)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (usbDevices.isEmpty()) {
                Text(
                    text = "当前未检测到在线 USB OTG 串口转换器 (支持 FTDI / CH34x / CP210x / PL2303 / CDC)。",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                usbDevices.forEach { dev ->
                    val bound = config.preferredVendorId == dev.vendorId && config.preferredProductId == dev.productId
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (bound) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (bound) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Usb, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dev.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "驱动: ${dev.driverName} · ${if (dev.hasPermission) "已授权" else "待授权"}",
                                    fontSize = 11.sp,
                                    color = if (dev.hasPermission) sshColors.success else sshColors.warning
                                )
                            }
                            if (!dev.hasPermission) {
                                OutlinedButton(
                                    onClick = { onRequestUsbPermission(dev.deviceId) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("授权", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            OutlinedButton(
                                onClick = {
                                    if (bound) {
                                        onConfigChange(
                                            config.copy(
                                                preferredVendorId = null,
                                                preferredProductId = null,
                                                preferredSerialNumber = null,
                                                deviceDisplayName = null
                                            )
                                        )
                                    } else {
                                        onConfigChange(
                                            config.copy(
                                                preferredVendorId = dev.vendorId,
                                                preferredProductId = dev.productId,
                                                preferredSerialNumber = dev.serialNumber,
                                                deviceDisplayName = dev.label
                                            )
                                        )
                                    }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (bound) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    contentColor = if (bound) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                if (bound) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                                Text(if (bound) "已绑定" else "绑定", fontSize = 11.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelnetProtocolConfigCard(
    config: TelnetConfig,
    onConfigChange: (TelnetConfig) -> Unit
) {
    val sshColors = LocalSshColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Telnet 通道安全设置",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("启用 Telnet-over-TLS 加密传输", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("若目标交换机/网关开启了 TELNETS (默认端口 992)，建议启用 TLS 防止抓包嗅探。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = config.useTls,
                    onCheckedChange = { onConfigChange(config.copy(useTls = it)) }
                )
            }
            if (config.useTls) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("校验服务器 TLS 证书链与主机名", fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = config.verifyTlsCertificate,
                        onCheckedChange = { onConfigChange(config.copy(verifyTlsCertificate = it)) }
                    )
                }
                if (!config.verifyTlsCertificate) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = sshColors.warningContainer,
                        border = BorderStroke(1.dp, sshColors.warning.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = sshColors.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                SingleLineBadge(
                                    text = "⚠️ 已放宽 TLS 主机名校验",
                                    containerColor = sshColors.warning.copy(alpha = 0.2f),
                                    contentColor = sshColors.onWarningContainer
                                )
                                Text(
                                    text = "仅仍验证系统 CA 信任链，但不再比对服务器域名/IP 与证书 SAN（存在跨域名中间人替换风险），生产环境建议始终开启校验。",
                                    fontSize = 11.sp,
                                    color = sshColors.onWarningContainer,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = sshColors.warningContainer,
                    border = BorderStroke(1.dp, sshColors.warning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = sshColors.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            SingleLineBadge(
                                text = "⚠️ 明文传输风险提示",
                                containerColor = sshColors.warning.copy(alpha = 0.2f),
                                contentColor = sshColors.onWarningContainer
                            )
                            Text(
                                text = "当前以纯明文 TCP 通信（账号密码及执行指令可被网络链路监听），仅建议在隔离内网或带外运维总线环境使用。",
                                fontSize = 11.5.sp,
                                color = sshColors.onWarningContainer,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoshProtocolConfigCard(
    config: MoshConfig,
    hasJumpHost: Boolean,
    onConfigChange: (MoshConfig) -> Unit
) {
    val sshColors = LocalSshColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Mosh SSP 漫游与 UDP 参数",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedTextField(
                value = config.udpPortRange,
                onValueChange = { onConfigChange(config.copy(udpPortRange = it.trim())) },
                label = { Text("服务端 UDP 端口或范围 (如 60000:61000)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("启用高延迟本地回显预测", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("在蜂窝弱网/高 RTT 下瞬时预测纯文本输入，并在收到服务端 EchoAck 后消解。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = config.enableLocalEchoPrediction,
                    onCheckedChange = { onConfigChange(config.copy(enableLocalEchoPrediction = it)) }
                )
            }
            if (hasJumpHost) {
                Text(
                    text = "⚠️ 已选择跳板机：Mosh 数据面基于 UDP 直连，保存或连接前请清除跳板机设置。",
                    fontSize = 11.5.sp,
                    color = sshColors.warning
                )
            }
        }
    }
}

@Composable
fun LocalShellInfoCard() {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Android 应用沙盒 Local Shell (/system/bin/sh)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "无需远端服务器与 IP 地址，将在本机应用数据目录沙盒下启动交互式 Shell（受 Android SELinux 权限约束，不含 Root 提权能力），适合快速执行本地诊断命令。",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}
