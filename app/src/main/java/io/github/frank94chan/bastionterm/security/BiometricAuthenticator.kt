package io.github.frank94chan.bastionterm.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import io.github.frank94chan.bastionterm.core.designsystem.security.BiometricPromptGateway

/**
 * 基于 AndroidX BiometricPrompt (BIOMETRIC_STRONG or DEVICE_CREDENTIAL) 的宿主认证网关。
 */
class FragmentActivityBiometricGateway(
    private val activity: FragmentActivity
) : BiometricPromptGateway {

    private val allowedAuthenticators: Int =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun canAuthenticate(): Boolean {
        return try {
            BiometricManager.from(activity)
                .canAuthenticate(allowedAuthenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    override fun authenticate(
        title: String,
        subtitle: String,
        description: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onCancel()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                ) {
                    onCancel()
                } else {
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // 系统弹窗会保持提示用户重试，无需立即关闭
            }
        }

        try {
            val prompt = BiometricPrompt(activity, executor, callback)
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .apply {
                    if (!description.isNullOrBlank()) {
                        setDescription(description)
                    }
                }
                .setAllowedAuthenticators(allowedAuthenticators)
                .build()
            prompt.authenticate(promptInfo)
        } catch (t: Throwable) {
            onError(t.localizedMessage ?: "无法启动系统生物识别/凭据验证")
        }
    }
}
