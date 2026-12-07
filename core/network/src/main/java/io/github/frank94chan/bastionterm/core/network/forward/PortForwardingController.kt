package io.github.frank94chan.bastionterm.core.network.forward

import io.github.frank94chan.bastionterm.core.model.ActiveTunnelState
import io.github.frank94chan.bastionterm.core.model.ActiveTunnelStatus
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * SSH 端口转发控制器
 * 严格支持 本地端口转发 (Local)、远端端口转发 (Remote) 与基于 RFC 1928 + RFC 4254 direct-tcpip 的 SOCKS5 动态代理
 */
class PortForwardingController(private val session: Session) {

    // 记录已激活规则对应的真实分配端口 (解决 bindPort=0 自动分配端口的追踪与关闭问题)
    private val activeRules = ConcurrentHashMap<String, Int>()

    // SOCKS5 代理服务器上下文管理（限制并发客户端上限防止本地资源耗尽）
    private data class Socks5ServerContext(
        val serverSocket: ServerSocket,
        val job: Job,
        val openSockets: MutableSet<Socket> = Collections.synchronizedSet(mutableSetOf()),
        val clientPermits: Semaphore = Semaphore(MAX_SOCKS5_CONCURRENT_CLIENTS)
    )
    private val activeSocksServers = ConcurrentHashMap<String, Socks5ServerContext>()
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val MAX_SOCKS5_CONCURRENT_CLIENTS = 64
        private val WILDCARD_BIND_ADDRESSES = setOf(
            "0.0.0.0",
            "::",
            "[::]",
            "::0",
            "[::0]",
            "0:0:0:0:0:0:0:0",
            "[0:0:0:0:0:0:0:0]"
        )

        internal fun resolveSafeBindAddress(raw: String, forceLoopback: Boolean): String {
            val trimmed = raw.trim().removePrefix("[").removeSuffix("]")
            if (trimmed.isEmpty() || raw.trim().lowercase() in WILDCARD_BIND_ADDRESSES || trimmed.lowercase() in WILDCARD_BIND_ADDRESSES) {
                return "127.0.0.1"
            }
            if (forceLoopback) {
                val isLoopback = trimmed == "127.0.0.1" ||
                    trimmed.equals("localhost", ignoreCase = true) ||
                    trimmed == "::1" ||
                    runCatching { InetAddress.getByName(trimmed).isLoopbackAddress }.getOrDefault(false)
                if (!isLoopback) {
                    return "127.0.0.1"
                }
            }
            return trimmed
        }
    }

    private val _tunnelStatesFlow = MutableStateFlow<Map<String, ActiveTunnelState>>(emptyMap())
    val tunnelStatesFlow: StateFlow<Map<String, ActiveTunnelState>> = _tunnelStatesFlow.asStateFlow()

    suspend fun startForward(rule: PortForwardRule): Int = withContext(Dispatchers.IO) {
        if (!session.isConnected) {
            val err = IllegalStateException("SSH Session 未连接，无法启动端口转发！")
            _tunnelStatesFlow.update {
                it + (rule.id to ActiveTunnelState(rule, ActiveTunnelStatus.ERROR, 0, err.message))
            }
            throw err
        }

        // 若同一规则已在运行，先关闭再重启
        if (activeRules.containsKey(rule.id)) {
            stopForward(rule)
        }

        _tunnelStatesFlow.update {
            it + (rule.id to ActiveTunnelState(rule, ActiveTunnelStatus.STARTING, 0, null))
        }

        // 安全收敛：阻止 IPv4/IPv6 通配绑定 (0.0.0.0 / ::)，且未鉴权 SOCKS5 代理强制绑定回环地址
        val safeBindAddress = resolveSafeBindAddress(
            raw = rule.bindAddress,
            forceLoopback = rule.forwardType == ForwardType.DYNAMIC_SOCKS5
        )

        try {
            val assignedPort = when (rule.forwardType) {
                ForwardType.LOCAL -> {
                    val assigned = session.setPortForwardingL(
                        safeBindAddress,
                        rule.bindPort,
                        rule.targetHost,
                        rule.targetPort
                    )
                    activeRules[rule.id] = assigned
                    assigned
                }
                ForwardType.REMOTE -> {
                    session.setPortForwardingR(
                        safeBindAddress,
                        rule.bindPort,
                        rule.targetHost,
                        rule.targetPort
                    )
                    val effectivePort = if (rule.bindPort > 0) rule.bindPort else 0
                    activeRules[rule.id] = effectivePort
                    effectivePort
                }
                ForwardType.DYNAMIC_SOCKS5 -> {
                    val bindInet = try {
                        InetAddress.getByName(safeBindAddress)
                    } catch (_: Exception) {
                        InetAddress.getByName("127.0.0.1")
                    }
                    val serverSocket = ServerSocket(rule.bindPort, 50, bindInet)
                    val assigned = serverSocket.localPort

                    val context = Socks5ServerContext(
                        serverSocket = serverSocket,
                        job = coroutineScope.launch {
                            runSocks5Server(serverSocket, rule.id)
                        }
                    )
                    activeSocksServers[rule.id] = context
                    activeRules[rule.id] = assigned
                    assigned
                }
            }
            _tunnelStatesFlow.update {
                it + (rule.id to ActiveTunnelState(rule, ActiveTunnelStatus.ACTIVE, assignedPort, null))
            }
            assignedPort
        } catch (t: Throwable) {
            activeRules.remove(rule.id)
            _tunnelStatesFlow.update {
                it + (rule.id to ActiveTunnelState(rule, ActiveTunnelStatus.ERROR, 0, t.localizedMessage ?: t.message))
            }
            throw t
        }
    }

    private suspend fun runSocks5Server(serverSocket: ServerSocket, ruleId: String) = withContext(Dispatchers.IO) {
        try {
            while (isActive && !serverSocket.isClosed) {
                val clientSocket = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                val serverContext = activeSocksServers[ruleId] ?: break
                if (!serverContext.clientPermits.tryAcquire()) {
                    runCatching { clientSocket.close() }
                    continue
                }
                serverContext.openSockets.add(clientSocket)

                coroutineScope.launch {
                    try {
                        handleSocks5Client(clientSocket, serverContext)
                    } finally {
                        serverContext.clientPermits.release()
                    }
                }
            }
        } finally {
            try { serverSocket.close() } catch (_: Throwable) {}
        }
    }

    private suspend fun handleSocks5Client(clientSocket: Socket, serverContext: Socks5ServerContext) {
        var channel: ChannelDirectTCPIP? = null
        try {
            clientSocket.soTimeout = 15000
            val input = DataInputStream(clientSocket.getInputStream())
            val output = DataOutputStream(clientSocket.getOutputStream())

            // 1. SOCKS5 握手认证阶段 (RFC 1928)
            val ver = input.readByte().toInt() and 0xFF
            if (ver != 0x05) {
                clientSocket.close()
                return
            }
            val nMethods = input.readByte().toInt() and 0xFF
            if (nMethods == 0) {
                clientSocket.close()
                return
            }
            val methods = ByteArray(nMethods)
            input.readFully(methods)
            if (methods.none { (it.toInt() and 0xFF) == 0x00 }) {
                // 不支持的认证方法 (0xFF)
                output.write(byteArrayOf(0x05.toByte(), 0xFF.toByte()))
                output.flush()
                return
            }

            // 回复无需认证 (0x05, 0x00)
            output.write(byteArrayOf(0x05.toByte(), 0x00.toByte()))
            output.flush()

            // 2. SOCKS5 请求连接阶段
            val reqVer = input.readByte().toInt() and 0xFF
            val cmd = input.readByte().toInt() and 0xFF
            input.readByte() // rsv
            val atyp = input.readByte().toInt() and 0xFF

            if (reqVer != 0x05 || cmd != 0x01) { // 仅支持 CONNECT 命令 (0x01)
                // 响应不支持的命令 (0x07)
                output.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            val targetHost: String = when (atyp) {
                0x01 -> { // IPv4
                    val ip = ByteArray(4)
                    input.readFully(ip)
                    InetAddress.getByAddress(ip).hostAddress ?: ""
                }
                0x03 -> { // 域名 Domain
                    val len = input.readByte().toInt() and 0xFF
                    val domainBytes = ByteArray(len)
                    input.readFully(domainBytes)
                    String(domainBytes, Charsets.UTF_8)
                }
                0x04 -> { // IPv6
                    val ip = ByteArray(16)
                    input.readFully(ip)
                    InetAddress.getByAddress(ip).hostAddress ?: ""
                }
                else -> {
                    output.write(byteArrayOf(0x05, 0x08, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                    output.flush()
                    return
                }
            }
            val targetPort = input.readUnsignedShort()
            if (targetHost.isBlank() || targetPort !in 1..65535) {
                output.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            if (!session.isConnected) {
                output.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            // 3. 打开 SSH direct-tcpip 隧道
            clientSocket.soTimeout = 0 // 取消传输超时
            val directChannel = session.openChannel("direct-tcpip") as ChannelDirectTCPIP
            directChannel.setHost(targetHost)
            directChannel.setPort(targetPort)
            directChannel.setInputStream(clientSocket.getInputStream())
            directChannel.setOutputStream(clientSocket.getOutputStream())
            directChannel.connect(10000)
            channel = directChannel

            // 回复连接建立成功 (REP: 0x00)
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()

            // 协作式挂起等待直至通道关闭，避免阻塞 IO 线程池
            while (currentCoroutineContext().isActive && directChannel.isConnected && !clientSocket.isClosed) {
                delay(250)
            }
        } catch (_: Throwable) {
            // 连接异常或客户端主动断开
        } finally {
            serverContext.openSockets.remove(clientSocket)
            try { channel?.disconnect() } catch (_: Throwable) {}
            try { clientSocket.close() } catch (_: Throwable) {}
        }
    }

    suspend fun stopForward(rule: PortForwardRule) = withContext(Dispatchers.IO) {
        val safeBindAddress = resolveSafeBindAddress(
            raw = rule.bindAddress,
            forceLoopback = rule.forwardType == ForwardType.DYNAMIC_SOCKS5
        )
        val portToClose = activeRules[rule.id] ?: rule.bindPort

        try {
            when (rule.forwardType) {
                ForwardType.LOCAL -> {
                    if (session.isConnected) {
                        session.delPortForwardingL(safeBindAddress, portToClose)
                    }
                }
                ForwardType.REMOTE -> {
                    if (session.isConnected) {
                        session.delPortForwardingR(portToClose)
                    }
                }
                ForwardType.DYNAMIC_SOCKS5 -> {
                    activeSocksServers.remove(rule.id)?.let { ctx ->
                        ctx.job.cancel()
                        try { ctx.serverSocket.close() } catch (_: Throwable) {}
                        synchronized(ctx.openSockets) {
                            for (s in ctx.openSockets) {
                                try { s.close() } catch (_: Throwable) {}
                            }
                            ctx.openSockets.clear()
                        }
                    }
                }
            }
        } finally {
            activeRules.remove(rule.id)
            _tunnelStatesFlow.update { it - rule.id }
        }
    }

    fun isRuleActive(ruleId: String): Boolean = activeRules.containsKey(ruleId)

    fun getActivePort(ruleId: String): Int? = activeRules[ruleId]

    /**
     * 释放所有 SOCKS5 代理监听套接字、活跃客户端连接与协程作用域，防止会话断开时发生 Socket/协程泄漏。
     */
    fun closeAll() {
        val servers = activeSocksServers.values.toList()
        activeSocksServers.clear()
        activeRules.clear()
        _tunnelStatesFlow.value = emptyMap()
        for (ctx in servers) {
            ctx.job.cancel()
            try { ctx.serverSocket.close() } catch (_: Throwable) {}
            synchronized(ctx.openSockets) {
                for (s in ctx.openSockets) {
                    try { s.close() } catch (_: Throwable) {}
                }
                ctx.openSockets.clear()
            }
        }
        coroutineScope.cancel()
    }
}
