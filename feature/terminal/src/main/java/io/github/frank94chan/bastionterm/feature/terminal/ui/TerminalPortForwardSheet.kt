package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.ActiveTunnelState
import io.github.frank94chan.bastionterm.core.model.ActiveTunnelStatus
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalPortForwardSheet(
    sessionId: String,
    onDismiss: () -> Unit,
    viewModel: TerminalPortForwardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(sessionId) {
        viewModel.bindSession(sessionId)
    }

    var showCreateDialog by remember { mutableStateOf(false) }

    val combinedRules = remember(uiState.savedRules, uiState.adHocRules) {
        uiState.savedRules + uiState.adHocRules
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "端口转发与 SOCKS5 隧道",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.hostLabel} · 默认绑定 127.0.0.1 回环安全隔离",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    enabled = uiState.isSessionConnected,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新增隧道", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(16.dp))
                        Text(err, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.clearError() }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "关闭", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            if (combinedRules.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "当前主机暂无配置的端口转发规则。点击右上角「新增隧道」即可立即建立本地、远端或 SOCKS5 动态代理隧道。",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(combinedRules, key = { it.id }) { rule ->
                        val activeState = uiState.activeTunnels[rule.id]
                        val isSaved = uiState.savedRules.any { it.id == rule.id }
                        TunnelRuleCard(
                            rule = rule,
                            activeState = activeState,
                            isSavedRule = isSaved,
                            canControl = uiState.isSessionConnected,
                            onStart = { viewModel.startRule(rule) },
                            onStop = { viewModel.stopRule(rule) },
                            onDelete = if (isSaved) {
                                { viewModel.deleteSavedRule(rule) }
                            } else null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showCreateDialog) {
        CreateTunnelDialog(
            onConfirm = { name, type, bindAddr, bindPort, targetHost, targetPort, saveToHost ->
                val ok = viewModel.createAndStartRule(
                    name = name,
                    forwardType = type,
                    bindAddress = bindAddr,
                    bindPortText = bindPort,
                    targetHost = targetHost,
                    targetPortText = targetPort,
                    saveToHost = saveToHost
                )
                if (ok) showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
private fun TunnelRuleCard(
    rule: PortForwardRule,
    activeState: ActiveTunnelState?,
    isSavedRule: Boolean,
    canControl: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val status = activeState?.status
    val isActive = status == ActiveTunnelStatus.ACTIVE || status == ActiveTunnelStatus.STARTING
    val effectiveBindPort = when {
        activeState != null && activeState.assignedPort > 0 -> activeState.assignedPort
        rule.bindPort > 0 -> rule.bindPort
        else -> 0
    }
    val typeLabel = when (rule.forwardType) {
        ForwardType.LOCAL -> "LOCAL -L"
        ForwardType.REMOTE -> "REMOTE -R"
        ForwardType.DYNAMIC_SOCKS5 -> "SOCKS5 -D"
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.5.dp,
            color = if (isActive) LocalSshColors.current.success else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    text = typeLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (!isSavedRule) {
                    SingleLineBadge(
                        text = "临时",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SingleLineBadge(
                    text = when (status) {
                        ActiveTunnelStatus.ACTIVE -> if (effectiveBindPort > 0) "运行中 :$effectiveBindPort" else "运行中"
                        ActiveTunnelStatus.STARTING -> "启动中"
                        ActiveTunnelStatus.ERROR -> "绑定失败"
                        null -> "未启动"
                    },
                    containerColor = when (status) {
                        ActiveTunnelStatus.ACTIVE -> LocalSshColors.current.successContainer
                        ActiveTunnelStatus.STARTING -> LocalSshColors.current.warningContainer
                        ActiveTunnelStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                        null -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = when (status) {
                        ActiveTunnelStatus.ACTIVE -> LocalSshColors.current.onSuccessContainer
                        ActiveTunnelStatus.STARTING -> LocalSshColors.current.onWarningContainer
                        ActiveTunnelStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            val endpointSummary = when (rule.forwardType) {
                ForwardType.DYNAMIC_SOCKS5 -> {
                    val portDesc = if (effectiveBindPort > 0) "$effectiveBindPort" else "自动分配"
                    "本机 SOCKS5 代理 -> ${rule.bindAddress}:$portDesc"
                }
                ForwardType.LOCAL -> {
                    val portDesc = if (effectiveBindPort > 0) "$effectiveBindPort" else "自动"
                    "${rule.bindAddress}:$portDesc -> ${rule.targetHost}:${rule.targetPort}"
                }
                ForwardType.REMOTE -> {
                    val portDesc = if (effectiveBindPort > 0) "$effectiveBindPort" else "自动"
                    "远端 ${rule.bindAddress}:$portDesc -> 本地 ${rule.targetHost}:${rule.targetPort}"
                }
            }
            Text(
                text = endpointSummary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val tunnelError = activeState?.errorMessage
            if (status == ActiveTunnelStatus.ERROR && !tunnelError.isNullOrBlank()) {
                Text(
                    text = tunnelError,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "删除规则",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                if (isActive) {
                    OutlinedButton(
                        onClick = onStop,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("停止", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(
                        onClick = onStart,
                        enabled = canControl,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("启动", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateTunnelDialog(
    onConfirm: (
        name: String,
        type: ForwardType,
        bindAddress: String,
        bindPort: String,
        targetHost: String,
        targetPort: String,
        saveToHost: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("动态隧道") }
    var forwardType by remember { mutableStateOf(ForwardType.LOCAL) }
    var bindAddress by remember { mutableStateOf("127.0.0.1") }
    var bindPort by remember { mutableStateOf("0") }
    var targetHost by remember { mutableStateOf("127.0.0.1") }
    var targetPort by remember { mutableStateOf("8080") }
    var saveToHost by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建端口转发 / SOCKS5 隧道", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        ForwardType.LOCAL to "本地转发 (-L)",
                        ForwardType.REMOTE to "远端转发 (-R)",
                        ForwardType.DYNAMIC_SOCKS5 to "SOCKS5 (-D)"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = forwardType == type,
                            onClick = { forwardType = type },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bindAddress,
                        onValueChange = { bindAddress = it },
                        label = { Text("绑定地址") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = bindPort,
                        onValueChange = { bindPort = it.filter { ch -> ch.isDigit() } },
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
                            label = { Text(if (forwardType == ForwardType.LOCAL) "目标主机" else "本地目标") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = targetPort,
                            onValueChange = { targetPort = it.filter { ch -> ch.isDigit() } },
                            label = { Text("目标端口") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "同步保存到当前主机持久规则",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = saveToHost, onCheckedChange = { saveToHost = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(name, forwardType, bindAddress, bindPort, targetHost, targetPort, saveToHost)
                },
                enabled = name.isNotBlank()
            ) {
                Text("创建并启动", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}
