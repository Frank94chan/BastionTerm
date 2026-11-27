package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.KnownHostsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteIdentityUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteKeyPairUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.GenerateOrImportKeyPairUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.RemoveKnownHostUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveIdentityUseCase
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.KnownHostEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class CredentialsManagementViewModel @Inject constructor(
    credentialRepository: CredentialRepository,
    hostRepository: HostRepository,
    private val knownHostsRepository: KnownHostsRepository,
    settingsRepository: SettingsRepository,
    private val saveIdentityUseCase: SaveIdentityUseCase,
    private val deleteIdentityUseCase: DeleteIdentityUseCase,
    private val generateOrImportKeyPairUseCase: GenerateOrImportKeyPairUseCase,
    private val deleteKeyPairUseCase: DeleteKeyPairUseCase,
    private val removeKnownHostUseCase: RemoveKnownHostUseCase
) : ViewModel() {

    val identities: StateFlow<List<Identity>> = credentialRepository.observeAllIdentities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val keyPairs: StateFlow<List<KeyPair>> = credentialRepository.observeAllKeyPairs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hosts: StateFlow<List<Host>> = hostRepository.observeAllHosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val knownHostEntries: StateFlow<List<KnownHostEntry>> = knownHostsRepository.entriesFlow

    val biometricProtectSecrets: StateFlow<Boolean> = settingsRepository.settingsFlow
        .map { it.biometricProtectSecrets }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = settingsRepository.getSettings().biometricProtectSecrets
        )

    private val _revealedIdentityIds = MutableStateFlow<Set<String>>(emptySet())
    val revealedIdentityIds: StateFlow<Set<String>> = _revealedIdentityIds.asStateFlow()

    private val _revealedPrivateKeyIds = MutableStateFlow<Set<String>>(emptySet())
    val revealedPrivateKeyIds: StateFlow<Set<String>> = _revealedPrivateKeyIds.asStateFlow()

    fun refreshKnownHosts() {
        knownHostsRepository.refresh()
    }

    fun setIdentityPasswordVisible(identityId: String, visible: Boolean) {
        _revealedIdentityIds.update { set ->
            if (visible) set + identityId else set - identityId
        }
    }

    fun setPrivateKeyVisible(keyPairId: String, visible: Boolean) {
        _revealedPrivateKeyIds.update { set ->
            if (visible) set + keyPairId else set - keyPairId
        }
    }

    fun clearSensitiveReveals() {
        _revealedIdentityIds.value = emptySet()
        _revealedPrivateKeyIds.value = emptySet()
    }

    fun saveIdentity(identity: Identity) {
        viewModelScope.launch {
            runCatching { saveIdentityUseCase(identity) }
        }
    }

    fun deleteIdentity(identity: Identity) {
        viewModelScope.launch {
            deleteIdentityUseCase(identity)
        }
    }

    fun generateAndSaveKeyPair(
        alias: String,
        algorithm: KeyType,
        passphrase: String?
    ): Result<KeyPair> {
        return runCatching {
            val kp = generateOrImportKeyPairUseCase.generate(
                alias = alias,
                keyType = algorithm,
                passphrase = passphrase?.ifBlank { null }
            )
            viewModelScope.launch {
                generateOrImportKeyPairUseCase.save(kp)
            }
            kp
        }
    }

    fun importAndSaveKeyPair(
        alias: String,
        privateKeyText: String,
        passphrase: String?
    ): Result<KeyPair> {
        return runCatching {
            val trimmedKey = privateKeyText.trim()
            val cleanPass = passphrase?.ifBlank { null }
            val parsed = generateOrImportKeyPairUseCase.parseImported(
                privateKeyText = trimmedKey,
                passphrase = cleanPass,
                comment = alias
            )
            val kp = KeyPair(
                id = UUID.randomUUID().toString(),
                alias = alias,
                keyType = parsed.keyType,
                privateKeyOpenSsh = trimmedKey,
                publicKeyOpenSsh = parsed.publicKeyOpenSsh,
                fingerprintSha256 = parsed.fingerprintSha256,
                passphrase = cleanPass
            )
            viewModelScope.launch {
                generateOrImportKeyPairUseCase.save(kp)
            }
            kp
        }
    }

    fun deleteKeyPair(keyPair: KeyPair) {
        viewModelScope.launch {
            deleteKeyPairUseCase(keyPair)
        }
    }

    fun removeKnownHost(host: String, type: String) {
        removeKnownHostUseCase(host, type)
    }
}
