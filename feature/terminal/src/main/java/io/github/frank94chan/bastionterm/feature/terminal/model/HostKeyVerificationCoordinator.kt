package io.github.frank94chan.bastionterm.feature.terminal.model

import io.github.frank94chan.bastionterm.core.model.HostKeyVerificationRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveHostKeyPrompt(
    val request: HostKeyVerificationRequest,
    val decision: CompletableDeferred<Boolean>
)

/**
 * 全局 SSH 服务器公钥指纹交互式核验协调器：
 * - 使用 Mutex 串行化并发连接的 TOFU 校验请求；
 * - 若远端公钥变更 (MITM 风险)，在告知用户之后强制返回 false 阻断直连。
 */
@Singleton
class HostKeyVerificationCoordinator @Inject constructor() {

    private val mutex = Mutex()
    private val _pendingHostKeyPrompt = MutableStateFlow<ActiveHostKeyPrompt?>(null)
    val pendingHostKeyPrompt: StateFlow<ActiveHostKeyPrompt?> = _pendingHostKeyPrompt.asStateFlow()

    suspend fun requestVerification(request: HostKeyVerificationRequest): Boolean {
        if (request.isKeyChanged) {
            return mutex.withLock {
                val deferred = CompletableDeferred<Boolean>()
                _pendingHostKeyPrompt.value = ActiveHostKeyPrompt(request, deferred)
                try {
                    deferred.await()
                } finally {
                    _pendingHostKeyPrompt.value = null
                }
                false
            }
        }
        return mutex.withLock {
            val deferred = CompletableDeferred<Boolean>()
            _pendingHostKeyPrompt.value = ActiveHostKeyPrompt(request, deferred)
            try {
                deferred.await()
            } finally {
                _pendingHostKeyPrompt.value = null
            }
        }
    }

    fun respond(trust: Boolean) {
        val current = _pendingHostKeyPrompt.value ?: return
        val effectiveDecision = if (current.request.isKeyChanged) false else trust
        if (!current.decision.isCompleted) {
            current.decision.complete(effectiveDecision)
        }
        _pendingHostKeyPrompt.value = null
    }
}
