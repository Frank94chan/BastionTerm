package io.github.frank94chan.bastionterm.core.model

import kotlinx.serialization.Serializable

data class HostKeyVerificationRequest(
    val hostname: String,
    val port: Int,
    val alias: String,
    val keyType: String,
    val sha256Fingerprint: String,
    val md5Fingerprint: String,
    val isKeyChanged: Boolean,
    val existingFingerprint: String? = null
)

data class KnownHostEntry(
    val host: String,
    val type: String,
    val sha256Fingerprint: String,
    val keyBase64: String,
    val comment: String = ""
)

data class RemoteFileItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val permissions: String,
    val lastModifiedEpochSec: Long
)

enum class SftpTransferDirection {
    UPLOAD,
    DOWNLOAD
}

enum class SftpTransferStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class SftpSortOrder {
    NAME_ASC,
    NAME_DESC,
    SIZE_DESC,
    MODIFIED_DESC
}

data class SftpTransferTask(
    val taskId: String,
    val fileName: String,
    val remotePath: String,
    val direction: SftpTransferDirection,
    val transferredBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val status: SftpTransferStatus = SftpTransferStatus.QUEUED,
    val errorMessage: String? = null
)

enum class ActiveTunnelStatus {
    STARTING,
    ACTIVE,
    ERROR
}

data class ActiveTunnelState(
    val rule: PortForwardRule,
    val status: ActiveTunnelStatus,
    val assignedPort: Int = 0,
    val errorMessage: String? = null
)

@Serializable
data class FontOption(
    val name: String,
    val isCustom: Boolean = false,
    val filePath: String? = null
)

data class JumpHostSpec(
    val host: Host,
    val identity: Identity,
    val keyPair: KeyPair? = null,
    val nextHop: JumpHostSpec? = null
)

data class ImportedSessionItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val label: String,
    val hostname: String,
    val port: Int = 22,
    val username: String = "root",
    val folderPath: List<String> = emptyList(),
    val protocol: ConnectionProtocol = ConnectionProtocol.SSH2,
    val description: String? = null,
    var isSelected: Boolean = true
) {
    val fullFolderPath: String
        get() = if (folderPath.isEmpty()) "未分组" else folderPath.joinToString(" / ")
}

enum class ImportConflictStrategy(val label: String, val description: String) {
    SKIP("跳过已存在", "若已存在相同主机名与端口的主机，则跳过不导入"),
    OVERWRITE("覆盖已有配置", "使用导入的配置覆盖本地同名/同地址主机"),
    KEEP_BOTH("保留两者 (重命名)", "在导入的主机别名后自动添加数字序号")
}

data class ImportResult(
    val importedHostsCount: Int,
    val createdGroupsCount: Int,
    val createdIdentitiesCount: Int,
    val skippedCount: Int
)
