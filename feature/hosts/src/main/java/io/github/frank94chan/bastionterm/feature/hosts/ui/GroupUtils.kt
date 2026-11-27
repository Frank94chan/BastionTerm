package io.github.frank94chan.bastionterm.feature.hosts.ui

import io.github.frank94chan.bastionterm.core.model.HostGroup

// ==========================================
// 嵌套多级文件夹层级工具函数
// ==========================================

fun getGroupPath(groupId: String?, allGroups: List<HostGroup>): List<HostGroup> {
    if (groupId.isNullOrEmpty()) return emptyList()
    val path = mutableListOf<HostGroup>()
    var currId: String? = groupId
    val visited = mutableSetOf<String>()
    while (currId != null && currId !in visited) {
        visited.add(currId)
        val g = allGroups.find { it.id == currId }
        if (g != null) {
            path.add(0, g)
            currId = g.parentId
        } else {
            break
        }
    }
    return path
}

fun getAllDescendantGroupIds(groupId: String, allGroups: List<HostGroup>): Set<String> {
    val results = mutableSetOf(groupId)
    val toVisit = mutableListOf(groupId)
    while (toVisit.isNotEmpty()) {
        val curr = toVisit.removeAt(0)
        val children = allGroups.filter { it.parentId == curr }
        for (child in children) {
            if (results.add(child.id)) {
                toVisit.add(child.id)
            }
        }
    }
    return results
}

fun getGroupDisplayPath(group: HostGroup, allGroups: List<HostGroup>): String {
    val path = getGroupPath(group.id, allGroups)
    return if (path.isEmpty()) group.name else path.joinToString(" / ") { it.name }
}

/**
 * 紧凑无多余空格的多层级文件夹路径（如「一级/二级/三级」），用于主机卡片微标区分同名子文件夹。
 */
fun getGroupCompactPath(group: HostGroup, allGroups: List<HostGroup>): String {
    val path = getGroupPath(group.id, allGroups)
    return if (path.isEmpty()) group.name else path.joinToString("/") { it.name }
}
