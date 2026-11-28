package io.github.frank94chan.bastionterm.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundServiceLifecycleCoordinatorTest {

    private class RecordingAdapter(
        var allowPlatformStart: Boolean = true,
        var allowForegroundBind: Boolean = true
    ) : ForegroundServiceHostAdapter {
        val events = mutableListOf<String>()

        override fun requestPlatformStartForegroundService(sessionCount: Int, summary: String): Boolean {
            events.add("startFgs($sessionCount,$summary)")
            return allowPlatformStart
        }

        override fun ensureForegroundContract(sessionCount: Int, summary: String): Boolean {
            events.add("startForeground($sessionCount,$summary)")
            return allowForegroundBind
        }

        override fun updateNotificationInPlace(sessionCount: Int, summary: String) {
            events.add("notify($sessionCount,$summary)")
        }

        override fun performPlatformStop(lastStartId: Int?) {
            events.add("stopSelf($lastStartId)")
        }
    }

    @Test
    fun `fast stop before onCreate never aborts pending FGS and fulfills startForeground before stopping`() {
        val coordinator = ForegroundServiceLifecycleCoordinator()
        val adapter = RecordingAdapter()

        // 1. 主机开始连接 -> 触发 startForegroundService，此时 Service.onCreate 尚未执行
        coordinator.requestStart(1, "BadHost", adapter)
        assertEquals(1, coordinator.pendingStartTokens)
        assertEquals(listOf("startFgs(1,BadHost)"), adapter.events)

        // 2. 毫秒级快速连接失败 -> 请求停止，不得在绑定前停服
        coordinator.requestStop(adapter)
        assertEquals(1, coordinator.pendingStartTokens)
        assertEquals(0, coordinator.desiredSessionCount)
        assertEquals(listOf("startFgs(1,BadHost)"), adapter.events)

        // 3. 系统稍后回调 onCreate 与 onStartCommand：必须先兑现 startForeground，再安全 stopSelf
        coordinator.onServiceCreated(adapter)
        assertTrue(coordinator.isCreated)
        assertTrue(coordinator.isForegroundActive)

        val disposition = coordinator.onStartCommand(startId = 1, adapter = adapter)
        assertEquals(StartCommandOutcome.STOPPED, disposition)
        assertEquals(0, coordinator.pendingStartTokens)
        assertFalse(coordinator.isForegroundActive)

        assertEquals(
            listOf(
                "startFgs(1,BadHost)",
                "startForeground(1,BastionTerm 终端长连接就绪)",
                "stopSelf(1)"
            ),
            adapter.events
        )

        coordinator.onServiceDestroyed()
        assertFalse(coordinator.isCreated)
    }

    @Test
    fun `opening multiple failing hosts coalesces FGS starts and cleans up once all fail`() {
        val coordinator = ForegroundServiceLifecycleCoordinator()
        val adapter = RecordingAdapter()

        // 批量同时开启 4 台失败主机：只应发送 1 次 startForegroundService
        coordinator.requestStart(1, "H1", adapter)
        coordinator.requestStart(2, "H1", adapter)
        coordinator.requestStart(3, "H1", adapter)
        coordinator.requestStart(4, "H1", adapter)

        assertEquals(1, coordinator.pendingStartTokens)
        assertEquals(listOf("startFgs(1,H1)"), adapter.events)

        // 4 台在 Service 创建前全部瞬间失败
        coordinator.requestStart(3, "H2", adapter)
        coordinator.requestStart(2, "H3", adapter)
        coordinator.requestStart(1, "H4", adapter)
        coordinator.requestStop(adapter)
        assertEquals(listOf("startFgs(1,H1)"), adapter.events)

        coordinator.onServiceCreated(adapter)
        val disposition = coordinator.onStartCommand(startId = 10, adapter = adapter)
        assertEquals(StartCommandOutcome.STOPPED, disposition)
        assertEquals(0, coordinator.pendingStartTokens)
        assertEquals("stopSelf(10)", adapter.events.last())
    }

    @Test
    fun `requestStart updates active foreground service in place without redundant FGS token and preserves restart after stop`() {
        val coordinator = ForegroundServiceLifecycleCoordinator()
        val adapter = RecordingAdapter()

        coordinator.requestStart(1, "Prod1", adapter)
        coordinator.onServiceCreated(adapter)
        assertEquals(StartCommandOutcome.KEEP_RUNNING, coordinator.onStartCommand(startId = 1, adapter = adapter))

        // 服务已在前台中，新增第 2 台会话只原地更新通知
        coordinator.requestStart(2, "Prod2", adapter)
        assertEquals(0, coordinator.pendingStartTokens)
        assertTrue(adapter.events.contains("notify(2,Prod2)"))
        assertEquals(1, adapter.events.count { it.startsWith("startFgs") })

        // 全部结束 -> 安全停止
        coordinator.requestStop(adapter)
        assertFalse(coordinator.isForegroundActive)
        assertEquals("stopSelf(1)", adapter.events.last())

        // 在 onDestroy 尚未送达前再次发起新连接，仍可正常拉起新 FGS，且 onDestroy 不应清除刚发出的 token
        coordinator.requestStart(1, "Prod3", adapter)
        assertEquals(1, coordinator.pendingStartTokens)
        assertEquals(2, adapter.events.count { it.startsWith("startFgs") })

        coordinator.onServiceDestroyed()
        assertEquals(1, coordinator.pendingStartTokens)
        coordinator.onServiceCreated(adapter)
        assertEquals(StartCommandOutcome.KEEP_RUNNING, coordinator.onStartCommand(startId = 2, adapter = adapter))
        assertEquals(0, coordinator.pendingStartTokens)
        assertTrue(coordinator.isForegroundActive)
    }

    @Test
    fun `failed startForegroundService rolls back pending token and stop when never started is no-op`() {
        val coordinator = ForegroundServiceLifecycleCoordinator()
        val adapter = RecordingAdapter(allowPlatformStart = false)

        coordinator.requestStop(adapter)
        assertTrue(adapter.events.isEmpty())

        coordinator.requestStart(1, "Denied", adapter)
        assertEquals(0, coordinator.pendingStartTokens)

        // 随后即使调用 stop 也必须为空操作
        coordinator.requestStop(adapter)
        assertEquals(listOf("startFgs(1,Denied)"), adapter.events)
    }

    @Test
    fun `recovery restart keeps running when snapshots exist and stops cleanly when none remain`() {
        val coordinator = ForegroundServiceLifecycleCoordinator()
        val adapter = RecordingAdapter()

        coordinator.onServiceCreated(adapter)
        assertEquals(
            StartCommandOutcome.KEEP_RUNNING,
            coordinator.onRecoveryStartCommand(startId = 5, recoveredCount = 2, recoveredSummary = "Restored", adapter = adapter)
        )
        assertEquals(2, coordinator.desiredSessionCount)
        assertTrue(coordinator.isForegroundActive)

        coordinator.requestStop(adapter)
        coordinator.onServiceDestroyed()

        coordinator.onServiceCreated(adapter)
        assertEquals(
            StartCommandOutcome.STOPPED,
            coordinator.onRecoveryStartCommand(startId = 6, recoveredCount = 0, recoveredSummary = "", adapter = adapter)
        )
        assertEquals("stopSelf(6)", adapter.events.last())
    }
}
