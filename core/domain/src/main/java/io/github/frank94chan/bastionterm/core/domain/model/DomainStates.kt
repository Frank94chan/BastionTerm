package io.github.frank94chan.bastionterm.core.domain.model

import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostGroup
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem
import io.github.frank94chan.bastionterm.core.model.JumpHostSpec
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.Snippet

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
