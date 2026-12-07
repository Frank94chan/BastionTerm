package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.MoshConfig
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.TelnetConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4DomainUseCasesTest {

    private class FakeHostRepo(initial: List<Host> = emptyList()) : HostRepository {
        val hosts = MutableStateFlow(initial)
        override fun observeAllHosts(): Flow<List<Host>> = hosts
        override suspend fun getHostById(id: String): Host? = hosts.value.find { it.id == id }
        override suspend fun getAllHostsOnce(): List<Host> = hosts.value
        override suspend fun upsertHost(host: Host) {
            hosts.value = hosts.value.filterNot { it.id == host.id } + host
        }
        override suspend fun updateHosts(hosts: List<Host>) {
            val byId = hosts.associateBy { it.id }
            this.hosts.value = this.hosts.value.map { byId[it.id] ?: it }
        }
        override suspend fun deleteHost(host: Host) { hosts.value = hosts.value.filterNot { it.id == host.id } }
        override suspend fun deleteHosts(hosts: List<Host>) {
            val ids = hosts.map { it.id }.toSet()
            this.hosts.value = this.hosts.value.filterNot { it.id in ids }
        }
    }

    private class FakeCredentialRepo(
        initialIdentities: List<Identity> = emptyList(),
        initialKeys: List<KeyPair> = emptyList()
    ) : CredentialRepository {
        val identities = MutableStateFlow(initialIdentities)
        val keys = MutableStateFlow(initialKeys)
        override fun observeAllIdentities(): Flow<List<Identity>> = identities
        override fun observeAllKeyPairs(): Flow<List<KeyPair>> = keys
        override suspend fun getIdentityById(id: String): Identity? = identities.value.find { it.id == id }
        override suspend fun getKeyPairById(id: String): KeyPair? = keys.value.find { it.id == id }
        override suspend fun getAllIdentitiesOnce(): List<Identity> = identities.value
        override suspend fun getAllKeyPairsOnce(): List<KeyPair> = keys.value
        override suspend fun upsertIdentity(identity: Identity) {
            identities.value = identities.value.filterNot { it.id == identity.id } + identity
        }
        override suspend fun deleteIdentity(identity: Identity) {}
        override suspend fun upsertKeyPair(keyPair: KeyPair) {}
        override suspend fun deleteKeyPair(keyPair: KeyPair) {}
    }

    private class FakePortForwardRepo : PortForwardRepository {
        val rules = MutableStateFlow<List<PortForwardRule>>(emptyList())
        override fun observeAllRules(): Flow<List<PortForwardRule>> = rules
        override fun observeRulesForHost(hostId: String): Flow<List<PortForwardRule>> =
            rules.map { it.filter { r -> r.hostId == hostId } }
        override suspend fun getRulesForHostOnce(hostId: String): List<PortForwardRule> =
            rules.value.filter { it.hostId == hostId }
        override suspend fun upsertRule(rule: PortForwardRule) {}
        override suspend fun replaceRulesForHost(hostId: String, rules: List<PortForwardRule>) {
            this.rules.value = this.rules.value.filterNot { it.hostId == hostId } + rules
        }
        override suspend fun deleteRule(rule: PortForwardRule) {}
    }

    @Test
    fun `resolveConnectionRequestUseCase bypasses SSH prompts for SERIAL, LOCAL_SHELL and unbound TELNET`() = runTest {
        val useCase = ResolveConnectionRequestUseCase(
            hostRepository = FakeHostRepo(),
            credentialRepository = FakeCredentialRepo(),
            portForwardRepository = FakePortForwardRepo()
        )

        val serialRes = useCase(
            Host(id = "s1", label = "USB UART", hostname = "", port = 0, protocol = ConnectionProtocol.SERIAL, serialConfig = SerialConfig())
        )
        assertTrue(serialRes is ConnectionResolution.Ready)
        assertEquals(AuthType.NONE, (serialRes as ConnectionResolution.Ready).identity.authType)
        assertNull(serialRes.jumpHostSpec)

        val localRes = useCase(
            Host(id = "l1", label = "Local Sandbox", hostname = "", port = 0, protocol = ConnectionProtocol.LOCAL_SHELL)
        )
        assertTrue(localRes is ConnectionResolution.Ready)
        assertEquals(AuthType.NONE, (localRes as ConnectionResolution.Ready).identity.authType)

        val telnetRes = useCase(
            Host(id = "t1", label = "Legacy BBS", hostname = "192.168.1.20", port = 23, protocol = ConnectionProtocol.TELNET, telnetConfig = TelnetConfig(useTls = false))
        )
        assertTrue(telnetRes is ConnectionResolution.Ready)
        assertEquals(AuthType.NONE, (telnetRes as ConnectionResolution.Ready).identity.authType)

        val moshHost = Host(
            id = "m1",
            label = "Mosh Edge",
            hostname = "203.0.113.10",
            port = 22,
            protocol = ConnectionProtocol.MOSH,
            moshConfig = MoshConfig()
        )
        val moshRes = useCase(moshHost)
        assertTrue(moshRes is ConnectionResolution.NeedsPassword)
    }

    @Test
    fun `saveHostUseCase validates blank endpoint exemption and blocks MOSH with JumpHost`() = runTest {
        val hostRepo = FakeHostRepo()
        val credRepo = FakeCredentialRepo()
        val pfRepo = FakePortForwardRepo()
        val saveHost = SaveHostUseCase(hostRepo, credRepo, pfRepo)

        // SERIAL & LOCAL_SHELL save with empty hostname and port 0
        val serial = Host(id = "h-ser", label = "Console", hostname = "", port = 0, protocol = ConnectionProtocol.SERIAL)
        val local = Host(id = "h-loc", label = "Local", hostname = "", port = 0, protocol = ConnectionProtocol.LOCAL_SHELL)
        saveHost(serial, null, emptyList(), emptyList())
        saveHost(local, null, emptyList(), listOf(serial))
        assertEquals(2, hostRepo.getAllHostsOnce().size)

        // MOSH with jumpHostId must be rejected
        var rejectedMoshJump = false
        try {
            saveHost(
                Host(
                    id = "h-mosh-bad",
                    label = "Bad Mosh",
                    hostname = "10.0.0.5",
                    port = 22,
                    protocol = ConnectionProtocol.MOSH,
                    jumpHostId = "h-ser"
                ),
                null,
                emptyList(),
                listOf(serial)
            )
        } catch (e: IllegalArgumentException) {
            rejectedMoshJump = e.message?.contains("Mosh") == true
        }
        assertTrue(rejectedMoshJump)

        // TELNET requires valid endpoint
        var rejectedEmptyTelnet = false
        try {
            saveHost(
                Host(id = "h-tel-bad", label = "Tel", hostname = "", port = 23, protocol = ConnectionProtocol.TELNET),
                null,
                emptyList(),
                emptyList()
            )
        } catch (_: IllegalArgumentException) {
            rejectedEmptyTelnet = true
        }
        assertTrue(rejectedEmptyTelnet)
    }

    @Test
    fun `validateAndSavePortForwardRuleUseCase clamps wildcard and non-loopback SOCKS5 bind addresses`() {
        val validator = ValidateAndSavePortForwardRuleUseCase(FakePortForwardRepo())

        val ipv6WildcardLocal = validator.normalizeAndValidate(
            PortForwardRule(
                id = "pf1",
                hostId = "h1",
                name = "V6Wildcard",
                forwardType = ForwardType.LOCAL,
                bindAddress = "[::]",
                bindPort = 8080,
                targetHost = "127.0.0.1",
                targetPort = 80
            )
        )
        assertEquals("127.0.0.1", ipv6WildcardLocal.bindAddress)

        val lanSocks = validator.normalizeAndValidate(
            PortForwardRule(
                id = "pf2",
                hostId = "h1",
                name = "SocksLan",
                forwardType = ForwardType.DYNAMIC_SOCKS5,
                bindAddress = "192.168.1.50",
                bindPort = 1080,
                targetHost = "",
                targetPort = 0
            )
        )
        assertEquals("127.0.0.1", lanSocks.bindAddress)

        val loopbackV6Socks = validator.normalizeAndValidate(
            PortForwardRule(
                id = "pf3",
                hostId = "h1",
                name = "SocksV6Loopback",
                forwardType = ForwardType.DYNAMIC_SOCKS5,
                bindAddress = "::1",
                bindPort = 1081,
                targetHost = "",
                targetPort = 0
            )
        )
        assertEquals("::1", loopbackV6Socks.bindAddress)
    }
}
