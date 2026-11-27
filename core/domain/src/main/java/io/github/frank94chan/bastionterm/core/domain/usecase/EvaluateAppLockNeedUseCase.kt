package io.github.frank94chan.bastionterm.core.domain.usecase

import javax.inject.Inject

class EvaluateAppLockNeedUseCase @Inject constructor() {
    operator fun invoke(
        biometricLockEnabled: Boolean,
        biometricTimeoutSeconds: Int,
        lastBackgroundEpochMs: Long,
        nowElapsedRealtimeMs: Long
    ): Boolean {
        if (!biometricLockEnabled) return false
        if (lastBackgroundEpochMs <= 0L) return false
        if (biometricTimeoutSeconds <= 0) return true
        val elapsedMs = (nowElapsedRealtimeMs - lastBackgroundEpochMs).coerceAtLeast(0L)
        return elapsedMs >= biometricTimeoutSeconds.toLong() * 1000L
    }
}
