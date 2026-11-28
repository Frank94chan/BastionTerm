package io.github.frank94chan.bastionterm.feature.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.frank94chan.bastionterm.core.database.AppDatabase
import io.github.frank94chan.bastionterm.core.database.entity.HostEntity
import io.github.frank94chan.bastionterm.core.database.entity.HostGroupEntity
import io.github.frank94chan.bastionterm.core.database.entity.IdentityEntity
import io.github.frank94chan.bastionterm.core.database.entity.KeyPairEntity
import io.github.frank94chan.bastionterm.core.database.entity.PortForwardEntity
import io.github.frank94chan.bastionterm.core.database.entity.SnippetEntity
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportResolver
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.security.crypto.SecureVaultPacker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ShareDispatcher {

    fun shareEncryptedVault(
        context: Context,
        encryptedVaultBytes: ByteArray,
        fileName: String = "bastionterm_export_${System.currentTimeMillis()}.btvault"
    ) {
        val exportDir = File(context.cacheDir, "vaults").apply { if (!exists()) mkdirs() }

        try {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            exportDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        } catch (_: Throwable) {}

        val safeFileName = File(fileName).name
        val targetFile = File(exportDir, safeFileName)
        val canonicalExportDir = exportDir.canonicalPath
        val canonicalTarget = targetFile.canonicalPath
        require(canonicalTarget.startsWith(canonicalExportDir)) {
            "非法导出文件名路径穿越攻击检测: $fileName"
        }

        FileOutputStream(targetFile).use { fos ->
            fos.write(encryptedVaultBytes)
        }

        val contentUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "BastionTerm 加密资产备份")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooserIntent = Intent.createChooser(shareIntent, "分享加密配置文件 (支持蓝牙/应用)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(chooserIntent)
    }
}

internal object VaultSyncTopology {

    /**
     * 对嵌套目录进行拓扑排序（父目录必须在子目录前插入），并自动斩断环状/悬空 parentId，消除自引用外键异常。
     */
    fun sortGroupsTopologically(
        groups: List<HostGroup>,
        existingGroupIds: Set<String> = emptySet()
    ): List<HostGroup> {
        if (groups.isEmpty()) return emptyList()
        val allGroupIds = existingGroupIds + groups.map { it.id }
        val sanitized = groups.map { g ->
            val validParent = g.parentId?.takeIf { it.isNotBlank() && it != g.id && it in allGroupIds }
            if (validParent == g.parentId) g else g.copy(parentId = validParent)
        }

        val resolvedIds = existingGroupIds.toMutableSet()
        val pending = sanitized.toMutableList()
        val result = ArrayList<HostGroup>(sanitized.size)

        while (pending.isNotEmpty()) {
            var progressed = false
            val iter = pending.iterator()
            while (iter.hasNext()) {
                val g = iter.next()
                val parentId = g.parentId
                if (parentId == null || parentId in resolvedIds) {
                    result.add(g)
                    resolvedIds.add(g.id)
                    iter.remove()
                    progressed = true
                }
            }
            if (!progressed) {
                // 打破循环引用（将本批次首个待排序分组的 parentId 置空并继续推进）
                val cycleBreak = pending.removeAt(0).copy(parentId = null)
                result.add(cycleBreak)
                resolvedIds.add(cycleBreak.id)
            }
        }
        return result
    }

    /**
     * 对主机资产进行拓扑排序（跳板机 JumpHost 必须在依赖它的业务节点前插入），并清洗悬空外键防止约束失败。
     */
    fun sortHostsTopologically(
        hosts: List<Host>,
        existingHostIds: Set<String> = emptySet(),
        validIdentityIds: Set<String>,
        validGroupIds: Set<String>,
        validSnippetIds: Set<String>
    ): List<Host> {
        if (hosts.isEmpty()) return emptyList()
        val allHostIds = existingHostIds + hosts.map { it.id }
        val sanitized = hosts.map { h ->
            h.copy(
                jumpHostId = h.jumpHostId?.takeIf { it.isNotBlank() && it != h.id && it in allHostIds },
                identityId = h.identityId?.takeIf { it.isNotBlank() && it in validIdentityIds },
                groupId = h.groupId?.takeIf { it.isNotBlank() && it in validGroupIds },
                snippetId = h.snippetId?.takeIf { it.isNotBlank() && it in validSnippetIds }
            )
        }

        val resolvedIds = existingHostIds.toMutableSet()
        val pending = sanitized.toMutableList()
        val result = ArrayList<Host>(sanitized.size)

        while (pending.isNotEmpty()) {
            var progressed = false
            val iter = pending.iterator()
            while (iter.hasNext()) {
                val h = iter.next()
                val jumpId = h.jumpHostId
                if (jumpId == null || jumpId in resolvedIds) {
                    result.add(h)
                    resolvedIds.add(h.id)
                    iter.remove()
                    progressed = true
                }
            }
            if (!progressed) {
                val cycleBreak = pending.removeAt(0).copy(jumpHostId = null)
                result.add(cycleBreak)
                resolvedIds.add(cycleBreak.id)
            }
        }
        return result
    }
}

class VaultSyncManager(private val database: AppDatabase) {

    suspend fun buildExportPlan(
        selection: VaultExportSelection = VaultExportSelection(),
        highlightRules: List<HighlightRule> = emptyList()
    ): VaultExportPlan = withContext(Dispatchers.IO) {
        val hosts = database.hostDao().getAllHostsFlow().first().map { it.toDomain() }
        val identities = database.identityDao().getAllIdentitiesFlow().first().map { it.toDomain() }
        val keyPairs = database.keyPairDao().getAllKeyPairsFlow().first().map { it.toDomain() }
        val groups = database.hostGroupDao().getAllGroupsFlow().first().map { it.toDomain() }
        val portForwards = database.portForwardDao().getAllPortForwardsFlow().first().map { it.toDomain() }
        val snippets = database.snippetDao().getAllSnippetsFlow().first().map { it.toDomain() }

        VaultExportResolver.resolve(
            selection = selection,
            allHosts = hosts,
            allGroups = groups,
            allIdentities = identities,
            allKeyPairs = keyPairs,
            allPortForwards = portForwards,
            allSnippets = snippets,
            allHighlightRules = highlightRules
        )
    }

    fun packExportPayload(
        payload: ExportVaultPayload,
        masterPassword: CharArray,
        cipherType: Byte = SecureVaultPacker.CIPHER_AES_GCM
    ): ByteArray = SecureVaultPacker.pack(payload, masterPassword, cipherType)

    suspend fun exportVaultWithMasterPassword(
        masterPassword: CharArray,
        cipherType: Byte = SecureVaultPacker.CIPHER_AES_GCM,
        highlightRules: List<HighlightRule> = emptyList(),
        selection: VaultExportSelection = VaultExportSelection()
    ): ByteArray = withContext(Dispatchers.IO) {
        val plan = buildExportPlan(selection = selection, highlightRules = highlightRules)
        packExportPayload(plan.payload, masterPassword, cipherType)
    }

    /**
     * 导入 .btvault 加密包，按严谨外键依赖与树形拓扑顺序事务化落库：
     * KeyPairs -> Identities -> Snippets -> Groups (拓扑) -> Hosts (拓扑) -> PortForwards
     */
    suspend fun importVaultWithMasterPassword(
        vaultBytes: ByteArray,
        masterPassword: CharArray
    ): ExportVaultPayload = withContext(Dispatchers.IO) {
        val payload = SecureVaultPacker.unpack(vaultBytes, masterPassword)

        val existingKeyIds = database.keyPairDao().getAllKeyPairsFlow().first().map { it.id }.toSet()
        val existingIdentityIds = database.identityDao().getAllIdentitiesFlow().first().map { it.id }.toSet()
        val existingSnippetIds = database.snippetDao().getAllSnippetsFlow().first().map { it.id }.toSet()
        val existingGroupIds = database.hostGroupDao().getAllGroupsFlow().first().map { it.id }.toSet()
        val existingHostIds = database.hostDao().getAllHostsFlow().first().map { it.id }.toSet()

        val allKeyIds = existingKeyIds + payload.keyPairs.map { it.id }
        val allIdentityIds = existingIdentityIds + payload.identities.map { it.id }
        val allSnippetIds = existingSnippetIds + payload.snippets.map { it.id }
        val allGroupIds = existingGroupIds + payload.groups.map { it.id }

        val sortedGroups = VaultSyncTopology.sortGroupsTopologically(payload.groups, existingGroupIds)
        val sortedHosts = VaultSyncTopology.sortHostsTopologically(
            hosts = payload.hosts,
            existingHostIds = existingHostIds,
            validIdentityIds = allIdentityIds,
            validGroupIds = allGroupIds,
            validSnippetIds = allSnippetIds
        )
        val allHostIds = existingHostIds + sortedHosts.map { it.id }
        val validPortForwards = payload.portForwards.filter { it.hostId in allHostIds }

        database.runInTransaction {
            if (payload.keyPairs.isNotEmpty()) {
                database.keyPairDao().insertKeyPairs(payload.keyPairs.map {
                    KeyPairEntity(
                        it.id,
                        it.alias,
                        it.keyType,
                        it.privateKeyOpenSsh,
                        it.publicKeyOpenSsh,
                        it.fingerprintSha256,
                        it.passphrase,
                        it.createdAtEpochMs
                    )
                })
            }
            if (payload.identities.isNotEmpty()) {
                database.identityDao().insertIdentities(payload.identities.map {
                    val safeKeyId = it.keyId?.takeIf { kid -> kid in allKeyIds }
                    IdentityEntity(
                        it.id,
                        it.title,
                        it.username,
                        it.authType,
                        it.plainPassword,
                        safeKeyId,
                        it.passphrase,
                        it.isDefault
                    )
                })
            }
            if (payload.snippets.isNotEmpty()) {
                database.snippetDao().insertSnippets(payload.snippets.map { SnippetEntity.fromDomain(it) })
            }
            if (sortedGroups.isNotEmpty()) {
                database.hostGroupDao().insertGroups(sortedGroups.map { HostGroupEntity.fromDomain(it) })
            }
            if (sortedHosts.isNotEmpty()) {
                database.hostDao().insertHosts(sortedHosts.map { HostEntity.fromDomain(it) })
            }
            if (validPortForwards.isNotEmpty()) {
                database.portForwardDao().insertPortForwards(validPortForwards.map { PortForwardEntity.fromDomain(it) })
            }
        }

        payload
    }
}
