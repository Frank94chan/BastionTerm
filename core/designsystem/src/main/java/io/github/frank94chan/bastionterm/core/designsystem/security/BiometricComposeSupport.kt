package io.github.frank94chan.bastionterm.core.designsystem.security

import android.content.Context
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.AuthenticationRequest.BodyContent
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

internal class PendingAuthCallbacks(
    val onSuccess: () -> Unit,
    val onError: (String) -> Unit,
    val onCancel: () -> Unit
)

internal class PendingAuthHolder {
    var current: PendingAuthCallbacks? = null
}

/**
 * 基于 `androidx.biometric:biometric-compose:1.4.0` 的轻量 Compose 生物识别认证句柄。
 * - 使用 `BIOMETRIC_STRONG` + `DeviceCredential` 回退，无需宿主继承 `FragmentActivity`；
 * - 支持在同一页面下由多个操作复用单个 launcher，并具备防重入与单次消费回调保护。
 */
@Stable
class BiometricAuthenticator internal constructor(
    private val context: Context,
    private val pendingHolder: PendingAuthHolder,
    private val onLaunch: (AuthenticationRequest) -> Unit
) {
    fun canAuthenticate(): Boolean {
        val authenticators =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return try {
            BiometricManager.from(context)
                .canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    fun authenticate(
        title: String,
        subtitle: String,
        description: String? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        if (pendingHolder.current != null) {
            return
        }
        val request = AuthenticationRequest.biometricRequest(
            title = title,
            Biometric.Fallback.DeviceCredential
        ) {
            setMinStrength(Biometric.Strength.Class3())
            setSubtitle(subtitle)
            if (!description.isNullOrBlank()) {
                setContent(BodyContent.PlainText(description))
            }
        }
        pendingHolder.current = PendingAuthCallbacks(
            onSuccess = onSuccess,
            onError = onError,
            onCancel = onCancel
        )
        try {
            onLaunch(request)
        } catch (t: Throwable) {
            val callbacks = pendingHolder.current
            pendingHolder.current = null
            callbacks?.onError(t.localizedMessage ?: "无法启动系统生物识别/凭据验证")
        }
    }
}

/**
 * 在 Composable 顶层创建基于 `rememberAuthenticationLauncher` 的生物识别认证句柄。
 * 请勿在 `LazyColumn` 等可复用子项内调用。
 */
@Composable
fun rememberBiometricAuthenticator(): BiometricAuthenticator {
    val context = LocalContext.current
    val pendingHolder = remember { PendingAuthHolder() }
    val launcher = rememberAuthenticationLauncher { result ->
        val callbacks = pendingHolder.current
        pendingHolder.current = null
        when (result) {
            is AuthenticationResult.Success -> callbacks?.onSuccess?.invoke()
            is AuthenticationResult.Error -> {
                if (result.errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    result.errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    result.errorCode == BiometricPrompt.ERROR_CANCELED
                ) {
                    callbacks?.onCancel?.invoke()
                } else {
                    callbacks?.onError?.invoke(result.errString.toString())
                }
            }
            is AuthenticationResult.CustomFallbackSelected -> callbacks?.onCancel?.invoke()
        }
    }
    return remember(context, pendingHolder, launcher) {
        BiometricAuthenticator(
            context = context,
            pendingHolder = pendingHolder,
            onLaunch = { request -> launcher.launch(request) }
        )
    }
}
