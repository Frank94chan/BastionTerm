package io.github.frank94chan.bastionterm.core.data

import androidx.room.withTransaction
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.database.entity.HostEntity
import io.github.frank94chan.bastionterm.core.database.entity.HostGroupEntity
import io.github.frank94chan.bastionterm.core.database.entity.IdentityEntity
import io.github.frank94chan.bastionterm.core.database.entity.KeyPairEntity
import io.github.frank94chan.bastionterm.core.database.entity.PortForwardEntity
import io.github.frank94chan.bastionterm.core.database.entity.SnippetEntity
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.GroupRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.Snippet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomHostRepository @Inject constructor(
    private val coordinator: EncryptedDatabaseCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : HostRepository {

    override fun observeAllHosts(): Flow<List<Host>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.hostDao().getAllHostsFlow().map { list -> list.map { it.toDomain() } }
        }

    override suspend fun getHostById(id: String): Host? = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostDao().getHostById(id)?.toDomain()
    }

    override suspend fun getAllHostsOnce(): List<Host> = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostDao().getAllHostsFlow().first().map { it.toDomain() }
    }

    override suspend fun upsertHost(host: Host) = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostDao().insertHost(HostEntity.fromDomain(host))
    }

    override suspend fun updateHosts(hosts: List<Host>) = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostDao().updateHosts(hosts.map { HostEntity.fromDomain(it) })
    }

    override suspend fun deleteHost(host: Host) = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostDao().deleteHost(HostEntity.fromDomain(host))
    }

    override suspend fun deleteHosts(hosts: List<Host>) = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostDao().deleteHosts(hosts.map { HostEntity.fromDomain(it) })
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomGroupRepository @Inject constructor(
    private val coordinator: EncryptedDatabaseCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : GroupRepository {

    override fun observeAllGroups(): Flow<List<HostGroup>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.hostGroupDao().getAllGroupsFlow().map { list -> list.map { it.toDomain() } }
        }

    override suspend fun upsertGroup(group: HostGroup) = withContext(ioDispatcher) {
        coordinator.requireDatabase().hostGroupDao().insertGroup(HostGroupEntity.fromDomain(group))
    }

    override suspend fun updateGroups(groups: List<HostGroup>) = withContext(ioDispatcher) {
        val dao = coordinator.requireDatabase().hostGroupDao()
        groups.forEach { dao.updateGroup(HostGroupEntity.fromDomain(it)) }
    }

    override suspend fun deleteGroupWithCleanup(
        groupId: String,
        childGroups: List<HostGroup>,
        childHosts: List<Host>
    ) = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        db.withTransaction {
            if (childHosts.isNotEmpty()) {
                db.hostDao().updateHosts(childHosts.map { HostEntity.fromDomain(it) })
            }
            if (childGroups.isNotEmpty()) {
                childGroups.forEach { db.hostGroupDao().updateGroup(HostGroupEntity.fromDomain(it)) }
            }
            db.hostGroupDao().deleteGroupById(groupId)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomCredentialRepository @Inject constructor(
    private val coordinator: EncryptedDatabaseCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : CredentialRepository {

    override fun observeAllIdentities(): Flow<List<Identity>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.identityDao().getAllIdentitiesFlow().map { list -> list.map { it.toDomain() } }
        }

    override fun observeAllKeyPairs(): Flow<List<KeyPair>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.keyPairDao().getAllKeyPairsFlow().map { list -> list.map { it.toDomain() } }
        }

    override suspend fun getIdentityById(id: String): Identity? = withContext(ioDispatcher) {
        coordinator.requireDatabase().identityDao().getIdentityById(id)?.toDomain()
    }

    override suspend fun getKeyPairById(id: String): KeyPair? = withContext(ioDispatcher) {
        coordinator.requireDatabase().keyPairDao().getKeyPairById(id)?.toDomain()
    }

    override suspend fun getAllIdentitiesOnce(): List<Identity> = withContext(ioDispatcher) {
        coordinator.requireDatabase().identityDao().getAllIdentitiesFlow().first().map { it.toDomain() }
    }

    override suspend fun getAllKeyPairsOnce(): List<KeyPair> = withContext(ioDispatcher) {
        coordinator.requireDatabase().keyPairDao().getAllKeyPairsFlow().first().map { it.toDomain() }
    }

    override suspend fun upsertIdentity(identity: Identity) = withContext(ioDispatcher) {
        coordinator.requireDatabase().identityDao().insertIdentity(IdentityEntity.fromDomain(identity))
    }

    override suspend fun deleteIdentity(identity: Identity) = withContext(ioDispatcher) {
        coordinator.requireDatabase().identityDao().deleteIdentity(IdentityEntity.fromDomain(identity))
    }

    override suspend fun upsertKeyPair(keyPair: KeyPair) = withContext(ioDispatcher) {
        coordinator.requireDatabase().keyPairDao().insertKeyPair(KeyPairEntity.fromDomain(keyPair))
    }

    override suspend fun deleteKeyPair(keyPair: KeyPair) = withContext(ioDispatcher) {
        coordinator.requireDatabase().keyPairDao().deleteKeyPair(KeyPairEntity.fromDomain(keyPair))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomPortForwardRepository @Inject constructor(
    private val coordinator: EncryptedDatabaseCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : PortForwardRepository {

    override fun observeAllRules(): Flow<List<PortForwardRule>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.portForwardDao().getAllPortForwardsFlow().map { list -> list.map { it.toDomain() } }
        }

    override fun observeRulesForHost(hostId: String): Flow<List<PortForwardRule>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.portForwardDao().getPortForwardsForHostFlow(hostId).map { list -> list.map { it.toDomain() } }
        }

    override suspend fun getRulesForHostOnce(hostId: String): List<PortForwardRule> = withContext(ioDispatcher) {
        coordinator.requireDatabase().portForwardDao().getPortForwardsForHostSync(hostId).map { it.toDomain() }
    }

    override suspend fun upsertRule(rule: PortForwardRule) = withContext(ioDispatcher) {
        coordinator.requireDatabase().portForwardDao().insertPortForward(PortForwardEntity.fromDomain(rule))
    }

    override suspend fun replaceRulesForHost(hostId: String, rules: List<PortForwardRule>) = withContext(ioDispatcher) {
        val db = coordinator.requireDatabase()
        db.withTransaction {
            db.portForwardDao().deletePortForwardsByHostId(hostId)
            if (rules.isNotEmpty()) {
                db.portForwardDao().insertPortForwards(rules.map { PortForwardEntity.fromDomain(it) })
            }
        }
    }

    override suspend fun deleteRule(rule: PortForwardRule) = withContext(ioDispatcher) {
        coordinator.requireDatabase().portForwardDao().deletePortForward(PortForwardEntity.fromDomain(rule))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomSnippetRepository @Inject constructor(
    private val coordinator: EncryptedDatabaseCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : SnippetRepository {

    override fun observeAllSnippets(): Flow<List<Snippet>> =
        coordinator.readyDatabaseFlow.flatMapLatest { db ->
            db.snippetDao().getAllSnippetsFlow().map { list -> list.map { it.toDomain() } }
        }

    override suspend fun getSnippetById(id: String): Snippet? = withContext(ioDispatcher) {
        coordinator.requireDatabase().snippetDao().getSnippetById(id)?.toDomain()
    }

    override suspend fun upsertSnippet(snippet: Snippet) = withContext(ioDispatcher) {
        coordinator.requireDatabase().snippetDao().insertSnippet(SnippetEntity.fromDomain(snippet))
    }

    override suspend fun deleteSnippet(snippet: Snippet) = withContext(ioDispatcher) {
        coordinator.requireDatabase().snippetDao().deleteSnippet(SnippetEntity.fromDomain(snippet))
    }
}
