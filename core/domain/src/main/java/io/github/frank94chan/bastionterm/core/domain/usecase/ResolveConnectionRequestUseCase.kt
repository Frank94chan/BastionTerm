package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.model.ConnectionResolution
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.JumpHostSpec
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import java.util.UUID
import javax.inject.Inject

class ResolveConnectionRequestUseCase @Inject constructor(
    private val hostRepository: HostRepository,
    private val credentialRepository: CredentialRepository,
    private val portForwardRepository: PortForwardRepository
) {
    /**
     * 完整解析连接目标、认证凭据、最多 5 跳防环 JumpHost 链及自启端口转发规则；
     * 若第一跳跳板机或目标机采用空密码认证，挂起提示用户输入。
     */
    suspend operator fun invoke(host: Host): ConnectionResolution {
        // 物理串口与本地沙盒 Shell 不涉及 SSH 凭据、跳板机与端口转发
        if (host.protocol == ConnectionProtocol.SERIAL || host.protocol == ConnectionProtocol.LOCAL_SHELL) {
            val localIdentity = Identity(
                id = "local-${host.id}",
                title = if (host.protocol == ConnectionProtocol.SERIAL) "USB 串口直连" else "本地 Shell",
                username = if (host.protocol == ConnectionProtocol.SERIAL) "serial" else "local",
                authType = AuthType.NONE
            )
            return ConnectionResolution.Ready(
                host = host,
                identity = localIdentity,
                keyPair = null,
                jumpHostSpec = null,
                autoStartForwards = emptyList()
            )
        }

        val foundIdentity = if (!host.identityId.isNullOrEmpty()) {
            credentialRepository.getIdentityById(host.identityId!!)
        } else {
            null
        }

        // TELNET 未绑定凭据时不强迫弹 SSH 密码窗，直接进入交互登录通道
        if (host.protocol == ConnectionProtocol.TELNET) {
            val telnetIdentity = foundIdentity ?: Identity(
                id = "telnet-${host.id}",
                title = "${host.label} (Telnet)",
                username = "telnet",
                authType = AuthType.NONE
            )
            return ConnectionResolution.Ready(
                host = host,
                identity = telnetIdentity,
                keyPair = null,
                jumpHostSpec = null,
                autoStartForwards = emptyList()
            )
        }

        val identity = foundIdentity ?: Identity(
            id = UUID.randomUUID().toString(),
            title = "${host.label} 凭据",
            username = "root",
            authType = AuthType.PASSWORD,
            plainPassword = ""
        )
        val keyPair = resolveKeyPairForIdentity(identity)

        val firstJumpHost = if (!host.jumpHostId.isNullOrEmpty()) {
            hostRepository.getHostById(host.jumpHostId!!)
        } else {
            null
        }
        val firstJumpIdentity = if (firstJumpHost != null) {
            (firstJumpHost.identityId?.let { credentialRepository.getIdentityById(it) })
                ?: Identity(
                    id = UUID.randomUUID().toString(),
                    title = "${firstJumpHost.label} 凭据",
                    username = "root",
                    authType = AuthType.PASSWORD,
                    plainPassword = ""
                )
        } else {
            null
        }
        val firstJumpKeyPair = firstJumpIdentity?.let { resolveKeyPairForIdentity(it) }

        val autoStartForwards = portForwardRepository
            .getRulesForHostOnce(host.id)
            .filter { it.autoStart }

        val jumpSpec = buildJumpHostSpecChain(
            targetHost = host,
            firstHopHost = firstJumpHost,
            firstHopIdentity = firstJumpIdentity,
            firstHopKeyPair = firstJumpKeyPair
        )

        val needJumpPassword = firstJumpHost != null && firstJumpIdentity != null &&
            firstJumpIdentity.authType == AuthType.PASSWORD && firstJumpIdentity.plainPassword.isNullOrBlank()
        val needTargetPassword = identity.authType == AuthType.PASSWORD && identity.plainPassword.isNullOrBlank()

        return if (needJumpPassword || needTargetPassword) {
            ConnectionResolution.NeedsPassword(
                host = host,
                identity = identity,
                keyPair = keyPair,
                jumpHostHost = firstJumpHost,
                jumpHostIdentity = firstJumpIdentity,
                jumpHostKeyPair = firstJumpKeyPair,
                jumpHostSpec = jumpSpec,
                autoStartForwards = autoStartForwards,
                promptingForJumpHost = needJumpPassword
            )
        } else {
            ConnectionResolution.Ready(
                host = host,
                identity = identity,
                keyPair = keyPair,
                jumpHostSpec = jumpSpec,
                autoStartForwards = autoStartForwards
            )
        }
    }

    suspend fun rememberPasswordForHost(
        targetHost: Host,
        updatedIdentity: Identity
    ) {
        credentialRepository.upsertIdentity(updatedIdentity)
        if (targetHost.identityId.isNullOrEmpty()) {
            hostRepository.upsertHost(targetHost.copy(identityId = updatedIdentity.id))
        }
    }

    suspend fun buildJumpHostSpecChain(
        targetHost: Host,
        firstHopHost: Host?,
        firstHopIdentity: Identity?,
        firstHopKeyPair: KeyPair?
    ): JumpHostSpec? {
        val visited = HashSet<String>().apply { add(targetHost.id) }
        val maxHops = 5

        suspend fun resolveNode(hopHostId: String?, depth: Int, isFirstHop: Boolean): JumpHostSpec? {
            if (hopHostId.isNullOrBlank() || depth >= maxHops || !visited.add(hopHostId)) return null
            val hop = (if (isFirstHop) firstHopHost else null)
                ?: hostRepository.getHostById(hopHostId)
                ?: return null
            val hopIdentity = (if (isFirstHop) firstHopIdentity else null)
                ?: hop.identityId?.let { credentialRepository.getIdentityById(it) }
                ?: Identity(
                    id = "jump-fallback-${hop.id}",
                    title = "${hop.label} 凭据",
                    username = "root",
                    authType = AuthType.PASSWORD
                )
            val hopKey = (if (isFirstHop) firstHopKeyPair else null)
                ?: resolveKeyPairForIdentity(hopIdentity)
            return JumpHostSpec(
                host = hop,
                identity = hopIdentity,
                keyPair = hopKey,
                nextHop = resolveNode(hop.jumpHostId, depth + 1, isFirstHop = false)
            )
        }

        val initialId = firstHopHost?.id ?: targetHost.jumpHostId
        return resolveNode(initialId, depth = 0, isFirstHop = firstHopHost != null)
    }

    private suspend fun resolveKeyPairForIdentity(identity: Identity): KeyPair? {
        return if (identity.authType == AuthType.KEY && !identity.keyId.isNullOrBlank()) {
            credentialRepository.getKeyPairById(identity.keyId!!)
        } else {
            null
        }
    }
}
