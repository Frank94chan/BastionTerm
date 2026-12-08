package io.github.frank94chan.bastionterm

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.common.di.MonotonicClock
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.feature.terminal.model.SessionRecoveryStore
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import io.github.frank94chan.bastionterm.service.TerminalSessionService
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 进程级 Application 容器 (Hilt DI 根宿主)：
 * - 注入全局 TerminalSessionManager 并维持前台服务更新与 LMKD 加密快照保存；
 * - 注册 ProcessLifecycleOwner 观察者，精确统计应用退至后台时间以驱动生物识别隐私锁屏。
 */
@HiltAndroidApp
class BastionTermApplication : Application() {

    @Inject
    lateinit var sessionManager: TerminalSessionManager

    @Inject
    lateinit var appLockRepository: AppLockRepository

    @Inject
    lateinit var monotonicClock: MonotonicClock

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onCreate() {
        super.onCreate()
        sessionManager.scope.launch(ioDispatcher) {
            cleanupStaleExportCache()
        }

        TerminalSessionService.keepAlivePulseHandler = {
            sessionManager.performBackgroundKeepAliveTick()
        }
        TerminalSessionService.recommendedPulseIntervalProvider = {
            sessionManager.recommendedKeepAlivePulseIntervalSeconds()
        }
        TerminalSessionService.networkChangedHandler = { networkAvailable ->
            sessionManager.notifyNetworkChanged(networkAvailable)
        }

        sessionManager.onSessionsChanged = { sessions ->
            val connectedSessions = sessions.filter { it.isLiveConnection }
            if (connectedSessions.isNotEmpty()) {
                val summary = connectedSessions.firstOrNull()
                    ?.let { "${it.displayTitle} (${it.displaySubtitle})" }
                    .orEmpty()
                TerminalSessionService.start(applicationContext, connectedSessions.size, summary)
            } else {
                TerminalSessionService.stop(applicationContext)
            }
            SessionRecoveryStore.saveSnapshots(applicationContext, sessions)
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                appLockRepository.onAppBackgrounded(monotonicClock.elapsedRealtimeMs())
            }

            override fun onStart(owner: LifecycleOwner) {
                appLockRepository.onAppForegrounded(monotonicClock.elapsedRealtimeMs())
                if (sessionManager.getLiveSessions().isNotEmpty()) {
                    sessionManager.performBackgroundKeepAliveTick()
                }
            }
        })
    }

    private fun cleanupStaleExportCache() {
        runCatching {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            listOf("logs", "vaults").forEach { subDir ->
                java.io.File(cacheDir, subDir).takeIf { it.isDirectory }?.listFiles()?.forEach { file ->
                    if (file.isFile && file.lastModified() < cutoff) {
                        file.delete()
                    }
                }
            }
        }
    }
}
