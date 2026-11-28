package io.github.frank94chan.bastionterm.core.domain.model

import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import io.github.frank94chan.bastionterm.core.model.JumpHostSpec
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.model.VaultImportPreview

sealed interface DatabaseSessionState {
    data object Loading : DatabaseSessionState
    data object Ready : DatabaseSessionState
    data class RecoveryRequired(
        val message: String,
        val isKeystoreError: Boolean
    ) : DatabaseSessionState
}

sealed interface IncomingImportPayload {
    data class EncryptedVault(
        val fileName: String,
        val rawBytes: ByteArray
    ) : IncomingImportPayload

    data class SecureCrtXml(
        val items: List<ImportedSessionItem>
    ) : IncomingImportPayload
}

data class ParsedPrivateKeyInfo(
    val publicKeyOpenSsh: String,
    val fingerprintSha256: String,
    val keyType: KeyType
)

data class HostsOverviewSnapshot(
    val hosts: List<Host> = emptyList(),
    val groups: List<HostGroup> = emptyList(),
    val identities: List<Identity> = emptyList(),
    val keyPairs: List<KeyPair> = emptyList(),
    val snippets: List<Snippet> = emptyList(),
    val portForwards: List<PortForwardRule> = emptyList()
)

sealed interface ConnectionResolution {
    data class Ready(
        val host: Host,
        val identity: Identity,
        val keyPair: KeyPair?,
        val jumpHostSpec: JumpHostSpec?,
        val autoStartForwards: List<PortForwardRule>
    ) : ConnectionResolution

    data class NeedsPassword(
        val host: Host,
        val identity: Identity,
        val keyPair: KeyPair?,
        val jumpHostHost: Host?,
        val jumpHostIdentity: Identity?,
        val jumpHostKeyPair: KeyPair?,
        val jumpHostSpec: JumpHostSpec?,
        val autoStartForwards: List<PortForwardRule>,
        val promptingForJumpHost: Boolean
    ) : ConnectionResolution
}

data class VaultDecryptionResult(
    val payload: ExportVaultPayload,
    val restoredHighlightRulesCount: Int
)

/**
 * 解密后的加密备份与非敏感冲突预览（载荷仅在内存暂存，确认或取消后即刻释放）。
 */
data class DecryptedVaultPackage(
    val payload: ExportVaultPayload,
    val preview: VaultImportPreview
)

/**
 * `.btvault` 导入最终执行结果统计，用于向用户反馈精准的新增、覆盖、跳过与设置兼容适应结果。
 */
data class VaultImportSummary(
    val strategy: ImportConflictStrategy,
    val addedHostsCount: Int,
    val overwrittenHostsCount: Int,
    val skippedHostsCount: Int,
    val addedGroupsCount: Int,
    val overwrittenGroupsCount: Int,
    val addedIdentitiesCount: Int,
    val overwrittenIdentitiesCount: Int,
    val addedKeyPairsCount: Int,
    val overwrittenKeyPairsCount: Int,
    val addedSnippetsCount: Int,
    val addedPortForwardsCount: Int,
    val addedHighlightRulesCount: Int,
    val overwrittenHighlightRulesCount: Int,
    val appliedAppSettings: Boolean = false,
    val fellBackBiometrics: Boolean = false,
    val fellBackFontFrom: String? = null
)
