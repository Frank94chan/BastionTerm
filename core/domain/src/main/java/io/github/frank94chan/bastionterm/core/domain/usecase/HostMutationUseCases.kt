package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.repository.GroupRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import java.util.UUID
import javax.inject.Inject

class BatchUpdateHostsUseCase @Inject constructor(
    private val hostRepository: HostRepository
) {
    suspend operator fun invoke(updatedHosts: List<Host>) {
        if (updatedHosts.isNotEmpty()) {
            hostRepository.updateHosts(updatedHosts)
        }
    }
}

class DeleteHostsUseCase @Inject constructor(
    private val hostRepository: HostRepository
) {
    suspend operator fun invoke(hosts: List<Host>) {
        if (hosts.isEmpty()) return
        if (hosts.size == 1) {
            hostRepository.deleteHost(hosts.first())
        } else {
            hostRepository.deleteHosts(hosts)
        }
    }
}

class MoveHostsToFolderUseCase @Inject constructor(
    private val hostRepository: HostRepository
) {
    suspend operator fun invoke(hosts: List<Host>, targetGroupId: String?) {
        if (hosts.isEmpty()) return
        hostRepository.updateHosts(hosts.map { it.copy(groupId = targetGroupId) })
    }
}

class DuplicateHostsUseCase @Inject constructor(
    private val hostRepository: HostRepository
) {
    suspend operator fun invoke(hosts: List<Host>) {
        val now = System.currentTimeMillis()
        hosts.forEachIndexed { idx, orig ->
            hostRepository.upsertHost(
                orig.copy(
                    id = UUID.randomUUID().toString(),
                    label = "${orig.label} (副本)",
                    createdAtEpochMs = now + idx
                )
            )
        }
    }
}

class ManageFolderUseCase @Inject constructor(
    private val groupRepository: GroupRepository
) {
    suspend fun saveFolder(group: HostGroup) {
        require(group.name.isNotBlank()) { "文件夹名称不能为空" }
        groupRepository.upsertGroup(group)
    }

    suspend fun deleteFolderWithRelink(
        groupToDelete: HostGroup,
        allGroups: List<HostGroup>,
        allHosts: List<Host>
    ) {
        val affectedHosts = allHosts
            .filter { it.groupId == groupToDelete.id }
            .map { it.copy(groupId = groupToDelete.parentId) }
        val affectedChildGroups = allGroups
            .filter { it.parentId == groupToDelete.id }
            .map { it.copy(parentId = groupToDelete.parentId) }
        groupRepository.deleteGroupWithCleanup(
            groupId = groupToDelete.id,
            childGroups = affectedChildGroups,
            childHosts = affectedHosts
        )
    }
}
