# BastionTerm (移动端旗舰级安全终端与运维工作站)

[![Android 16+ Exclusive](https://img.shields.io/badge/Android-16%2B%20(API%2036%2B)%20Exclusive-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![CI](https://github.com/Frank94Chan/BastionTerm/actions/workflows/ci.yml/badge.svg)](https://github.com/Frank94Chan/BastionTerm/actions/workflows/ci.yml)
[![Release](https://img.shields.io/badge/Release-v0.1.4%20(Release)-007ACC?style=flat-square&logo=git&logoColor=white)](https://github.com/Frank94Chan/BastionTerm/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Java](https://img.shields.io/badge/JDK-25-orange?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org)
[![Gradle](https://img.shields.io/badge/Gradle-9.9.4-02303A?style=flat-square&logo=gradle&logoColor=white)](https://gradle.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20(1.5.0)-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Clean Architecture](https://img.shields.io/badge/Architecture-Clean%20%2B%20Hilt%20UDF-00C853?style=flat-square)](https://github.com/Frank94Chan/BastionTerm)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)

> **BastionTerm** 是一款专为 **Android 16+ (API 36+)** 深度定制打造的移动端旗舰级系统管理与终端运维工作站。采用 `:core:domain` / `:core:data` + Hilt Clean Architecture 分层，集 **SSH2 / Mosh / Telnet(TLS) / USB OTG 物理串口 / 本地 Shell** 多协议引擎、资产与端口转发全生命周期管理、平板大屏折叠双栏工作台、实时延迟 RTT HUD、SFTP 远程文件管理器、生物识别隐私锁、E2EE 跨端同步以及系统级防杀保活于一体。

---

## 🌟 核心特性与架构亮点

### 1. 资产与凭据全生命周期管理 (`:feature:hosts`)
- **多级嵌套文件夹与面包屑导航**：支持无限层级资产树结构、目录专属色彩标记、面包屑路径快速穿透与回溯。
- **全属性批量编辑 (`BatchEditHostsDialog`)**：支持对选中的主机集群统一修改认证凭据、代码片段模板引用绑定/解绑、高亮规则组、登录自动执行脚本、跳板机路由、主题配色、编程字体、字号与列宽双向自适应换算（集成 9-18sp 字号及 40-132 列常用预设档位）、退格键模式与心跳保活间隔。
- **统一凭据中心与密钥对管理 (`CredentialsManagementDialog`)**：
  - 支持账号密码认证与公私钥认证；
  - 内置 **Ed25519 / ECDSA / RSA** 安全私钥生成器（支持 PBES2 AES-256-CBC 口令加密）与 PKCS#1/PKCS#8/OpenSSH 私钥解析导入；
  - 新增 **主机公钥指纹 (`known_hosts`) 管理标签页**，支持查看 SHA-256 指纹与安全移除旧记录；
  - 支持主机绑定私有凭据、引用全局公共共享凭据池或通过“另存为专属”安全克隆，严防跨主机凭据串改。
- **网络设备登录脚本与宏控制引擎 (`LogonScriptExecutor`)**：
  - **专为网络设备优化**：深度支持 Cisco、Huawei、H3C、Ruijie 等交换机/路由器分页与多步交互；
  - **宏控制标签支持**：内置 `[SPACE]`（纯空格翻页）、`[ENTER]`（回车）、`[DELAY:1s]`（毫秒/秒级精准延时）、`^C`、`^Z` 宏控制标签与快捷插入条，支持在单机配置、批量编辑、全局代码片段库及终端中联动执行。

### 2. 终端模拟器核心引擎与高吞吐渲染 (`:core:terminal-emulator` & `:feature:terminal`)
- **有状态 UTF-8 增量解码**：内置带残余字节缓冲的 `CharsetDecoder` 状态机，彻底攻克 4096B 网络分包边界处 3~4 字节汉字与 Emoji 截断为乱码（`U+FFFD`）的行业历史痛点。
- **内存溢出硬上限防御**：针对恶意未闭合 CSI / OSC 转义序列或 `cat` 二进制流，设置硬性安全上限（CSI $\le 256$ 字节，OSC $\le 4096$ 字节），超限自动熔断丢弃，杜绝 OOM 崩溃。
- **扁平原始数组行缓冲与零对象快照 (`TerminalBuffer`)**：摒弃传统的 60 万+ `TerminalCell` 堆对象模型，在 `TerminalLine` 内部采用 5 组紧凑原始类型数组（`CharArray`/`IntArray` 位域编码宽字符与 SGR 样式），配合 `CircularLineBuffer` 环形复用池、`Arrays.fill` / `System.arraycopy` 块拷贝与轻量 `snapshotNonBlankSearchLines()`，大幅降低 ART GC 扫描压力。
- **分片协作锁与低延迟读写架构 (`TerminalParser` & `SshSession`)**：采用可检测渲染等待线程的 `ReentrantLock` 协作锁与非阻塞 `tryLock` 视口采样，在连续大块吞吐时每 512 字符及长扫描每 512 行按需让锁让渡 UI VSync 取帧，并将响铃/DSR 网络回写移出锁外；内置 UTF-8 复用解码缓冲、`UnicodeWidth` ASCII 快路径、连续 ASCII 整段批写入（`writeAsciiSpanLocked`）、16KB SSH/Telnet 读缓冲、SSH 低延迟 `TCP_NODELAY`/`IPTOS_LOWDELAY` Socket 工厂、写入合并队列及活跃流量期间跳过保活/RTT 探测；`AsciinemaRecorder` 采用后台有界队列异步刷盘。
- **Run 批量合并绘制、后台异步高亮与捏合平滑缩放 (`TerminalView`)**：硬件加速绘制链路支持 256 色静态 LUT、空白尾部裁剪、同行连续前/背景色及文本样式 Run 合批绘制、后台单线程去重队列异步执行高亮正则匹配（首帧零阻塞）、按行二分游标高亮搜索匹配（零逐格全表扫描）与双指捏合缩放延后重排（`onScaleEnd` / 120ms 防抖后再重排缓冲区）；搜索定位与命令行输入解耦，`TerminalScreen` 通过 `derivedStateOf` 隔离键盘动画帧重组。
- **高精度长按划词选择与双向拖拽手柄 (`TerminalSelectionToolbar`)**：
  - 长按终端字符触发触觉震动反馈，自动识别单词边界并进入高亮划选模式；
  - 双向图针拖拽手柄（Start/End Handles），支持精准划选任意字符与多行输出；
  - 悬浮操作条集成复制所选、全选、粘贴及一键跳转全量编辑器。
- **全量缓冲区虚拟化编辑器 (`TerminalBufferEditorDialog`)**：
  - 后台异步提取 `TerminalBuffer` 逻辑行列表（支持在全局设置按 **2K / 5K / 10K / 20K** 档位定制 `maxScrollback`）；
  - 采用 **`LazyColumn` 逐行虚拟化渲染**，行号 Gutter 与每行内容同 Row 绑定（软折行永不错位、万行以上不断号），默认滚动至底部最新输出；支持关键词/正则后台高亮、**双指捏合手势实时缩放字体（7~24sp）**、点选行号起止区间批量复制、草稿微调及发送至终端、一键导出分享 `.txt`。
- **SFTP 远程文件管理器 (`SftpFileManagerDialog`)**：
  - 直接复用当前 SSH 会话通道（自动穿透最多 5 跳 JumpHost 链路），支持面包屑导航、隐藏文件过滤开关、名称/大小/时间多维排序与实时关键词检索；
  - 支持多文件 SAF 并发批量上传/下载传输队列与 `AtomicBoolean` 瞬时取消（会话断开或重连时自动安全清理）、目录创建、重命名、八进制 `chmod` 权限修改与二次确认删除。
- **USB OTG 物理串口 / Telnet & TLS / 本地 Shell 多协议工作台**：
  - **纯 Kotlin Mosh 移动漫游协议栈 (`MoshTerminalTransport`)**：通过 SSH 安全引导 `mosh-server new` 握手，依托 BouncyCastle 1.87 `OCBBlockCipher` 实现 AES-128-OCB3 帧加密、无外部代码生成依赖 Protobuf2 编解码（2MB 解压上限防 Zip Bomb）、行内低延迟回显预测渲染，并对接 Android 16 网络回调无缝重绑定 UDP Socket；
  - **USB OTG 串口控制台 (`usb-serial-for-android:3.12.0` + `AndroidUsbSerialGateway`)**：免 Root 直连 CP210x / FTDI / CH34x / CDC 串口线，自定义波特率/数据位/停止位/校验位/流控、VID/PID/SN 设备绑定与 Android 16 显式 `setPackage` USB 权限弹窗抑锁配对；
  - **Telnet (含 Telnet-over-TLS) & Local Shell**：RFC IAC/NAWS/TTYPE 自动协商（明文仅横幅与 HUD 轻量警示，不阻塞连接）与 Android 应用沙盒 `/system/bin/sh -i`；
  - **大屏双栏自适应 & TopAppBar RTT HUD**：窗口宽度 `>= 840.dp` 自动启用可折叠 `340.dp` 左侧资产栏 + 右侧终端多 Tab 工作台；顶栏紧凑单行 `TerminalRttHudPill` 实时监测 SSH/Mosh/Telnet RTT 与串口波特率（点击查看漫游与链路诊断详情）。
- **SSH 端口转发与 SOCKS5 动态代理 (`TerminalPortForwardSheet` + `AddOrEditHostDialog`)**：
  - **持久化与自启规则**：主机编辑新增 **「端口转发」** 标签页，支持 Local (`-L`) / Remote (`-R`) / SOCKS5 (`-D`) 规则保存、公网 `0.0.0.0` 安全回环收敛校验与 `autoStart` 连接自动挂载（单条绑定失败不中断主 Shell 会话）；
  - **运行时状态抽屉**：终端顶栏与上下文菜单内置实时隧道控制抽屉，支持随手创建临时隧道、`bindPort = 0` 随机可用端口精确回显、手动启停与活跃数微标追踪。

### 3. 军工级安全底座、生物识别锁与容灾保护 (`:core:database` & `:core:security` & `:app`)
- **BiometricCompose 生物识别隐私锁与全窗口防截屏门控 (`AppLockOverlay` + `SecurityUiHelpers`)**：
  - 基于 `ComponentActivity` 与 `androidx.biometric:biometric-compose:1.4.0` 的 `rememberAuthenticationLauncher`（支持 `BIOMETRIC_STRONG` 强生物识别与 `DEVICE_CREDENTIAL` 锁屏凭据兜底），覆盖冷启动与 `ProcessLifecycleOwner` 后台超时锁屏；
  - 锁屏界面托管于不可取消全屏 `Dialog`，并结合 `WindowInspector.getGlobalWindowViews()` 与 `ApplySecureDialogWindowPolicy` 将 `FLAG_SECURE` 同步至全部弹窗/BottomSheet 窗口；SAF 抑锁豁免采用单调时钟有界时间窗（30s 上限），杜绝无界绕过；
  - 支持开启 `biometricProtectSecrets` 选项，对查看/复制明文密码、查看明文私钥、导出 `.btvault` 加密保险箱以及关闭生物识别开关均强制执行二次验证。
- **协议、粘贴、ReDoS 与剪贴板纵深防御**：
  - 修复 SFTP 上传文件名/`mkdir`/`rename` 路径遍历（拦截 `..`、`/`、`\` 与控制字符），收敛 SOCKS5 监听对 IPv4/IPv6 通配符的绑定限制并实施并发客户端限流；
  - 实装 Mosh 下行 64 位抗重放滑动窗口、Bracketed Paste 控制序列逃逸清洗、OSC 0/2 标题双向/控制字符清洗、高亮正则步数熔断防 ReDoS，以及仅对私钥复制附加 `ClipDescription.EXTRA_IS_SENSITIVE`（日常终端复制保持明文可用）。
- **SQLCipher 256 位全库加密 (统一 Raw Key 规格)**：全量持久化数据采用 SQLCipher 4.22.0 Raw Key (`"x'<64hex>'"`) 进行 AES-256 全库加密存储，兼容旧版 32B PBKDF2 数据库在线 `PRAGMA rekey` 无损升级；数据库主口令由 Android Keystore 硬件级 TEE/StrongBox AES-GCM 保护，异常时严格拒绝降级明文或覆盖密钥。
- **异步初始化与交互式容灾恢复 (`DatabaseRecoveryScreen`)**：
  - 在 `Dispatchers.IO` 异步解封加密数据库，杜绝主线程阻塞；
  - 遭遇密文损坏或硬件密钥不可用时，保留原始数据库现场并挂起专有恢复引导界面，支持重试解锁或用户显式二次确认后隔离原库（`.corrupted.<ts>`）再从 `.btvault` 加密备份重建恢复。
- **Room 2.8.5 级联完整性与拓扑原子事务**：
  - 引入外键级联约束（`ForeignKey.CASCADE`）与专属索引；
  - `.btvault` 导入按“密钥 -> 凭据 -> 代码片段 -> 拓扑排序文件夹 -> 拓扑排序主机 -> 端口转发”在 `@Transaction` 原子事务中安全落库，自动防环并清洗悬空外键。
- **KnownHosts 交互式 TOFU 与 MITM 强阻断**：基于 `HostKeyRepository.check()` 状态码捕获与 `CompletableDeferred` 弹窗 (`HostKeyVerificationDialog`)：首次连接明确展示 SHA-256/MD5 指纹由用户显式确认信任；检测到公钥变更 (`CHANGED`) 立即强阻断直连并提示旧/新指纹对比，彻底防御中间人攻击；支持 per-host `legacyAlgorithmsEnabled` 现代/兼容算法实例级隔离与多跳 `JumpHost` 级联传递。
- **敏感凭据内存物理擦除**：密码、私钥明文与解密口令在使用完毕后通过 `Arrays.fill((byte) 0)` 立即物理清空，防止内存堆转储（Heap Dump）嗅探泄露。

### 4. 端到端加密备份与兼容 XML 导入 (`:feature:sync-share`)
- **兼容 XML 会话批量导入强化**：
  - 支持解析兼容 SecureCRT 格式的多形态 XML 语法树，自动剥离 UTF-8 BOM 头与十六进制端口；
  - 全面开启 Android Expat 解析器 XXE 强防御（禁用外部 DTD、外部通用实体与参数实体）；
  - 路径 `/` 字符防碰撞编码与 $\mathcal{O}(1)$ 批次判重，支持数千节点毫秒级平滑导入。
- **.btvault 工业级安全保险箱**：
  - 采用 **Argon2id** (64MB 内存 / 4 次迭代 / 并行度 2) 派生密钥，结合 **AES-256-GCM / ChaCha20-Poly1305** AEAD 认证加密；
  - **56 字节明文 Header AAD 认证绑定**：将版本号、魔数与 KDF 盐值严格绑定到 AEAD `cipher.updateAAD`，任何文件头篡改均会在解密时被硬件级算法直接识别并阻断。

### 5. 系统级后台保活与 UI/UX 核心铁律
- **Android 16 前台服务保活**：
  - 声明 `specialUse` 前台服务类型（搭配 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`），彻底解除 Android 15/16 对 `dataSync` 前台服务 24 小时内累计最多 6 小时的硬性配额限制；
  - 重写 `Service.onTimeout()` 实现优雅安全降级，持有 `WakeLock` 与 `WifiLock` 双锁，锁屏或切后台网络连接持久不灭；
  - 适配主流 OEM（小米 HyperOS、OPPO ColorOS、vivo OriginOS、华为 HarmonyOS）后台自启动与电池白名单引导。
- **系统低内存杀进程（LMKD）密文快照恢复**：
  - `BastionTermApplication` 进程级托管会话与 Keystore AES-256-GCM 异步加密的终端历史尾行快照（`session_recovery_snapshot.enc`，通过 `getTailText(80)` 直取末尾避免全量拷贝），并将冷启动过期导出缓存清理、高亮规则 JSON 解析及电池白名单状态检查移至后台 IO；冷启动在非活跃只读态恢复离线历史标签页并提供分隔横幅与“一键重连全部/清理快照”操作条，绝不擅自静默外连。
- **Termux 同款无联想纯英文终端键盘 + 合并切换按键**：默认 `EN` 模式参考 Termux 使用 `InputType.TYPE_NULL` + `IME_FLAG_FORCE_ASCII`，彻底消除 Gboard 英文词语联想与候选词缓冲并支持 Gboard 工具栏 `📋` 粘贴与 `performContextMenuAction`/`commitContent`；底栏左侧键盘按钮支持**单击唤起/收起软键盘、长按切换 `EN` / `中/EN` 拼音输入**；`TerminalFontRepository` 供主机配置与终端视图全局复用，支持 SAF 安全校验导入 `.ttf/.otf` 自定义编程字体。
- **UI 防变形铁律 (AGENTS.md 第 7.1 节)**：
  - 所有微标（Badge/Chip/Tag）必须显式声明 `maxLines = 1` 与 `softWrap = false`，杜绝汉字折行撑高容器导致的布局走样；同行左侧长文本强制声明权重与省略。
- **UX 防误触断开铁律 (AGENTS.md 第 7.2 节)**：
  - 单会话关闭、活跃会话断开、重连触发、全部批量关闭以及应用返回退出，**严禁静默执行**，全部强制弹出显式二次确认弹窗，并对活跃连接进行高危警告，严防生产任务意外中断。

---

## 🏗️ 模块化工程架构

```
BastionTerm (13 Modules, Clean Architecture + Hilt 2.61)
├── app/                         # 应用外壳与装配层 (@HiltAndroidApp / MainViewModel / AppLockViewModel)
│   ├── BastionTermApplication.kt # 进程级 SessionManager 托管、ProcessLifecycleOwner 锁监听与 HostKey 仲裁
│   ├── MainActivity.kt          # ComponentActivity 全局入口、AppLockOverlay、异步 DB 状态机与指纹核验
│   ├── TerminalSessionService.kt# specialUse 前台服务双锁保活
│   └── KeepAlivePermissionHelper.kt # OEM 省电白名单引导
├── core:model/                  # 纯 Kotlin 领域模型层 (零 Android SDK / DI 依赖)
│   ├── Host.kt, Group.kt, Identity.kt, KeyPair.kt, Snippet.kt, PortForwardRule
│   ├── HighlightRule.kt, TerminalTheme.kt, Phase3Models.kt, AppVersion.kt
├── core:domain/                 # 纯 JVM 业务逻辑层 (Repository 接口 / DomainStates / 8 个核心 UseCase)
├── core:data/                   # Android Hilt 仓储实现、EncryptedDatabaseCoordinator 与系统网关
├── core:designsystem/           # Material 3 设计系统、字体仓库、大屏自适应断点与 HUD 组件
│   ├── SshTheme.kt              # 三态主题、Material You 动态壁纸取色与 AMOLED 纯黑
│   ├── SshExtendedColors.kt     # WCAG 强对比度扩展语义色 (含 onWarning / onSuccess)
│   ├── TerminalColorSchemes.kt  # 6 套可实时热切换终端配色方案与 256 色映射
│   ├── TerminalFontRepository.kt# 全局共享字体引擎与 SAF .ttf/.otf 导入校验
│   ├── adaptive/ & TerminalRttHudPill.kt # >=840dp 双栏断点与单行 RTT 状态 HUD / 诊断窗
│   └── ContrastAndBadges.kt     # WCAG 2.1 AA >= 4.5:1 自适应对比度与 SingleLineBadge
├── core:common/                 # 公共基础工具、Dispatcher 限定符与 MonotonicClock
├── core:database/               # Room 2.8.5 (Schema v1) 与 SQLCipher 4.22.0 持久化层
│   ├── AppDatabase.java         # 数据库声明、SQLCipher Raw Key 与自动容灾自愈
│   ├── entity/ & dao/           # 6 张数据表与严格事务封装
├── core:network/                # 全协议 TerminalTransport 通信层 (SSH2 / Mosh / Telnet / Serial / Local)
│   ├── mosh/                    # 纯 Kotlin AES-128-OCB3、Protobuf2 编解码、分片重组与行内回显预测
│   ├── telnet/ & serial/ & local/ # RFC Telnet(TLS) 状态机、串口抽象契约与沙盒 Shell
│   ├── SshSession.kt            # mwiede/jsch SSH2 客户端、ProxyJump 隧道与 PTY 控制
│   ├── SftpClientManager.kt     # SFTP 文件浏览、断点续传与安全取消控制
│   └── PortForwardingController.kt # 本地/远程端口转发与 SOCKS5 动态代理 (含 0 端口解析)
├── core:security/               # 密码学、私钥编解码、保险箱加解密与消费端 R8 规则
│   ├── KeyGeneratorHelper.kt    # Ed25519/ECDSA/RSA PBES2 加密生成与全格式解析
│   └── SecureVaultPacker.kt     # Argon2id + AES-GCM/ChaCha20-Poly1305 .btvault 容器
├── core:terminal-emulator/      # 终端仿真核心引擎
│   ├── TerminalParser.kt        # 有状态 UTF-8 复用解码、分片让锁与 ASCII 批写快路径
│   ├── TerminalBuffer.kt        # 紧凑原始数组 TerminalLine 环形缓冲与 ReentrantLock 快照
│   └── UnicodeWidth.kt          # ASCII 快路径与全半角东亚字符等宽测距
├── feature:hosts/               # @HiltViewModel UDF 资产、端口转发规则 Tab、凭据中心与高亮配置
├── feature:terminal/            # @HiltViewModel UDF 终端视口、SFTP 文件管理器与端口转发抽屉
└── feature:sync-share/          # 兼容 XML 会话导入与 .btvault E2EE 加密保险箱
```

---

## 🛠️ 构建与开发环境

| 规范项目 | 版本 / 标准 | 说明 |
| :--- | :--- | :--- |
| **JDK 版本** | **Java 25** | AGP 9.5.3 + Kotlin 2.4.21 + KSP 2.3.16 + Gradle 9.9.4，全模块统一 `jvmTarget = "25"` |
| **构建系统** | **Gradle 9.9.4** | 启用 Configuration Cache 与资源化时间注入 (`@string/app_build_time`) |
| **Android SDK** | **MinSdk 36 / TargetSdk 36 / CompileSdk 37 (37.1 Minor)** | Android 16+ (API 36+) 运行基线，基于 `android-37.1` 编译 Compose 1.13 |
| **UI 框架** | **Jetpack Compose BOM 2026.12.00 (Material 3 1.5.0)** | 全量 Material Design 3 语义主题、动态取色、AMOLED 纯黑与 WCAG 对比度护栏 |
| **密码学底座** | **SQLCipher 4.22.0 + BouncyCastle 1.87 + mwiede JSch 2.28.10** | 军工级全库加密、现代 SSH 协议栈与 Argon2id KDF |

---

## 🚀 快速上手与编译指南

### 1. 检出与环境准备
确保本地已安装 **JDK 25**，且 Android SDK 已安装 **Android SDK Platform 37.1 (`platforms;android-37.1`)** 与 **Build-Tools 36.0.0**（用于 `compileSdk = 37.1` 编译，运行时要求 Android 16+ / API 36+）。

```bash
git clone https://github.com/Frank94Chan/BastionTerm.git
cd BastionTerm
```

### 2. 运行单元测试与 Lint 检查
```bash
# 验证全量模块单元测试与 Android Lint 静态规范
./gradlew clean test lintDebug --continue --warning-mode all
```

### 3. 研发流程规范：提交即定型，构建即印鉴 (Commit Before Build)
由于构建系统会在编译期自动提取 Git 40位/7位 SHA-1 Commit Hash 注入 `BuildConfig` 并将秒级时间写入 `@string/app_build_time`（兼容 Configuration Cache），**正式构建前必须先清理临时补丁/方案文档并提交代码保持工作区干净**：

```bash
# 1. 清理临时生成的 patch md 等过程文件
Remove-Item "*patch*.md" -ErrorAction SilentlyContinue

# 2. 重新生成全量 Codebase 审查导出文件 (AI_CODEBASE_REVIEW_EXPORT.md)
powershell -ExecutionPolicy Bypass -File scripts/export_codebase_for_ai.ps1

# 3. 暂存并提交代码生成版本指纹
git add .
git commit -m "feat(terminal): 优化环形行缓冲内存复用"

# 4. 构建纯净 Release / Debug 安装包 (按需加 -PsplitAbi=true 按 CPU 架构拆分极简包；无签名仅传 -PallowUnsignedRelease=true)
./gradlew assembleRelease assembleDebug
./gradlew assembleRelease -PsplitAbi=true

# 5. 安装到已连接的 Android 16+ 设备
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## 📄 开源许可证与第三方声明

- 本项目由 [Frank Chan (Frank94Chan)](https://github.com/Frank94Chan) 维护，基于 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 协议开源。
- 依赖的第三方开源库及内置终端配色方案归属声明详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 安全漏洞私密反馈请查阅 [SECURITY.md](.github/SECURITY.md)。
