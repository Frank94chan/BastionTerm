package io.github.frank94chan.bastionterm.ui.lock

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalBiometricPromptGateway

/**
 * 全屏应用隐私锁屏遮罩：
 * - 使用不透明 Material 3 Surface 遮挡后台主机与终端输出内容；
 * - 支持生物识别与设备锁屏凭据 (PIN/图案/密码) 解锁。
 */
@Composable
fun AppLockOverlay(
    uiState: AppLockUiState,
    onRefreshAvailability: () -> Unit,
    onAuthSucceeded: () -> Unit,
    onAuthError: (String) -> Unit,
    onDisableLockWhenHardwareRemoved: () -> Unit
) {
    val biometricGateway = LocalBiometricPromptGateway.current
    val context = LocalContext.current
    var hasAutoPrompted by remember(uiState.isLocked) { mutableStateOf(false) }

    val triggerPrompt: () -> Unit = {
        onRefreshAvailability()
        val gateway = biometricGateway
        if (gateway != null && gateway.canAuthenticate()) {
            gateway.authenticate(
                title = "解锁 BastionTerm",
                subtitle = "请验证生物识别或设备锁屏凭据以继续访问",
                description = "已保护所有主机凭据、私钥及活跃 SSH 会话",
                onSuccess = onAuthSucceeded,
                onError = onAuthError,
                onCancel = {}
            )
        } else {
            onAuthError("当前设备未设置可用的生物识别或系统锁屏凭据")
        }
    }

    LaunchedEffect(uiState.isLocked, uiState.canAuthenticate) {
        if (uiState.isLocked && uiState.canAuthenticate && !hasAutoPrompted) {
            hasAutoPrompted = true
            triggerPrompt()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (uiState.canAuthenticate) Icons.Default.Fingerprint else Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Text(
                        text = "BastionTerm 已锁定",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "后台超时或应用锁定已开启，需验证您的身份后才能查看主机资产与终端内容。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!uiState.errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = uiState.errorMessage,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    if (uiState.canAuthenticate) {
                        Button(
                            onClick = triggerPrompt,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("立即解锁", maxLines = 1, softWrap = false)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("前往系统安全设置", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onDisableLockWhenHardwareRemoved,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("设备凭据已移除，解除锁定", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
