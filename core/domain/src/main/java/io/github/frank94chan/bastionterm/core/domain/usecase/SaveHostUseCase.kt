package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import javax.inject.Inject

class SaveHostUseCase @Inject constructor(
    private val hostRepository: HostRepository,
    private val credentialRepository: CredentialRepository,
    private val portForwardRepository: PortForwardRepository
) {
    /**
     * 校验主机合法性与跳板机无环性，安全保存专属凭据（绝不篡改共享凭据池）并原子替代端口转发规则。
     */
    suspend operator fun invoke(
        host: Host,
        inlineIdentityToSave: Identity?,
        portForwards: List<PortForwardRule>?,
        allExistingHosts: List<Host>
    ) {
        val needsRemoteEndpoint = host.protocol != ConnectionProtocol.SERIAL &&
            host.protocol != ConnectionProtocol.LOCAL_SHELL
        if (needsRemoteEndpoint) {
            require(host.hostname.isNotBlank()) { "主机名或 IP 地址不能为空" }
            require(host.port in 1..65535) { "端口号必须在 1..65535 之间" }
        }
        if (host.protocol == ConnectionProtocol.MOSH) {
            require(host.jumpHostId.isNullOrBlank()) { "Mosh 基于端到端 UDP 直连，暂不支持配置 SSH 跳板机" }
        }
        if (!host.jumpHostId.isNullOrBlank()) {
            require(isJumpHostValid(host.id, host.jumpHostId!!, allExistingHosts)) {
                "所选跳板机与当前主机形成了循环引用链路，请选择其他节点"
            }
        }

        if (inlineIdentityToSave != null) {
            credentialRepository.upsertIdentity(inlineIdentityToSave)
        }
        hostRepository.upsertHost(host)
        if (portForwards != null) {
            portForwardRepository.replaceRulesForHost(
                hostId = host.id,
                rules = portForwards.map { it.copy(hostId = host.id) }
            )
        }
    }

    companion object {
        fun isJumpHostValid(editingHostId: String, candidateJumpId: String, allHosts: List<Host>): Boolean {
            if (candidateJumpId == editingHostId) return false
            val hostMap = allHosts.associateBy { it.id }
            val visited = HashSet<String>().apply { add(editingHostId) }
            var currentId: String? = candidateJumpId
            var steps = 0
            while (!currentId.isNullOrBlank() && steps < 32) {
                if (!visited.add(currentId)) {
                    return false
                }
                currentId = hostMap[currentId]?.jumpHostId
                steps++
            }
            return true
        }
    }
}
