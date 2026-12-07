package io.github.frank94chan.bastionterm.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import io.github.frank94chan.bastionterm.MainActivity
import io.github.frank94chan.bastionterm.feature.terminal.model.SessionRecoveryStore
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * 生产级前台连接保活服务 (Foreground Service) - 适配 Android 16+ (API 36+) 架构规范
 * 职责：
 * 1. 迁移至 specialUse 前台服务类型，彻底根除 dataSync 6小时累计运行配额硬限制 (HIGH-A01)
 * 2. 严密的 safeStartForeground 契约异常捕获与 stopSelf 自救，杜绝 5 秒超时崩溃 (HIGH-A02)
 * 3. 区分 intent == null 的 START_STICKY LMKD 杀进程重启场景，联动 SessionRecoveryStore 容灾 (HIGH-A03)
 * 4. 修复 stop() 误用 startService 反向拉起服务缺陷，改用直接注销 (MED-A01)
 * 5. 升级 WIFI_MODE_FULL_LOW_LATENCY、WakeLock 状态续期与 ConnectivityManager.NetworkCallback (MED-A02)
 * 6. 锁屏通知采用 VISIBILITY_PRIVATE 并配置脱敏 publicVersion，杜绝内网 IP 与账号泄露 (MED-A03)
 */
class TerminalSessionService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var keepAliveScheduler: ScheduledExecutorService? = null
    @Volatile
    private var currentPulseIntervalSeconds: Long = KEEPALIVE_PULSE_INTERVAL_SECONDS
    @Volatile
    private var lastNetworkCapabilitiesTriggerMs: Long = 0L
    var isForegroundActive = false
        private set

    var activeSessionCount: Int = 0
        private set
    var activeSummary: String = ""
        private set

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        acquireLocks()
        registerNetworkCallback()
        coordinator.onServiceCreated(buildServiceHostAdapter(this))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        acquireLocks()
        val adapter = buildServiceHostAdapter(this)

        if (intent?.action == ACTION_STOP) {
            val disposition = coordinator.onStopActionStartCommand(startId, adapter)
            return if (disposition == StartCommandOutcome.KEEP_RUNNING) START_STICKY else START_NOT_STICKY
        }

        if (intent == null) {
            val recoverableSnapshots = SessionRecoveryStore.loadSnapshots(this)
            val recoveredCount = recoverableSnapshots.size
            val recoveredSummary = if (recoveredCount > 0) {
                "${recoverableSnapshots.first().hostLabel} 等 $recoveredCount 个会话待自愈"
            } else {
                ""
            }
            val disposition = coordinator.onRecoveryStartCommand(
                startId = startId,
                recoveredCount = recoveredCount,
                recoveredSummary = recoveredSummary,
                adapter = adapter
            )
            if (disposition == StartCommandOutcome.KEEP_RUNNING) {
                ensureKeepAliveScheduler()
                return START_STICKY
            }
            return START_NOT_STICKY
        }

        val disposition = coordinator.onStartCommand(startId, adapter)
        return if (disposition == StartCommandOutcome.KEEP_RUNNING) {
            ensureKeepAliveScheduler()
            START_STICKY
        } else {
            START_NOT_STICKY
        }
    }

    private fun safeStartForeground(notification: Notification): Boolean {
        return try {
            // Android 16+ (API 36+) 独占 specialUse 前台服务类型
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
            isForegroundActive = true
            true
        } catch (e: Throwable) {
            // HIGH-A02: 契约失败防御自救，尝试普通 startForeground，若仍然失败则返回 false 交由外层记录异常并止损
            try {
                startForeground(NOTIFICATION_ID, notification)
                isForegroundActive = true
                true
            } catch (fatalErr: Throwable) {
                android.util.Log.e("TerminalSessionService", "Failed to startForeground", fatalErr)
                isForegroundActive = false
                false
            }
        }
    }

    private fun applyForegroundNotification(sessionCount: Int, summary: String): Boolean {
        val safeCount = sessionCount.coerceAtLeast(1)
        activeSessionCount = safeCount
        activeSummary = summary
        lastActiveCount = safeCount
        lastActiveSummary = summary
        ensureKeepAliveScheduler(forceRescheduleIfChanged = true)
        return safeStartForeground(buildNotification(safeCount, summary))
    }

    private fun updateActiveNotificationInPlace(sessionCount: Int, summary: String) {
        acquireLocks()
        ensureKeepAliveScheduler(forceRescheduleIfChanged = true)
        activeSessionCount = sessionCount
        activeSummary = summary
        lastActiveCount = sessionCount
        lastActiveSummary = summary
        val notification = buildNotification(sessionCount, summary)
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager?.notify(NOTIFICATION_ID, notification)
    }

    /**
     * Android 15/16+ 前台服务超时回调 (HIGH-A01 安全降级)
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        try {
            android.util.Log.w("TerminalSessionService", "Foreground service timed out for fgsType: $fgsType, gracefully stopping.")
            coordinator.markForegroundClearedExternally()
            stopKeepAliveScheduler()
            unregisterNetworkCallback()
            releaseLocks()
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
            stopSelfResult(startId)
        } catch (t: Throwable) {
            android.util.Log.e("TerminalSessionService", "Error during onTimeout handling", t)
        }
    }

    private fun resolveTargetPulseIntervalSeconds(): Long {
        return (recommendedPulseIntervalProvider?.invoke()
            ?: TerminalSessionManager.activeInstanceOrNull()?.recommendedKeepAlivePulseIntervalSeconds()
            ?: KEEPALIVE_PULSE_INTERVAL_SECONDS).coerceIn(5L, KEEPALIVE_PULSE_INTERVAL_SECONDS)
    }

    private fun ensureKeepAliveScheduler(forceRescheduleIfChanged: Boolean = false) {
        val targetInterval = resolveTargetPulseIntervalSeconds()
        if (keepAliveScheduler != null) {
            if (!forceRescheduleIfChanged || targetInterval == currentPulseIntervalSeconds) {
                return
            }
            stopKeepAliveScheduler()
        }
        currentPulseIntervalSeconds = targetInterval
        val executor = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "SshServiceKeepAlivePulse").apply { isDaemon = true }
        }
        keepAliveScheduler = executor
        executor.scheduleWithFixedDelay(
            {
                try {
                    if (activeSessionCount <= 0 && getActiveSessionsFromManager().isEmpty()) {
                        return@scheduleWithFixedDelay
                    }
                    // Renew Power/WiFi locks periodically so >=10min background runs stay awake on vendor ROMs.
                    acquireLocks()
                    val handler = keepAlivePulseHandler
                    if (handler != null) {
                        handler.invoke()
                    } else {
                        TerminalSessionManager.activeInstanceOrNull()?.performBackgroundKeepAliveTick()
                    }
                } catch (t: Throwable) {
                    android.util.Log.w("TerminalSessionService", "Background keep-alive pulse warning: ${t.message}")
                }
            },
            targetInterval,
            targetInterval,
            TimeUnit.SECONDS
        )
    }

    private fun stopKeepAliveScheduler() {
        try {
            keepAliveScheduler?.shutdownNow()
        } catch (_: Throwable) {
        } finally {
            keepAliveScheduler = null
        }
    }

    private fun acquireLocks() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (wakeLock == null) {
                wakeLock = powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "BastionTerm::TerminalSessionWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                    acquire(12 * 60 * 60 * 1000L) // 最长 12 小时保活保护
                }
            } else if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(12 * 60 * 60 * 1000L)
            }

            // 启用现代低延迟 WifiLock (API 36+)
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiLock == null) {
                wifiLock = wifiManager?.createWifiLock(
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY,
                    "BastionTerm::TerminalSessionWifiLock"
                )?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            } else if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        } catch (e: Exception) {
            android.util.Log.w("TerminalSessionService", "Failed to acquire power/wifi locks: ${e.message}")
        }
    }

    private fun releaseLocks() {
        try {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
            wakeLock = null

            wifiLock?.let {
                if (it.isHeld) it.release()
            }
            wifiLock = null
        } catch (e: Exception) {
            android.util.Log.w("TerminalSessionService", "Failed to release power/wifi locks: ${e.message}")
        }
    }

    private fun registerNetworkCallback() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (networkCallback == null && cm != null) {
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        // 网络链路恢复或 Wi-Fi/蜂窝切换，刷新保活锁并通知传输层做实时健康检查与 UDP 漫游重绑
                        acquireLocks()
                        val handler = networkChangedHandler
                        if (handler != null) {
                            handler.invoke(true)
                        } else {
                            TerminalSessionManager.activeInstanceOrNull()?.notifyNetworkChanged(true)
                        }
                    }

                    override fun onLost(network: Network) {
                        val handler = networkChangedHandler
                        if (handler != null) {
                            handler.invoke(false)
                        } else {
                            TerminalSessionManager.activeInstanceOrNull()?.notifyNetworkChanged(false)
                        }
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: android.net.NetworkCapabilities
                    ) {
                        val now = System.currentTimeMillis()
                        if (now - lastNetworkCapabilitiesTriggerMs < 15_000L) return
                        lastNetworkCapabilitiesTriggerMs = now
                        val handler = networkChangedHandler
                        if (handler != null) {
                            handler.invoke(true)
                        } else {
                            TerminalSessionManager.activeInstanceOrNull()?.notifyNetworkChanged(true)
                        }
                    }
                }
                cm.registerDefaultNetworkCallback(callback)
                networkCallback = callback
            }
        } catch (_: Throwable) {}
    }

    private fun unregisterNetworkCallback() {
        try {
            networkCallback?.let {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(it)
            }
            networkCallback = null
        } catch (_: Throwable) {}
    }

    /**
     * 构建保活常驻通知
     * MED-A03: 锁屏采用 VISIBILITY_PRIVATE 并配置脱敏 publicVersion，杜绝内网 IP 与账号泄露
     */
    fun buildNotification(sessionCount: Int, summary: String): Notification {
        val hasActiveSessions = sessionCount > 0

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 绑定删除回调意图：若在 Android 16+ 等系统上手势强行划掉通知，自动原地自愈
        val deleteIntent = Intent(this, KeepAliveNotificationReceiver::class.java).apply {
            action = ACTION_NOTIFICATION_DISMISSED
        }
        val pendingDeleteIntent = PendingIntent.getBroadcast(
            this,
            1,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (summary.isNotBlank()) {
            "保持 $sessionCount 个活跃会话: $summary"
        } else {
            "正在保持 $sessionCount 个 SSH 会话在后台持续运行"
        }

        // 1. 构建锁屏脱敏公共通知 (Public Version)，隐藏内网真实 IP 与端口
        val publicNotification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("BastionTerm 连接保持中")
            .setContentText("正在安全保持后台 SSH 终端长连接")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        // 2. 构建包含详情的主通知 (Private Version)
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("BastionTerm 连接保持中")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (hasActiveSessions) {
            builder.setOngoing(true)
            builder.setAutoCancel(false)
            builder.setSubText("会话保活中 · 不可清除")
            builder.setDeleteIntent(pendingDeleteIntent)
            builder.extras.putBoolean("android.requestPromotedOngoing", true)
        } else {
            builder.setOngoing(false)
            builder.setAutoCancel(true)
        }

        val notification = builder.build()
        if (hasActiveSessions) {
            notification.flags = notification.flags or
                Notification.FLAG_ONGOING_EVENT or
                Notification.FLAG_NO_CLEAR or
                Notification.FLAG_FOREGROUND_SERVICE
        }

        return notification
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SSH 会话后台保持服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "在应用切入后台时保持 SSH 连接与网络会话不断开"
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val managerSessions = getActiveSessionsFromManager()
        val count = if (managerSessions.isNotEmpty()) managerSessions.size else (if (activeSessionCount > 0) activeSessionCount else lastActiveCount)
        val summary = managerSessions.firstOrNull()?.let { "${it.displayTitle} (${it.displaySubtitle})" }
            ?: (if (activeSummary.isNotBlank()) activeSummary else lastActiveSummary)
        if (count > 0) {
            acquireLocks()
            val notification = buildNotification(count, summary)
            safeStartForeground(notification)
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.notify(NOTIFICATION_ID, notification)
        }
    }

    fun stopForegroundService(targetStartId: Int? = null) {
        stopKeepAliveScheduler()
        unregisterNetworkCallback()
        releaseLocks()
        activeSessionCount = 0
        activeSummary = ""
        lastActiveCount = 0
        lastActiveSummary = ""
        if (isForegroundActive) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        if (targetStartId != null) {
            stopSelfResult(targetStartId)
        } else {
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        coordinator.onServiceDestroyed()
        stopKeepAliveScheduler()
        unregisterNetworkCallback()
        releaseLocks()
        if (isForegroundActive) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "bastionterm_session_channel"
        private const val NOTIFICATION_ID = 10001
        private const val KEEPALIVE_PULSE_INTERVAL_SECONDS = 25L
        private const val ACTION_UPDATE = "io.github.frank94chan.bastionterm.ACTION_UPDATE_SESSIONS"
        private const val ACTION_STOP = "io.github.frank94chan.bastionterm.ACTION_STOP_SERVICE"
        const val ACTION_NOTIFICATION_DISMISSED = "io.github.frank94chan.bastionterm.ACTION_NOTIFICATION_DISMISSED"
        private const val EXTRA_SESSION_COUNT = "extra_session_count"
        private const val EXTRA_SESSION_SUMMARY = "extra_session_summary"

        @Volatile
        var keepAlivePulseHandler: (() -> Unit)? = null

        @Volatile
        var recommendedPulseIntervalProvider: (() -> Long)? = null

        @Volatile
        var networkChangedHandler: ((Boolean) -> Unit)? = null

        @Volatile
        var instance: TerminalSessionService? = null
            private set

        @Volatile
        private var lastActiveCount: Int = 0

        @Volatile
        private var lastActiveSummary: String = ""

        fun getActiveSessionsFromManager(): List<TerminalSession> {
            return try {
                val manager = TerminalSessionManager.activeInstanceOrNull() ?: return emptyList()
                manager.getLiveSessions()
            } catch (_: Throwable) {
                emptyList()
            }
        }

        /**
         * 通知栏被手势移除时的自愈恢复 (HIGH-A02 防崩溃保护)
         */
        fun restoreNotification(context: Context) {
            val service = instance
            if (service != null && service.isForegroundActive) {
                val managerSessions = getActiveSessionsFromManager()
                val count = if (managerSessions.isNotEmpty()) managerSessions.size else service.activeSessionCount
                val summary = managerSessions.firstOrNull()?.let { "${it.displayTitle} (${it.displaySubtitle})" }
                    ?: service.activeSummary
                if (count > 0) {
                    val notification = service.buildNotification(count, summary)
                    val notificationManager = service.getSystemService(NotificationManager::class.java)
                    notificationManager?.notify(NOTIFICATION_ID, notification)
                }
            }
        }

        private val mainHandler = Handler(Looper.getMainLooper())
        private val coordinator = ForegroundServiceLifecycleCoordinator()

        private fun runOnMainThread(action: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                action()
            } else {
                mainHandler.post(action)
            }
        }

        private fun buildServiceHostAdapter(context: Context): ForegroundServiceHostAdapter {
            val appContext = context.applicationContext
            return object : ForegroundServiceHostAdapter {
                override fun requestPlatformStartForegroundService(sessionCount: Int, summary: String): Boolean {
                    return try {
                        val intent = Intent(appContext, TerminalSessionService::class.java).apply {
                            action = ACTION_UPDATE
                            putExtra(EXTRA_SESSION_COUNT, sessionCount)
                            putExtra(EXTRA_SESSION_SUMMARY, summary)
                        }
                        appContext.startForegroundService(intent)
                        true
                    } catch (e: Exception) {
                        android.util.Log.w("TerminalSessionService", "startForegroundService failed: ${e.message}")
                        false
                    }
                }

                override fun ensureForegroundContract(sessionCount: Int, summary: String): Boolean {
                    return instance?.applyForegroundNotification(sessionCount, summary) ?: false
                }

                override fun updateNotificationInPlace(sessionCount: Int, summary: String) {
                    instance?.updateActiveNotificationInPlace(sessionCount, summary)
                }

                override fun performPlatformStop(lastStartId: Int?) {
                    instance?.stopForegroundService(lastStartId)
                }
            }
        }

        fun start(context: Context, sessionCount: Int, summary: String = "") {
            val appCtx = context.applicationContext
            runOnMainThread {
                lastActiveCount = sessionCount
                lastActiveSummary = summary
                coordinator.requestStart(sessionCount, summary, buildServiceHostAdapter(appCtx))
            }
        }

        /**
         * 安全停止服务：
         * 通过 [ForegroundServiceLifecycleCoordinator] 严格保证任何在途 `startForegroundService()`
         * 先完成 `startForeground()` 契约，绝不在未绑定前直接调用 `context.stopService()`。
         */
        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runOnMainThread {
                lastActiveCount = 0
                lastActiveSummary = ""
                coordinator.requestStop(buildServiceHostAdapter(appCtx))
            }
        }
    }
}
