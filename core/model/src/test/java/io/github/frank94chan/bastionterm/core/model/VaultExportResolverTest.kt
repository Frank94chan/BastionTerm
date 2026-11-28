package io.github.frank94chan.bastionterm.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultExportResolverTest {

    private val teamRoot = HostGroup(id = "g-team", name = "团队", parentId = null)
    private val teamProd = HostGroup(id = "g-prod", name = "生产", parentId = "g-team")
    private val teamTest = HostGroup(id = "g-test", name = "测试", parentId = "g-team")
    private val personalGroup = HostGroup(id = "g-personal", name = "个人", parentId = null)

    private val teamKey = KeyPair(
        id = "k-team",
        alias = "team-ed25519",
        keyType = KeyType.ED25519,
        privateKeyOpenSsh = "TEAM_PRIV",
        publicKeyOpenSsh = "TEAM_PUB",
        fingerprintSha256 = "SHA256:team"
    )
    private val sharedJumpKey = KeyPair(
        id = "k-jump",
        alias = "bastion-rsa",
        keyType = KeyType.RSA,
        privateKeyOpenSsh = "JUMP_PRIV",
        publicKeyOpenSsh = "JUMP_PUB",
        fingerprintSha256 = "SHA256:jump"
    )
    private val personalOnlyKey = KeyPair(
        id = "k-personal",
        alias = "personal-only",
        keyType = KeyType.ED25519,
        privateKeyOpenSsh = "PERSONAL_PRIV",
        publicKeyOpenSsh = "PERSONAL_PUB",
        fingerprintSha256 = "SHA256:personal"
    )

    private val teamIdentity = Identity(
        id = "i-team",
        title = "团队部署账号",
        username = "deploy",
        authType = AuthType.KEY,
        keyId = "k-team"
    )
    private val sharedIdentity = Identity(
        id = "i-shared",
        title = "共用运维密码",
        username = "ops",
        authType = AuthType.PASSWORD,
        plainPassword = "ops-secret"
    )
    private val jumpIdentity = Identity(
        id = "i-jump",
        title = "跳板机凭据",
        username = "jumpuser",
        authType = AuthType.KEY,
        keyId = "k-jump"
    )
    private val unusedIdentitySameKey = Identity(
        id = "i-unused-same-key",
        title = "未导出同密钥账号",
        username = "altjump",
        authType = AuthType.KEY,
        keyId = "k-jump"
    )
    private val personalIdentity = Identity(
        id = "i-personal",
        title = "私人Root",
        username = "root",
        authType = AuthType.KEY,
        keyId = "k-personal"
    )

    private val teamSnippet = Snippet(id = "s-team", title = "查看负载", command = "uptime")
    private val jumpSnippet = Snippet(id = "s-jump", title = "私人跳板初始化", command = "cat ~/.secret")
    private val personalSnippet = Snippet(id = "s-personal", title = "个人命令", command = "echo private")

    @Test
    fun `exportAll true exports complete asset snapshot verbatim`() {
        val prodHost = Host(id = "h-prod", label = "Prod-1", hostname = "10.0.1.10", groupId = "g-prod", identityId = "i-team")
        val personalHost = Host(id = "h-pers", label = "Home-NAS", hostname = "192.168.1.2", groupId = "g-personal", identityId = "i-personal")
        val plan = VaultExportResolver.resolve(
            selection = VaultExportSelection(exportAll = true),
            allHosts = listOf(prodHost, personalHost),
            allGroups = listOf(teamRoot, teamProd, personalGroup),
            allIdentities = listOf(teamIdentity, personalIdentity),
            allKeyPairs = listOf(teamKey, personalOnlyKey),
            allPortForwards = listOf(PortForwardRule(id = "pf1", hostId = "h-prod", name = "DB", bindPort = 5432, targetPort = 5432)),
            allSnippets = listOf(teamSnippet, personalSnippet),
            allHighlightRules = HighlightRule.getDefaultRules()
        )

        assertEquals(2, plan.payload.hosts.size)
        assertEquals(3, plan.payload.groups.size)
        assertEquals(2, plan.payload.identities.size)
        assertEquals(2, plan.payload.keyPairs.size)
        assertEquals(2, plan.payload.snippets.size)
        assertEquals(4, plan.payload.highlightRules.size)
        assertEquals(0, plan.pulledJumpHostCount)
        assertFalse(plan.hasCrossBoundaryRisk)
    }

    @Test
    fun `subset export isolates personal assets and carries structural ancestor groups cleanly`() {
        val directRootHost = Host(
            id = "h-root-unselected",
            label = "Root-Private-Admin",
            hostname = "10.0.0.1",
            groupId = "g-team",
            identityId = "i-personal"
        )
        val prodHost = Host(
            id = "h-prod",
            label = "Prod-Web",
            hostname = "10.0.1.10",
            groupId = "g-prod",
            identityId = "i-team",
            snippetId = "s-team",
            highlightGroupName = "团队日志高亮"
        )
        val testHost = Host(
            id = "h-test",
            label = "Test-Web",
            hostname = "10.0.2.10",
            groupId = "g-test",
            identityId = "i-personal"
        )
        val personalHost = Host(
            id = "h-pers",
            label = "NAS",
            hostname = "192.168.1.9",
            groupId = "g-personal",
            identityId = "i-personal"
        )
        val pfProd = PortForwardRule(id = "pf-prod", hostId = "h-prod", name = "API", bindPort = 8080, targetPort = 8080)
        val pfPers = PortForwardRule(id = "pf-pers", hostId = "h-pers", name = "SMB", bindPort = 445, targetPort = 445)
        val teamRule = HighlightRule(id = "hr-team", name = "OOM", pattern = "OutOfMemory", groupName = "团队日志高亮")
        val persRule = HighlightRule(id = "hr-pers", name = "Secret", pattern = "my-internal-token", groupName = "个人规则")

        val plan = VaultExportResolver.resolve(
            selection = VaultExportSelection(exportAll = false, selectedGroupIds = setOf("g-prod")),
            allHosts = listOf(directRootHost, prodHost, testHost, personalHost),
            allGroups = listOf(teamRoot, teamProd, teamTest, personalGroup),
            allIdentities = listOf(teamIdentity, personalIdentity),
            allKeyPairs = listOf(teamKey, personalOnlyKey),
            allPortForwards = listOf(pfProd, pfPers),
            allSnippets = listOf(teamSnippet, personalSnippet),
            allHighlightRules = listOf(teamRule, persRule)
        )

        // 只导出了 g-prod 下的 Prod-Web；未选中父组 g-team 下的直属主机不导出，但 g-team 目录结构保留
        assertEquals(listOf("h-prod"), plan.payload.hosts.map { it.id })
        assertEquals(setOf("g-team", "g-prod"), plan.payload.groups.map { it.id }.toSet())
        assertEquals(listOf("团队"), plan.ancestorGroupOnlyNames)
        assertEquals(listOf("i-team"), plan.payload.identities.map { it.id })
        assertEquals(listOf("k-team"), plan.payload.keyPairs.map { it.id })
        assertEquals(listOf("pf-prod"), plan.payload.portForwards.map { it.id })
        assertEquals(listOf("s-team"), plan.payload.snippets.map { it.id })
        assertEquals(listOf("hr-team"), plan.payload.highlightRules.map { it.id })
        assertFalse(plan.hasCrossBoundaryRisk)
    }

    @Test
    fun `subset export resolves multi-hop jump closure, flags cross-boundary risks, and strips personal fields on pulled jumps`() {
        val jump1 = Host(
            id = "h-jump-1",
            label = "Private-GW-1",
            hostname = "203.0.113.10",
            groupId = "g-personal",
            identityId = "i-jump",
            jumpHostId = "h-jump-2",
            snippetId = "s-jump",
            tags = listOf("个人", "敏感"),
            autoRunCommands = listOf("whoami"),
            highlightGroupName = "个人规则",
            notes = "私人跳板机备注"
        )
        val jump2 = Host(
            id = "h-jump-2",
            label = "Root-Bastion-2",
            hostname = "203.0.113.1",
            groupId = null,
            identityId = "i-shared",
            jumpHostId = "h-jump-1" // 模拟异常环路
        )
        val prodHost = Host(
            id = "h-prod",
            label = "Prod-DB",
            hostname = "10.0.1.50",
            groupId = "g-prod",
            identityId = "i-shared",
            jumpHostId = "h-jump-1"
        )
        val personalOther = Host(
            id = "h-pers-other",
            label = "Personal-Dev",
            hostname = "10.9.9.9",
            groupId = "g-personal",
            identityId = "i-shared"
        )

        val pfOnJump = PortForwardRule(id = "pf-jump", hostId = "h-jump-1", name = "PrivateNAS", bindPort = 9000, targetPort = 9000)
        val pfOnProd = PortForwardRule(id = "pf-prod", hostId = "h-prod", name = "PG", bindPort = 5432, targetPort = 5432)

        val plan = VaultExportResolver.resolve(
            selection = VaultExportSelection(exportAll = false, selectedGroupIds = setOf("g-prod")),
            allHosts = listOf(jump1, jump2, prodHost, personalOther),
            allGroups = listOf(teamRoot, teamProd, personalGroup),
            allIdentities = listOf(sharedIdentity, jumpIdentity, unusedIdentitySameKey, personalIdentity),
            allKeyPairs = listOf(sharedJumpKey, personalOnlyKey),
            allPortForwards = listOf(pfOnJump, pfOnProd),
            allSnippets = listOf(jumpSnippet, teamSnippet),
            allHighlightRules = listOf(HighlightRule(id = "hr-pers", name = "S", pattern = "secret", groupName = "个人规则"))
        )

        assertTrue(plan.hasCrossBoundaryRisk)
        assertEquals(1, plan.primaryHostCount)
        assertEquals(2, plan.pulledJumpHostCount)
        assertEquals(setOf("h-prod", "h-jump-1", "h-jump-2"), plan.payload.hosts.map { it.id }.toSet())

        // 验证个人分组并未被个人跳板机拖入
        assertFalse("g-personal" in plan.payload.groups.map { it.id })

        // 验证被拖入跳板机已剥离个人群组/片段/脚本/高亮/标签/备注及端口转发
        val exportedJump1 = plan.payload.hosts.first { it.id == "h-jump-1" }
        assertNull(exportedJump1.groupId)
        assertNull(exportedJump1.snippetId)
        assertNull(exportedJump1.highlightGroupName)
        assertTrue(exportedJump1.tags.isEmpty())
        assertTrue(exportedJump1.autoRunCommands.isEmpty())
        assertEquals("", exportedJump1.notes)
        assertEquals(listOf("pf-prod"), plan.payload.portForwards.map { it.id })
        assertTrue(plan.payload.snippets.isEmpty())
        assertTrue(plan.payload.highlightRules.isEmpty())

        // 验证跳板机风险明细（因 jump2 也存在回环引用 jump1，双方引用标签均应被忠实统计）
        val jump1Notice = plan.pulledJumpHostNotices.first { it.host.id == "h-jump-1" }
        assertEquals("个人", jump1Notice.sourceGroupPath)
        assertEquals(setOf("Prod-DB", "Root-Bastion-2"), jump1Notice.referencedByHostLabels.toSet())

        val jump2Notice = plan.pulledJumpHostNotices.first { it.host.id == "h-jump-2" }
        assertEquals("未分组", jump2Notice.sourceGroupPath)
        assertEquals(listOf("Private-GW-1"), jump2Notice.referencedByHostLabels)

        // 验证凭据共用与跳板引入风控画像
        val sharedNotice = plan.identityNotices.first { it.identity.id == "i-shared" }
        assertFalse(sharedNotice.isPulledByJumpHostOnly)
        assertEquals(1, sharedNotice.sharedWithUnselectedCount)

        val jumpIdentNotice = plan.identityNotices.first { it.identity.id == "i-jump" }
        assertTrue(jumpIdentNotice.isPulledByJumpHostOnly)
        assertEquals(0, jumpIdentNotice.sharedWithUnselectedCount)

        // 验证密钥与跳板引入/未导出凭据复用提示
        val keyNotice = plan.keyPairNotices.first { it.keyPair.id == "k-jump" }
        assertTrue(keyNotice.isPulledByJumpHostOnly)
        assertEquals(1, keyNotice.sharedWithOtherIdentitiesCount)
    }

    @Test
    fun `subset export handles includeUngroupedHosts and sanitizes stale or non-key references`() {
        val ungroupedHost = Host(
            id = "h-ungrouped",
            label = "Temp-Server",
            hostname = "10.0.9.1",
            groupId = null,
            identityId = "i-stale-pass",
            jumpHostId = "h-missing-jump",
            snippetId = "s-missing"
        )
        val staleKeyPassIdentity = Identity(
            id = "i-stale-pass",
            title = "Password Identity with stale keyId",
            username = "ops",
            authType = AuthType.PASSWORD,
            plainPassword = "pw",
            keyId = "k-personal" // 非 KEY 类型不应拖入私钥
        )

        val plan = VaultExportResolver.resolve(
            selection = VaultExportSelection(
                exportAll = false,
                selectedGroupIds = emptySet(),
                includeUngroupedHosts = true
            ),
            allHosts = listOf(ungroupedHost),
            allGroups = listOf(personalGroup),
            allIdentities = listOf(staleKeyPassIdentity),
            allKeyPairs = listOf(personalOnlyKey),
            allPortForwards = emptyList(),
            allSnippets = emptyList(),
            allHighlightRules = emptyList()
        )

        val exportedHost = plan.payload.hosts.single()
        assertNull(exportedHost.jumpHostId)
        assertNull(exportedHost.snippetId)
        assertEquals(listOf("i-stale-pass"), plan.payload.identities.map { it.id })
        assertNull(plan.payload.identities.single().keyId)
        assertTrue(plan.payload.keyPairs.isEmpty())
        assertNull(plan.payload.appSettings)
    }

    @Test
    fun `appSettings are included only when includeAppSettings is enabled in selection`() {
        val sampleHost = Host(
            id = "h-prod",
            label = "Prod-App",
            hostname = "10.0.1.5",
            groupId = "g-prod",
            identityId = "i-team"
        )
        val sampleSettings = AppSettings(
            defaultFontSizeSp = 17,
            themeMode = ThemeMode.DARK,
            antiIdleMode = AntiIdleMode.PTY_NUL
        )
        val fullWithSettings = VaultExportResolver.resolve(
            selection = VaultExportSelection(exportAll = true, includeAppSettings = true),
            allHosts = listOf(sampleHost),
            allGroups = listOf(teamRoot, teamProd),
            allIdentities = listOf(teamIdentity),
            allKeyPairs = listOf(teamKey),
            allPortForwards = emptyList(),
            allSnippets = emptyList(),
            allHighlightRules = emptyList(),
            appSettings = sampleSettings
        )
        assertTrue(fullWithSettings.includesAppSettings)
        assertEquals(sampleSettings, fullWithSettings.payload.appSettings)

        val subsetWithoutSettings = VaultExportResolver.resolve(
            selection = VaultExportSelection(exportAll = false, selectedGroupIds = setOf("g-prod")),
            allHosts = listOf(sampleHost),
            allGroups = listOf(teamRoot, teamProd),
            allIdentities = listOf(teamIdentity),
            allKeyPairs = listOf(teamKey),
            allPortForwards = emptyList(),
            allSnippets = emptyList(),
            allHighlightRules = emptyList(),
            appSettings = sampleSettings
        )
        assertFalse(subsetWithoutSettings.includesAppSettings)
        assertNull(subsetWithoutSettings.payload.appSettings)
    }
}
