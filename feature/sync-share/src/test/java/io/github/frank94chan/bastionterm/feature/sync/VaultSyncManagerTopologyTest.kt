package io.github.frank94chan.bastionterm.feature.sync

import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.LocalVaultSnapshot
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.ThemeMode
import io.github.frank94chan.bastionterm.core.model.VaultExportResolver
import io.github.frank94chan.bastionterm.core.model.VaultExportSelection
import io.github.frank94chan.bastionterm.core.model.VaultImportResolver
import io.github.frank94chan.bastionterm.core.security.crypto.SecureVaultPacker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSyncManagerTopologyTest {

    @Test
    fun testSortGroupsTopologicallyChildBeforeParentAndCycleBreak() {
        val child = HostGroup(id = "g-child", name = "Child", parentId = "g-parent")
        val parent = HostGroup(id = "g-parent", name = "Parent", parentId = null)
        val orphan = HostGroup(id = "g-orphan", name = "Orphan", parentId = "missing-id")
        val cycA = HostGroup(id = "g-a", name = "A", parentId = "g-b")
        val cycB = HostGroup(id = "g-b", name = "B", parentId = "g-a")

        val sorted = VaultSyncTopology.sortGroupsTopologically(listOf(child, parent, orphan, cycA, cycB))
        val order = sorted.map { it.id }

        assertTrue(
            "Parent must precede child",
            order.indexOf("g-parent") < order.indexOf("g-child")
        )
        assertNull(
            "Dangling parentId must be nulled",
            sorted.first { it.id == "g-orphan" }.parentId
        )
        val cycSortedA = sorted.first { it.id == "g-a" }
        val cycSortedB = sorted.first { it.id == "g-b" }
        assertTrue(
            "Cycle must be broken by clearing one parentId",
            cycSortedA.parentId == null || cycSortedB.parentId == null
        )
    }

    @Test
    fun testSortHostsTopologicallyJumpChainAndSanitizesDanglingForeignKeys() {
        val appHost = Host(
            id = "h-app",
            label = "App",
            hostname = "10.0.1.10",
            jumpHostId = "h-jump2",
            identityId = "missing-ident",
            groupId = "valid-group",
            snippetId = "missing-snip"
        )
        val jump2 = Host(
            id = "h-jump2",
            label = "Jump2",
            hostname = "10.0.1.2",
            jumpHostId = "h-jump1",
            identityId = "valid-ident"
        )
        val jump1 = Host(
            id = "h-jump1",
            label = "Jump1",
            hostname = "1.2.3.4"
        )

        val sorted = VaultSyncTopology.sortHostsTopologically(
            hosts = listOf(appHost, jump2, jump1),
            validIdentityIds = setOf("valid-ident"),
            validGroupIds = setOf("valid-group"),
            validSnippetIds = setOf("valid-snip")
        )
        val order = sorted.map { it.id }
        assertEquals(listOf("h-jump1", "h-jump2", "h-app"), order)

        val cleanedApp = sorted.last()
        assertNull(cleanedApp.identityId)
        assertEquals("valid-group", cleanedApp.groupId)
        assertNull(cleanedApp.snippetId)
    }

    @Test
    fun testSubsetExportPackUnpackAndImportTopologyRoundTrip() {
        val teamParent = HostGroup(id = "g-team", name = "Team")
        val teamSub = HostGroup(id = "g-sub", name = "Prod", parentId = "g-team")
        val personalGroup = HostGroup(id = "g-pers", name = "Personal")

        val key = KeyPair(
            id = "k-team",
            alias = "team-key",
            keyType = KeyType.ED25519,
            privateKeyOpenSsh = "PRIV",
            publicKeyOpenSsh = "PUB",
            fingerprintSha256 = "SHA256:t"
        )
        val jumpCred = Identity(id = "i-jump", title = "Jump", username = "jump", authType = AuthType.KEY, keyId = "k-team")
        val targetCred = Identity(id = "i-target", title = "App", username = "app", authType = AuthType.PASSWORD, plainPassword = "pw")
        val personalCred = Identity(id = "i-pers", title = "Personal", username = "me", authType = AuthType.PASSWORD, plainPassword = "secret")

        val pulledJump = Host(id = "h-jump", label = "Jump", hostname = "1.2.3.4", groupId = "g-pers", identityId = "i-jump", notes = "private")
        val appHost = Host(id = "h-app", label = "ProdApp", hostname = "10.0.1.5", groupId = "g-sub", identityId = "i-target", jumpHostId = "h-jump")
        val personalHost = Host(id = "h-pers", label = "MyPC", hostname = "192.168.1.9", groupId = "g-pers", identityId = "i-pers")
        val pfApp = PortForwardRule(id = "pf1", hostId = "h-app", name = "DB", bindPort = 5432, targetPort = 5432)

        val plan = VaultExportResolver.resolve(
            selection = VaultExportSelection(exportAll = false, selectedGroupIds = setOf("g-sub")),
            allHosts = listOf(appHost, pulledJump, personalHost),
            allGroups = listOf(teamSub, teamParent, personalGroup),
            allIdentities = listOf(jumpCred, targetCred, personalCred),
            allKeyPairs = listOf(key),
            allPortForwards = listOf(pfApp),
            allSnippets = emptyList(),
            allHighlightRules = emptyList()
        )

        val encryptedBytes = SecureVaultPacker.pack(plan.payload, "team-master-pass".toCharArray())
        val unpacked = SecureVaultPacker.unpack(encryptedBytes, "team-master-pass".toCharArray())

        val sortedGroups = VaultSyncTopology.sortGroupsTopologically(unpacked.groups)
        assertEquals(listOf("g-team", "g-sub"), sortedGroups.map { it.id })

        val sortedHosts = VaultSyncTopology.sortHostsTopologically(
            hosts = unpacked.hosts,
            validIdentityIds = unpacked.identities.map { it.id }.toSet(),
            validGroupIds = sortedGroups.map { it.id }.toSet(),
            validSnippetIds = unpacked.snippets.map { it.id }.toSet()
        )
        assertEquals(listOf("h-jump", "h-app"), sortedHosts.map { it.id })
        assertNull(sortedHosts.first().groupId)
        assertEquals("", sortedHosts.first().notes)
        assertEquals("g-sub", sortedHosts.last().groupId)
        assertEquals(listOf("pf1"), unpacked.portForwards.map { it.id })
    }

    @Test
    fun `keep both resolution preserves valid topological order after id remapping`() {
        val sampleSettings = AppSettings(themeMode = ThemeMode.DARK, defaultFontSizeSp = 16)
        val groupParent = HostGroup(id = "g-p", name = "Parent")
        val groupChild = HostGroup(id = "g-c", name = "Child", parentId = "g-p")
        val ident = Identity(id = "i-1", title = "Ops", username = "ops", authType = AuthType.PASSWORD, plainPassword = "pw")
        val jump = Host(id = "h-jump", label = "Jump", hostname = "1.1.1.1", groupId = "g-p", identityId = "i-1")
        val app = Host(id = "h-app", label = "App", hostname = "10.0.0.2", groupId = "g-c", identityId = "i-1", jumpHostId = "h-jump")

        val plan = VaultExportResolver.resolve(
            selection = VaultExportSelection(
                exportAll = false,
                selectedGroupIds = setOf("g-c"),
                includeAppSettings = true
            ),
            allHosts = listOf(app, jump),
            allGroups = listOf(groupChild, groupParent),
            allIdentities = listOf(ident),
            allKeyPairs = emptyList(),
            allPortForwards = emptyList(),
            allSnippets = emptyList(),
            allHighlightRules = emptyList(),
            appSettings = sampleSettings
        )
        val unpacked = SecureVaultPacker.unpack(
            SecureVaultPacker.pack(plan.payload, "secret".toCharArray()),
            "secret".toCharArray()
        )
        assertEquals(sampleSettings, unpacked.appSettings)

        val local = LocalVaultSnapshot(
            hostIds = setOf("h-jump", "h-app"),
            groupIds = setOf("g-p", "g-c"),
            identityIds = setOf("i-1")
        )
        val preview = VaultImportResolver.preview("bundle.btvault", unpacked, local)
        assertEquals(2, preview.conflictingHostCount)
        assertEquals(2, preview.conflictingGroupCount)
        assertEquals(1, preview.conflictingIdentityCount)
        assertEquals(ThemeMode.DARK, preview.appSettingsSummary?.themeMode)

        var idx = 0
        val resolution = VaultImportResolver.resolve(
            payload = unpacked,
            local = local,
            existingHighlightRules = emptyList(),
            strategy = ImportConflictStrategy.KEEP_BOTH,
            idGenerator = { "dup-${++idx}" }
        )
        val sortedGroups = VaultSyncTopology.sortGroupsTopologically(resolution.groupsToUpsert, local.groupIds)
        val sortedHosts = VaultSyncTopology.sortHostsTopologically(
            hosts = resolution.hostsToUpsert,
            existingHostIds = local.hostIds,
            validIdentityIds = resolution.allValidIdentityIds,
            validGroupIds = resolution.allValidGroupIds,
            validSnippetIds = resolution.allValidSnippetIds
        )
        assertEquals(2, sortedGroups.size)
        assertNull(sortedGroups[0].parentId)
        assertEquals(sortedGroups[0].id, sortedGroups[1].parentId)
        assertEquals(2, sortedHosts.size)
        assertNull(sortedHosts[0].jumpHostId)
        assertEquals(sortedHosts[0].id, sortedHosts[1].jumpHostId)
        assertEquals(resolution.identitiesToUpsert.single().id, sortedHosts[1].identityId)
    }
}
