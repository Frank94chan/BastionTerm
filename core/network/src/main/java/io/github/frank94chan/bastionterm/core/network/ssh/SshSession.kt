package io.github.frank94chan.bastionterm.core.network.ssh

import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.network.forward.PortForwardingController
import com.jcraft.jsch.Channel
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

typealias HostKeyVerificationRequest = io.github.frank94chan.bastionterm.core.model.HostKeyVerificationRequest
typealias KnownHostEntry = io.github.frank94chan.bastionterm.core.model.KnownHostEntry

object KnownHostsManager {
    internal val knownHostsLock = Any()

    fun computeSha256Fingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    fun computeSha256FingerprintFromBase64(keyBase64: String): String {
        return try {
            computeSha256Fingerprint(Base64.getDecoder().decode(keyBase64))
        } catch (_: Throwable) {
            "SHA256:unknown"
        }
    }

    fun listEntries(knownHostsFile: File): List<KnownHostEntry> {
        if (!knownHostsFile.exists()) return emptyList()
        return synchronized(knownHostsLock) {
            try {
                val jsch = JSch()
                jsch.setKnownHosts(knownHostsFile.absolutePath)
                val keys = jsch.hostKeyRepository?.hostKey ?: return@synchronized emptyList()
                keys.map { hk ->
                    KnownHostEntry(
                        host = hk.host ?: "",
                        type = hk.type ?: "",
                        sha256Fingerprint = computeSha256FingerprintFromBase64(hk.key ?: ""),
                        keyBase64 = hk.key ?: "",
                        comment = hk.comment ?: ""
                    )
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }

    fun removeEntry(knownHostsFile: File, host: String, type: String): Boolean {
        if (!knownHostsFile.exists()) return false
        return synchronized(knownHostsLock) {
            try {
                val jsch = JSch()
                jsch.setKnownHosts(knownHostsFile.absolutePath)
                jsch.hostKeyRepository?.remove(host, type)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }
}

/**
 * SSH2 真实连接管理类：
 * - 实例级算法白名单隔离（默认仅允许现代高强度算法，仅在 host.legacyAlgorithmsEnabled = true 时单机向下兼容）
 * - 支持多跳跳板机级联 ProxyJump 与完整失败回滚（不泄漏跳板机/端口/守护写线程）
 * - 依托 HostKeyRepository.check() 返回码实现交互式 SHA-256 TOFU 指纹确认与 CHANGED 变更 MITM 强阻断
 */
class SshSession(
    val host: Host,
    val identity: Identity,
    val keyPair: KeyPair? = null,
    val jumpHostSession: SshSession? = null,
    val knownHostsFile: File? = null,
    val strictHostKeyChecking: Boolean = true,
    val allowTofuFirstConnect: Boolean = true,
    val onVerifyHostKey: (suspend (HostKeyVerificationRequest) -> Boolean)? = null,
    private val monotonicClockMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    companion object {
        private const val MODERN_HOST_KEY_ALGS =
            "ssh-ed25519,ecdsa-sha2-nistp256,ecdsa-sha2-nistp384,ecdsa-sha2-nistp521,rsa-sha2-512,rsa-sha2-256"
        private const val LEGACY_HOST_KEY_ALGS =
            "$MODERN_HOST_KEY_ALGS,ssh-rsa"

        private const val MODERN_KEX_ALGS =
            "curve25519-sha256,curve25519-sha256@libssh.org,ecdh-sha2-nistp256,ecdh-sha2-nistp384,ecdh-sha2-nistp521,diffie-hellman-group-exchange-sha256,diffie-hellman-group16-sha512,diffie-hellman-group18-sha512,diffie-hellman-group14-sha256"
        private const val LEGACY_KEX_ALGS =
            "$MODERN_KEX_ALGS,diffie-hellman-group14-sha1,diffie-hellman-group-exchange-sha1,diffie-hellman-group1-sha1"

        private const val MODERN_CIPHERS =
            "chacha20-poly1305@openssh.com,aes128-gcm@openssh.com,aes256-gcm@openssh.com,aes128-ctr,aes192-ctr,aes256-ctr"
        private const val LEGACY_CIPHERS =
            "$MODERN_CIPHERS,aes128-cbc,aes192-cbc,aes256-cbc,3des-cbc"

        private const val MODERN_MACS =
            "hmac-sha2-256-etm@openssh.com,hmac-sha2-512-etm@openssh.com,hmac-sha2-256,hmac-sha2-512"
        private const val LEGACY_MACS =
            "$MODERN_MACS,hmac-sha1-etm@openssh.com,hmac-sha1"

        /**
         * 为单个 SSH 会话生成非全局污染的算法策略表
         */
        fun buildSessionAlgorithmConfig(legacyAlgorithmsEnabled: Boolean): Map<String, String> {
            val hostKeys = if (legacyAlgorithmsEnabled) LEGACY_HOST_KEY_ALGS else MODERN_HOST_KEY_ALGS
            val kex = if (legacyAlgorithmsEnabled) LEGACY_KEX_ALGS else MODERN_KEX_ALGS
            val ciphers = if (legacyAlgorithmsEnabled) LEGACY_CIPHERS else MODERN_CIPHERS
            val macs = if (legacyAlgorithmsEnabled) LEGACY_MACS else MODERN_MACS
            return mapOf(
                "server_host_key" to hostKeys,
                "PubkeyAcceptedAlgorithms" to hostKeys,
                "PubkeyAcceptedKeyTypes" to hostKeys,
                "kex" to kex,
                "cipher.s2c" to ciphers,
                "cipher.c2s" to ciphers,
                "mac.s2c" to macs,
                "mac.c2s" to macs,
                "enable_server_sig_algs" to "yes",
                "TCPKeepAlive" to "yes"
            )
        }

        internal const val DEFAULT_SERVER_ALIVE_COUNT_MAX = 12

        /**
         * Configures JSch protocol keep-alive without clobbering SO_TIMEOUT.
         * JSch's Session.setServerAliveInterval internally assigns SO_TIMEOUT so Session.run()
         * wakes on InterruptedIOException and dispatches keepalive@jcraft.com probes.
         */
        internal fun applyKeepAliveSettings(targetSession: Session, intervalSeconds: Int): Int {
            val clampedSeconds = intervalSeconds.coerceIn(5, 60)
            val intervalMs = clampedSeconds * 1000
            targetSession.serverAliveInterval = intervalMs
            targetSession.serverAliveCountMax = DEFAULT_SERVER_ALIVE_COUNT_MAX
            return intervalMs
        }

        /**
         * Clears JSch Channel.connectTimeout after channel.connect() completes so subsequent
         * window-change requests (setPtySize) do not set want_reply=true and block up to 10s
         * on devices (e.g., Huawei/Cisco switches) that ignore or omit window-change replies.
         */
        internal fun clearChannelConnectTimeout(channel: Channel) {
            runCatching {
                val field = Channel::class.java.getDeclaredField("connectTimeout")
                field.isAccessible = true
                field.setInt(channel, 0)
            }
        }

        internal const val SOCKET_CONNECT_TIMEOUT_MS = 15_000
        internal const val SOCKET_LOW_DELAY_TOS = 0x10
        internal const val SOCKET_RECEIVE_BUFFER_BYTES = 65_536
        internal const val MAX_WRITE_COALESCE_BYTES = 16_384

        /**
         * 配置低延迟交互 Socket：关闭 Nagle 算法 (TCP_NODELAY) 并标记低延迟 TOS，
         * 消除网络设备分页/逐字交互时的 Nagle + Delayed ACK 停顿。
         */
        internal fun configureLowLatencySocket(socket: Socket) {
            runCatching { socket.tcpNoDelay = true }
            runCatching { socket.trafficClass = SOCKET_LOW_DELAY_TOS }
            runCatching { socket.receiveBufferSize = SOCKET_RECEIVE_BUFFER_BYTES }
        }

        internal fun createLowLatencySocketFactory(): SocketFactory = object : SocketFactory {
            override fun createSocket(host: String?, port: Int): Socket {
                val socket = Socket()
                runCatching { socket.receiveBufferSize = SOCKET_RECEIVE_BUFFER_BYTES }
                socket.connect(InetSocketAddress(host, port), SOCKET_CONNECT_TIMEOUT_MS)
                configureLowLatencySocket(socket)
                return socket
            }

            override fun getInputStream(socket: Socket): InputStream = socket.getInputStream()

            override fun getOutputStream(socket: Socket): OutputStream = socket.getOutputStream()
        }
    }

    private data class PendingHostKeyCheck(
        val status: Int,
        val alias: String,
        val keyType: String,
        val sha256Fingerprint: String,
        val md5Fingerprint: String,
        val existingFingerprint: String?
    )

    private var jsch: JSch = JSch()
    var session: Session? = null
        private set
    var channelShell: ChannelShell? = null
        private set

    private var localForwardPort: Int = 0
    private val portForwardingControllers = java.util.Collections.synchronizedList(mutableListOf<PortForwardingController>())

    @Volatile
    private var defaultPortForwardingController: PortForwardingController? = null

    fun registerPortForwardingController(controller: PortForwardingController) {
        portForwardingControllers.add(controller)
    }

    fun getOrCreatePortForwardingController(): PortForwardingController? {
        val currentSession = session ?: return null
        if (!currentSession.isConnected) return null
        defaultPortForwardingController?.let { return it }
        return synchronized(portForwardingControllers) {
            defaultPortForwardingController ?: PortForwardingController(currentSession).also {
                defaultPortForwardingController = it
                portForwardingControllers.add(it)
            }
        }
    }

    fun createSftpClientManager(): io.github.frank94chan.bastionterm.core.network.sftp.SftpClientManager? {
        val currentSession = session ?: return null
        if (!currentSession.isConnected) return null
        return io.github.frank94chan.bastionterm.core.network.sftp.SftpClientManager(currentSession)
    }

    @Volatile
    private var pendingHostKeyCheck: PendingHostKeyCheck? = null

    var inputStream: InputStream? = null
        private set
    var outputStream: OutputStream? = null
        private set

    val isConnected: Boolean
        get() = session?.isConnected == true && (channelShell?.isConnected == true || channelShell == null)

    @Volatile
    var writeTraceLogger: ((String) -> Unit)? = null

    private val keepAliveProbeLock = Any()
    private val lastOutboundActivityMs = java.util.concurrent.atomic.AtomicLong(monotonicClockMs())

    fun lastOutboundActivityElapsedMs(): Long = lastOutboundActivityMs.get()

    private val writeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ssh-writer-${host.hostname}").apply { isDaemon = true }
    }
    private val pendingWriteQueue = ConcurrentLinkedQueue<ByteArray>()
    private val drainWriteScheduled = AtomicBoolean(false)

    // Separate executor so slow/unresponsive PTY window-change requests never block stdin or logon script writes.
    private val ptyResizeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ssh-pty-resize-${host.hostname}").apply { isDaemon = true }
    }

    /**
     * 对指定 Session 实例应用加密套件策略（便于单测在不建立 TCP 连接的情况下验证实例级隔离）
     */
    internal fun applySecurityConfig(targetSession: Session) {
        for ((key, value) in buildSessionAlgorithmConfig(host.legacyAlgorithmsEnabled)) {
            targetSession.setConfig(key, value)
        }
    }

    fun connect(
        termType: String = "xterm-256color",
        columns: Int = 80,
        rows: Int = 24,
        openShell: Boolean = true,
        onProgress: ((step: String) -> Unit)? = null
    ) {
        var sess: Session? = null
        var channel: ChannelShell? = null
        var allocatedLocalForwardPort = 0
        var privateKeyBytes: ByteArray? = null
        var passphraseBytes: ByteArray? = null

        try {
            // 1. 递归建立跳板机链隧道 (ProxyJump)
            var targetHost = host.hostname
            var targetPort = host.port

            if (jumpHostSession != null) {
                if (!jumpHostSession.isConnected) {
                    onProgress?.invoke("[1/4] 正在连接跳板机 (${jumpHostSession.host.label} @ ${jumpHostSession.host.hostname}:${jumpHostSession.host.port})...")
                    jumpHostSession.connect(
                        termType = termType,
                        columns = columns,
                        rows = rows,
                        openShell = false,
                        onProgress = { step ->
                            onProgress?.invoke("  [跳板机] $step")
                        }
                    )
                }

                val jumpSession = jumpHostSession.session
                if (jumpSession != null && jumpSession.isConnected) {
                    onProgress?.invoke("[1/4] 正在通过跳板机建立代理隧道 (${jumpHostSession.host.label} -> ${host.hostname}:${host.port})...")
                    val assignedPort = jumpSession.setPortForwardingL(0, host.hostname, host.port)
                    if (assignedPort <= 0) {
                        throw java.io.IOException("跳板机本地端口转发建立失败")
                    }
                    allocatedLocalForwardPort = assignedPort
                    localForwardPort = assignedPort
                    targetHost = "127.0.0.1"
                    targetPort = assignedPort
                    onProgress?.invoke("[1/4] 跳板机代理隧道就绪 (127.0.0.1:$assignedPort -> ${host.hostname}:${host.port})")
                } else {
                    throw java.io.IOException("跳板机连接失败，无法建立 ProxyJump 转发隧道")
                }
            } else {
                onProgress?.invoke("[1/4] 正在解析目标地址 ${targetHost}:${targetPort}...")
            }

            // 2. KnownHosts 指纹仓库初始化 + HostKeyRepository.check 状态码精准捕获
            if (knownHostsFile != null) {
                synchronized(KnownHostsManager.knownHostsLock) {
                    knownHostsFile.parentFile?.mkdirs()
                    if (!knownHostsFile.exists()) {
                        knownHostsFile.createNewFile()
                    }
                    jsch.setKnownHosts(knownHostsFile.absolutePath)
                    val delegateRepo = jsch.hostKeyRepository
                    if (delegateRepo != null) {
                        jsch.setHostKeyRepository(object : HostKeyRepository {
                            override fun check(hostAlias: String?, key: ByteArray?): Int {
                                val res = synchronized(KnownHostsManager.knownHostsLock) {
                                    delegateRepo.check(hostAlias, key)
                                }
                                if (key != null && hostAlias != null) {
                                    val hk = try {
                                        HostKey(hostAlias, key)
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    val existing = if (res == HostKeyRepository.CHANGED) {
                                        synchronized(KnownHostsManager.knownHostsLock) {
                                            delegateRepo.getHostKey(hostAlias, hk?.type)
                                                ?.firstOrNull()
                                                ?.let { KnownHostsManager.computeSha256FingerprintFromBase64(it.key ?: "") }
                                        }
                                    } else {
                                        null
                                    }
                                    pendingHostKeyCheck = PendingHostKeyCheck(
                                        status = res,
                                        alias = hostAlias,
                                        keyType = hk?.type ?: "unknown",
                                        sha256Fingerprint = KnownHostsManager.computeSha256Fingerprint(key),
                                        md5Fingerprint = hk?.getFingerPrint(jsch) ?: "",
                                        existingFingerprint = existing
                                    )
                                }
                                return res
                            }

                            override fun add(hostkey: HostKey?, ui: UserInfo?) =
                                synchronized(KnownHostsManager.knownHostsLock) { delegateRepo.add(hostkey, ui) }

                            override fun remove(host: String?, type: String?) =
                                synchronized(KnownHostsManager.knownHostsLock) { delegateRepo.remove(host, type) }

                            override fun remove(host: String?, type: String?, key: ByteArray?) =
                                synchronized(KnownHostsManager.knownHostsLock) { delegateRepo.remove(host, type, key) }

                            override fun getKnownHostsRepositoryID(): String? =
                                delegateRepo.knownHostsRepositoryID

                            override fun getHostKey(): Array<HostKey>? =
                                synchronized(KnownHostsManager.knownHostsLock) { delegateRepo.hostKey }

                            override fun getHostKey(host: String?, type: String?): Array<HostKey>? =
                                synchronized(KnownHostsManager.knownHostsLock) { delegateRepo.getHostKey(host, type) }
                        })
                    }
                }
            }

            // 3. 初始化认证凭据
            val password = identity.plainPassword ?: ""
            if (identity.authType == AuthType.KEY && keyPair != null) {
                onProgress?.invoke("[2/4] 正在加载 OpenSSH 私钥凭据...")
                val privBytes = keyPair.privateKeyOpenSsh.toByteArray(Charsets.UTF_8).also { privateKeyBytes = it }
                val passBytes = keyPair.passphrase?.toByteArray(Charsets.UTF_8)?.also { passphraseBytes = it }
                jsch.addIdentity("key-${keyPair.id}", privBytes, null, passBytes)
            }

            onProgress?.invoke("[2/4] 正在发起 TCP 握手并协商密钥算法...")
            sess = jsch.getSession(identity.username, targetHost, targetPort)
            sess.setSocketFactory(createLowLatencySocketFactory())
            if (jumpHostSession != null) {
                val realAlias = if (host.port == 22) host.hostname else "[${host.hostname}]:${host.port}"
                sess.setHostKeyAlias(realAlias)
            }

            // 4. 交互式指纹确认与认证代理
            val userInfo = object : UserInfo, UIKeyboardInteractive {
                override fun getPassphrase(): String? = keyPair?.passphrase
                override fun getPassword(): String = password
                override fun promptPassword(message: String?): Boolean = true
                override fun promptPassphrase(message: String?): Boolean = true

                override fun promptYesNo(message: String?): Boolean {
                    if (!strictHostKeyChecking) return true
                    val captured = pendingHostKeyCheck
                    val msg = message.orEmpty()
                    val isKeyChanged = if (captured != null) {
                        captured.status == HostKeyRepository.CHANGED
                    } else {
                        msg.contains("CHANGED", ignoreCase = true) ||
                            msg.contains("IDENTIFICATION HAS CHANGED", ignoreCase = true)
                    }

                    val request = HostKeyVerificationRequest(
                        hostname = host.hostname,
                        port = host.port,
                        alias = captured?.alias ?: host.hostname,
                        keyType = captured?.keyType ?: "ssh-host-key",
                        sha256Fingerprint = captured?.sha256Fingerprint ?: "SHA256:unknown",
                        md5Fingerprint = captured?.md5Fingerprint ?: "",
                        isKeyChanged = isKeyChanged,
                        existingFingerprint = captured?.existingFingerprint
                    )

                    if (isKeyChanged) {
                        // 密钥变更强阻断：先触发 UI 警告对比面板，但始终拒绝直接建链，需用户前往指纹管理主动移除旧记录
                        val verifier = onVerifyHostKey
                        if (verifier != null) {
                            try {
                                runBlocking { verifier.invoke(request) }
                            } catch (_: Throwable) {}
                        }
                        return false
                    }

                    // 首次未知主机 (NOT_INCLUDED)
                    val verifier = onVerifyHostKey
                    if (verifier != null) {
                        onProgress?.invoke("[2/4] 等待确认服务器公钥指纹 (${request.sha256Fingerprint})...")
                        return try {
                            runBlocking { verifier.invoke(request) }
                        } catch (_: Throwable) {
                            false
                        }
                    }

                    // 未提供交互回调时的无头策略兜底（受 allowTofuFirstConnect 控制）
                    val isUnknown = captured?.status == HostKeyRepository.NOT_INCLUDED
                    return allowTofuFirstConnect && knownHostsFile != null && isUnknown
                }

                override fun showMessage(message: String?) {}

                override fun promptKeyboardInteractive(
                    destination: String?,
                    name: String?,
                    instruction: String?,
                    prompt: Array<out String>?,
                    echo: BooleanArray?
                ): Array<String>? {
                    if (prompt == null || prompt.isEmpty()) return null
                    val responses = Array(prompt.size) { "" }
                    for (i in prompt.indices) {
                        val p = prompt[i].lowercase()
                        if (p.contains("password") || p.contains("passphrase") || p.contains("密码")) {
                            responses[i] = password
                        }
                    }
                    return responses
                }
            }

            sess.userInfo = userInfo
            if (identity.authType == AuthType.PASSWORD && password.isNotEmpty()) {
                sess.setPassword(password)
            }

            val hostKeyPolicy = when {
                !strictHostKeyChecking -> "no"
                onVerifyHostKey != null || (allowTofuFirstConnect && knownHostsFile != null) -> "ask"
                else -> "yes"
            }
            sess.setConfig("StrictHostKeyChecking", hostKeyPolicy)
            sess.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password")
            applySecurityConfig(sess)

            applyKeepAliveSettings(sess, host.keepAliveIntervalSeconds)

            onProgress?.invoke("[3/4] 正在验证身份凭据 (${identity.username} @ ${identity.authType.name})...")
            sess.connect(15000)
            // Re-assert keep-alive timeout after handshake connect() completes.
            applyKeepAliveSettings(sess, host.keepAliveIntervalSeconds)
            session = sess

            // 5. 分配交互式 PTY Shell
            if (openShell) {
                onProgress?.invoke("[4/4] 正在分配 PTY 虚拟终端 (${termType} ${columns}x${rows})...")
                channel = sess.openChannel("shell") as ChannelShell
                channel.setPtyType(termType, columns, rows, 0, 0)
                channel.setPty(true)

                inputStream = channel.inputStream
                outputStream = channel.outputStream

                channel.connect(10000)
                clearChannelConnectTimeout(channel)
                channelShell = channel
                lastOutboundActivityMs.set(monotonicClockMs())
                onProgress?.invoke("[✔] 连接建立成功！已进入交互式 Shell。")
            } else {
                onProgress?.invoke("[✔] 跳板机传输层通道已建立（仅端口转发，不开启交互 Shell）。")
            }
        } catch (e: Throwable) {
            try { channel?.disconnect() } catch (_: Throwable) {}
            try { sess?.disconnect() } catch (_: Throwable) {}
            if (allocatedLocalForwardPort > 0 && jumpHostSession?.session?.isConnected == true) {
                try {
                    jumpHostSession.session?.delPortForwardingL(allocatedLocalForwardPort)
                } catch (_: Throwable) {}
            }
            localForwardPort = 0
            disconnect()
            throw e
        } finally {
            privateKeyBytes?.let { java.util.Arrays.fill(it, 0.toByte()) }
            passphraseBytes?.let { java.util.Arrays.fill(it, 0.toByte()) }
        }
    }

    fun resizePty(columns: Int, rows: Int, widthPx: Int = 0, heightPx: Int = 0) {
        if (ptyResizeExecutor.isShutdown) return
        val queuedNs = System.nanoTime()
        ptyResizeExecutor.execute {
            val startNs = System.nanoTime()
            try {
                channelShell?.setPtySize(columns, rows, widthPx, heightPx)
                val queueMs = (startNs - queuedNs) / 1_000_000L
                val ioMs = (System.nanoTime() - startNs) / 1_000_000L
                if (queueMs > 50L || ioMs > 50L) {
                    writeTraceLogger?.invoke("resizePty(${columns}x${rows}) queue=${queueMs}ms io=${ioMs}ms")
                }
            } catch (e: Exception) {
                writeTraceLogger?.invoke("resizePty error: ${e.message}")
            }
        }
    }

    fun write(data: ByteArray) {
        if (data.isEmpty() || writeExecutor.isShutdown) return
        pendingWriteQueue.add(data)
        if (drainWriteScheduled.compareAndSet(false, true)) {
            val queuedNs = System.nanoTime()
            try {
                writeExecutor.execute {
                    drainPendingWrites(queuedNs)
                }
            } catch (_: RejectedExecutionException) {
                drainWriteScheduled.set(false)
            }
        }
    }

    private fun drainPendingWrites(initialQueuedNs: Long) {
        var queuedNs = initialQueuedNs
        try {
            while (true) {
                drainWriteScheduled.set(false)
                val first = pendingWriteQueue.poll() ?: break
                val startNs = System.nanoTime()
                val second = pendingWriteQueue.poll()
                val payload = if (second == null) {
                    first
                } else {
                    val merged = ByteArrayOutputStream(first.size + second.size + 64)
                    merged.write(first)
                    merged.write(second)
                    while (merged.size() < MAX_WRITE_COALESCE_BYTES) {
                        val next = pendingWriteQueue.poll() ?: break
                        merged.write(next)
                    }
                    merged.toByteArray()
                }
                val os = outputStream
                if (os == null) {
                    pendingWriteQueue.clear()
                    writeTraceLogger?.invoke("write(${payload.size}B) skipped: outputStream=null")
                    break
                }
                os.write(payload)
                os.flush()
                lastOutboundActivityMs.set(monotonicClockMs())
                val queueMs = (startNs - queuedNs) / 1_000_000L
                val ioMs = (System.nanoTime() - startNs) / 1_000_000L
                if (queueMs > 10L || ioMs > 10L) {
                    writeTraceLogger?.invoke("write(${payload.size}B) queue=${queueMs}ms flush=${ioMs}ms")
                }
                if (pendingWriteQueue.isEmpty()) break
                if (!drainWriteScheduled.compareAndSet(false, true)) break
                queuedNs = System.nanoTime()
            }
        } catch (e: Exception) {
            writeTraceLogger?.invoke("write error: ${e.message}")
        }
    }

    fun write(command: String) {
        write(command.toByteArray(Charsets.UTF_8))
    }

    /**
     * 发送 VTY 防空闲字节序列，仅在当前通道已建立且写入队列可用时入队，并刷新活跃时间戳。
     */
    fun writeAntiIdle(data: ByteArray): Boolean {
        if (data.isEmpty() || !isConnected || writeExecutor.isShutdown || outputStream == null) {
            return false
        }
        writeExecutor.execute {
            try {
                val os = outputStream ?: return@execute
                os.write(data)
                os.flush()
                lastOutboundActivityMs.set(monotonicClockMs())
            } catch (e: Exception) {
                writeTraceLogger?.invoke("writeAntiIdle(${data.size}B) error: ${e.message}")
            }
        }
        return true
    }

    /**
     * 发送同步保活心跳探测，用于实时计算 TCP + SSH 链路往返延迟 (RTT) 与级联跳板机保活
     */
    fun sendKeepAliveProbe(includeJumpHops: Boolean = true): Boolean {
        val currentSession = session ?: return false
        if (!currentSession.isConnected) return false
        return synchronized(keepAliveProbeLock) {
            if (includeJumpHops) {
                val jumpAlive = runCatching {
                    jumpHostSession?.sendKeepAliveProbe(includeJumpHops = true) ?: true
                }.getOrDefault(false)
                if (!jumpAlive) {
                    return@synchronized false
                }
            }
            try {
                currentSession.sendKeepAliveMsg()
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun disconnect() {
        val controllersToClose = synchronized(portForwardingControllers) {
            portForwardingControllers.toList().also { portForwardingControllers.clear() }
        }
        for (controller in controllersToClose) {
            try {
                controller.closeAll()
            } catch (_: Throwable) {}
        }
        try {
            channelShell?.disconnect()
            if (localForwardPort > 0 && jumpHostSession?.session?.isConnected == true) {
                try {
                    jumpHostSession.session?.delPortForwardingL(localForwardPort)
                } catch (_: Exception) {}
            }
            session?.disconnect()
            jumpHostSession?.disconnect()
        } catch (_: Exception) {
        } finally {
            defaultPortForwardingController = null
            channelShell = null
            session = null
            localForwardPort = 0
            pendingWriteQueue.clear()
            drainWriteScheduled.set(false)
            shutdownExecutor(writeExecutor)
            shutdownExecutor(ptyResizeExecutor)
        }
    }

    private fun shutdownExecutor(executor: ExecutorService) {
        try {
            executor.shutdown()
            if (!executor.awaitTermination(300, TimeUnit.MILLISECONDS)) {
                executor.shutdownNow()
            }
        } catch (_: Throwable) {
            executor.shutdownNow()
        }
    }
}
