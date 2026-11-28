package io.github.frank94chan.bastionterm.core.model

import java.util.UUID

/**
 * 随 .btvault 包携带的全局偏好设置摘要与跨设备安全适配预检信息（不含任何明文秘密）。
 */
data class AppSettingsImportSummary(
    val themeMode: ThemeMode,
    val defaultFont: String,
    val defaultFontSizeSp: Int,
    val defaultColorScheme: String,
    val antiIdleMode: AntiIdleMode,
    val extraKeysCount: Int,
    val biometricLockEnabled: Boolean,
    val biometricProtectSecrets: Boolean,
    val fellBackBiometrics: Boolean = false,
    val fellBackFontFrom: String? = null
)

data class SanitizedAppSettingsResult(
    val settings: AppSettings,
    val fellBackBiometrics: Boolean,
    val fellBackFontFrom: String?
)

/**
 * 跨设备恢复 [AppSettings] 的安全兜底适配器：
 * - 若目标设备尚未配置生物识别或锁屏凭据，自动关闭生物识别应用锁与敏感项二次验证防止锁死；
 * - 若包内配置的自定义字体在当前设备不存在，自动回退至系统等宽字体；
 * - 夹紧数值型设置项边界。
 */
object AppSettingsTransferSanitizer {

    fun sanitizeForDevice(
        imported: AppSettings,
        canUseBiometricOrDeviceCredential: Boolean,
        availableFontNames: Set<String>
    ): SanitizedAppSettingsResult {
        val hadBiometricPolicy = imported.biometricLockEnabled || imported.biometricProtectSecrets
        val fellBackBiometrics = !canUseBiometricOrDeviceCredential && hadBiometricPolicy

        val allowedFonts = availableFontNames + TerminalFontDefaults.SYSTEM_MONOSPACE
        val cleanFont = imported.defaultFont.trim()
        val fontMissing = cleanFont.isEmpty() || cleanFont !in allowedFonts
        val fellBackFontFrom = if (fontMissing && cleanFont.isNotEmpty()) cleanFont else null

        val sanitized = imported.copy(
            defaultFont = if (fontMissing) TerminalFontDefaults.SYSTEM_MONOSPACE else cleanFont,
            defaultKeepAliveSeconds = imported.defaultKeepAliveSeconds.coerceAtLeast(0),
            biometricLockEnabled = if (canUseBiometricOrDeviceCredential) imported.biometricLockEnabled else false,
            biometricProtectSecrets = if (canUseBiometricOrDeviceCredential) imported.biometricProtectSecrets else false,
            biometricTimeoutSeconds = imported.biometricTimeoutSeconds.coerceAtLeast(0),
            selectionHighlightAlphaPercent = imported.selectionHighlightAlphaPercent.coerceIn(35, 95),
            antiIdleIntervalSeconds = imported.antiIdleIntervalSeconds.coerceIn(15, 1800),
            autoReconnectMaxAttempts = imported.autoReconnectMaxAttempts.coerceIn(1, 10)
        )
        return SanitizedAppSettingsResult(
            settings = sanitized,
            fellBackBiometrics = fellBackBiometrics,
            fellBackFontFrom = fellBackFontFrom
        )
    }

    fun buildSummary(
        imported: AppSettings,
        canUseBiometricOrDeviceCredential: Boolean = true,
        availableFontNames: Set<String> = setOf(TerminalFontDefaults.SYSTEM_MONOSPACE)
    ): AppSettingsImportSummary {
        val sanitized = sanitizeForDevice(
            imported = imported,
            canUseBiometricOrDeviceCredential = canUseBiometricOrDeviceCredential,
            availableFontNames = availableFontNames
        )
        return AppSettingsImportSummary(
            themeMode = sanitized.settings.themeMode,
            defaultFont = sanitized.settings.defaultFont,
            defaultFontSizeSp = sanitized.settings.defaultFontSizeSp,
            defaultColorScheme = sanitized.settings.defaultColorScheme,
            antiIdleMode = sanitized.settings.antiIdleMode,
            extraKeysCount = sanitized.settings.extraKeysRow1.size + sanitized.settings.extraKeysRow2.size,
            biometricLockEnabled = sanitized.settings.biometricLockEnabled,
            biometricProtectSecrets = sanitized.settings.biometricProtectSecrets,
            fellBackBiometrics = sanitized.fellBackBiometrics,
            fellBackFontFrom = sanitized.fellBackFontFrom
        )
    }
}

/**
 * 本地库已有 ID 与占位名称快照，用于 .btvault 导入前精确 UUID 冲突判定及 KEEP_BOTH 命名消歧。
 */
data class LocalVaultSnapshot(
    val hostIds: Set<String> = emptySet(),
    val groupIds: Set<String> = emptySet(),
    val identityIds: Set<String> = emptySet(),
    val keyPairIds: Set<String> = emptySet(),
    val portForwardIds: Set<String> = emptySet(),
    val snippetIds: Set<String> = emptySet(),
    val highlightRuleIds: Set<String> = emptySet(),
    val usedHostLabels: Set<String> = emptySet(),
    val usedGroupNames: Set<String> = emptySet(),
    val usedIdentityTitles: Set<String> = emptySet(),
    val usedKeyAliases: Set<String> = emptySet(),
    val usedPortForwardNames: Set<String> = emptySet(),
    val usedSnippetTitles: Set<String> = emptySet(),
    val usedHighlightRuleNames: Set<String> = emptySet()
)

/**
 * 解密后的 .btvault 安全展示预览（严格剥离明文密码与私钥内容，仅用于 UI 冲突确认）。
 */
data class VaultImportPreview(
    val fileName: String,
    val exportedAt: Long,
    val hostCount: Int,
    val groupCount: Int,
    val identityCount: Int,
    val keyPairCount: Int,
    val portForwardCount: Int,
    val snippetCount: Int,
    val highlightRuleCount: Int,
    val conflictingHostCount: Int,
    val conflictingGroupCount: Int,
    val conflictingIdentityCount: Int,
    val conflictingKeyPairCount: Int,
    val conflictingPortForwardCount: Int,
    val conflictingSnippetCount: Int,
    val conflictingHighlightRuleCount: Int,
    val conflictingHostLabels: List<String> = emptyList(),
    val conflictingIdentityTitles: List<String> = emptyList(),
    val conflictingKeyAliases: List<String> = emptyList(),
    val conflictingGroupNames: List<String> = emptyList(),
    val appSettingsSummary: AppSettingsImportSummary? = null
) {
    val totalConflictCount: Int
        get() = conflictingHostCount +
            conflictingGroupCount +
            conflictingIdentityCount +
            conflictingKeyPairCount +
            conflictingPortForwardCount +
            conflictingSnippetCount +
            conflictingHighlightRuleCount

    val hasConflicts: Boolean
        get() = totalConflictCount > 0
}

/**
 * 按 [ImportConflictStrategy] 解析出的最终待写入载荷集合及各维度统计结果。
 */
data class VaultImportResolution(
    val strategy: ImportConflictStrategy,
    val keyPairsToUpsert: List<KeyPair>,
    val identitiesToUpsert: List<Identity>,
    val snippetsToUpsert: List<Snippet>,
    val groupsToUpsert: List<HostGroup>,
    val hostsToUpsert: List<Host>,
    val portForwardsToUpsert: List<PortForwardRule>,
    val mergedHighlightRules: List<HighlightRule>,
    val allValidKeyIds: Set<String>,
    val allValidIdentityIds: Set<String>,
    val allValidSnippetIds: Set<String>,
    val allValidGroupIds: Set<String>,
    val allValidHostIds: Set<String>,
    val addedHostsCount: Int,
    val overwrittenHostsCount: Int,
    val skippedHostsCount: Int,
    val addedGroupsCount: Int,
    val overwrittenGroupsCount: Int,
    val skippedGroupsCount: Int,
    val addedIdentitiesCount: Int,
    val overwrittenIdentitiesCount: Int,
    val skippedIdentitiesCount: Int,
    val addedKeyPairsCount: Int,
    val overwrittenKeyPairsCount: Int,
    val skippedKeyPairsCount: Int,
    val addedSnippetsCount: Int,
    val addedPortForwardsCount: Int,
    val addedHighlightRulesCount: Int,
    val overwrittenHighlightRulesCount: Int
)

/**
 * 纯 Kotlin .btvault 冲突预览与全链路外键重映射解析器（单一真源）：
 * - 按实体 UUID (`id`) 精确判定冲突；
 * - SKIP：跳过与本地同 UUID 条目，仅写入新增条目并允许新条目关联本地已有父分组/凭据；
 * - OVERWRITE：按 UUID 覆盖更新本地条目并写入新增条目；
 * - KEEP_BOTH：为冲突条目分配新 UUID 与后缀 `(n)`，同时重映射包内全部内部外键关联，原本地条目零修改。
 */
object VaultImportResolver {

    private data class PlannedEntitySlot<T>(
        val original: T,
        val targetId: String,
        val targetName: String
    )

    private data class PlannedBatch<T>(
        val slots: List<PlannedEntitySlot<T>>,
        val idMap: Map<String, String>,
        val validIds: Set<String>,
        val addedCount: Int,
        val overwrittenCount: Int,
        val skippedCount: Int
    )

    fun preview(
        fileName: String,
        payload: ExportVaultPayload,
        local: LocalVaultSnapshot,
        canUseBiometricOrDeviceCredential: Boolean = true,
        availableFontNames: Set<String> = setOf(TerminalFontDefaults.SYSTEM_MONOSPACE)
    ): VaultImportPreview {
        val conflictingHosts = payload.hosts.filter { it.id in local.hostIds }
        val conflictingGroups = payload.groups.filter { it.id in local.groupIds }
        val conflictingIdentities = payload.identities.filter { it.id in local.identityIds }
        val conflictingKeyPairs = payload.keyPairs.filter { it.id in local.keyPairIds }
        val conflictingPortForwards = payload.portForwards.filter { it.id in local.portForwardIds }
        val conflictingSnippets = payload.snippets.filter { it.id in local.snippetIds }
        val conflictingHighlightRules = payload.highlightRules.filter { it.id in local.highlightRuleIds }

        val settingsSummary = payload.appSettings?.let { settings ->
            AppSettingsTransferSanitizer.buildSummary(
                imported = settings,
                canUseBiometricOrDeviceCredential = canUseBiometricOrDeviceCredential,
                availableFontNames = availableFontNames
            )
        }

        return VaultImportPreview(
            fileName = fileName,
            exportedAt = payload.exportedAt,
            hostCount = payload.hosts.size,
            groupCount = payload.groups.size,
            identityCount = payload.identities.size,
            keyPairCount = payload.keyPairs.size,
            portForwardCount = payload.portForwards.size,
            snippetCount = payload.snippets.size,
            highlightRuleCount = payload.highlightRules.size,
            conflictingHostCount = conflictingHosts.size,
            conflictingGroupCount = conflictingGroups.size,
            conflictingIdentityCount = conflictingIdentities.size,
            conflictingKeyPairCount = conflictingKeyPairs.size,
            conflictingPortForwardCount = conflictingPortForwards.size,
            conflictingSnippetCount = conflictingSnippets.size,
            conflictingHighlightRuleCount = conflictingHighlightRules.size,
            conflictingHostLabels = conflictingHosts.map { it.label }.distinct(),
            conflictingIdentityTitles = conflictingIdentities.map { it.title }.distinct(),
            conflictingKeyAliases = conflictingKeyPairs.map { it.alias }.distinct(),
            conflictingGroupNames = conflictingGroups.map { it.name }.distinct(),
            appSettingsSummary = settingsSummary
        )
    }

    fun resolve(
        payload: ExportVaultPayload,
        local: LocalVaultSnapshot,
        existingHighlightRules: List<HighlightRule>,
        strategy: ImportConflictStrategy,
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): VaultImportResolution {
        val keyBatch = planEntityBatch(
            incoming = payload.keyPairs,
            existingIds = local.keyPairIds,
            existingLowerNames = local.usedKeyAliases,
            strategy = strategy,
            idGenerator = idGenerator,
            getId = { it.id },
            getName = { it.alias }
        )
        val identityBatch = planEntityBatch(
            incoming = payload.identities,
            existingIds = local.identityIds,
            existingLowerNames = local.usedIdentityTitles,
            strategy = strategy,
            idGenerator = idGenerator,
            getId = { it.id },
            getName = { it.title }
        )
        val snippetBatch = planEntityBatch(
            incoming = payload.snippets,
            existingIds = local.snippetIds,
            existingLowerNames = local.usedSnippetTitles,
            strategy = strategy,
            idGenerator = idGenerator,
            getId = { it.id },
            getName = { it.title }
        )
        val groupBatch = planEntityBatch(
            incoming = payload.groups,
            existingIds = local.groupIds,
            existingLowerNames = local.usedGroupNames,
            strategy = strategy,
            idGenerator = idGenerator,
            getId = { it.id },
            getName = { it.name }
        )
        val hostBatch = planEntityBatch(
            incoming = payload.hosts,
            existingIds = local.hostIds,
            existingLowerNames = local.usedHostLabels,
            strategy = strategy,
            idGenerator = idGenerator,
            getId = { it.id },
            getName = { it.label }
        )
        val pfBatch = planEntityBatch(
            incoming = payload.portForwards,
            existingIds = local.portForwardIds,
            existingLowerNames = local.usedPortForwardNames,
            strategy = strategy,
            idGenerator = idGenerator,
            getId = { it.id },
            getName = { it.name }
        )

        val resolvedKeys = keyBatch.slots.map { slot ->
            slot.original.copy(id = slot.targetId, alias = slot.targetName)
        }
        val resolvedIdentities = identityBatch.slots.map { slot ->
            val remappedKeyId = slot.original.keyId
                ?.let { keyBatch.idMap[it] ?: it }
                ?.takeIf { it.isNotBlank() && it in keyBatch.validIds }
            slot.original.copy(
                id = slot.targetId,
                title = slot.targetName,
                keyId = remappedKeyId
            )
        }
        val resolvedSnippets = snippetBatch.slots.map { slot ->
            slot.original.copy(id = slot.targetId, title = slot.targetName)
        }
        val resolvedGroups = groupBatch.slots.map { slot ->
            val remappedParent = slot.original.parentId
                ?.let { groupBatch.idMap[it] ?: it }
                ?.takeIf { it.isNotBlank() && it != slot.targetId && it in groupBatch.validIds }
            slot.original.copy(
                id = slot.targetId,
                name = slot.targetName,
                parentId = remappedParent
            )
        }
        val resolvedHosts = hostBatch.slots.map { slot ->
            val remappedJump = slot.original.jumpHostId
                ?.let { hostBatch.idMap[it] ?: it }
                ?.takeIf { it.isNotBlank() && it != slot.targetId && it in hostBatch.validIds }
            val remappedIdentity = slot.original.identityId
                ?.let { identityBatch.idMap[it] ?: it }
                ?.takeIf { it.isNotBlank() && it in identityBatch.validIds }
            val remappedGroup = slot.original.groupId
                ?.let { groupBatch.idMap[it] ?: it }
                ?.takeIf { it.isNotBlank() && it in groupBatch.validIds }
            val remappedSnippet = slot.original.snippetId
                ?.let { snippetBatch.idMap[it] ?: it }
                ?.takeIf { it.isNotBlank() && it in snippetBatch.validIds }

            slot.original.copy(
                id = slot.targetId,
                label = slot.targetName,
                jumpHostId = remappedJump,
                identityId = remappedIdentity,
                groupId = remappedGroup,
                snippetId = remappedSnippet
            )
        }
        val resolvedPortForwards = pfBatch.slots.mapNotNull { slot ->
            val remappedHostId = slot.original.hostId
                .let { hostBatch.idMap[it] ?: it }
                .takeIf { it.isNotBlank() && it in hostBatch.validIds }
                ?: return@mapNotNull null
            slot.original.copy(
                id = slot.targetId,
                name = slot.targetName,
                hostId = remappedHostId
            )
        }

        val (mergedRules, addedRules, overwrittenRules) = resolveHighlightRules(
            incoming = payload.highlightRules,
            existing = existingHighlightRules,
            strategy = strategy,
            idGenerator = idGenerator
        )

        return VaultImportResolution(
            strategy = strategy,
            keyPairsToUpsert = resolvedKeys,
            identitiesToUpsert = resolvedIdentities,
            snippetsToUpsert = resolvedSnippets,
            groupsToUpsert = resolvedGroups,
            hostsToUpsert = resolvedHosts,
            portForwardsToUpsert = resolvedPortForwards,
            mergedHighlightRules = mergedRules,
            allValidKeyIds = keyBatch.validIds,
            allValidIdentityIds = identityBatch.validIds,
            allValidSnippetIds = snippetBatch.validIds,
            allValidGroupIds = groupBatch.validIds,
            allValidHostIds = hostBatch.validIds,
            addedHostsCount = hostBatch.addedCount,
            overwrittenHostsCount = hostBatch.overwrittenCount,
            skippedHostsCount = hostBatch.skippedCount,
            addedGroupsCount = groupBatch.addedCount,
            overwrittenGroupsCount = groupBatch.overwrittenCount,
            skippedGroupsCount = groupBatch.skippedCount,
            addedIdentitiesCount = identityBatch.addedCount,
            overwrittenIdentitiesCount = identityBatch.overwrittenCount,
            skippedIdentitiesCount = identityBatch.skippedCount,
            addedKeyPairsCount = keyBatch.addedCount,
            overwrittenKeyPairsCount = keyBatch.overwrittenCount,
            skippedKeyPairsCount = keyBatch.skippedCount,
            addedSnippetsCount = snippetBatch.addedCount,
            addedPortForwardsCount = pfBatch.addedCount,
            addedHighlightRulesCount = addedRules,
            overwrittenHighlightRulesCount = overwrittenRules
        )
    }

    private fun <T> planEntityBatch(
        incoming: List<T>,
        existingIds: Set<String>,
        existingLowerNames: Set<String>,
        strategy: ImportConflictStrategy,
        idGenerator: () -> String,
        getId: (T) -> String,
        getName: (T) -> String
    ): PlannedBatch<T> {
        val knownIds = existingIds.toMutableSet()
        val seenIncomingIds = HashSet<String>()
        val usedLowerNames = existingLowerNames.mapTo(HashSet()) { it.trim().lowercase() }
        val idMap = HashMap<String, String>()
        val slots = ArrayList<PlannedEntitySlot<T>>(incoming.size)

        var addedCount = 0
        var overwrittenCount = 0
        var skippedCount = 0

        for (item in incoming) {
            val origId = getId(item)
            val origName = getName(item)
            val conflictsWithExisting = origId in existingIds
            val isFirstSeen = seenIncomingIds.add(origId)

            when (strategy) {
                ImportConflictStrategy.SKIP -> {
                    if (conflictsWithExisting || !isFirstSeen) {
                        skippedCount++
                        continue
                    }
                    knownIds.add(origId)
                    slots.add(PlannedEntitySlot(item, origId, origName))
                    addedCount++
                }
                ImportConflictStrategy.OVERWRITE -> {
                    knownIds.add(origId)
                    slots.add(PlannedEntitySlot(item, origId, origName))
                    if (conflictsWithExisting || !isFirstSeen) {
                        overwrittenCount++
                    } else {
                        addedCount++
                    }
                }
                ImportConflictStrategy.KEEP_BOTH -> {
                    if (conflictsWithExisting || !isFirstSeen) {
                        val newId = generateUniqueId(knownIds, idGenerator)
                        knownIds.add(newId)
                        idMap.putIfAbsent(origId, newId)
                        val newName = disambiguateName(origName, usedLowerNames)
                        slots.add(PlannedEntitySlot(item, newId, newName))
                        addedCount++
                    } else {
                        knownIds.add(origId)
                        usedLowerNames.add(origName.trim().lowercase())
                        slots.add(PlannedEntitySlot(item, origId, origName))
                        addedCount++
                    }
                }
            }
        }

        return PlannedBatch(
            slots = slots,
            idMap = idMap,
            validIds = knownIds,
            addedCount = addedCount,
            overwrittenCount = overwrittenCount,
            skippedCount = skippedCount
        )
    }

    private fun resolveHighlightRules(
        incoming: List<HighlightRule>,
        existing: List<HighlightRule>,
        strategy: ImportConflictStrategy,
        idGenerator: () -> String
    ): Triple<List<HighlightRule>, Int, Int> {
        if (incoming.isEmpty()) return Triple(existing, 0, 0)

        val result = existing.toMutableList()
        val indexById = existing.withIndex().associateTo(HashMap()) { it.value.id to it.index }
        val knownIds = existing.mapTo(HashSet()) { it.id }
        val usedLowerNames = existing.mapTo(HashSet()) { it.name.trim().lowercase() }
        var added = 0
        var overwritten = 0

        for (rule in incoming) {
            val existingIdx = indexById[rule.id]
            if (existingIdx != null) {
                when (strategy) {
                    ImportConflictStrategy.SKIP -> Unit
                    ImportConflictStrategy.OVERWRITE -> {
                        result[existingIdx] = rule
                        overwritten++
                    }
                    ImportConflictStrategy.KEEP_BOTH -> {
                        val newId = generateUniqueId(knownIds, idGenerator)
                        knownIds.add(newId)
                        val newName = disambiguateName(rule.name, usedLowerNames)
                        indexById[newId] = result.size
                        result.add(rule.copy(id = newId, name = newName))
                        added++
                    }
                }
            } else {
                knownIds.add(rule.id)
                usedLowerNames.add(rule.name.trim().lowercase())
                indexById[rule.id] = result.size
                result.add(rule)
                added++
            }
        }
        return Triple(result, added, overwritten)
    }

    private fun generateUniqueId(knownIds: Set<String>, idGenerator: () -> String): String {
        var candidate = idGenerator()
        while (candidate in knownIds) {
            candidate = idGenerator()
        }
        return candidate
    }

    private fun disambiguateName(rawName: String, usedLowerNames: MutableSet<String>): String {
        val base = rawName.trim().ifEmpty { "未命名" }
        var index = 1
        var candidate = "$base ($index)"
        while (candidate.lowercase() in usedLowerNames) {
            index++
            candidate = "$base ($index)"
        }
        usedLowerNames.add(candidate.lowercase())
        return candidate
    }
}
