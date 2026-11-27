package io.github.frank94chan.bastionterm

import io.github.frank94chan.bastionterm.core.domain.model.DatabaseSessionState
import io.github.frank94chan.bastionterm.core.domain.repository.DatabaseStateRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class HiltDiAndDatabaseTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var databaseStateRepository: DatabaseStateRepository

    @Inject
    lateinit var hostRepository: HostRepository

    @Inject
    lateinit var portForwardRepository: PortForwardRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Before
    fun init() {
        hiltRule.inject()
    }

    @Test
    fun databaseUnlocksAndCascadesPortForwardsOnHostDelete() = runBlocking {
        databaseStateRepository.initializeIfNeeded()
        assertTrue(databaseStateRepository.state.value is DatabaseSessionState.Ready)

        val testHost = Host(
            id = "hilt-test-host",
            label = "HiltSmoke",
            hostname = "127.0.0.1"
        )
        val rule = PortForwardRule(
            id = "hilt-test-rule",
            hostId = testHost.id,
            name = "TestRule",
            forwardType = ForwardType.LOCAL,
            bindPort = 19090,
            targetHost = "127.0.0.1",
            targetPort = 80
        )

        hostRepository.upsertHost(testHost)
        portForwardRepository.upsertRule(rule)
        assertEquals(1, portForwardRepository.getRulesForHostOnce(testHost.id).size)

        hostRepository.deleteHost(testHost)
        assertTrue(portForwardRepository.getRulesForHostOnce(testHost.id).isEmpty())
    }
}
