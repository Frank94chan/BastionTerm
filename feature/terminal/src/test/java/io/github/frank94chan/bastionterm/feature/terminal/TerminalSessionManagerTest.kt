package io.github.frank94chan.bastionterm.feature.terminal

import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.SessionRecoveryStore
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalSessionManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val host1 = Host(
        id = "host-1",
        label = "测试路由器",
        hostname = "192.168.1.1",
        port = 22,
        identityId = "id-1"
    )

    private val host2 = Host(
        id = "host-2",
        label = "云端服务器",
        hostname = "47.98.0.1",
        port = 2222,
        identityId = "id-2"
    )

    private val identity = Identity(
        id = "id-1",
        title = "默认账户",
        username = "root",
        authType = AuthType.PASSWORD,
        plainPassword = "test-password"
    )

    @Test
    fun testOpenMultipleSessionsAndActiveTracking() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        // 1. 打开第一个会话
        val session1 = manager.openSession(host1, identity)
        assertEquals(1, manager.sessions.size)
        assertEquals(session1.id, manager.activeSessionId)
        assertEquals(session1, manager.activeSession)

        // 2. 打开第二个会话
        val session2 = manager.openSession(host2, identity)
        assertEquals(2, manager.sessions.size)
        assertEquals(session2.id, manager.activeSessionId)
        assertEquals(session2, manager.activeSession)

        // 3. 切换回第一个会话
        manager.switchTo(session1.id)
        assertEquals(session1.id, manager.activeSessionId)
        assertEquals(session1, manager.activeSession)
    }

    @Test
    fun testCloseSessionTransitions() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        val s1 = manager.openSession(host1, identity)
        val s2 = manager.openSession(host2, identity)
        val s3 = manager.openSession(host1, identity)

        assertEquals(3, manager.sessions.size)
        assertEquals(s3.id, manager.activeSessionId)

        // 关闭最后一个活跃会话 (s3)，应该自动顺延切换到 s2
        manager.closeSession(s3.id)
        assertEquals(2, manager.sessions.size)
        assertEquals(s2.id, manager.activeSessionId)

        // 切换到 s1 并关闭 s1，应该自动顺延切换到此时的第一项 (s2)
        manager.switchTo(s1.id)
        manager.closeSession(s1.id)
        assertEquals(1, manager.sessions.size)
        assertEquals(s2.id, manager.activeSessionId)

        // 关闭最后一个会话 (s2)，会话列表清空且 activeSessionId 为 null
        manager.closeSession(s2.id)
        assertTrue(manager.sessions.isEmpty())
        assertNull(manager.activeSessionId)
        assertNull(manager.activeSession)
    }

    @Test
    fun testCloseAllSessions() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        manager.openSession(host1, identity)
        manager.openSession(host2, identity)
        assertEquals(2, manager.sessions.size)

        manager.closeAllSessions()
        assertTrue(manager.sessions.isEmpty())
        assertNull(manager.activeSessionId)
    }

    @Test
    fun testDuplicateSession() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        val s1 = manager.openSession(host1, identity)
        val s2 = manager.duplicateSession(s1.id)

        assertNotNull(s2)
        assertEquals(2, manager.sessions.size)
        assertEquals(host1.label, s2?.host?.label)
        assertEquals(s2?.id, manager.activeSessionId)
    }

    @Test
    fun testSessionWithSnippetIdBinding() = testScope.runTest {
        var resolvedId: String? = null
        val manager = TerminalSessionManager(
            scope = this,
            snippetResolver = { id ->
                resolvedId = id
                listOf("echo 'Dynamic Snippet'")
            }
        )

        val hostWithSnippet = host1.copy(snippetId = "snip-100")
        val session = manager.openSession(hostWithSnippet, identity)

        assertNotNull(session)
        assertEquals("snip-100", session.host.snippetId)
    }

    @Test
    fun testConnectedSessionsFiltering() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        val s1 = manager.openSession(host1, identity)
        val s2 = manager.openSession(host2, identity)
        val s3 = manager.openSession(host1, identity)

        // 模拟连接状态
        s1.connectionState = SshConnectionState.Connected(host1)
        s2.connectionState = SshConnectionState.Connecting("连接中...")
        s3.connectionState = SshConnectionState.Connected(host1)

        val connected = manager.getConnectedSessions()
        assertEquals(2, connected.size)
        assertTrue(connected.any { it.id == s1.id })
        assertTrue(connected.any { it.id == s3.id })
    }

    @Test
    fun testSendBatchCommandFiltering() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        val s1 = manager.openSession(host1, identity)
        val s2 = manager.openSession(host2, identity)

        s1.connectionState = SshConnectionState.Connected(host1)
        s2.connectionState = SshConnectionState.Connecting("正在连接...")

        // 向 s1 和 s2 同时批量发送命令，应仅有已连接状态的 s1 成功执行
        val dispatched = manager.sendBatchCommand(
            targetSessionIds = setOf(s1.id, s2.id),
            command = "uptime",
            appendEnter = true
        )

        assertEquals(1, dispatched.size)
        assertEquals(s1.id, dispatched.first().id)

        // 命令为空或目标集合为空时返回空列表
        val emptyCmd = manager.sendBatchCommand(setOf(s1.id), "")
        assertTrue(emptyCmd.isEmpty())

        val emptyTargets = manager.sendBatchCommand(emptySet(), "ls -la")
        assertTrue(emptyTargets.isEmpty())
    }

    @Test
    fun testProtocolGuardrailsFailCleanlyWithoutGatewayOrForUnsupportedMoshJump() = testScope.runTest {
        val manager = TerminalSessionManager(this)
        val serialHost = host1.copy(id = "host-serial", protocol = ConnectionProtocol.SERIAL)
        val serialSession = manager.openSession(serialHost, identity)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(
            "SERIAL without SerialPortGateway should enter Error state cleanly",
            serialSession.connectionState is SshConnectionState.Error
        )

        val moshJumpHost = host1.copy(
            id = "host-mosh-jump",
            protocol = ConnectionProtocol.MOSH,
            jumpHostId = "bastion-1"
        )
        val moshSession = manager.openSession(moshJumpHost, identity)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(
            "MOSH with JumpHost should be explicitly rejected",
            moshSession.connectionState is SshConnectionState.Error
        )
    }

    @Test
    fun testRestoreFromSnapshotsAddsOfflineTabsAndAllowsDismiss() = testScope.runTest {
        val manager = TerminalSessionManager(this)
        val snap = SessionRecoveryStore.RecoverableSnapshot(
            sessionId = "snap-1",
            hostId = host1.id,
            hostLabel = host1.label,
            hostname = host1.hostname,
            port = host1.port,
            username = identity.username,
            authType = AuthType.PASSWORD.name,
            keyPairId = null,
            jumpHostId = null,
            customFont = null,
            colorSchemeName = null,
            fontSizeSp = 14f,
            bufferTailText = "last-line-output",
            timestamp = 123456L
        )
        val restoredCount = manager.restoreFromSnapshots(
            snapshots = listOf(snap),
            resolveHost = { host1 },
            resolveIdentity = { identity },
            resolveKeyPair = { null }
        )

        assertEquals(1, restoredCount)
        assertTrue(manager.hasRestoredOfflineSnapshots())
        assertTrue(manager.sessions.first().isRestoredSnapshot)
        assertTrue(manager.sessions.first().connectionState is SshConnectionState.Disconnected)

        manager.dismissRestoredOfflineSnapshots()
        assertTrue(manager.sessions.isEmpty())
    }

    @Test
    fun testOpenSessionsBatchPreservesOrderAndFocusesFirst() = testScope.runTest {
        val manager = TerminalSessionManager(this)
        val existing = manager.openSession(host1, identity)

        val created = manager.openSessions(
            listOf(
                TerminalSessionManager.SessionOpenSpec(host = host2, identity = identity),
                TerminalSessionManager.SessionOpenSpec(host = host1, identity = identity)
            )
        )

        assertEquals(2, created.size)
        assertEquals(3, manager.sessions.size)
        assertEquals(listOf(existing.id, created[0].id, created[1].id), manager.sessions.map { it.id })
        assertEquals(host2.id, created[0].host.id)
        assertEquals(host1.id, created[1].host.id)
        // Must focus the first newly opened session in batch order
        assertEquals(created.first().id, manager.activeSessionId)
        assertEquals(created.first(), manager.activeSession)
    }

    @Test
    fun testLiveSessionsFilteringAndCloseActiveSessionIfErrorPreservesDisconnectedHistory() = testScope.runTest {
        val manager = TerminalSessionManager(this)

        val sDisconnected = manager.openSession(host1, identity)
        sDisconnected.parser.feed("historical shell output\r\n")
        sDisconnected.connectionState = SshConnectionState.Disconnected("连接已结束")

        val sError = manager.openSession(host2, identity)
        sError.connectionState = SshConnectionState.Error(RuntimeException("auth failed"))

        val sLive = manager.openSession(host1.copy(id = "host-3", label = "Live"), identity)
        sLive.connectionState = SshConnectionState.Connected(sLive.host)

        // getLiveSessions 仅包含 Connected / Connecting
        assertEquals(listOf(sLive.id), manager.getLiveSessions().map { it.id })
        assertTrue(manager.isHostInLiveSession("host-3"))
        assertFalse(manager.isHostInLiveSession(host1.id))
        assertFalse(manager.isHostInLiveSession(host2.id))

        // Connected 会话不会触发自动关闭
        manager.switchTo(sLive.id)
        assertFalse(manager.closeActiveSessionIfError())
        assertEquals(3, manager.sessions.size)

        // Error 会话在返回时应自动关闭
        manager.switchTo(sError.id)
        assertTrue(manager.closeActiveSessionIfError())
        assertEquals(listOf(sDisconnected.id, sLive.id), manager.sessions.map { it.id })

        // Disconnected 会话绝不自动关闭，保留其终端历史输出
        manager.switchTo(sDisconnected.id)
        assertFalse(manager.closeActiveSessionIfError())
        assertEquals(2, manager.sessions.size)
        assertTrue(sDisconnected.buffer.getAllText().contains("historical shell output"))
    }
}
