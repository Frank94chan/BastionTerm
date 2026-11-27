package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.ParsedPrivateKeyInfo
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CryptoKeyGateway
import io.github.frank94chan.bastionterm.core.domain.repository.KnownHostsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.Snippet
import javax.inject.Inject

class SaveIdentityUseCase @Inject constructor(
    private val credentialRepository: CredentialRepository
) {
    suspend operator fun invoke(identity: Identity) {
        require(identity.title.isNotBlank()) { "凭据标题不能为空" }
        require(identity.username.isNotBlank()) { "登录用户名不能为空" }
        credentialRepository.upsertIdentity(identity)
    }
}

class DeleteIdentityUseCase @Inject constructor(
    private val credentialRepository: CredentialRepository
) {
    suspend operator fun invoke(identity: Identity) {
        credentialRepository.deleteIdentity(identity)
    }
}

class GenerateOrImportKeyPairUseCase @Inject constructor(
    private val credentialRepository: CredentialRepository,
    private val cryptoKeyGateway: CryptoKeyGateway
) {
    fun generate(alias: String, keyType: KeyType, keySizeBits: Int = 4096, passphrase: String? = null): KeyPair {
        require(alias.isNotBlank()) { "私钥别名不能为空" }
        return cryptoKeyGateway.generateKeyPair(alias.trim(), keyType, keySizeBits, passphrase)
    }

    fun parseImported(privateKeyText: String, passphrase: String?, comment: String): ParsedPrivateKeyInfo {
        return cryptoKeyGateway.parsePrivateKey(privateKeyText, passphrase, comment)
    }

    suspend fun save(keyPair: KeyPair) {
        credentialRepository.upsertKeyPair(keyPair)
    }
}

class DeleteKeyPairUseCase @Inject constructor(
    private val credentialRepository: CredentialRepository
) {
    suspend operator fun invoke(keyPair: KeyPair) {
        credentialRepository.deleteKeyPair(keyPair)
    }
}

class RemoveKnownHostUseCase @Inject constructor(
    private val knownHostsRepository: KnownHostsRepository
) {
    operator fun invoke(host: String, type: String): Boolean {
        return knownHostsRepository.removeEntry(host, type)
    }
}

class SaveSnippetUseCase @Inject constructor(
    private val snippetRepository: SnippetRepository
) {
    suspend operator fun invoke(snippet: Snippet) {
        require(snippet.title.isNotBlank()) { "模板名称不能为空" }
        snippetRepository.upsertSnippet(snippet)
    }
}

class DeleteSnippetUseCase @Inject constructor(
    private val snippetRepository: SnippetRepository
) {
    suspend operator fun invoke(snippet: Snippet) {
        snippetRepository.deleteSnippet(snippet)
    }
}
