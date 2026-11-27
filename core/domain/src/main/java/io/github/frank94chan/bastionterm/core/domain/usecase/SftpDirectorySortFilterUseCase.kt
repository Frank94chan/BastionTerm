package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.model.RemoteFileItem
import io.github.frank94chan.bastionterm.core.model.SftpSortOrder
import javax.inject.Inject

class SftpDirectorySortFilterUseCase @Inject constructor() {

    fun normalizeRemotePath(rawPath: String): String {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return "/"
        val stack = ArrayDeque<String>()
        for (segment in trimmed.split('/')) {
            when {
                segment.isEmpty() || segment == "." -> Unit
                segment == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(segment)
            }
        }
        return if (stack.isEmpty()) "/" else "/" + stack.joinToString("/")
    }

    fun joinRemotePath(directoryPath: String, childName: String): String {
        val cleanChild = childName.trim().trim('/')
        val base = normalizeRemotePath(directoryPath)
        if (cleanChild.isEmpty()) return base
        return if (base == "/") "/$cleanChild" else "$base/$cleanChild"
    }

    fun parentRemotePath(path: String): String {
        val normalized = normalizeRemotePath(path)
        if (normalized == "/") return "/"
        val lastSlash = normalized.lastIndexOf('/')
        return if (lastSlash <= 0) "/" else normalized.substring(0, lastSlash)
    }

    fun breadcrumbSegments(path: String): List<Pair<String, String>> {
        val normalized = normalizeRemotePath(path)
        val result = ArrayList<Pair<String, String>>()
        result.add("/" to "/")
        if (normalized == "/") return result
        val acc = StringBuilder()
        for (seg in normalized.removePrefix("/").split('/')) {
            if (seg.isEmpty()) continue
            acc.append('/').append(seg)
            result.add(seg to acc.toString())
        }
        return result
    }

    fun sortAndFilter(
        items: List<RemoteFileItem>,
        showHidden: Boolean,
        sortOrder: SftpSortOrder,
        searchQuery: String = ""
    ): List<RemoteFileItem> {
        val q = searchQuery.trim()
        val filtered = items.filter { item ->
            (showHidden || !item.name.startsWith(".")) &&
                (q.isEmpty() || item.name.contains(q, ignoreCase = true))
        }
        val comparator = when (sortOrder) {
            SftpSortOrder.NAME_ASC -> compareBy<RemoteFileItem> { !it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SftpSortOrder.NAME_DESC -> compareBy<RemoteFileItem> { !it.isDirectory }
                .thenByDescending(String.CASE_INSENSITIVE_ORDER) { it.name }
            SftpSortOrder.SIZE_DESC -> compareBy<RemoteFileItem> { !it.isDirectory }
                .thenByDescending { it.sizeBytes }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SftpSortOrder.MODIFIED_DESC -> compareBy<RemoteFileItem> { !it.isDirectory }
                .thenByDescending { it.lastModifiedEpochSec }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        return filtered.sortedWith(comparator)
    }
}
