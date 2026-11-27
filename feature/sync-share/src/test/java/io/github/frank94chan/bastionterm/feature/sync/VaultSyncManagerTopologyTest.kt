package io.github.frank94chan.bastionterm.feature.sync

import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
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
}
