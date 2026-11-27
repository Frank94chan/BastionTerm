package io.github.frank94chan.bastionterm.core.domain.usecase

import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import javax.inject.Inject

class ValidateAndSavePortForwardRuleUseCase @Inject constructor(
    private val portForwardRepository: PortForwardRepository
) {
    fun normalizeAndValidate(rule: PortForwardRule): PortForwardRule {
        val trimmedName = rule.name.trim()
        require(trimmedName.isNotEmpty()) { "转发规则名称不能为空" }

        // 回环安全收口：防止将 0.0.0.0 暴露在公共 Wi-Fi/蜂窝网络下
        val safeBindAddress = rule.bindAddress.trim().let {
            if (it.isBlank() || it == "0.0.0.0") "127.0.0.1" else it
        }

        when (rule.forwardType) {
            ForwardType.LOCAL -> {
                require(rule.bindPort == 0 || rule.bindPort in 1024..65535 || rule.bindPort in 1..65535) {
                    "本地监听端口必须为 0 (随机) 或 1..65535"
                }
                require(rule.targetHost.isNotBlank()) { "目标主机地址不能为空" }
                require(rule.targetPort in 1..65535) { "目标端口必须在 1..65535 之间" }
            }
            ForwardType.REMOTE -> {
                require(rule.bindPort == 0 || rule.bindPort in 1..65535) {
                    "远端绑定端口必须为 0 (自动) 或 1..65535"
                }
                require(rule.targetHost.isNotBlank()) { "本地映射目标地址不能为空" }
                require(rule.targetPort in 1..65535) { "本地映射目标端口必须在 1..65535 之间" }
            }
            ForwardType.DYNAMIC_SOCKS5 -> {
                require(rule.bindPort == 0 || rule.bindPort in 1..65535) {
                    "SOCKS5 代理监听端口必须为 0 (自动分配) 或 1..65535"
                }
            }
        }

        val normalizedTargetHost = if (rule.forwardType == ForwardType.DYNAMIC_SOCKS5) {
            "127.0.0.1"
        } else {
            rule.targetHost.trim()
        }
        val normalizedTargetPort = if (rule.forwardType == ForwardType.DYNAMIC_SOCKS5) {
            0
        } else {
            rule.targetPort
        }

        return rule.copy(
            name = trimmedName,
            bindAddress = safeBindAddress,
            targetHost = normalizedTargetHost,
            targetPort = normalizedTargetPort
        )
    }

    suspend fun saveValidated(rule: PortForwardRule): PortForwardRule {
        val normalized = normalizeAndValidate(rule)
        portForwardRepository.upsertRule(normalized)
        return normalized
    }

    suspend fun deleteRule(rule: PortForwardRule) {
        portForwardRepository.deleteRule(rule)
    }
}
