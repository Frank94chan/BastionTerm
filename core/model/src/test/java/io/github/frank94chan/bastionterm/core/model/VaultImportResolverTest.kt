package io.github.frank94chan.bastionterm.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultImportResolverTest {

    private fun buildSampleLocal(): LocalVaultSnapshot = LocalVaultSnapshot(
        hostIds = setOf("h-jump", "h-web"),
        groupIds = setOf("g-prod"),
        identityIds = setOf("i-ops"),
        keyPairIds = setOf("k-ops"),
        portForwardIds = setOf("pf-web"),
        snippetIds = setOf("s-top"),
        highlightRuleIds = setOf("hr-custom"),
        usedHostLabels = setOf("jump gateway", "prod web"),
        usedGroupNames = setOf("production"),
        usedIdentityTitles = setOf("ops admin"),
        usedKeyAliases = setOf("ops-key"),
        usedPortForwardNames = setOf("web tunnel"),
        usedSnippetTitles = setOf("check top"),
        usedHighlightRuleNames = setOf("custom rule")
    )

    private fun buildConflictingVault(): ExportVaultPayload {
        val kpConflicting = KeyPair(
            id = "k-ops",
            alias = "Ops-Key",
            keyType = KeyType.ED25519,
            privateKeyOpenSsh = "NEW_PRIV",
            publicKeyOpenSsh = "NEW_PUB",
            fingerprintSha256 = "SHA256:new"
        )
        val identConflicting = Identity(
            id = "i-ops",
            title = "Ops Admin",
            username = "ops",
            authType = AuthType.KEY,
            keyId = "k-ops"
        )
        val identNew = Identity(
            id = "i-new",
            title = "Deploy User",
            username = "deploy",
            authType = AuthType.KEY,
            keyId = "k-ops"
        )
        val grpConflicting = HostGroup(id = "g-prod", name = "Production")
        val grpNewChild = HostGroup(id = "g-sub", name = "API Tier", parentId = "g-prod")
        val snipConflicting = Snippet(id = "s-top", title = "Check Top", command = "htop")
        val snipNew = Snippet(id = "s-df", title = "Disk Free", command = "df -h")

        // 故意把引用 jumpHost 的业务机排在 jumpHost 前方，验证反向外键重映射同样完整
        val newApiHost = Host(
            id = "h-api",
            label = "API Server",
            hostname = "10.0.2.10",
            groupId = "g-sub",
            identityId = "i-ops",
            jumpHostId = "h-jump",
            snippetId = "s-top"
        )
        val conflictingWebHost = Host(
            id = "h-web",
            label = "Prod Web",
            hostname = "10.0.2.11",
            groupId = "g-prod",
            identityId = "i-new",
            jumpHostId = "h-jump",
            snippetId = "s-df"
        )
        val conflictingJumpHost = Host(
            id = "h-jump",
            label = "Jump Gateway",
            hostname = "1.2.3.4",
            groupId = "g-prod",
            identityId = "i-ops"
        )
        val pfConflicting = PortForwardRule(
            id = "pf-web",
            hostId = "h-web",
            name = "Web Tunnel",
            bindPort = 18080,
            targetPort = 8080
        )
        val pfNewOnClonedHost = PortForwardRule(
            id = "pf-api",
            hostId = "h-api",
            name = "API Metrics",
            bindPort = 19090,
            targetPort = 9090
        )

        return ExportVaultPayload(
            exportedAt = 123456L,
            keyPairs = listOf(kpConflicting),
            identities = listOf(identConflicting, identNew),
            groups = listOf(grpConflicting, grpNewChild),
            snippets = listOf(snipConflicting, snipNew),
            hosts = listOf(newApiHost, conflictingWebHost, conflictingJumpHost),
            portForwards = listOf(pfConflicting, pfNewOnClonedHost),
            highlightRules = listOf(
                HighlightRule(id = "hr-custom", name = "Custom Rule", pattern = "ERR"),
                HighlightRule(id = "hr-new", name = "Latency Rule", pattern = "SLOW")
            )
        )
    }

    @Test
    fun `preview accurately summarizes conflicts across all entity categories`() {
        val preview = VaultImportResolver.preview(
            fileName = "team.btvault",
            payload = buildConflictingVault(),
            local = buildSampleLocal()
        )
        assertEquals(3, preview.hostCount)
        assertEquals(2, preview.conflictingHostCount)
        assertEquals(1, preview.conflictingGroupCount)
        assertEquals(1, preview.conflictingIdentityCount)
        assertEquals(1, preview.conflictingKeyPairCount)
        assertEquals(1, preview.conflictingPortForwardCount)
        assertEquals(1, preview.conflictingSnippetCount)
        assertEquals(1, preview.conflictingHighlightRuleCount)
        assertEquals(8, preview.totalConflictCount)
        assertTrue(preview.hasConflicts)
        assertEquals(listOf("Prod Web", "Jump Gateway"), preview.conflictingHostLabels)
    }

    @Test
    fun `skip strategy writes only unseen entities and preserves existing parent links`() {
        val payload = buildConflictingVault()
        val existingRules = listOf(HighlightRule(id = "hr-custom", name = "Local Rule", pattern = "LOCAL"))
        val resolution = VaultImportResolver.resolve(
            payload = payload,
            local = buildSampleLocal(),
            existingHighlightRules = existingRules,
            strategy = ImportConflictStrategy.SKIP
        )

        assertTrue(resolution.keyPairsToUpsert.isEmpty())
        assertEquals(listOf("i-new"), resolution.identitiesToUpsert.map { it.id })
        assertEquals("k-ops", resolution.identitiesToUpsert.single().keyId)
        assertEquals(listOf("g-sub"), resolution.groupsToUpsert.map { it.id })
        assertEquals("g-prod", resolution.groupsToUpsert.single().parentId)
        assertEquals(listOf("s-df"), resolution.snippetsToUpsert.map { it.id })

        assertEquals(1, resolution.addedHostsCount)
        assertEquals(0, resolution.overwrittenHostsCount)
        assertEquals(2, resolution.skippedHostsCount)
        val addedHost = resolution.hostsToUpsert.single()
        assertEquals("h-api", addedHost.id)
        assertEquals("g-sub", addedHost.groupId)
        assertEquals("i-ops", addedHost.identityId)
        assertEquals("h-jump", addedHost.jumpHostId)
        assertEquals("s-top", addedHost.snippetId)

        assertEquals(listOf("pf-api"), resolution.portForwardsToUpsert.map { it.id })
        assertEquals("LOCAL", resolution.mergedHighlightRules.first { it.id == "hr-custom" }.pattern)
        assertTrue(resolution.mergedHighlightRules.any { it.id == "hr-new" })
    }

    @Test
    fun `overwrite strategy replaces conflicting entities using original ids`() {
        val payload = buildConflictingVault()
        val existingRules = listOf(HighlightRule(id = "hr-custom", name = "Old", pattern = "OLD"))
        val resolution = VaultImportResolver.resolve(
            payload = payload,
            local = buildSampleLocal(),
            existingHighlightRules = existingRules,
            strategy = ImportConflictStrategy.OVERWRITE
        )

        assertEquals(1, resolution.addedHostsCount)
        assertEquals(2, resolution.overwrittenHostsCount)
        assertEquals(0, resolution.skippedHostsCount)
        assertEquals(setOf("h-api", "h-web", "h-jump"), resolution.hostsToUpsert.map { it.id }.toSet())
        assertEquals(1, resolution.overwrittenHighlightRulesCount)
        assertEquals("ERR", resolution.mergedHighlightRules.first { it.id == "hr-custom" }.pattern)
    }

    @Test
    fun `keep both generates new ids and remaps all internal foreign keys cleanly`() {
        var seq = 0
        val payload = buildConflictingVault()
        val existingRules = listOf(HighlightRule(id = "hr-custom", name = "Custom Rule", pattern = "OLD"))
        val resolution = VaultImportResolver.resolve(
            payload = payload,
            local = buildSampleLocal(),
            existingHighlightRules = existingRules,
            strategy = ImportConflictStrategy.KEEP_BOTH,
            idGenerator = { "copy-${++seq}" }
        )

        val clonedKey = resolution.keyPairsToUpsert.single()
        assertEquals("copy-1", clonedKey.id)
        assertEquals("Ops-Key (1)", clonedKey.alias)

        val clonedIdent = resolution.identitiesToUpsert.first { it.title == "Ops Admin (1)" }
        val newIdent = resolution.identitiesToUpsert.first { it.id == "i-new" }
        assertEquals("copy-2", clonedIdent.id)
        assertEquals("copy-1", clonedIdent.keyId)
        assertEquals("copy-1", newIdent.keyId)

        val clonedSnip = resolution.snippetsToUpsert.first { it.id != "s-df" }
        assertEquals("copy-3", clonedSnip.id)
        assertEquals("Check Top (1)", clonedSnip.title)

        val clonedGroup = resolution.groupsToUpsert.first { it.id != "g-sub" }
        val newChildGroup = resolution.groupsToUpsert.first { it.id == "g-sub" }
        assertEquals("copy-4", clonedGroup.id)
        assertEquals("Production (1)", clonedGroup.name)
        assertEquals(clonedGroup.id, newChildGroup.parentId)

        val clonedJump = resolution.hostsToUpsert.first { it.label == "Jump Gateway (1)" }
        val clonedWeb = resolution.hostsToUpsert.first { it.label == "Prod Web (1)" }
        val newApi = resolution.hostsToUpsert.first { it.id == "h-api" }

        assertEquals(clonedIdent.id, clonedJump.identityId)
        assertEquals(clonedGroup.id, clonedJump.groupId)

        assertEquals(clonedJump.id, clonedWeb.jumpHostId)
        assertEquals(newIdent.id, clonedWeb.identityId)
        assertEquals(clonedGroup.id, clonedWeb.groupId)
        assertEquals("s-df", clonedWeb.snippetId)

        // 未冲突的新主机的外键也必须同步重映射到本次克隆出来的新跳板机、新凭据、新代码片段
        assertEquals(clonedJump.id, newApi.jumpHostId)
        assertEquals(clonedIdent.id, newApi.identityId)
        assertEquals(clonedSnip.id, newApi.snippetId)
        assertEquals("g-sub", newApi.groupId)

        val clonedPf = resolution.portForwardsToUpsert.first { it.name == "Web Tunnel (1)" }
        assertEquals(clonedWeb.id, clonedPf.hostId)

        assertEquals(
            listOf("Custom Rule", "Custom Rule (1)", "Latency Rule"),
            resolution.mergedHighlightRules.map { it.name }
        )
        val clonedRule = resolution.mergedHighlightRules.first { it.name == "Custom Rule (1)" }
        assertEquals("ERR", clonedRule.pattern)
    }

    @Test
    fun `appSettings sanitizer downgrades biometrics when unavailable and falls back missing fonts`() {
        val imported = AppSettings(
            defaultFont = "MyPrivateCustomFont",
            defaultFontSizeSp = 16,
            biometricLockEnabled = true,
            biometricProtectSecrets = true,
            selectionHighlightAlphaPercent = 120,
            antiIdleIntervalSeconds = 5,
            autoReconnectMaxAttempts = 99
        )

        val fallbackResult = AppSettingsTransferSanitizer.sanitizeForDevice(
            imported = imported,
            canUseBiometricOrDeviceCredential = false,
            availableFontNames = setOf(TerminalFontDefaults.SYSTEM_MONOSPACE)
        )
        assertTrue(fallbackResult.fellBackBiometrics)
        assertEquals("MyPrivateCustomFont", fallbackResult.fellBackFontFrom)
        assertFalse(fallbackResult.settings.biometricLockEnabled)
        assertFalse(fallbackResult.settings.biometricProtectSecrets)
        assertEquals(TerminalFontDefaults.SYSTEM_MONOSPACE, fallbackResult.settings.defaultFont)
        assertEquals(95, fallbackResult.settings.selectionHighlightAlphaPercent)
        assertEquals(15, fallbackResult.settings.antiIdleIntervalSeconds)
        assertEquals(10, fallbackResult.settings.autoReconnectMaxAttempts)

        val preservedResult = AppSettingsTransferSanitizer.sanitizeForDevice(
            imported = imported,
            canUseBiometricOrDeviceCredential = true,
            availableFontNames = setOf(TerminalFontDefaults.SYSTEM_MONOSPACE, "MyPrivateCustomFont")
        )
        assertFalse(preservedResult.fellBackBiometrics)
        assertNull(preservedResult.fellBackFontFrom)
        assertTrue(preservedResult.settings.biometricLockEnabled)
        assertTrue(preservedResult.settings.biometricProtectSecrets)
        assertEquals("MyPrivateCustomFont", preservedResult.settings.defaultFont)
    }
}
