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

data class GroupTreeDisplayNode(
    val group: HostGroup,
    val depth: Int
)

/**
 * 将分组列表按父子层级深度优先展开，用于导出筛选树展示（对环状或孤立 parentId 具备容错兜底）。
 */
fun flattenGroupsHierarchically(groups: List<HostGroup>): List<GroupTreeDisplayNode> {
    if (groups.isEmpty()) return emptyList()
    val groupsById = groups.associateBy { it.id }
    val childrenByParent = groups.groupBy { g ->
        val pid = g.parentId?.takeIf { it.isNotBlank() && it != g.id && it in groupsById }
        pid
    }
    val visited = HashSet<String>()
    val result = ArrayList<GroupTreeDisplayNode>(groups.size)

    fun visit(node: HostGroup, depth: Int) {
        if (!visited.add(node.id)) return
        result.add(GroupTreeDisplayNode(node, depth))
        val children = childrenByParent[node.id].orEmpty().sortedBy { it.name.lowercase() }
        for (child in children) {
            visit(child, depth + 1)
        }
    }

    val roots = childrenByParent[null].orEmpty().sortedBy { it.name.lowercase() }
    for (root in roots) {
        visit(root, 0)
    }
    for (g in groups) {
        if (g.id !in visited) {
            visit(g, 0)
        }
    }
    return result
}
