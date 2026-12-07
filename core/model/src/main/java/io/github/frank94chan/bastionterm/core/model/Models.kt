package io.github.frank94chan.bastionterm.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ConnectionProtocol {
    SSH2,
    MOSH,
    TELNET,
    SERIAL,
    LOCAL_SHELL
}

@Serializable
enum class AuthType {
    PASSWORD,
    KEY,
    HARDWARE_KEY, // YubiKey FIDO2 / U2F Security Key (sk-ssh-ed25519 / sk-ecdsa)
    NONE
}

@Serializable
enum class KeyType {
    ED25519,              // 现代默认高安全椭圆曲线 (256-bit Edwards Curve)
    RSA,                  // RSA-SHA2-512 / RSA-SHA2-256 (2048-4096 bits)
    ECDSA,                // ECDSA NIST P-256 / P-384 / P-521
    SK_ED25519,           // OpenSSH 8.2+ FIDO2 / U2F 硬件安全密钥 (sk-ssh-ed25519@openssh.com)
    SK_ECDSA,             // OpenSSH 8.2+ FIDO2 / U2F 硬件安全密钥 (sk-ecdsa-sha2-nistp256@openssh.com)
    POST_QUANTUM_HYBRID   // 后量子混合密钥架构 (ML-KEM-768 + X25519 / sntrup761x25519)
}

@Serializable
enum class ForwardType {
    LOCAL,
    REMOTE,
    DYNAMIC_SOCKS5
}

/**
 * 终端退格键删除序列模式 (Backspace Mode)
 */
@Serializable
enum class BackspaceMode {
    DEL_ASCII_127,  // 现代 Linux / OpenSSH 默认 ^? (\u007F - ASCII 127)
    CTRL_H_ASCII_8, // 特殊嵌入式/路由/AIX/FreeBSD 兼容 ^H (\u0008 - ASCII 8)
    AUTO_ADAPT      // 智能探测与自适应
}

/**
 * 终端防空闲踢线 (VTY Anti-Idle) 策略：
 * - PROTOCOL_ONLY: 默认策略，仅发送 SSH 传输层心跳，不向远端 PTY 注入任何字节
 * - PTY_NUL: 超过空闲阈值后发送 NUL 空字节 (0x00)，刷新网络设备 VTY 空闲计时器
 * - CUSTOM_STRING: 超过空闲阈值后发送用户自定义的转义字符序列（如 \n）
 */
@Serializable
enum class AntiIdleMode(val label: String) {
    PROTOCOL_ONLY("关闭（仅协议心跳）"),
    PTY_NUL("发送 NUL 空字节 (\\x00)"),
    CUSTOM_STRING("自定义防呆字符")
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

object TerminalFontDefaults {
    const val SYSTEM_MONOSPACE = "System Monospace"
    const val DEFAULT_COLOR_SCHEME = "Catppuccin Mocha"
}

@Serializable
data class Host(
    val id: String,
    val label: String,
    val hostname: String,
    val port: Int = 22,
    val protocol: ConnectionProtocol = ConnectionProtocol.SSH2,
    val identityId: String? = null,
    val jumpHostId: String? = null,
    val groupId: String? = null,
    val tags: List<String> = emptyList(),
    val colorTagHex: String? = "#3B82F6",
    val snippetId: String? = null,
    val autoRunCommands: List<String> = emptyList(),
    val customFont: String? = TerminalFontDefaults.SYSTEM_MONOSPACE,
    val fontSizeSp: Int = 14,
    val colorSchemeName: String = TerminalFontDefaults.DEFAULT_COLOR_SCHEME,
    val keepAliveIntervalSeconds: Int = 10,
    val backspaceMode: BackspaceMode = BackspaceMode.DEL_ASCII_127,
    val extraKeysProfileId: String? = null,
    val highlightGroupName: String? = null,
    val notes: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val legacyAlgorithmsEnabled: Boolean = false,
    val serialConfig: SerialConfig? = null,
    val telnetConfig: TelnetConfig? = null,
    val moshConfig: MoshConfig? = null,
    val antiIdleMode: AntiIdleMode? = null,
    val antiIdleIntervalSeconds: Int? = null,
    val antiIdleCustomString: String? = null
)

@Serializable
data class Identity(
    val id: String,
    val title: String,
    val username: String,
    val authType: AuthType = AuthType.PASSWORD,
    val plainPassword: String? = null, // 在内存或加密传输容器中可用
    val keyId: String? = null,
    val passphrase: String? = null,
    val isDefault: Boolean = false
)

@Serializable
data class KeyPair(
    val id: String,
    val alias: String,
    val keyType: KeyType = KeyType.ED25519,
    val privateKeyOpenSsh: String, // 原始私钥文本（加密后存储/打包）
    val publicKeyOpenSsh: String,
    val fingerprintSha256: String,
    val passphrase: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class PortForwardRule(
    val id: String,
    val hostId: String,
    val name: String,
    val forwardType: ForwardType = ForwardType.LOCAL,
    val bindAddress: String = "127.0.0.1",
    val bindPort: Int,
    val targetHost: String = "127.0.0.1",
    val targetPort: Int,
    val autoStart: Boolean = false
)

@Serializable
data class Snippet(
    val id: String,
    val title: String,
    val command: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val isMacro: Boolean = false
)

@Serializable
data class HostGroup(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val colorHex: String = "#64748B"
)

/**
 * 完整导出容器载荷模型（包含资产、解耦凭据、密钥与代码片段）
 */
@Serializable
data class ExportVaultPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val appIdentifier: String = "io.github.frank94chan.bastionterm",
    val hosts: List<Host> = emptyList(),
    val identities: List<Identity> = emptyList(),
    val keyPairs: List<KeyPair> = emptyList(),
    val groups: List<HostGroup> = emptyList(),
    val portForwards: List<PortForwardRule> = emptyList(),
    val snippets: List<Snippet> = emptyList(),
    val highlightRules: List<HighlightRule> = emptyList(),
    val appSettings: AppSettings? = null
)

@Serializable
data class HighlightRule(
    val id: String,
    val name: String,
    val pattern: String,
    val isRegex: Boolean = true,
    val isCaseSensitive: Boolean = false,
    val fgColorHex: String? = "#F38BA8", // Text color
    val bgColorHex: String? = null,      // Background color
    val isBold: Boolean = true,
    val isUnderline: Boolean = false,
    val isEnabled: Boolean = true,
    val groupName: String = "默认分组"
) {
    companion object {
        fun getDefaultRules(): List<HighlightRule> = listOf(
            HighlightRule(
                id = "rule-error",
                name = "错误 / 异常 / 致命",
                pattern = "\\b(ERROR|FATAL|CRITICAL|FAILED|FAILURE|Exception|Errno|NullPointerException)\\b",
                isRegex = true,
                isCaseSensitive = false,
                fgColorHex = "#F38BA8",
                bgColorHex = "#450A0A",
                isBold = true,
                groupName = "默认分组"
            ),
            HighlightRule(
                id = "rule-warning",
                name = "警告 / 注意",
                pattern = "\\b(WARN|WARNING|ATTENTION|DEPRECATED)\\b",
                isRegex = true,
                isCaseSensitive = false,
                fgColorHex = "#FAB387",
                bgColorHex = null,
                isBold = true,
                groupName = "默认分组"
            ),
            HighlightRule(
                id = "rule-success",
                name = "成功 / 完成 / 通过",
                pattern = "\\b(SUCCESS|SUCCESSFUL|PASSED|OK|COMPLETED|ONLINE)\\b",
                isRegex = true,
                isCaseSensitive = false,
                fgColorHex = "#A6E3A1",
                bgColorHex = null,
                isBold = true,
                groupName = "默认分组"
            ),
            HighlightRule(
                id = "rule-ip",
                name = "IPv4 网络地址",
                pattern = "\\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\b",
                isRegex = true,
                isCaseSensitive = false,
                fgColorHex = "#89B4FA",
                bgColorHex = null,
                isBold = true,
                isUnderline = true,
                groupName = "默认分组"
            )
        )
    }
}

enum class ExtraKeyCategory {
    FUNCTION,
    DIRECTION,
    CONTROL,
    SYMBOL
}

@Serializable
data class ExtraKeyDef(
    val id: String,
    val label: String,
    val description: String,
    val category: ExtraKeyCategory
)

object ExtraKeyDefaults {
    val defaultRow1: List<String> = listOf(
        "KEYBOARD", "BUFFER_EDITOR", "SNIPPETS", "BATCH_COMMAND",
        "UP", "DOWN", "LEFT", "RIGHT",
        "ESC", "TAB", "BKSP", "CTRL_H", "CTRL", "ALT",
        "CTRL_C", "CTRL_D", "CTRL_Z", "CTRL_L",
        "HOME", "END", "PGUP", "PGDN"
    )

    val defaultRow2: List<String> = listOf(
        "|", "/", "\\", "~", "`", "$", "-", "_", "=", ":", ";", "\"", "'", "{", "}", "[", "]", "&", "*", "?"
    )

    val allKnownKeys: List<ExtraKeyDef> = listOf(
        // 功能键
        ExtraKeyDef("KEYBOARD", "键盘/EN", "单击唤起或隐藏软键盘，长按切换 EN/中英模式", ExtraKeyCategory.FUNCTION),
        ExtraKeyDef("BUFFER_EDITOR", "全量编辑器", "提取终端缓冲区文本至沉浸式编辑器", ExtraKeyCategory.FUNCTION),
        ExtraKeyDef("SNIPPETS", "代码片段", "快捷执行/插入代码片段 (</>)", ExtraKeyCategory.FUNCTION),
        ExtraKeyDef("BATCH_COMMAND", "批量发送", "向多台已连接主机批量发送命令", ExtraKeyCategory.FUNCTION),

        // 方向键
        ExtraKeyDef("UP", "▲", "向上方向键 (KEY_UP)", ExtraKeyCategory.DIRECTION),
        ExtraKeyDef("DOWN", "▼", "向下方向键 (KEY_DOWN)", ExtraKeyCategory.DIRECTION),
        ExtraKeyDef("LEFT", "◀", "向左方向键 (KEY_LEFT)", ExtraKeyCategory.DIRECTION),
        ExtraKeyDef("RIGHT", "▶", "向右方向键 (KEY_RIGHT)", ExtraKeyCategory.DIRECTION),

        // 控制键
        ExtraKeyDef("ESC", "ESC", "Esc 退出控制键", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("TAB", "TAB", "Tab 命令自动补全键", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("BKSP", "BKSP", "退格删除键 (Backspace)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("CTRL_H", "^H", "退格控制字符 (0x08)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("CTRL", "CTRL", "Ctrl 修饰键锁定切换", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("ALT", "ALT", "Alt 修饰键锁定切换", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("CTRL_C", "^C", "中断当前前台进程 (SIGINT)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("CTRL_D", "^D", "退出/文件结束符 (EOF)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("CTRL_Z", "^Z", "挂起进程至后台 (SIGTSTP)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("CTRL_L", "^L", "快速清屏 (Clear Screen)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("HOME", "HOME", "跳转至当前行首", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("END", "END", "跳转至当前行尾", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("PGUP", "PGUP", "向上翻页 (Page Up)", ExtraKeyCategory.CONTROL),
        ExtraKeyDef("PGDN", "PGDN", "向下翻页 (Page Down)", ExtraKeyCategory.CONTROL),

        // 符号键
        ExtraKeyDef("|", "|", "管道符 (Pipe)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("/", "/", "斜杠 (Slash)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("\\", "\\", "反斜杠 (Backslash)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("~", "~", "波浪号/家目录 (Tilde)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("`", "`", "反引号 (Backtick)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("$", "$", "美元符/变量符 (Dollar)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("-", "-", "连字符/减号 (Hyphen)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("_", "_", "下划线 (Underscore)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("=", "=", "等号 (Equals)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef(":", ":", "冒号 (Colon)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef(";", ";", "分号 (Semicolon)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("\"", "\"", "双引号 (Double Quote)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("'", "'", "单引号 (Single Quote)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("{", "{", "左花括号 (Left Brace)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("}", "}", "右花括号 (Right Brace)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("[", "[", "左中括号 (Left Bracket)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("]", "]", "右中括号 (Right Bracket)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("&", "&", "与符/后台执行 (Ampersand)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("*", "*", "星号/通配符 (Asterisk)", ExtraKeyCategory.SYMBOL),
        ExtraKeyDef("?", "?", "问号 (Question)", ExtraKeyCategory.SYMBOL)
    )

    fun getDef(id: String): ExtraKeyDef {
        return allKnownKeys.firstOrNull { it.id == id } ?: ExtraKeyDef(id, id, id, ExtraKeyCategory.SYMBOL)
    }
}

@Serializable
enum class SelectionHighlightStyle(val label: String) {
    THEME_ACCENT("主题强调色"),
    INVERSE("高对比反色"),
    AMBER("琥珀金"),
    EMERALD("翠绿"),
    CORAL("珊瑚红")
}

@Serializable
enum class RefreshRatePolicy(val label: String, val description: String) {
    ADAPTIVE_VRR("自适应 VRR", "交互与高流输出自动提频至硬件上限，静止智能降频省电"),
    LOCK_MAX("锁定峰值", "始终锁定同分辨率最高可用刷新率 (支持 60-185Hz)"),
    POWER_SAVE_60HZ("60Hz 省电", "限制最高 60Hz 刷新率以降低功耗")
}

object TerminalScrollbackDefaults {
    const val MIN_LINES = 1000
    const val DEFAULT_LINES = 5000
    const val MAX_LINES = 20000
    val PRESET_OPTIONS = listOf(2000, 5000, 10000, 20000)

    fun sanitize(value: Int): Int = value.coerceIn(MIN_LINES, MAX_LINES)
}

@Serializable
data class AppSettings(
    val defaultFont: String = TerminalFontDefaults.SYSTEM_MONOSPACE,
    val defaultFontSizeSp: Int = 14,
    val defaultColorScheme: String = TerminalFontDefaults.DEFAULT_COLOR_SCHEME,
    val defaultColumns: Int = 80,
    val defaultRows: Int = 24,
    val terminalMaxScrollbackLines: Int = TerminalScrollbackDefaults.DEFAULT_LINES,
    val defaultKeepAliveSeconds: Int = 10,
    val defaultBackspaceMode: BackspaceMode = BackspaceMode.DEL_ASCII_127,
    val hapticFeedbackEnabled: Boolean = true,
    val audibleBellEnabled: Boolean = false,
    val cursorBlinkingEnabled: Boolean = true,
    val secureScreenProtectionEnabled: Boolean = false,
    val extraKeysRow1: List<String> = ExtraKeyDefaults.defaultRow1,
    val extraKeysRow2: List<String> = ExtraKeyDefaults.defaultRow2,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val amoledDarkEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val biometricTimeoutSeconds: Int = 30,
    val biometricProtectSecrets: Boolean = false,
    val showRttHudEnabled: Boolean = true,
    val tabletDualPaneEnabled: Boolean = true,
    val lockPhonePortraitEnabled: Boolean = true,
    val selectionHighlightStyle: SelectionHighlightStyle = SelectionHighlightStyle.THEME_ACCENT,
    val selectionHighlightAlphaPercent: Int = 65,
    val antiIdleMode: AntiIdleMode = AntiIdleMode.PROTOCOL_ONLY,
    val antiIdleIntervalSeconds: Int = 180,
    val antiIdleCustomString: String = "\\n",
    val autoReconnectOnNetworkDrop: Boolean = true,
    val autoReconnectMaxAttempts: Int = 5,
    val refreshRatePolicy: RefreshRatePolicy = RefreshRatePolicy.ADAPTIVE_VRR
)
