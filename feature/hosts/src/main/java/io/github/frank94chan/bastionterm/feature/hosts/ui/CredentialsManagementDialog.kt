package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalBiometricPromptGateway
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalIsAppLocked
import io.github.frank94chan.bastionterm.core.designsystem.security.copySensitiveTextToClipboard
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.KnownHostEntry
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialsManagementDialog(
    onDismiss: () -> Unit,
    viewModel: CredentialsManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val biometricGateway = LocalBiometricPromptGateway.current
    val identities by viewModel.identities.collectAsState()
    val keyPairs by viewModel.keyPairs.collectAsState()
    val hosts by viewModel.hosts.collectAsState()
    val knownHostEntries by viewModel.knownHostEntries.collectAsState()
    val biometricProtectSecrets by viewModel.biometricProtectSecrets.collectAsState()
    val revealedIdentityIds by viewModel.revealedIdentityIds.collectAsState()
    val revealedPrivateKeyIds by viewModel.revealedPrivateKeyIds.collectAsState()
    val isAppLocked = LocalIsAppLocked.current

    LaunchedEffect(isAppLocked) {
        if (isAppLocked) {
            viewModel.clearSensitiveReveals()
        }
    }

    DisposableEffect(Unit) {
        viewModel.refreshKnownHosts()
        onDispose { viewModel.clearSensitiveReveals() }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }

    var editingIdentity by remember { mutableStateOf<Identity?>(null) }
    var showEditIdentityDialog by remember { mutableStateOf(false) }
    var identityToDelete by remember { mutableStateOf<Identity?>(null) }

    var editingKeyPair by remember { mutableStateOf<KeyPair?>(null) }
    var showEditKeyPairDialog by remember { mutableStateOf(false) }
    var keyPairToDelete by remember { mutableStateOf<KeyPair?>(null) }
    var viewPublicKeyPair by remember { mutableStateOf<KeyPair?>(null) }
    var knownHostToDelete by remember { mutableStateOf<KnownHostEntry?>(null) }
    var showKnownHostsSearch by remember { mutableStateOf(false) }
    var knownHostSearchQuery by remember { mutableStateOf("") }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = "凭据与密钥管理中心",
                    subtitle = "管理登录凭据、SSH 私钥库与受信任主机指纹",
                    onBack = onDismiss,
                    actions = {
                        if (selectedTabIndex != 2) {
                            Button(
                                onClick = {
                                    if (selectedTabIndex == 0) {
                                        editingIdentity = null
                                        showEditIdentityDialog = true
                                    } else {
                                        editingKeyPair = null
                                        showEditKeyPairDialog = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (selectedTabIndex == 0) "新建凭据" else "添加密钥", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        } else {
                            Button(
                                onClick = {
                                    val next = !showKnownHostsSearch
                                    showKnownHostsSearch = next
                                    if (!next) {
                                        knownHostSearchQuery = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (showKnownHostsSearch || knownHostSearchQuery.isNotBlank()) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    contentColor = if (showKnownHostsSearch || knownHostSearchQuery.isNotBlank()) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    }
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (showKnownHostsSearch) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = if (showKnownHostsSearch) "收起搜索" else "搜索主机指纹",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (showKnownHostsSearch) "收起" else "搜索",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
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
                // 紧凑带边框图标 Tab 栏：水平居中排版图标与文字，消除上方多余空白并与主机编辑页对齐
                CompactPillTabBar(
                    tabs = listOf(
                        "凭据 (${identities.size})" to Icons.Default.Password,
                        "私钥库 (${keyPairs.size})" to Icons.Default.Key,
                        "主机指纹 (${knownHostEntries.size})" to Icons.Default.Security
                    ),
                    selectedIndex = selectedTabIndex,
                    columnsPerRow = 3,
                    onSelect = { selectedTabIndex = it }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {

                // 内容列表
                if (selectedTabIndex == 0) {
                    // 凭据列表
                    if (identities.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("暂无独立登录凭据，点击右上角新建", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(identities, key = { it.id }, contentType = { "identity_card" }) { identity ->
                                val isPasswordVisible = identity.id in revealedIdentityIds

                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (identity.authType == AuthType.KEY) Icons.Default.Key else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = identity.title,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (identity.isDefault) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(shape = RoundedCornerShape(4.dp), color = LocalSshColors.current.warning.copy(alpha = 0.2f)) {
                                                        Text(
                                                            text = "默认",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = LocalSshColors.current.warning,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            Text(
                                                text = "用户名: ${identity.username} • 认证方式: ${identity.authType.name}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )

                                            if (identity.authType == AuthType.PASSWORD && !identity.plainPassword.isNullOrBlank()) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "密码: ${if (isPasswordVisible) identity.plainPassword else "••••••••"}",
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                        color = LocalSshColors.current.success
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            if (isPasswordVisible) {
                                                                viewModel.setIdentityPasswordVisible(identity.id, false)
                                                            } else if (biometricProtectSecrets && biometricGateway?.canAuthenticate() == true) {
                                                                biometricGateway.authenticate(
                                                                    title = "查看凭据密码",
                                                                    subtitle = "查看已保存的明文密码需要验证身份",
                                                                    onSuccess = { viewModel.setIdentityPasswordVisible(identity.id, true) },
                                                                    onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() }
                                                                )
                                                            } else {
                                                                viewModel.setIdentityPasswordVisible(identity.id, true)
                                                            }
                                                        },
                                                        modifier = Modifier.size(20.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                            contentDescription = "查看密码",
                                                            tint = MaterialTheme.colorScheme.outline,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    editingIdentity = identity
                                                    showEditIdentityDialog = true
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = "编辑", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                            }

                                            IconButton(
                                                onClick = { identityToDelete = identity },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedTabIndex == 1) {
                    // 密钥对列表
                    if (keyPairs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("暂无 SSH 密钥对，点击右上角快速生成或导入", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(keyPairs, key = { it.id }, contentType = { "keypair_card" }) { kp ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, tint = LocalSshColors.current.accent, modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = kp.alias, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text(text = "类型: ${kp.keyType.name}${if (!kp.passphrase.isNullOrEmpty()) " • 已口令保护" else ""}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                            Text(
                                                text = "指纹: ${kp.fingerprintSha256}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { viewPublicKeyPair = kp }, modifier = Modifier.size(36.dp)) {
                                                Icon(Icons.Default.Visibility, contentDescription = "查看公钥", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { keyPairToDelete = kp }, modifier = Modifier.size(36.dp)) {
                                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Tab 2: 受信任主机指纹 (known_hosts) 管理
                    val endpointLabelsMap = remember(hosts) {
                        val map = mutableMapOf<String, MutableList<String>>()
                        hosts.forEach { h ->
                            val cleanHost = h.hostname.trim().lowercase()
                            if (cleanHost.isNotEmpty()) {
                                val exactKey = if (h.port == 22) cleanHost else "[$cleanHost]:${h.port}"
                                map.getOrPut(exactKey) { mutableListOf() }.add(h.label)
                                map.getOrPut(cleanHost) { mutableListOf() }.add(h.label)
                            }
                        }
                        map.mapValues { (_, labels) -> labels.distinct() }
                    }
                    val filteredKnownHostEntries = remember(knownHostEntries, knownHostSearchQuery, endpointLabelsMap) {
                        val q = knownHostSearchQuery.trim()
                        if (q.isEmpty()) {
                            knownHostEntries
                        } else {
                            knownHostEntries.filter { entry ->
                                val hostKey = entry.host.trim().lowercase()
                                val aliases = endpointLabelsMap[hostKey].orEmpty()
                                entry.host.contains(q, ignoreCase = true) ||
                                    entry.type.contains(q, ignoreCase = true) ||
                                    entry.sha256Fingerprint.contains(q, ignoreCase = true) ||
                                    aliases.any { it.contains(q, ignoreCase = true) }
                            }
                        }
                    }

                    if (showKnownHostsSearch) {
                        OutlinedTextField(
                            value = knownHostSearchQuery,
                            onValueChange = { knownHostSearchQuery = it },
                            placeholder = { Text("搜索主机别名、IP/域名、算法或 SHA256 指纹...", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (knownHostSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { knownHostSearchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "清空",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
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
                                .padding(bottom = 8.dp)
                        )
                    }

                    if (knownHostEntries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("暂未记录任何已知主机指纹，首次连接 SSH 服务器并信任后将显示在此处。", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                        }
                    } else if (filteredKnownHostEntries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("未找到匹配的主机指纹", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                OutlinedButton(
                                    onClick = { knownHostSearchQuery = "" },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("清空搜索词", fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(filteredKnownHostEntries, key = { "${it.host}|${it.type}|${it.sha256Fingerprint}" }) { entry ->
                                val matchedAliases = endpointLabelsMap[entry.host.trim().lowercase()].orEmpty()
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Security, contentDescription = null, tint = LocalSshColors.current.success, modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = entry.host,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (matchedAliases.isNotEmpty()) {
                                                Text(
                                                    text = "关联主机: ${matchedAliases.joinToString("、")}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "算法: ${entry.type}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = entry.sha256Fingerprint,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { knownHostToDelete = entry }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "移除指纹", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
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

    // 编辑凭据弹窗
    if (showEditIdentityDialog) {
        EditIdentityDialog(
            identity = editingIdentity,
            availableKeyPairs = keyPairs,
            biometricProtectSecrets = biometricProtectSecrets,
            onDismiss = { showEditIdentityDialog = false },
            onSave = { saved ->
                viewModel.saveIdentity(saved)
                showEditIdentityDialog = false
            }
        )
    }

    // 新增/导入密钥对弹窗
    if (showEditKeyPairDialog) {
        AddKeyPairDialog(
            onDismiss = { showEditKeyPairDialog = false },
            onGenerateKeyPair = { alias, algorithm, pass ->
                viewModel.generateAndSaveKeyPair(alias, algorithm, pass)
            },
            onImportKeyPair = { alias, rawKey, pass ->
                viewModel.importAndSaveKeyPair(alias, rawKey, pass)
            }
        )
    }

    // 查看公钥/私钥详情弹窗（查看明文私钥受 biometricProtectSecrets 二次保护）
    if (viewPublicKeyPair != null) {
        val kp = viewPublicKeyPair!!
        val isPrivateRevealed = kp.id in revealedPrivateKeyIds
        AlertDialog(
            onDismissRequest = { viewPublicKeyPair = null },
            icon = { Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("SSH 密钥详情 (${kp.alias})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("请将此 OpenSSH 公钥追加至远端服务器的 ~/.ssh/authorized_keys 中：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = kp.publicKeyOpenSsh,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = LocalSshColors.current.success,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copySensitiveTextToClipboard(
                                    context = context,
                                    label = "SSH Public Key",
                                    text = kp.publicKeyOpenSsh,
                                    isSensitive = false
                                )
                                Toast.makeText(context, "已复制公钥", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("复制公钥", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                if (isPrivateRevealed) {
                                    viewModel.setPrivateKeyVisible(kp.id, false)
                                } else if (biometricProtectSecrets && biometricGateway?.canAuthenticate() == true) {
                                    biometricGateway.authenticate(
                                        title = "查看私钥明文",
                                        subtitle = "查看或导出此私钥全文需验证您的身份",
                                        onSuccess = { viewModel.setPrivateKeyVisible(kp.id, true) },
                                        onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() }
                                    )
                                } else {
                                    viewModel.setPrivateKeyVisible(kp.id, true)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (isPrivateRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isPrivateRevealed) "隐藏私钥" else "查看私钥", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }

                    if (isPrivateRevealed) {
                        ApplySecureDialogWindowPolicy(forceSecure = true)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = kp.privateKeyOpenSsh,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!kp.passphrase.isNullOrBlank()) {
                                    Text(
                                        text = "保护口令: ${kp.passphrase}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = LocalSshColors.current.warning
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        copySensitiveTextToClipboard(
                                            context = context,
                                            label = "SSH Private Key",
                                            text = kp.privateKeyOpenSsh,
                                            isSensitive = true
                                        )
                                        Toast.makeText(context, "已安全复制私钥至剪贴板", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("复制私钥文本", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewPublicKeyPair = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) { Text("完成", maxLines = 1, softWrap = false) }
            }
        )
    }

    // 删除凭据确认（带引用主机告警）
    if (identityToDelete != null) {
        val targetIdent = identityToDelete!!
        val refCount = hosts.count { it.identityId == targetIdent.id }
        AlertDialog(
            onDismissRequest = { identityToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("删除登录凭据") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要删除登录凭据「${targetIdent.title}」吗？")
                    if (refCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚠️ 当前有 $refCount 台主机正在引用此凭据，删除后对应主机连接时需重新配置凭据或输入密码。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteIdentity(targetIdent)
                        identityToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("确认删除", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            },
            dismissButton = {
                TextButton(onClick = { identityToDelete = null }) { Text("取消", maxLines = 1, softWrap = false) }
            }
        )
    }

    // 删除私钥确认（带引用主机告警）
    if (keyPairToDelete != null) {
        val targetKp = keyPairToDelete!!
        val refIdentities = identities.filter { it.keyId == targetKp.id }.map { it.id }.toSet()
        val refHostsCount = hosts.count { it.identityId in refIdentities }
        AlertDialog(
            onDismissRequest = { keyPairToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("删除 SSH 私钥") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要删除密钥对「${targetKp.alias}」吗？此操作不可逆！")
                    if (refHostsCount > 0 || refIdentities.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚠️ 当前有 ${refIdentities.size} 个凭据与 $refHostsCount 台主机正在引用此私钥，删除后密钥认证将失效。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteKeyPair(targetKp)
                        keyPairToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("确认删除", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            },
            dismissButton = {
                TextButton(onClick = { keyPairToDelete = null }) { Text("取消", maxLines = 1, softWrap = false) }
            }
        )
    }

    // 移除受信任主机指纹确认
    if (knownHostToDelete != null) {
        val entry = knownHostToDelete!!
        AlertDialog(
            onDismissRequest = { knownHostToDelete = null },
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("移除已知主机指纹") },
            text = {
                Text("确定从 known_hosts 移除「${entry.host} (${entry.type})」的信任指纹吗？下次连接时将重新要求您核对 SHA-256 指纹。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeKnownHost(entry.host, entry.type)
                        knownHostToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("确认移除", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { knownHostToDelete = null }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditIdentityDialog(
    identity: Identity?,
    availableKeyPairs: List<KeyPair>,
    biometricProtectSecrets: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (Identity) -> Unit
) {
    var title by remember { mutableStateOf(identity?.title ?: "") }
    var username by remember { mutableStateOf(identity?.username ?: "root") }
    var authType by remember { mutableStateOf(identity?.authType ?: AuthType.PASSWORD) }
    var plainPassword by remember { mutableStateOf(identity?.plainPassword ?: "") }
    var selectedKeyId by remember { mutableStateOf(identity?.keyId) }
    var passphrase by remember { mutableStateOf(identity?.passphrase ?: "") }
    var isDefault by remember { mutableStateOf(identity?.isDefault ?: false) }
    var isPasswordVisible by remember { mutableStateOf(false) }
    val isAppLocked = LocalIsAppLocked.current
    LaunchedEffect(isAppLocked) {
        if (isAppLocked) {
            isPasswordVisible = false
        }
    }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = if (identity != null) "编辑登录凭据" else "新建登录凭据",
                    subtitle = if (identity != null) "修改 SSH 登录用户名及认证凭据" else "创建可复用的主机登录身份",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                val newIdentity = Identity(
                                    id = identity?.id ?: UUID.randomUUID().toString(),
                                    title = title.trim().ifBlank { "$username 凭据" },
                                    username = username.trim(),
                                    authType = authType,
                                    plainPassword = plainPassword,
                                    keyId = if (authType == AuthType.KEY) selectedKeyId else null,
                                    passphrase = passphrase.ifBlank { null },
                                    isDefault = isDefault
                                )
                                onSave(newIdentity)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("保存凭据", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // 1. 凭据名称
                Text(
                    text = "凭据显示名称 *",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("如: 生产服务器 Root 凭据 / 运维账号", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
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

                Spacer(modifier = Modifier.height(14.dp))

                // 2. 登录用户名
                Text(
                    text = "登录用户名 (Username) *",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    placeholder = { Text("如: root, ubuntu, admin", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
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

                Spacer(modifier = Modifier.height(14.dp))

                // 3. 认证方式切换
                Text(
                    text = "认证方式 (Auth Type) *",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(AuthType.PASSWORD to "密码认证", AuthType.KEY to "私钥认证").forEach { (type, label) ->
                        val isSelected = authType == type
                        OutlinedButton(
                            onClick = { authType = type },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (authType == AuthType.PASSWORD) {
                    Text(
                        text = "登录密码 *",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = plainPassword,
                        onValueChange = { plainPassword = it },
                        placeholder = { Text("输入 SSH 登录密码", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        singleLine = true,
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            val editCtx = LocalContext.current
                            val editBio = LocalBiometricPromptGateway.current
                            IconButton(onClick = {
                                if (isPasswordVisible) {
                                    isPasswordVisible = false
                                } else if (biometricProtectSecrets && plainPassword.isNotEmpty() && editBio?.canAuthenticate() == true) {
                                    editBio.authenticate(
                                        title = "查看凭据密码",
                                        subtitle = "查看已保存的明文密码需要验证身份",
                                        onSuccess = { isPasswordVisible = true },
                                        onError = { err -> Toast.makeText(editCtx, err, Toast.LENGTH_SHORT).show() }
                                    )
                                } else {
                                    isPasswordVisible = true
                                }
                            }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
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
                } else {
                    // 私钥选择
                    var expandedKeyDropdown by remember { mutableStateOf(false) }
                    val currentKey = availableKeyPairs.find { it.id == selectedKeyId }

                    Text(
                        text = "关联 SSH 私钥 *",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = currentKey?.let { "${it.alias} (${it.keyType})" } ?: "未选择私钥 (请点击选择)",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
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
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { expandedKeyDropdown = !expandedKeyDropdown }
                        )

                        DropdownMenu(
                            expanded = expandedKeyDropdown,
                            onDismissRequest = { expandedKeyDropdown = false }
                        ) {
                            availableKeyPairs.forEach { kp ->
                                DropdownMenuItem(
                                    text = { Text("${kp.alias} (${kp.keyType})") },
                                    onClick = {
                                        selectedKeyId = kp.id
                                        expandedKeyDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun AddKeyPairDialog(
    onDismiss: () -> Unit,
    onGenerateKeyPair: (alias: String, algorithm: KeyType, passphrase: String?) -> Result<KeyPair>,
    onImportKeyPair: (alias: String, privateKeyText: String, passphrase: String?) -> Result<KeyPair>
) {
    var mode by remember { mutableIntStateOf(0) } // 0: 快速生成, 1: 导入私钥文本
    var selectedAlgorithm by remember { mutableStateOf(KeyType.ED25519) }
    var alias by remember { mutableStateOf("") }
    var privateKeyText by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = "添加 SSH 密钥对",
                    subtitle = if (mode == 0) "生成高强度 ${selectedAlgorithm.name} 私钥" else "导入并解密验证 OpenSSH / PEM 私钥",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                errorMessage = null
                                val defaultPrefix = when (selectedAlgorithm) {
                                    KeyType.RSA -> "id_rsa"
                                    KeyType.ECDSA -> "id_ecdsa"
                                    else -> "id_ed25519"
                                }
                                val finalAlias = alias.trim().ifBlank { "${defaultPrefix}_${System.currentTimeMillis() % 10000}" }
                                val pass = passphrase.ifBlank { null }
                                val result = if (mode == 0) {
                                    onGenerateKeyPair(finalAlias, selectedAlgorithm, pass)
                                } else {
                                    onImportKeyPair(finalAlias, privateKeyText.trim(), pass)
                                }
                                result.onSuccess {
                                    onDismiss()
                                }.onFailure { t ->
                                    errorMessage = t.localizedMessage ?: "密钥处理失败，请检查格式或 Passphrase 口令"
                                }
                            },
                            enabled = if (mode == 1) privateKeyText.isNotBlank() else true,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (mode == 0) "立即生成" else "校验并导入", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // 1. 添加模式切换
                Text(
                    text = "密钥创建方式 *",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "客户端生成新密钥", 1 to "导入现有私钥").forEach { (idx, label) ->
                        val isSelected = mode == idx
                        OutlinedButton(
                            onClick = {
                                mode = idx
                                errorMessage = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }

                if (mode == 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "非对称加密算法 *",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            KeyType.ED25519 to "Ed25519 (推荐)",
                            KeyType.ECDSA to "ECDSA P-256",
                            KeyType.RSA to "RSA-4096"
                        ).forEach { (alg, title) ->
                            CompactOptionChip(
                                selected = selectedAlgorithm == alg,
                                label = title,
                                onClick = { selectedAlgorithm = alg }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. 密钥别名
                Text(
                    text = "密钥别名 *",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    placeholder = { Text("如: id_ed25519_prod / github_deploy", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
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

                Spacer(modifier = Modifier.height(14.dp))

                // 3. 私钥保护密码 (生成时真实 AES-256 加密，导入时用于解密校验)
                Text(
                    text = if (mode == 0) "私钥保护口令 Passphrase (可选)" else "私钥解密口令 Passphrase (若私钥已加密则必填)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        errorMessage = null
                    },
                    placeholder = { Text("留空则不设密码", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    singleLine = true,
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                if (showPassphrase) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "显示或隐藏口令"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                if (mode == 1) {
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "私钥文本 (OpenSSH / PKCS#1 / PKCS#8 PEM 格式) *",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = privateKeyText,
                        onValueChange = {
                            privateKeyText = it
                            errorMessage = null
                        },
                        placeholder = { Text("粘贴私钥内容 (以 -----BEGIN ... PRIVATE KEY----- 开头)", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                        minLines = 5,
                        maxLines = 8,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = LocalSshColors.current.success
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false
                        ),
                        modifier = Modifier.fillMaxWidth(),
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
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
