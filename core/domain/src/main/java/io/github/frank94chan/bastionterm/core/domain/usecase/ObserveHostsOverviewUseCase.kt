package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.HostsOverviewSnapshot
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.GroupRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

class ObserveHostsOverviewUseCase @Inject constructor(
    private val hostRepository: HostRepository,
    private val groupRepository: GroupRepository,
    private val credentialRepository: CredentialRepository,
    private val snippetRepository: SnippetRepository,
    private val portForwardRepository: PortForwardRepository
) {
    operator fun invoke(): Flow<HostsOverviewSnapshot> {
        val baseFlow = combine(
            hostRepository.observeAllHosts(),
            groupRepository.observeAllGroups(),
            credentialRepository.observeAllIdentities(),
            credentialRepository.observeAllKeyPairs()
        ) { hosts, groups, identities, keyPairs ->
            QuadData(hosts, groups, identities, keyPairs)
        }
        return combine(
            baseFlow,
            snippetRepository.observeAllSnippets(),
            portForwardRepository.observeAllRules()
        ) { base, snippets, forwards ->
            HostsOverviewSnapshot(
                hosts = base.hosts,
                groups = base.groups,
                identities = base.identities,
                keyPairs = base.keyPairs,
                snippets = snippets,
                portForwards = forwards
            )
        }
    }

    private data class QuadData<A, B, C, D>(
        val hosts: A,
        val groups: B,
        val identities: C,
        val keyPairs: D
    )
}
