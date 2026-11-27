package io.github.frank94chan.bastionterm.core.designsystem.security

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 跨功能模块共享的生物识别与设备凭据认证网关契约，由宿主 FragmentActivity 提供实现。
 */
interface BiometricPromptGateway {
    fun canAuthenticate(): Boolean
    fun authenticate(
        title: String,
        subtitle: String,
        description: String? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit = {}
    )
}

val LocalBiometricPromptGateway = staticCompositionLocalOf<BiometricPromptGateway?> { null }
