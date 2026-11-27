package io.github.frank94chan.bastionterm.feature.terminal

import app.cash.turbine.test
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.SftpDirectorySortFilterUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.ValidateAndSavePortForwardRuleUseCase
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.SftpSortOrder
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import io.github.frank94chan.bastionterm.feature.terminal.sftp.LocalPickedFileMeta
import io.github.frank94chan.bastionterm.feature.terminal.sftp.SftpStreamGateway
import io.github.frank94chan.bastionterm.feature.terminal.ui.SftpBrowserViewModel
import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalPortForwardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalPhase3ViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeAppLockRepository : AppLockRepository {
        private val _isLocked = MutableStateFlow(false)
        override val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()
        var suppressed: Boolean = false
        override fun isBiometricOrDeviceCredentialAvailable(): Boolean = true
        override fun evaluateAndSyncOnPolicyChange(enabled: Boolean) {}
        override fun onAppBackgrounded(nowElapsedRealtimeMs: Long) {}
        override fun onAppForegrounded(nowElapsedRealtimeMs: Long) {}
        override fun markUnlocked(nowElapsedRealtimeMs: Long) {}
        override fun lockNow() {}
        override fun setSuppressNextBackgroundLock(suppress: Boolean) {
            suppressed = suppress
        }
    }

    private class FakeSftpStreamGateway : SftpStreamGateway {
        override fun inspectLocalUri(uriString: String) = LocalPickedFileMeta("test.bin", 128L)
        override fun openInputStream(uriString: String): InputStream? = null
        override fun openOutputStream(uriString: String): OutputStream? = null
    }

    private class FakePortForwardRepository(
        initial: List<PortForwardRule> = emptyList()
    ) : PortForwardRepository {
        val rules = MutableStateFlow(initial)
        override fun observeAllRules(): Flow<List<PortForwardRule>> = rules
        override fun observeRulesForHost(hostId: String): Flow<List<PortForwardRule>> =
            rules.map { list -> list.filter { it.hostId == hostId } }
        override suspend fun getRulesForHostOnce(hostId: String): List<PortForwardRule> =
            rules.value.filter { it.hostId == hostId }
        override suspend fun upsertRule(rule: PortForwardRule) {
            rules.value = rules.value.filterNot { it.id == rule.id } + rule
        }
        override suspend fun replaceRulesForHost(hostId: String, rules: List<PortForwardRule>) {
            this.rules.value = this.rules.value.filterNot { it.hostId == hostId } + rules
        }
        override suspend fun deleteRule(rule: PortForwardRule) {
            rules.value = rules.value.filterNot { it.id == rule.id }
        }
    }

    @Test
    fun `sftpBrowserViewModel guards disconnected session and SAF lock suppression`() = runTest {
        val manager = TerminalSessionManager(TestScope(testDispatcher))
        val session = TerminalSession(
            id = "sess-1",
            host = Host(id = "h1", label = "Prod", hostname = "10.0.0.1"),
            identity = Identity(id = "i1", title = "root", username = "root", authType = AuthType.PASSWORD)
        ).apply {
            connectionState = SshConnectionState.Disconnected("offline")
        }
        manager.sessions.add(session)

        val fakeLock = FakeAppLockRepository()
        val vm = SftpBrowserViewModel(
            sessionManager = manager,
            sortFilterUseCase = SftpDirectorySortFilterUseCase(),
            sftpStreamGateway = FakeSftpStreamGateway(),
            appLockRepository = fakeLock,
            ioDispatcher = testDispatcher
        )

        vm.uiState.test {
            awaitItem()
            vm.bindSession("sess-1")
            val bound = awaitItem()
            assertFalse(bound.isConnected)
            assertNotNull(bound.errorMessage)

            vm.prepareSafPicker()
            assertTrue(fakeLock.suppressed)
            vm.enqueueUploads(emptyList())
            assertFalse(fakeLock.suppressed)

            vm.toggleHiddenFiles()
            assertTrue(awaitItem().showHidden)

            vm.setSortOrder(SftpSortOrder.SIZE_DESC)
            assertEquals(SftpSortOrder.SIZE_DESC, awaitItem().sortOrder)

            vm.setSearchQuery("nginx")
            assertEquals("nginx", awaitItem().searchQuery)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `terminalPortForwardViewModel observes rules and validates invalid port inputs cleanly`() = runTest {
        val manager = TerminalSessionManager(TestScope(testDispatcher))
        val session = TerminalSession(
            id = "sess-pf",
            host = Host(id = "h-pf", label = "Bastion", hostname = "10.0.0.2"),
            identity = Identity(id = "i1", title = "root", username = "root", authType = AuthType.PASSWORD)
        )
        manager.sessions.add(session)

        val initialRule = PortForwardRule(
            id = "r-init",
            hostId = "h-pf",
            name = "SOCKS Proxy",
            forwardType = ForwardType.DYNAMIC_SOCKS5,
            bindPort = 10808,
            targetPort = 0,
            autoStart = true
        )
        val repo = FakePortForwardRepository(listOf(initialRule))
        val vm = TerminalPortForwardViewModel(
            sessionManager = manager,
            portForwardRepository = repo,
            validateAndSaveRuleUseCase = ValidateAndSavePortForwardRuleUseCase(repo),
            ioDispatcher = testDispatcher
        )

        vm.bindSession("sess-pf")
        assertEquals(1, vm.uiState.value.savedRules.size)
        assertEquals("SOCKS Proxy", vm.uiState.value.savedRules.first().name)

        // Port 99999 fails validation cleanly without throwing
        val invalidCreated = vm.createAndStartRule(
            name = "Bad Port",
            forwardType = ForwardType.LOCAL,
            bindAddress = "127.0.0.1",
            bindPortText = "99999",
            targetHost = "127.0.0.1",
            targetPortText = "80",
            saveToHost = false
        )
        assertFalse(invalidCreated)
        assertNotNull(vm.uiState.value.errorMessage)
    }
}
