## [1] 专属 AI 代码审查与系统安全审计指令 (AI Review & Audit Prompt)

```markdown
你是一位专注于 Android 移动安全、现代 Kotlin/Compose 高性能编程、系统底层通信与密码学的资深架构师与首席代码审计专家。
你已经获得了《BastionTerm 移动端系统管理与运维工作站》的全量核心源代码、构建脚本与架构设计规范。

请仔细阅读项目文档及全量源码，对整个工程进行全面、深入且严谨的代码审查与架构分析，并输出专业的《代码审查与安全架构评估报告》。

### 重点审查维度 (Core Review Dimensions)：

#### 1. 多协议栈与密码学安全 (SSH2, Mosh, Telnet, USB Serial & Crypto)
- mwiede JSch 2.28.8 协议栈与 CVE-2026-86231 修补：检查会话生命周期管理，异常断连、后台挂起或网络切换时是否存在 Channel、Session、Thread 泄漏？
- 纯 Kotlin Mosh SSP 引擎 (`MoshOcbCipher`、`MoshProtoCodec`、`MoshTerminalTransport`)：检查 BouncyCastle `OCBBlockCipher` 方向位与 Nonce 构造、2MB zlib 解压上限防 Zip Bomb、UDP Socket 漫游重绑定及物理擦除密钥 (`clearKey()`) 是否严谨？
- USB OTG 串口 (`AndroidUsbSerialGateway`) & Telnet/TLS：检查 Android 16 显式 `setPackage` `PendingIntent` + `RECEIVER_NOT_EXPORTED` 与 `setSuppressNextBackgroundLock` 配对防错锁；检查 Telnet 明文警示边界与非 SSH2 会话对 SFTP/端口转发的禁用收敛。
- 密钥生成与加解密：检查 RSA (2048/4096)、ECDSA (P-256/384/521)、Ed25519 的 PKCS#8 密钥生成逻辑与 BouncyCastle 安全提供者配置，是否符合现代前沿密码学标准？
- 凭据保险箱安全：Master Password 派生机制（Argon2 / PBKDF2）、AES-GCM-256 加密存储与 SQLCipher 数据库加密密钥生命周期。
- KnownHosts 防中间人攻击 (MITM) 与 TOFU：检查依托 `HostKeyRepository.check()` 返回码与 `HostKeyVerificationDialog`（首次核对 SHA-256 指纹信任、`CHANGED` 强制阻断与 `KnownHostsManager` 管理）的设计健壮性。
- 跳板机 (JumpHost / ProxyJump) 与端口转发 (Local, Remote, Dynamic SOCKS5)：检查多跳跳板机链表构造中 `knownHostsFile` 与 `onVerifyHostKey` 传递、异常链路完整回滚与目标会话 `HostKeyAlias` 绑定的安全性，以及每会话隔离 `legacyAlgorithmsEnabled`（禁用全局 `JSch.setConfig` 污染）；检查 `ValidateAndSavePortForwardRuleUseCase` 对 `0.0.0.0` 绑定回环的收敛与断开时 `PortForwardingController` / SFTP 队列 (`AtomicBoolean`) 清理。
- 生物识别隐私锁与敏感凭据门控：检查 `BiometricPrompt` (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`)、`AppLockOverlay` 遮罩及 `FLAG_SECURE`、后台超时判断 (`MonotonicClock`)、SAF 文件选择器触发前锁屏抑制配对、以及查看明文密码/私钥或导出 `.btvault` 保险箱时的 `biometricProtectSecrets` 二次校验。

#### 2. 终端模拟器核心引擎与高吞吐渲染 (Terminal Emulator & VT100/ANSI Parsing)
- VT100 / Xterm / ANSI 序列解析器 (`TerminalParser.kt`)：面对海量高频转义字符流（如 top、htop、大日志输出）时的 `@Synchronized` 解析、`38:2::R:G:B` 冒号语法与完整 DECCKM/DECTCEM/Bracketed Paste/DSR/RI 响应，以及 `onDecodedText` 无损录像透传的健壮性。
- 虚拟屏幕环形缓冲区 (`TerminalBuffer.kt`)：`ViewportSnapshotState` 无堆分配视口镜像、行对象池复用、行版本号追踪、`TerminalColorEncoding` 主题解耦与缩放 reflow 的内存安全上限。
- 终端 Compose 视图 (`TerminalView.kt`)：`LruCache` 高亮缓存、手势/光标控制、文本选择复制工具栏、`TerminalFontRepository` 共享 SAF 字体渲染，与全语种 IME + `[中/EN]` 输入状态集成。

#### 3. Android 系统架构与后台长连接保活 (Android System Architecture & Keep-Alive)
- 前台保活服务 (TerminalSessionService.kt)：是否完全适配 Android 16+ (MinSdk 36 / TargetSdk 36) 的前台服务类型（Foreground Service Type）规范，并在 `ConnectivityManager.NetworkCallback` 中安全通知 Mosh 漫游重绑定？
- 通知栏与待处理意图 (KeepAliveNotificationReceiver)：PendingIntent 的不可变性标志 (FLAG_IMMUTABLE) 与 BroadcastReceiver 的导出防护 (android:exported)。
- 状态保持与生命周期容灾：屏幕旋转、分屏多任务、系统低内存杀死进程后的会话状态与屏幕缓冲区恢复能力。

#### 4. Jetpack Compose UI/UX 健壮性与团队核心铁律审查 (UI/UX Integrity & Business Rules)
- 【UI 防变形铁律自检】：审查所有处于 Surface、Box 或微标容器内的 Badge/Chip/Tag/RTT HUD 胶囊（如自动脚本、跳板机、`TerminalRttHudPill` 等状态微标），是否严格配置了 maxLines = 1 与 softWrap = false，防止汉字折行导致卡片、TopAppBar 或弹窗高度被撑破变形。
- 【UX 防误触断开铁律自检】：审查所有断开或关闭 SSH 连接的入口（Tab 关闭、抽屉列表关闭、断开按钮、批量关闭），是否均具备显式的前置二次确认弹窗，并对活跃连接给出醒目的警告提醒。
- 重组性能优化：审查是否存在不必要的频繁重组、是否有未被 remember 缓存的高开销计算或状态订阅问题。

#### 5. Clean Architecture、Hilt 依赖注入与持久化导入安全 (Clean Architecture, Persistence & Import Security)
- `:core:domain` 纯 JVM 边界与 `:core:data` 数据实现分离：`@HiltViewModel` 与 `UseCase` 单向数据流是否彻底隔绝了 UI 层对 Room `AppDatabase` 的直接调用？`EncryptedDatabaseCoordinator` 的 `StateFlow<DatabaseSessionState>` 异步初始化与损坏隔离流是否健壮？
- Room 数据库 Entity 与 DAO 事务完整性（含 `SaveHostUseCase` 级联原子更新主机/内联凭据/端口转发规则），主从表关联与类型转换器 (`AppTypeConverters.kt`)。
- 第三方会话导入解析器 (SecureCrtXmlParser.kt、SessionImportManager.kt)：针对 XML/JSON 解析是否存在 XXE（XML 外部实体注入）、Billion Laughs 或路径遍历等安全隐患？
- 端到端加密同步 (VaultSyncManager.kt)：同步载荷的数据完整性校验与签名防篡改。

#### 6. 综合评分与落地改进建议 (Actionable Recommendations)
- 给出架构设计综合评分（满分 100 分），分模块列出高风险漏洞（High）、中风险缺陷（Medium）、低风险优化项（Low）。
- 对每一个发现的问题，给出具体的代码位置、问题机理分析以及重构/修复代码示例。
```
