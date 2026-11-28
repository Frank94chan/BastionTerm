package io.github.frank94chan.bastionterm.core.model

/**
 * .btvault 加密包导出范围配置：
 * - exportAll = true：全量导出全部资产与高亮规则（个人全量灾备）
 * - exportAll = false：按选定主机分组（可选含未分组主机）进行子集导出，并自动解析外键闭包
 * - includeAppSettings：是否随包备份全局偏好设置（全量备份默认开启，子集导出默认关闭）
 */
data class VaultExportSelection(
    val exportAll: Boolean = true,
    val selectedGroupIds: Set<String> = emptySet(),
    val includeUngroupedHosts: Boolean = false,
    val includeAppSettings: Boolean = exportAll
) {
    val isSubsetSelectionEmpty: Boolean
        get() = !exportAll && selectedGroupIds.isEmpty() && !includeUngroupedHosts
}

/**
 * 因跳板机外键链 (`jumpHostId`) 被跨分组自动拖入的跳板主机提示信息。
 */
data class ExportedJumpHostNotice(
    val host: Host,
    val sourceGroupPath: String,
    val referencedByHostLabels: List<String>
)

/**
 * 将被随包导出的身份凭据及其复用/跨边界风险画像。
 */
data class ExportedIdentityNotice(
    val identity: Identity,
    val isPulledByJumpHostOnly: Boolean,
    val sharedWithUnselectedCount: Int,
    val referencedByHostLabels: List<String>
) {
    val hasCrossBoundaryRisk: Boolean
        get() = isPulledByJumpHostOnly || sharedWithUnselectedCount > 0
}

/**
 * 将被随包导出的 SSH 密钥对及其复用/跨边界风险画像。
 */
data class ExportedKeyPairNotice(
    val keyPair: KeyPair,
    val isPulledByJumpHostOnly: Boolean,
    val sharedWithUnselectedCount: Int,
    val sharedWithOtherIdentitiesCount: Int,
    val referencedByIdentityTitles: List<String>
) {
    val hasCrossBoundaryRisk: Boolean
        get() = isPulledByJumpHostOnly || sharedWithUnselectedCount > 0 || sharedWithOtherIdentitiesCount > 0
}

/**
 * .btvault 导出执行计划（包含可直接打包的纯净 Payload 以及供导出前确认弹窗展示的依赖/风控明细）。
 */
data class VaultExportPlan(
    val selection: VaultExportSelection,
    val payload: ExportVaultPayload,
    val selectedGroupNames: List<String> = emptyList(),
    val ancestorGroupOnlyNames: List<String> = emptyList(),
    val primaryHostCount: Int = payload.hosts.size,
    val pulledJumpHostCount: Int = 0,
    val pulledJumpHostNotices: List<ExportedJumpHostNotice> = emptyList(),
    val identityNotices: List<ExportedIdentityNotice> = emptyList(),
    val keyPairNotices: List<ExportedKeyPairNotice> = emptyList()
) {
    val hasCrossBoundaryRisk: Boolean
        get() = pulledJumpHostNotices.isNotEmpty() ||
            identityNotices.any { it.hasCrossBoundaryRisk } ||
            keyPairNotices.any { it.hasCrossBoundaryRisk }

    val includesAppSettings: Boolean
        get() = payload.appSettings != null
}

/**
 * 纯 Kotlin 导出力度与外键闭包解析器（单一真源）：
 * 负责根据导出范围筛选主资产、无环递归追踪跳板机链、收集关联凭据/密钥/片段/高亮规则、
 * 剥离跨分组跳板机上的个人附属字段，并产出用于预览确认的风险提示画像。
 */
object VaultExportResolver {

    private const val LABEL_UNGROUPED = "未分组"

    fun resolve(
        selection: VaultExportSelection,
        allHosts: List<Host>,
        allGroups: List<HostGroup>,
        allIdentities: List<Identity>,
        allKeyPairs: List<KeyPair>,
        allPortForwards: List<PortForwardRule>,
        allSnippets: List<Snippet>,
        allHighlightRules: List<HighlightRule>,
        appSettings: AppSettings? = null,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): VaultExportPlan {
        if (selection.exportAll) {
            return resolveFullBackup(
                selection = selection,
                allHosts = allHosts,
                allGroups = allGroups,
                allIdentities = allIdentities,
                allKeyPairs = allKeyPairs,
                allPortForwards = allPortForwards,
                allSnippets = allSnippets,
                allHighlightRules = allHighlightRules,
                appSettings = appSettings,
                exportedAtEpochMs = exportedAtEpochMs
            )
        }

        val groupsById = allGroups.associateBy { it.id }
        val hostsById = allHosts.associateBy { it.id }
        val identitiesById = allIdentities.associateBy { it.id }
        val keysById = allKeyPairs.associateBy { it.id }
        val snippetsById = allSnippets.associateBy { it.id }

        val validSelectedGroupIds = selection.selectedGroupIds.filterTo(LinkedHashSet()) { it in groupsById }

        // 收集选定分组及其结构祖先目录（仅携带目录元数据以保留层级路径，不拖入祖先目录下的未选主机）
        val closureGroupIds = LinkedHashSet<String>()
        for (gid in validSelectedGroupIds) {
            var curr: String? = gid
            val pathVisited = HashSet<String>()
            while (curr != null && curr in groupsById && pathVisited.add(curr)) {
                closureGroupIds.add(curr)
                curr = groupsById[curr]?.parentId
            }
        }
        val ancestorOnlyGroupIds = closureGroupIds - validSelectedGroupIds
        val exportedGroups = allGroups
            .filter { it.id in closureGroupIds }
            .map { g ->
                val validParent = g.parentId?.takeIf { it.isNotBlank() && it != g.id && it in closureGroupIds }
                if (validParent == g.parentId) g else g.copy(parentId = validParent)
            }

        // 1. 主筛选集：属于所选分组（或可选包含未分组）的主机
        val primaryHostsRaw = allHosts.filter { host ->
            val gid = host.groupId?.takeIf { it.isNotBlank() }
            (gid != null && gid in validSelectedGroupIds) ||
                (selection.includeUngroupedHosts && gid == null)
        }
        val primaryHostIds = primaryHostsRaw.mapTo(LinkedHashSet()) { it.id }

        // 2. 外键闭包：沿 jumpHostId BFS 追踪未在主筛选集内的跨分组跳板机（支持循环防死锁）
        val allExportedHostIds = LinkedHashSet<String>(primaryHostIds)
        val pulledJumpHostIds = LinkedHashSet<String>()
        val queue = ArrayDeque<Host>().apply { addAll(primaryHostsRaw) }
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            val jumpId = curr.jumpHostId?.takeIf { it.isNotBlank() && it != curr.id } ?: continue
            val jumpHost = hostsById[jumpId] ?: continue
            if (allExportedHostIds.add(jumpId)) {
                pulledJumpHostIds.add(jumpId)
                queue.addLast(jumpHost)
            }
        }

        // 3. 按原序整理导出主机，并对外部关系字段进行净化隔离：
        // - 选中主机仅保留有效且在导出闭包内的外键
        // - 被拖入的跨分组跳板机剥离个人分组/代码片段/启动命令/高亮组/标签/备注，只保留中继连接参数
        val exportedHosts = allHosts.filter { it.id in allExportedHostIds }.map { host ->
            val cleanIdentityId = host.identityId?.takeIf { it.isNotBlank() && it in identitiesById }
            val cleanJumpId = host.jumpHostId?.takeIf { it.isNotBlank() && it != host.id && it in allExportedHostIds }
            if (host.id in primaryHostIds) {
                host.copy(
                    groupId = host.groupId?.takeIf { it.isNotBlank() && it in closureGroupIds },
                    identityId = cleanIdentityId,
                    jumpHostId = cleanJumpId,
                    snippetId = host.snippetId?.takeIf { it.isNotBlank() && it in snippetsById }
                )
            } else {
                host.copy(
                    groupId = null,
                    identityId = cleanIdentityId,
                    jumpHostId = cleanJumpId,
                    snippetId = null,
                    tags = emptyList(),
                    autoRunCommands = emptyList(),
                    highlightGroupName = null,
                    notes = ""
                )
            }
        }

        // 4. 收集闭包含有的凭据与私钥（仅当 AuthType.KEY 且存在有效 keyId 时追踪密钥对）
        val neededIdentityIds = exportedHosts.mapNotNullTo(LinkedHashSet()) { it.identityId }
        val exportedIdentities = allIdentities
            .filter { it.id in neededIdentityIds }
            .map { ident ->
                val validKeyId = if (ident.authType == AuthType.KEY) {
                    ident.keyId?.takeIf { it.isNotBlank() && it in keysById }
                } else {
                    null
                }
                if (validKeyId == ident.keyId) ident else ident.copy(keyId = validKeyId)
            }

        val neededKeyIds = exportedIdentities
            .filter { it.authType == AuthType.KEY }
            .mapNotNullTo(LinkedHashSet()) { it.keyId }
        val exportedKeyPairs = allKeyPairs.filter { it.id in neededKeyIds }

        // 5. 仅为主筛选集主机导出端口转发、绑定代码片段与显式绑定的自定义高亮规则
        val primaryExportedHosts = exportedHosts.filter { it.id in primaryHostIds }
        val exportedPortForwards = allPortForwards.filter { it.hostId in primaryHostIds }
        val neededSnippetIds = primaryExportedHosts.mapNotNullTo(LinkedHashSet()) { it.snippetId }
        val exportedSnippets = allSnippets.filter { it.id in neededSnippetIds }

        val neededHighlightGroups = primaryExportedHosts
            .mapNotNull { host ->
                host.highlightGroupName
                    ?.trim()
                    ?.takeIf { g -> g.isNotBlank() && g != "全部" && g != "默认 / 全部高亮规则" }
                    ?.lowercase()
            }
            .toSet()
        val exportedHighlightRules = if (neededHighlightGroups.isEmpty()) {
            emptyList()
        } else {
            allHighlightRules.filter { it.groupName.trim().lowercase() in neededHighlightGroups }
        }

        // 6. 生成跨分组跳板机、凭据复用与密钥复用风控提示画像
        val unselectedHosts = allHosts.filter { it.id !in allExportedHostIds }

        val pulledJumpHostNotices = allHosts
            .filter { it.id in pulledJumpHostIds }
            .map { rawJump ->
                val sanitized = exportedHosts.first { it.id == rawJump.id }
                val referrers = exportedHosts
                    .filter { it.jumpHostId == rawJump.id }
                    .map { it.label }
                    .distinct()
                ExportedJumpHostNotice(
                    host = sanitized,
                    sourceGroupPath = formatGroupPath(rawJump.groupId, groupsById),
                    referencedByHostLabels = referrers
                )
            }

        val identityNotices = buildIdentityNotices(
            exportedIdentities = exportedIdentities,
            exportedHosts = exportedHosts,
            unselectedHosts = unselectedHosts,
            pulledJumpHostIds = pulledJumpHostIds
        )

        val keyPairNotices = buildKeyPairNotices(
            exportedKeyPairs = exportedKeyPairs,
            exportedIdentities = exportedIdentities,
            allIdentities = allIdentities,
            exportedHosts = exportedHosts,
            unselectedHosts = unselectedHosts,
            pulledJumpHostIds = pulledJumpHostIds
        )

        val selectedGroupDisplayNames = allGroups
            .filter { it.id in validSelectedGroupIds }
            .map { formatGroupPath(it.id, groupsById) }
            .let { names -> if (selection.includeUngroupedHosts) names + "未分组主机" else names }

        val ancestorOnlyDisplayNames = allGroups
            .filter { it.id in ancestorOnlyGroupIds }
            .map { formatGroupPath(it.id, groupsById) }

        val payload = ExportVaultPayload(
            exportedAt = exportedAtEpochMs,
            hosts = exportedHosts,
            identities = exportedIdentities,
            keyPairs = exportedKeyPairs,
            groups = exportedGroups,
            portForwards = exportedPortForwards,
            snippets = exportedSnippets,
            highlightRules = exportedHighlightRules,
            appSettings = if (selection.includeAppSettings) appSettings else null
        )

        return VaultExportPlan(
            selection = selection,
            payload = payload,
            selectedGroupNames = selectedGroupDisplayNames,
            ancestorGroupOnlyNames = ancestorOnlyDisplayNames,
            primaryHostCount = primaryHostIds.size,
            pulledJumpHostCount = pulledJumpHostIds.size,
            pulledJumpHostNotices = pulledJumpHostNotices,
            identityNotices = identityNotices,
            keyPairNotices = keyPairNotices
        )
    }

    private fun resolveFullBackup(
        selection: VaultExportSelection,
        allHosts: List<Host>,
        allGroups: List<HostGroup>,
        allIdentities: List<Identity>,
        allKeyPairs: List<KeyPair>,
        allPortForwards: List<PortForwardRule>,
        allSnippets: List<Snippet>,
        allHighlightRules: List<HighlightRule>,
        appSettings: AppSettings?,
        exportedAtEpochMs: Long
    ): VaultExportPlan {
        val payload = ExportVaultPayload(
            exportedAt = exportedAtEpochMs,
            hosts = allHosts,
            identities = allIdentities,
            keyPairs = allKeyPairs,
            groups = allGroups,
            portForwards = allPortForwards,
            snippets = allSnippets,
            highlightRules = allHighlightRules,
            appSettings = if (selection.includeAppSettings) appSettings else null
        )
        return VaultExportPlan(
            selection = selection,
            payload = payload,
            selectedGroupNames = listOf("全部主机与配置"),
            primaryHostCount = allHosts.size,
            identityNotices = buildIdentityNotices(
                exportedIdentities = allIdentities,
                exportedHosts = allHosts,
                unselectedHosts = emptyList(),
                pulledJumpHostIds = emptySet()
            ),
            keyPairNotices = buildKeyPairNotices(
                exportedKeyPairs = allKeyPairs,
                exportedIdentities = allIdentities,
                allIdentities = allIdentities,
                exportedHosts = allHosts,
                unselectedHosts = emptyList(),
                pulledJumpHostIds = emptySet()
            )
        )
    }

    private fun buildIdentityNotices(
        exportedIdentities: List<Identity>,
        exportedHosts: List<Host>,
        unselectedHosts: List<Host>,
        pulledJumpHostIds: Set<String>
    ): List<ExportedIdentityNotice> {
        return exportedIdentities
            .map { ident ->
                val usedByExported = exportedHosts.filter { it.identityId == ident.id }
                val isPulledOnly = usedByExported.isNotEmpty() && usedByExported.all { it.id in pulledJumpHostIds }
                val sharedUnselected = unselectedHosts.count { it.identityId == ident.id }
                ExportedIdentityNotice(
                    identity = ident,
                    isPulledByJumpHostOnly = isPulledOnly,
                    sharedWithUnselectedCount = sharedUnselected,
                    referencedByHostLabels = usedByExported.map { it.label }.distinct()
                )
            }
            .sortedByDescending { it.hasCrossBoundaryRisk }
    }

    private fun buildKeyPairNotices(
        exportedKeyPairs: List<KeyPair>,
        exportedIdentities: List<Identity>,
        allIdentities: List<Identity>,
        exportedHosts: List<Host>,
        unselectedHosts: List<Host>,
        pulledJumpHostIds: Set<String>
    ): List<ExportedKeyPairNotice> {
        val exportedIdentityIds = exportedIdentities.mapTo(HashSet()) { it.id }
        return exportedKeyPairs
            .map { kp ->
                val refExportedIdents = exportedIdentities.filter { it.authType == AuthType.KEY && it.keyId == kp.id }
                val refExportedIdentIds = refExportedIdents.mapTo(HashSet()) { it.id }
                val allKeyIdentityIds = allIdentities
                    .filter { it.authType == AuthType.KEY && it.keyId == kp.id }
                    .mapTo(HashSet()) { it.id }

                val usedByExported = exportedHosts.filter { it.identityId in refExportedIdentIds }
                val isPulledOnly = usedByExported.isNotEmpty() && usedByExported.all { it.id in pulledJumpHostIds }
                val sharedUnselectedHosts = unselectedHosts.count { it.identityId in allKeyIdentityIds }
                val otherIdentities = allKeyIdentityIds.count { it !in exportedIdentityIds }

                ExportedKeyPairNotice(
                    keyPair = kp,
                    isPulledByJumpHostOnly = isPulledOnly,
                    sharedWithUnselectedCount = sharedUnselectedHosts,
                    sharedWithOtherIdentitiesCount = otherIdentities,
                    referencedByIdentityTitles = refExportedIdents.map { it.title }.distinct()
                )
            }
            .sortedByDescending { it.hasCrossBoundaryRisk }
    }

    private fun formatGroupPath(groupId: String?, groupsById: Map<String, HostGroup>): String {
        if (groupId.isNullOrBlank()) return LABEL_UNGROUPED
        val names = ArrayList<String>()
        var currId: String? = groupId
        val visited = HashSet<String>()
        while (currId != null && visited.add(currId)) {
            val g = groupsById[currId] ?: break
            names.add(0, g.name)
            currId = g.parentId
        }
        return if (names.isEmpty()) LABEL_UNGROUPED else names.joinToString(" / ")
    }
}
