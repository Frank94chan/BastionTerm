package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.RemoteFileItem
import io.github.frank94chan.bastionterm.core.model.SftpSortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3DomainUseCasesTest {

    private class FakeHostRepository(initial: List<Host> = emptyList()) : HostRepository {
        val hosts = MutableStateFlow(initial)
        override fun observeAllHosts(): Flow<List<Host>> = hosts
        override suspend fun getHostById(id: String): Host? = hosts.value.find { it.id == id }
        override suspend fun getAllHostsOnce(): List<Host> = hosts.value
        override suspend fun upsertHost(host: Host) {
            hosts.value = hosts.value.filterNot { it.id == host.id } + host
        }
        override suspend fun updateHosts(hosts: List<Host>) {
            val map = hosts.associateBy { it.id }
            this.hosts.value = this.hosts.value.map { map[it.id] ?: it }
        }
        override suspend fun deleteHost(host: Host) {
            hosts.value = hosts.value.filterNot { it.id == host.id }
        }
        override suspend fun deleteHosts(hosts: List<Host>) {
            val ids = hosts.map { it.id }.toSet()
            this.hosts.value = this.hosts.value.filterNot { it.id in ids }
        }
    }

    private class FakeCredentialRepository(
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
        override suspend fun deleteIdentity(identity: Identity) {
            identities.value = identities.value.filterNot { it.id == identity.id }
        }
        override suspend fun upsertKeyPair(keyPair: KeyPair) {
            keys.value = keys.value.filterNot { it.id == keyPair.id } + keyPair
        }
        override suspend fun deleteKeyPair(keyPair: KeyPair) {
            keys.value = keys.value.filterNot { it.id == keyPair.id }
        }
    }

    private class FakePortForwardRepository(initial: List<PortForwardRule> = emptyList()) : PortForwardRepository {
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
    fun `saveHostUseCase detects multi-hop jump cycle and persists valid forwards atomically`() = runTest {
        val hostA = Host(id = "a", label = "A", hostname = "10.0.0.1", jumpHostId = "b")
        val hostB = Host(id = "b", label = "B", hostname = "10.0.0.2", jumpHostId = "c")
        val hostC = Host(id = "c", label = "C", hostname = "10.0.0.3")
        val hostRepo = FakeHostRepository(listOf(hostA, hostB, hostC))
        val credRepo = FakeCredentialRepository()
        val pfRepo = FakePortForwardRepository()
        val useCase = SaveHostUseCase(hostRepo, credRepo, pfRepo)

        // Setting C -> A forms A -> B -> C -> A cycle
        var threwCycle = false
        try {
            useCase(
                host = hostC.copy(jumpHostId = "a"),
                inlineIdentityToSave = null,
                portForwards = null,
                allExistingHosts = listOf(hostA, hostB, hostC)
            )
        } catch (e: IllegalArgumentException) {
            threwCycle = true
        }
        assertTrue(threwCycle)

        val inlineId = Identity(id = "id-c", title = "C", username = "ops", authType = AuthType.PASSWORD, plainPassword = "pw")
        val forward = PortForwardRule(
            id = "pf-1",
            hostId = "wrong-id",
            name = "SOCKS",
            forwardType = ForwardType.DYNAMIC_SOCKS5,
            bindAddress = "127.0.0.1",
            bindPort = 1080,
            targetPort = 0,
            autoStart = true
        )
        useCase(
            host = hostC.copy(identityId = inlineId.id),
            inlineIdentityToSave = inlineId,
            portForwards = listOf(forward),
            allExistingHosts = listOf(hostA, hostB, hostC)
        )
        assertEquals(inlineId, credRepo.getIdentityById("id-c"))
        val savedForwards = pfRepo.getRulesForHostOnce("c")
        assertEquals(1, savedForwards.size)
        assertEquals("c", savedForwards.first().hostId)
    }

    @Test
    fun `validateAndSavePortForwardRuleUseCase hardens 0_0_0_0 and normalizes SOCKS5`() = runTest {
        val repo = FakePortForwardRepository()
        val useCase = ValidateAndSavePortForwardRuleUseCase(repo)

        val saved = useCase.saveValidated(
            PortForwardRule(
                id = "r1",
                hostId = "h1",
                name = "  动态代理  ",
                forwardType = ForwardType.DYNAMIC_SOCKS5,
                bindAddress = "0.0.0.0",
                bindPort = 0,
                targetHost = "example.com",
                targetPort = 9999
            )
        )
        assertEquals("动态代理", saved.name)
        assertEquals("127.0.0.1", saved.bindAddress)
        assertEquals("127.0.0.1", saved.targetHost)
        assertEquals(0, saved.targetPort)
        assertEquals(1, repo.getRulesForHostOnce("h1").size)
    }

    @Test
    fun `resolveConnectionRequestUseCase handles jump chain and autoStart forwards`() = runTest {
        val bastion = Host(id = "bastion", label = "Bastion", hostname = "1.2.3.4", identityId = "id-b")
        val prod = Host(id = "prod", label = "Prod", hostname = "10.0.1.5", identityId = "id-p", jumpHostId = "bastion")
        val bastionId = Identity(id = "id-b", title = "Bastion", username = "jump", authType = AuthType.KEY, keyId = "k1")
        val prodId = Identity(id = "id-p", title = "Prod", username = "root", authType = AuthType.PASSWORD, plainPassword = "")
        val keyPair = KeyPair(
            id = "k1",
            alias = "k1",
            keyType = KeyType.ED25519,
            privateKeyOpenSsh = "PRIV",
            publicKeyOpenSsh = "PUB",
            fingerprintSha256 = "SHA256:abc"
        )
        val rules = listOf(
            PortForwardRule(id = "pf-auto", hostId = "prod", name = "DB", forwardType = ForwardType.LOCAL, bindPort = 5432, targetHost = "127.0.0.1", targetPort = 5432, autoStart = true),
            PortForwardRule(id = "pf-man", hostId = "prod", name = "Manual", forwardType = ForwardType.DYNAMIC_SOCKS5, bindPort = 1080, targetPort = 0, autoStart = false)
        )
        val useCase = ResolveConnectionRequestUseCase(
            FakeHostRepository(listOf(bastion, prod)),
            FakeCredentialRepository(listOf(bastionId, prodId), listOf(keyPair)),
            FakePortForwardRepository(rules)
        )

        val res = useCase(prod)
        assertTrue(res is ConnectionResolution.NeedsPassword)
        val needsPass = res as ConnectionResolution.NeedsPassword
        assertFalse(needsPass.promptingForJumpHost)
        assertNotNull(needsPass.jumpHostSpec)
        assertEquals("Bastion", needsPass.jumpHostSpec!!.host.label)
        assertEquals("k1", needsPass.jumpHostSpec!!.keyPair?.id)
        assertEquals(1, needsPass.autoStartForwards.size)
        assertEquals("pf-auto", needsPass.autoStartForwards.first().id)
    }

    @Test
    fun `sftpDirectorySortFilterUseCase normalizes paths, sorts folders first, filters hidden`() {
        val useCase = SftpDirectorySortFilterUseCase()
        assertEquals("/var/log", useCase.normalizeRemotePath("/var/tmp/../log/./"))
        assertEquals("/", useCase.normalizeRemotePath("/../../"))
        assertEquals("/var/log/syslog", useCase.joinRemotePath("/var/log/", "/syslog"))
        assertEquals(
            listOf("/" to "/", "var" to "/var", "log" to "/var/log"),
            useCase.breadcrumbSegments("/var/log")
        )

        val items = listOf(
            RemoteFileItem("zebra.log", "/zebra.log", 100L, false, false, "-rw-r--r--", 20L),
            RemoteFileItem(".env", "/.env", 50L, false, false, "-rw-------", 30L),
            RemoteFileItem("alpha", "/alpha", 0L, true, false, "drwxr-xr-x", 10L)
        )
        val visibleNoHidden = useCase.sortAndFilter(items, showHidden = false, sortOrder = SftpSortOrder.SIZE_DESC)
        assertEquals(listOf("alpha", "zebra.log"), visibleNoHidden.map { it.name })

        val withHidden = useCase.sortAndFilter(items, showHidden = true, sortOrder = SftpSortOrder.NAME_ASC)
        assertEquals(listOf("alpha", ".env", "zebra.log"), withHidden.map { it.name })

        // Reject path traversal segments in SFTP remote child names
        for (bad in listOf("..", "../../.ssh/authorized_keys", "foo/../bar", "a\\b", "test\u0000.txt")) {
            var rejected = false
            try {
                useCase.joinRemotePath("/home/ops", bad)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue("Expected traversal rejection for '$bad'", rejected)
        }
    }

    @Test
    fun `evaluateAppLockNeedUseCase evaluates thresholds accurately`() {
        val useCase = EvaluateAppLockNeedUseCase()
        assertFalse(useCase(biometricLockEnabled = false, biometricTimeoutSeconds = 0, lastBackgroundEpochMs = 1000L, nowElapsedRealtimeMs = 90000L))
        assertFalse(useCase(biometricLockEnabled = true, biometricTimeoutSeconds = 30, lastBackgroundEpochMs = 0L, nowElapsedRealtimeMs = 90000L))
        assertTrue(useCase(biometricLockEnabled = true, biometricTimeoutSeconds = 0, lastBackgroundEpochMs = 1000L, nowElapsedRealtimeMs = 1001L))
        assertFalse(useCase(biometricLockEnabled = true, biometricTimeoutSeconds = 30, lastBackgroundEpochMs = 10_000L, nowElapsedRealtimeMs = 39_999L))
        assertTrue(useCase(biometricLockEnabled = true, biometricTimeoutSeconds = 30, lastBackgroundEpochMs = 10_000L, nowElapsedRealtimeMs = 40_000L))
    }
}
