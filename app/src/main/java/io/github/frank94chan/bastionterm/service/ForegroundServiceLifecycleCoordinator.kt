package io.github.frank94chan.bastionterm.service

/**
 * 纯 Kotlin 前台服务生命周期状态机协调器：
 * 严格约束 Android 12–16+ `startForegroundService()` -> `startForeground()` 契约，
 * 彻底消除以下两类系统级致命崩溃 (`ForegroundServiceDidNotStartInTimeException`)：
 * 1. `startForegroundService()` 发出后、`Service.onCreate()` 尚未执行前即调用 `stopService()` 导致的
 *    "Bringing down service while still waiting for start foreground" 闪退；
 * 2. 批量打开多个连接并快速全部失败时，重复下发 `startForegroundService()` 与提前 `stopSelf()` 竞态。
 */
internal interface ForegroundServiceHostAdapter {
    fun requestPlatformStartForegroundService(sessionCount: Int, summary: String): Boolean
    fun ensureForegroundContract(sessionCount: Int, summary: String): Boolean
    fun updateNotificationInPlace(sessionCount: Int, summary: String)
    fun performPlatformStop(lastStartId: Int?)
}

internal enum class StartCommandOutcome {
    KEEP_RUNNING,
    STOPPED
}

internal class ForegroundServiceLifecycleCoordinator {

    private val lock = Any()

    var desiredSessionCount: Int = 0
        private set
    var desiredSummary: String = ""
        private set
    var isCreated: Boolean = false
        private set
    var isForegroundActive: Boolean = false
        private set
    var pendingStartTokens: Int = 0
        private set
    var lastStartId: Int? = null
        private set

    fun requestStart(
        sessionCount: Int,
        summary: String,
        adapter: ForegroundServiceHostAdapter
    ) {
        if (sessionCount <= 0) {
            requestStop(adapter)
            return
        }

        var shouldUpdateInPlace = false
        var shouldIssuePlatformStart = false

        synchronized(lock) {
            desiredSessionCount = sessionCount
            desiredSummary = summary

            when {
                isCreated && isForegroundActive && pendingStartTokens == 0 -> {
                    shouldUpdateInPlace = true
                }
                isCreated && isForegroundActive && pendingStartTokens > 0 -> {
                    // 已有在途 startForegroundService，原地先刷新通知文案即可，避免向 AMS 堆积多余 FGS token
                    shouldUpdateInPlace = true
                }
                pendingStartTokens > 0 -> {
                    // Service 尚在创建队列中，仅更新最新会话目标并等待 onStartCommand 消费同一 token
                }
                else -> {
                    pendingStartTokens = 1
                    shouldIssuePlatformStart = true
                }
            }
        }

        if (shouldUpdateInPlace) {
            adapter.updateNotificationInPlace(sessionCount, summary)
        } else if (shouldIssuePlatformStart) {
            val dispatched = adapter.requestPlatformStartForegroundService(sessionCount, summary)
            if (!dispatched) {
                synchronized(lock) {
                    if (pendingStartTokens > 0) {
                        pendingStartTokens--
                    }
                }
            }
        }
    }

    fun requestStop(adapter: ForegroundServiceHostAdapter) {
        var shouldStopImmediately = false
        var stopStartId: Int? = null

        synchronized(lock) {
            desiredSessionCount = 0
            desiredSummary = ""
            // 核心守卫：只要仍有未兑现的 startForegroundService() token，绝不允许直接 stopService / stopSelf，
            // 必须等待 onCreate / onStartCommand 先履行 startForeground() 契约后再由协调器统一停止。
            if (pendingStartTokens == 0 && isCreated) {
                shouldStopImmediately = true
                stopStartId = lastStartId
            }
        }

        if (shouldStopImmediately) {
            ensureStoppedCleanly(stopStartId, adapter)
        }
    }

    fun onServiceCreated(adapter: ForegroundServiceHostAdapter) {
        val count: Int
        val summary: String
        synchronized(lock) {
            isCreated = true
            count = if (desiredSessionCount > 0) desiredSessionCount else 1
            summary = desiredSummary.ifBlank { "BastionTerm 终端长连接就绪" }
        }
        val bound = adapter.ensureForegroundContract(count, summary)
        synchronized(lock) {
            if (bound) {
                isForegroundActive = true
            }
        }
    }

    fun onStartCommand(
        startId: Int,
        adapter: ForegroundServiceHostAdapter
    ): StartCommandOutcome {
        var effectiveCount = 0
        var effectiveSummary = ""
        var needContractBeforeAction = false
        var shouldStopNow = false

        synchronized(lock) {
            lastStartId = startId
            if (pendingStartTokens > 0) {
                pendingStartTokens--
            }
            needContractBeforeAction = !isForegroundActive
            effectiveCount = desiredSessionCount
            effectiveSummary = desiredSummary
            shouldStopNow = pendingStartTokens == 0 && desiredSessionCount <= 0
        }

        if (needContractBeforeAction) {
            val contractCount = if (effectiveCount > 0) effectiveCount else 1
            val contractSummary = effectiveSummary.ifBlank { "BastionTerm 终端长连接就绪" }
            val bound = adapter.ensureForegroundContract(contractCount, contractSummary)
            synchronized(lock) {
                if (bound) {
                    isForegroundActive = true
                }
            }
        }

        if (shouldStopNow) {
            ensureStoppedCleanly(startId, adapter)
            return StartCommandOutcome.STOPPED
        }

        if (effectiveCount > 0) {
            adapter.updateNotificationInPlace(effectiveCount, effectiveSummary)
        }
        return StartCommandOutcome.KEEP_RUNNING
    }

    fun onRecoveryStartCommand(
        startId: Int,
        recoveredCount: Int,
        recoveredSummary: String,
        adapter: ForegroundServiceHostAdapter
    ): StartCommandOutcome {
        synchronized(lock) {
            lastStartId = startId
            if (pendingStartTokens > 0) {
                pendingStartTokens--
            }
            if (recoveredCount > 0) {
                desiredSessionCount = recoveredCount
                desiredSummary = recoveredSummary
            }
        }

        return if (recoveredCount > 0) {
            val bound = adapter.ensureForegroundContract(recoveredCount, recoveredSummary)
            synchronized(lock) {
                if (bound) {
                    isForegroundActive = true
                }
            }
            adapter.updateNotificationInPlace(recoveredCount, recoveredSummary)
            StartCommandOutcome.KEEP_RUNNING
        } else {
            val needContract = synchronized(lock) { !isForegroundActive }
            if (needContract) {
                val bound = adapter.ensureForegroundContract(1, "BastionTerm 终端会话已结束")
                synchronized(lock) {
                    if (bound) {
                        isForegroundActive = true
                    }
                }
            }
            val canStopNow = synchronized(lock) { pendingStartTokens == 0 && desiredSessionCount <= 0 }
            if (canStopNow) {
                ensureStoppedCleanly(startId, adapter)
                StartCommandOutcome.STOPPED
            } else {
                StartCommandOutcome.KEEP_RUNNING
            }
        }
    }

    fun onStopActionStartCommand(
        startId: Int,
        adapter: ForegroundServiceHostAdapter
    ): StartCommandOutcome {
        var needContract = false
        var canStopNow = false
        synchronized(lock) {
            lastStartId = startId
            if (pendingStartTokens > 0) {
                pendingStartTokens--
            }
            desiredSessionCount = 0
            desiredSummary = ""
            needContract = !isForegroundActive
            canStopNow = pendingStartTokens == 0
        }
        if (needContract) {
            val bound = adapter.ensureForegroundContract(1, "BastionTerm 终端会话已结束")
            synchronized(lock) {
                if (bound) {
                    isForegroundActive = true
                }
            }
        }
        return if (canStopNow) {
            ensureStoppedCleanly(startId, adapter)
            StartCommandOutcome.STOPPED
        } else {
            StartCommandOutcome.KEEP_RUNNING
        }
    }

    fun onServiceDestroyed() {
        synchronized(lock) {
            // 仅重置实例创建/前台状态；切勿清空在此瞬间刚排队的 pendingStartTokens 或 desiredSessionCount，
            // 以便随后新建的 Service 实例能够接续消费该启动请求。
            isCreated = false
            isForegroundActive = false
            lastStartId = null
        }
    }

    fun markForegroundClearedExternally() {
        synchronized(lock) {
            isForegroundActive = false
        }
    }

    private fun ensureStoppedCleanly(startId: Int?, adapter: ForegroundServiceHostAdapter) {
        synchronized(lock) {
            isForegroundActive = false
        }
        adapter.performPlatformStop(startId)
    }
}
