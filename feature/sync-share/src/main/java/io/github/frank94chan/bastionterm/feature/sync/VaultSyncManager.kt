package io.github.frank94chan.bastionterm.feature.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import io.github.frank94chan.bastionterm.core.database.AppDatabase
import io.github.frank94chan.bastionterm.core.database.entity.HostEntity
import io.github.frank94chan.bastionterm.core.database.entity.HostGroupEntity
import io.github.frank94chan.bastionterm.core.database.entity.IdentityEntity
import io.github.frank94chan.bastionterm.core.database.entity.KeyPairEntity
import io.github.frank94chan.bastionterm.core.database.entity.PortForwardEntity
import io.github.frank94chan.bastionterm.core.database.entity.SnippetEntity
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.LocalVaultSnapshot
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import io.github.frank94chan.bastionterm.core.model.VaultExportPlan
import io.github.frank94chan.bastionterm.core.model.VaultExportResolver
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.model.VaultImportPreview
import io.github.frank94chan.bastionterm.core.model.VaultImportResolution
import io.github.frank94chan.bastionterm.core.model.VaultImportResolver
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
        highlightRules: List<HighlightRule> = emptyList(),
        appSettings: AppSettings? = null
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
            allHighlightRules = highlightRules,
            appSettings = appSettings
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
        selection: VaultExportSelection = VaultExportSelection(),
        appSettings: AppSettings? = null
    ): ByteArray = withContext(Dispatchers.IO) {
        val plan = buildExportPlan(
            selection = selection,
            highlightRules = highlightRules,
            appSettings = appSettings
        )
        packExportPayload(plan.payload, masterPassword, cipherType)
    }

    /**
     * 解密 `.btvault` 加密包并基于本地数据库现状构建非敏感冲突与配置摘要预览，暂不落库。
     */
    suspend fun inspectEncryptedVault(
        fileName: String,
        vaultBytes: ByteArray,
        masterPassword: CharArray,
        existingHighlightRules: List<HighlightRule> = emptyList(),
        canUseBiometricOrDeviceCredential: Boolean = true,
        availableFontNames: Set<String> = setOf(TerminalFontDefaults.SYSTEM_MONOSPACE)
    ): Pair<ExportVaultPayload, VaultImportPreview> = withContext(Dispatchers.IO) {
        val payload = SecureVaultPacker.unpack(vaultBytes, masterPassword)
        val localSnapshot = loadLocalVaultSnapshot(existingHighlightRules)
        val preview = VaultImportResolver.preview(
            fileName = fileName,
            payload = payload,
            local = localSnapshot,
            canUseBiometricOrDeviceCredential = canUseBiometricOrDeviceCredential,
            availableFontNames = availableFontNames
        )
        payload to preview
    }

    /**
     * 按选定冲突策略将已解密的 `.btvault` 载荷按外键拓扑顺序原子化写入数据库。
     */
    suspend fun importPreparedVault(
        payload: ExportVaultPayload,
        strategy: ImportConflictStrategy = ImportConflictStrategy.OVERWRITE,
        existingHighlightRules: List<HighlightRule> = emptyList()
    ): VaultImportResolution = withContext(Dispatchers.IO) {
        database.withTransaction {
            val localSnapshot = loadLocalVaultSnapshot(existingHighlightRules)
            val resolution = VaultImportResolver.resolve(
                payload = payload,
                local = localSnapshot,
                existingHighlightRules = existingHighlightRules,
                strategy = strategy
            )

            val sortedGroups = VaultSyncTopology.sortGroupsTopologically(
                groups = resolution.groupsToUpsert,
                existingGroupIds = localSnapshot.groupIds
            )
            val sortedHosts = VaultSyncTopology.sortHostsTopologically(
                hosts = resolution.hostsToUpsert,
                existingHostIds = localSnapshot.hostIds,
                validIdentityIds = resolution.allValidIdentityIds,
                validGroupIds = resolution.allValidGroupIds,
                validSnippetIds = resolution.allValidSnippetIds
            )

            if (resolution.keyPairsToUpsert.isNotEmpty()) {
                database.keyPairDao().insertKeyPairs(resolution.keyPairsToUpsert.map {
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
            if (resolution.identitiesToUpsert.isNotEmpty()) {
                database.identityDao().insertIdentities(resolution.identitiesToUpsert.map {
                    val safeKeyId = it.keyId?.takeIf { kid -> kid in resolution.allValidKeyIds }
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
            if (resolution.snippetsToUpsert.isNotEmpty()) {
                database.snippetDao().insertSnippets(resolution.snippetsToUpsert.map { SnippetEntity.fromDomain(it) })
            }
            if (sortedGroups.isNotEmpty()) {
                database.hostGroupDao().insertGroups(sortedGroups.map { HostGroupEntity.fromDomain(it) })
            }
            if (sortedHosts.isNotEmpty()) {
                database.hostDao().insertHosts(sortedHosts.map { HostEntity.fromDomain(it) })
            }
            if (resolution.portForwardsToUpsert.isNotEmpty()) {
                database.portForwardDao().insertPortForwards(
                    resolution.portForwardsToUpsert.map { PortForwardEntity.fromDomain(it) }
                )
            }

            resolution
        }
    }

    /**
     * 一步解密并导入 .btvault 加密包（默认覆盖或按指定冲突策略落库）。
     */
    suspend fun importVaultWithMasterPassword(
        vaultBytes: ByteArray,
        masterPassword: CharArray,
        strategy: ImportConflictStrategy = ImportConflictStrategy.OVERWRITE
    ): ExportVaultPayload = withContext(Dispatchers.IO) {
        val payload = SecureVaultPacker.unpack(vaultBytes, masterPassword)
        importPreparedVault(payload = payload, strategy = strategy)
        payload
    }

    private suspend fun loadLocalVaultSnapshot(
        existingHighlightRules: List<HighlightRule>
    ): LocalVaultSnapshot {
        val keys = database.keyPairDao().getAllKeyPairsFlow().first()
        val identities = database.identityDao().getAllIdentitiesFlow().first()
        val snippets = database.snippetDao().getAllSnippetsFlow().first()
        val groups = database.hostGroupDao().getAllGroupsFlow().first()
        val hosts = database.hostDao().getAllHostsFlow().first()
        val portForwards = database.portForwardDao().getAllPortForwardsFlow().first()

        return LocalVaultSnapshot(
            hostIds = hosts.mapTo(HashSet()) { it.id },
            groupIds = groups.mapTo(HashSet()) { it.id },
            identityIds = identities.mapTo(HashSet()) { it.id },
            keyPairIds = keys.mapTo(HashSet()) { it.id },
            portForwardIds = portForwards.mapTo(HashSet()) { it.id },
            snippetIds = snippets.mapTo(HashSet()) { it.id },
            highlightRuleIds = existingHighlightRules.mapTo(HashSet()) { it.id },
            usedHostLabels = hosts.mapTo(HashSet()) { it.label.trim().lowercase() },
            usedGroupNames = groups.mapTo(HashSet()) { it.name.trim().lowercase() },
            usedIdentityTitles = identities.mapTo(HashSet()) { it.title.trim().lowercase() },
            usedKeyAliases = keys.mapTo(HashSet()) { it.alias.trim().lowercase() },
            usedPortForwardNames = portForwards.mapTo(HashSet()) { it.name.trim().lowercase() },
            usedSnippetTitles = snippets.mapTo(HashSet()) { it.title.trim().lowercase() },
            usedHighlightRuleNames = existingHighlightRules.mapTo(HashSet()) { it.name.trim().lowercase() }
        )
    }
}
