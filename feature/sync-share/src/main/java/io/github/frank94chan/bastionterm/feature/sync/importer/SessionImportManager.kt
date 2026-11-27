package io.github.frank94chan.bastionterm.feature.sync.importer

import androidx.room.withTransaction
import io.github.frank94chan.bastionterm.core.database.AppDatabase
import io.github.frank94chan.bastionterm.core.database.entity.HostEntity
import io.github.frank94chan.bastionterm.core.database.entity.HostGroupEntity
import io.github.frank94chan.bastionterm.core.database.entity.IdentityEntity
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * 第三方终端会话导入与批量入库管理器
 * 支持多级嵌套文件夹树自动解析与递归创建
 * 具备数据库原子事务保障、基于 List 路径的防斜杠碰撞机制与 O(1) 高效去重
 */
class SessionImportManager(private val database: AppDatabase) {

    /**
     * 批量导入会话列表并执行数据库事务写入
     */
    suspend fun importSessions(
        items: List<ImportedSessionItem>,
        strategy: ImportConflictStrategy = ImportConflictStrategy.SKIP
    ): ImportResult = withContext(Dispatchers.IO) {
        val selectedItems = items.filter { it.isSelected }
        if (selectedItems.isEmpty()) {
            return@withContext ImportResult(0, 0, 0, 0)
        }

        val existingHosts = database.hostDao().getAllHostsFlow().first().map { it.toDomain() }
        val existingGroups = database.hostGroupDao().getAllGroupsFlow().first().map { it.toDomain() }
        val existingIdentities = database.identityDao().getAllIdentitiesFlow().first().map { it.toDomain() }

        // 构建全部已有文件夹的 ID 索引与全路径层级列表索引 (解决 MED-D02: 使用 List<String> 作为 Map Key，杜绝名称含 '/' 时的路径拼接碰撞)
        val allGroupsById = existingGroups.associateBy { it.id }.toMutableMap()
        val groupPathMap = mutableMapOf<List<String>, HostGroup>()

        fun computeGroupFullPathSegments(group: HostGroup): List<String> {
            val segments = mutableListOf<String>()
            var current: HostGroup? = group
            val visited = mutableSetOf<String>()
            while (current != null && current.id !in visited) {
                visited.add(current.id)
                segments.add(0, current.name.trim().lowercase())
                current = if (!current.parentId.isNullOrEmpty()) allGroupsById[current.parentId] else null
            }
            return segments
        }

        for (group in existingGroups) {
            val segments = computeGroupFullPathSegments(group)
            if (segments.isNotEmpty()) {
                groupPathMap[segments] = group
            }
        }

        // 凭据缓存字典
        val identityMap = existingIdentities.associateBy { "${it.username.trim().lowercase()}@${it.authType.name}" }.toMutableMap()

        // 冲突检测索引字典与已占用 Label 集合 (解决 MED-D02: 消除 O(N^2) 线性遍历，支持同批次与历史数据 O(1) 判重)
        val hostEndpointMap = mutableMapOf<Triple<String, Int, ConnectionProtocol>, Host>()
        val hostLabelMap = mutableMapOf<String, Host>()
        val usedLabels = hashSetOf<String>()

        for (host in existingHosts) {
            hostEndpointMap[Triple(host.hostname.lowercase(), host.port, host.protocol)] = host
            hostLabelMap[host.label.lowercase()] = host
            usedLabels.add(host.label.lowercase())
        }

        val newlyCreatedGroups = mutableListOf<HostGroupEntity>()
        val newlyCreatedIdentities = mutableListOf<IdentityEntity>()
        val hostsToInsert = mutableListOf<HostEntity>()
        val hostsToUpdate = mutableListOf<HostEntity>()

        var importedCount = 0
        var skippedCount = 0

        val groupColors = listOf("#3B6FA8", "#2F7D65", "#9C6B2F", "#A84C4C", "#6C589E", "#36728A", "#994E72")
        var colorIndex = 0

        for (item in selectedItems) {
            // 1. 处理多级嵌套分组树 (HostGroup Hierarchy)
            var targetGroupId: String? = null
            if (item.folderPath.isNotEmpty()) {
                var currentParentId: String? = null
                val currentPathSegments = mutableListOf<String>()

                for (folderName in item.folderPath) {
                    val cleanName = folderName.trim()
                    if (cleanName.isBlank()) continue

                    currentPathSegments.add(cleanName.lowercase())
                    val segmentsSnapshot = currentPathSegments.toList()

                    val foundGroup = groupPathMap[segmentsSnapshot]
                    if (foundGroup != null) {
                        currentParentId = foundGroup.id
                    } else {
                        // 创建当前层级的文件夹并链接到 parentId
                        val newGroup = HostGroup(
                            id = UUID.randomUUID().toString(),
                            name = cleanName,
                            parentId = currentParentId,
                            colorHex = groupColors[colorIndex % groupColors.size]
                        )
                        colorIndex++
                        newlyCreatedGroups.add(HostGroupEntity.fromDomain(newGroup))
                        groupPathMap[segmentsSnapshot] = newGroup
                        allGroupsById[newGroup.id] = newGroup
                        currentParentId = newGroup.id
                    }
                }
                targetGroupId = currentParentId
            }

            // 2. 处理凭据 (Identity)
            val username = item.username.ifBlank { "root" }.trim()
            val identityKey = "${username.lowercase()}@${AuthType.PASSWORD.name}"
            val foundIdentity = identityMap[identityKey]
            val identityId: String

            if (foundIdentity != null) {
                identityId = foundIdentity.id
            } else {
                val newIdentity = Identity(
                    id = UUID.randomUUID().toString(),
                    title = "$username (密码认证)",
                    username = username,
                    authType = AuthType.PASSWORD,
                    plainPassword = "",
                    keyId = null,
                    passphrase = null,
                    isDefault = false
                )
                newlyCreatedIdentities.add(IdentityEntity.fromDomain(newIdentity))
                identityMap[identityKey] = newIdentity
                identityId = newIdentity.id
            }

            // 3. 冲突检测与主机组装 (Host) - O(1) 字典查找
            val cleanHostname = item.hostname.trim()
            val endpointKey = Triple(cleanHostname.lowercase(), item.port, item.protocol)
            val labelKey = item.label.trim().lowercase()

            val existingHost = hostEndpointMap[endpointKey] ?: hostLabelMap[labelKey]
            var finalLabel = item.label.trim()

            if (existingHost != null) {
                when (strategy) {
                    ImportConflictStrategy.SKIP -> {
                        skippedCount++
                        continue
                    }
                    ImportConflictStrategy.OVERWRITE -> {
                        val updated = existingHost.copy(
                            label = finalLabel,
                            hostname = cleanHostname,
                            port = item.port,
                            protocol = item.protocol,
                            identityId = identityId,
                            groupId = targetGroupId,
                            notes = item.description ?: existingHost.notes
                        )
                        hostsToUpdate.add(HostEntity.fromDomain(updated))
                        importedCount++
                        continue
                    }
                    ImportConflictStrategy.KEEP_BOTH -> {
                        var candidate = finalLabel
                        var suffixIndex = 1
                        while (usedLabels.contains(candidate.lowercase())) {
                            candidate = "${item.label.trim()} ($suffixIndex)"
                            suffixIndex++
                        }
                        finalLabel = candidate
                    }
                }
            }

            val newHost = Host(
                id = UUID.randomUUID().toString(),
                label = finalLabel,
                hostname = cleanHostname,
                port = item.port,
                protocol = item.protocol,
                identityId = identityId,
                jumpHostId = null,
                groupId = targetGroupId,
                tags = if (item.folderPath.isNotEmpty()) item.folderPath else emptyList(),
                colorTagHex = "#89B4FA",
                customFont = null,
                fontSizeSp = 14,
                colorSchemeName = "Catppuccin Mocha",
                keepAliveIntervalSeconds = 15,
                backspaceMode = BackspaceMode.DEL_ASCII_127,
                extraKeysProfileId = null,
                notes = item.description ?: "",
                createdAtEpochMs = System.currentTimeMillis()
            )

            // 纳入当前批次字典，防止同批次后续项重复漏检
            usedLabels.add(finalLabel.lowercase())
            hostEndpointMap[endpointKey] = newHost
            hostLabelMap[finalLabel.lowercase()] = newHost

            hostsToInsert.add(HostEntity.fromDomain(newHost))
            importedCount++
        }

        // 解决 HIGH-D01: 全量数据库批量操作纳入原子事务保护，任何单步失败均自动回滚，彻底杜绝脏数据
        database.withTransaction {
            if (newlyCreatedGroups.isNotEmpty()) {
                database.hostGroupDao().insertGroups(newlyCreatedGroups)
            }
            if (newlyCreatedIdentities.isNotEmpty()) {
                database.identityDao().insertIdentities(newlyCreatedIdentities)
            }
            if (hostsToInsert.isNotEmpty()) {
                database.hostDao().insertHosts(hostsToInsert)
            }
            if (hostsToUpdate.isNotEmpty()) {
                database.hostDao().updateHosts(hostsToUpdate)
            }
        }

        ImportResult(
            importedHostsCount = importedCount,
            createdGroupsCount = newlyCreatedGroups.size,
            createdIdentitiesCount = newlyCreatedIdentities.size,
            skippedCount = skippedCount
        )
    }
}
