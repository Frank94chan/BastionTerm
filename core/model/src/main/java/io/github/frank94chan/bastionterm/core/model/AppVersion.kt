package io.github.frank94chan.bastionterm.core.model

/**
 * 客户端全局版本信息、构建时间与 Git 提交元数据规格定义
 */
object AppVersion {
    const val APP_NAME = "BastionTerm"
    var versionName: String = "0.1.4"
    var versionCode: Int = 1
    const val RELEASE_CHANNEL = "正式首发版 (Release)"
    const val TARGET_PLATFORM = "Android 16+ Exclusive (API 36+)"
    const val RUNTIME_ENV = "JDK 25 / ART 16+ VRR"
    const val SSH_ENGINE = "mwiede JSch 2.28.10 + BouncyCastle 1.87"
    const val CRYPTO_SPECS = "AES-256-GCM / Ed25519 / RSA-4096 / Argon2id"
    const val RENDER_ENGINE = "Compose Canvas + Hardware Acceleration (60Hz-185Hz VRR/ARR)"

    @Volatile
    var runtimeDisplayBadge: String = "60-185Hz 自适应 VRR"
        private set

    @Volatile
    var runtimeDisplaySummary: String = RENDER_ENGINE
        private set

    @Volatile
    var runtimeMaxRefreshRateHz: Float = 120f
        private set

    fun updateRuntimeDisplayInfo(
        badge: String,
        summary: String,
        maxRefreshRateHz: Float
    ) {
        if (badge.isNotBlank()) runtimeDisplayBadge = badge
        if (summary.isNotBlank()) runtimeDisplaySummary = summary
        runtimeMaxRefreshRateHz = maxRefreshRateHz.coerceIn(
            DisplayRefreshRatePlanner.MIN_SUPPORTED_HZ,
            DisplayRefreshRatePlanner.MAX_SUPPORTED_HZ
        )
    }
    const val LICENSE_NAME = "GNU GPL v3.0"
    const val SOURCE_REPO_URL = "https://github.com/Frank94Chan/BastionTerm"
    const val SOURCE_REPO_DISPLAY = "github.com/Frank94Chan/BastionTerm"
    const val COPYRIGHT = "© 2026 Frank Chan (Frank94Chan) · GNU GPL v3.0"

    // 兼容历史常量调用
    val VERSION_NAME: String get() = versionName
    val VERSION_CODE: Int get() = versionCode

    // 动态构建信息（支持在 App 启动时由 Gradle BuildConfig 动态注入）
    var buildTime: String = "1970-01-01 00:00:00"
    var gitCommit: String = "0000000000000000000000000000000000000000"
    var gitCommitShort: String = "0000000"
    var isDirty: Boolean = false

    /**
     * 运行时由应用入口 (MainActivity) 动态绑定 Gradle 编译注入的精确版本元数据
     */
    fun init(
        versionName: String = "",
        versionCode: Int = 0,
        buildTime: String = "",
        gitCommit: String = "",
        gitCommitShort: String = "",
        isDirty: Boolean = false
    ) {
        if (versionName.isNotBlank()) this.versionName = versionName
        if (versionCode > 0) this.versionCode = versionCode
        if (buildTime.isNotBlank()) this.buildTime = buildTime
        if (gitCommit.isNotBlank()) this.gitCommit = gitCommit
        if (gitCommitShort.isNotBlank()) this.gitCommitShort = gitCommitShort
        this.isDirty = isDirty
    }

    /**
     * 获取展示用的规范化 Git 标识（包含 short hash 与 dirty 标记）
     */
    fun getFormattedCommit(): String {
        val base = if (gitCommitShort.isNotBlank()) gitCommitShort else gitCommit.take(7)
        return if (isDirty) "$base (dirty)" else base
    }

    /**
     * 生成供问题排查、技术支持与工单使用的环境规格描述
     */
    fun getDiagnosticInfo(
        deviceManufacturer: String = "Android Device",
        deviceModel: String = "",
        androidRelease: String = "16",
        sdkInt: Int = 36,
        supportedAbis: String = "arm64-v8a"
    ): String {
        return buildString {
            appendLine("=== $APP_NAME 诊断信息 ===")
            appendLine("应用版本: v$VERSION_NAME (Build $VERSION_CODE) - $RELEASE_CHANNEL")
            appendLine("构建时间: $buildTime")
            appendLine("Git 提交: $gitCommit${if (isDirty) " (存在未提交修改/dirty)" else ""}")
            appendLine("核心引擎: $SSH_ENGINE")
            appendLine("加密体系: $CRYPTO_SPECS")
            appendLine("渲染管道: $runtimeDisplaySummary")
            appendLine("设备型号: $deviceManufacturer $deviceModel".trim())
            appendLine("系统版本: Android $androidRelease (API $sdkInt)")
            appendLine("系统架构: $supportedAbis")
            appendLine("Java 运行时: $RUNTIME_ENV")
            appendLine("===============================")
        }
    }
}
