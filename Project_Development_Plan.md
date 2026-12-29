# BastionTerm（全功能多协议终端与运维工作站）架构设计与演进指导书

> **项目名称**：BastionTerm (`io.github.frank94chan.bastionterm`)  
> **核心规范**：Java 25 | Gradle 9.9.4 | Android 16+ (API Level 36+) | Material 3 (Compose) | Clean Architecture + Hilt 2.61 UDF  
> **版本准则**：“提交即定型，构建即印鉴” (Commit Before Build)  
> **开源协议**：GNU GPL v3.0  
> **最后修订**：2026 年 12 月

---

## 1. 项目定位与技术规范

### 1.1 项目定位与核心目标
本项目旨在打造移动端旗舰级、高扩展、军工级安全与高稳定性的系统管理与终端运维套件。针对移动设备网络切换频繁、后台易被 OEM 杀进程、小屏编辑命令困难、大文本输出卡顿及长耗时会话易误触断开等痛点，提供系统级底层技术方案。

---

### 1.2 编译与运行环境配置

| 参数项 | 目标版本 / 规范 | 详细说明 |
| :--- | :--- | :--- |
| **JDK 版本** | **Java 25** | AGP 9.5.3 + Kotlin 2.4.21 + KSP 2.3.16 + Gradle 9.9.4，全模块统一 `jvmTarget = "25"` |
| **构建工具** | **Gradle 9.9.4 + Hilt 2.61** | 启用 Configuration Cache、Hilt `@HiltAndroidApp` 注入、`-PsplitAbi=true` ABI 拆分与 Release 签名校验门禁 |
| **最低系统要求** | **Android 16+ (API Level 36+)** | 独占适配 Android 16+ 平台基准能力 |
| **目标/编译版本** | **TargetSdk 36 / CompileSdk 37 (`minor = 1`)** | 运行时对齐 Android 16，编译平台基于 `android-37.1` 适配 Compose UI 1.13 |
| **UI 开发框架** | **Jetpack Compose (Material 3)** | Material 3 规范与 `:core:designsystem` (三态主题 / 动态壁纸取色 / AMOLED 纯黑 / 对比度护栏) |
| **架构模式** | **Clean Architecture + Hilt @HiltViewModel + UDF** | `:core:domain` 纯 JVM 接口/UseCase 与 `:core:data` 实现解耦、单向数据流（UDF）、Coroutines + Flow |
| **密码学底座** | **SQLCipher 4.22.0 + BouncyCastle 1.87 + mwiede JSch 2.28.10** | AES-256 全库加密、TOFU HostKey 校验与硬件 Keystore 隔离 |

---

### 1.3 核心依赖版本目录 (`gradle/libs.versions.toml`)

```toml
[versions]
agp = "9.5.3"
kotlin = "2.4.21"
ksp = "2.3.16"
jvmTarget = "25"
minSdk = "36"
targetSdk = "36"
compileSdk = "37"
compileSdkMinor = "1"

# Core Architecture & UI
composeBom = "2026.12.00"
room = "2.8.5"
sqlcipher = "4.22.0"
sqliteKtx = "2.7.1"

# Security & Crypto
bouncyCastle = "1.87"

# Protocols & Terminal
jsch = "2.28.10"
usbSerial = "3.12.0"
```

---

## 2. 模块化分层架构与系统拓扑

系统严格遵循 Clean Architecture 架构分层，拆分为 13 个独立 Gradle 子模块：

```mermaid
graph TD
    App[":app (@HiltAndroidApp / AppLock / MainActivity / Service)"]
    FeatTerminal[":feature:terminal (UI / SFTP / PortForward Drawer)"]
    FeatHosts[":feature:hosts (Assets / Credentials / PortForward Tab)"]
    CoreDomain[":core:domain (Pure JVM UseCases & Repository Interfaces)"]
    CoreData[":core:data (Hilt Data Impls & EncryptedDatabaseCoordinator)"]
    FeatSync[":feature:sync-share (E2EE Vault & SecureCRT)"]
    CoreDesign[":core:designsystem (M3 Themes / BiometricGateway / Badges)"]
    CoreTermEmu[":core:terminal-emulator (VT100 Engine)"]
    CoreNet[":core:network (mwiede/jsch SSH2 / SFTP / PortForward)"]
    CoreDb[":core:database (Room + SQLCipher)"]
    CoreSec[":core:security (Keystore / Argon2id)"]
    CoreComm[":core:common (Dispatchers / MonotonicClock)"]
    CoreModel[":core:model (Pure Domain Entities)"]

    App --> FeatTerminal
    App --> FeatHosts
    App --> CoreData
    App --> CoreDomain
    App --> CoreDesign
    FeatTerminal --> CoreDomain
    FeatTerminal --> CoreDesign
    FeatTerminal --> CoreTermEmu
    FeatTerminal --> CoreNet
    FeatTerminal --> CoreModel
    FeatHosts --> CoreDomain
    FeatHosts --> CoreDesign
    FeatHosts --> CoreModel
    CoreData --> CoreDomain
    CoreData --> CoreDb
    CoreData --> CoreSec
    CoreData --> CoreNet
    CoreData --> FeatSync
    CoreDomain --> CoreModel
    FeatSync --> CoreDb
    FeatSync --> CoreSec
    CoreDesign --> CoreModel
    CoreTermEmu --> CoreModel
    CoreNet --> CoreModel
    CoreNet --> CoreSec
    CoreDb --> CoreModel
    CoreSec --> CoreModel
    CoreComm --> CoreModel
```

### 2.1 子模块核心职责
1. **`:core:model` (纯 Kotlin 领域层)**：定义 Host、Group、Identity、KeyPair、Snippet、PortForwardRule、HighlightRule、Phase3Models、Phase4Models（`SerialConfig`、`TelnetConfig`、`MoshConfig`、`UsbSerialDeviceDescriptor`、`TerminalTransportTelemetry`）等领域实体。**铁律：禁止引入任何 Android SDK 或 DI 依赖**，确保完全解耦。
2. **`:core:domain` (纯 JVM 业务逻辑层)**：定义 Repository / `SerialPortGateway` 抽象契约、`DomainStates` 与核心业务 UseCase（仅依赖 `:core:model`、`javax.inject` 与协程）。
3. **`:core:data` (Android Hilt 数据仓储层)**：实现 `:core:domain` 契约，提供 `EncryptedDatabaseCoordinator`（异步 `StateFlow<DatabaseSessionState>`）、`AndroidUsbSerialGateway`（基于 `UsbManager` + `usb-serial-for-android` 与 Android 16 显式 `setPackage` 权限申请/抑锁配对）及 `Settings`、`AppLock`、`VaultSync`、`Font`、`Crypto` 网关。
4. **`:core:designsystem` (设计系统、字体仓库、大屏断点与 HUD 组件)**：提供 Material 3 基础色盘与扩展语义色、`TerminalColorSchemes`、SAF 共享字体引擎、`rememberBiometricAuthenticator`（`biometric-compose:1.4.0`）封装、三态主题/Material You/AMOLED、WCAG 2.1 AA 对比度护栏、`WindowLayoutMetrics` (`>= 840.dp` 断点) 与单行 `TerminalRttHudPill` / `TerminalTelemetryDetailDialog`。
5. **`:core:database` (持久化层)**：Room 2.8.5 (Schema v1) 与 SQLCipher 4.22.0 Raw Key。内置 PBKDF2 在线 `PRAGMA rekey` 兼容迁移、Android Keystore 硬件主密钥保护与 `DatabaseRecoveryScreen` 交互式容灾恢复。
6. **`:core:network` (全协议传输层)**：定义统一 `TerminalTransport` 抽象，集成基于 `mwiede/jsch` 的 SSH2 / SFTP / ProxyJump / PortForward 协议栈、纯 Kotlin Mosh SSP 引擎（`MoshOcbCipher` + `MoshProtoCodec` + UDP 漫游 + `MoshPredictionEngine`）、RFC Telnet/TLS、串口抽象适配器与沙盒 Local Shell。
7. **`:core:terminal-emulator` (终端仿真引擎)**：有状态 UTF-8 复用解码与 `onDecodedText` 录像透传、紧凑原始数组 `TerminalLine` 行池、`ViewportSnapshotState` 无堆分配视口镜像、`ReentrantLock` 分片协作让锁、`writeAsciiSpanLocked` 与 `UnicodeWidth` ASCII 快路径、CSI/OSC 内存与控制字符上限防护（含 `38:2::R:G:B` 与完整 VT100 DECCKM/DECTCEM/Bracketed Paste/DSR/RI）。
8. **`:core:security` (安全与密码学)**：Android Keystore 硬件隔离主密钥、Ed25519/ECDSA/RSA 真实 PBES2 (AES-256-CBC) 口令加密与全格式私钥解码 (`KeyGeneratorHelper`)、Argon2id 密钥派生、内存敏感凭据物理擦除及消费端 R8 规则。
9. **`:feature:hosts` (资产与凭据业务 `@HiltViewModel`)**：主机管理、面包屑导航、端口转发持久化规则 Tab、批量属性编辑、统一凭据池（含生物识别密码/私钥查看门控）、网络设备登录脚本与宏调度。
10. **`:feature:terminal` (终端交互业务 `@HiltViewModel`)**：顶栏多会话标签页、防误触二次确认拦截、ExtraKeys 黄金按键、长按划词拖拽手柄、全量富文本编辑器、`SftpFileManagerDialog` 与 `TerminalPortForwardSheet`。
11. **`:feature:sync-share` (导入与同步业务)**：兼容 XML 会话批量导入（XXE 防御与防碰撞）、`.btvault` 工业级端到端加密保险箱（Header AAD 绑定）。
12. **`:core:common` (基础设施层)**：底层协程调度器限定符、单调时钟 `MonotonicClock`、通用扩展函数与工具类。
13. **`:app` (装配、隐私锁与保活层)**：`@HiltAndroidApp` 入口、`ComponentActivity` 宿主与 `AppLockOverlay` (`FLAG_SECURE`)、`specialUse` 前台服务双锁保活、系统低内存杀死 START_STICKY 恢复容灾。

---

## 3. 五大维度核心重构成果与技术规范

经过专项深度审查与系统重构，工程已攻克 30 余项高危及中危系统缺陷，建立了高可靠的技术标准：

### 3.1 维度一：SSH 协议栈与底层安全
- **mwiede JSch 2.28.10 与安全加固**：基于已修补 CVE-2026-86231 及 `2.28.9/2.28.10` 安全补丁（远端包长限制、私钥 `0600`、host key 算法强校验、`known_hosts` 通配符修复）的 JSch 2.28.10 版本，强化底层协议栈安全性。
- **KnownHosts 交互式 SHA-256 核验与严格防 MITM 阻断**：基于 `HostKeyRepository.check()` 状态码捕获与挂起式 `HostKeyVerificationDialog`，首次连接清晰核对 SHA-256/MD5 指纹再由用户显式信任写入 `known_hosts`（TOFU）；一旦检测到公钥变更（`CHANGED`）直接强阻断直连并在对比窗展示旧/新指纹告警，彻底防御中间人攻击；多跳 `JumpHost` 链自动传参并绑定目标 `HostKeyAlias`。
- **实例级算法白名单隔离**：废弃 `JSch.setConfig` 全局静态修改，在每个 `Session` 独立注入加密算法白名单；默认仅启用现代 Curve25519/AEAD/SHA-2，按需在主机级别配置 `legacyAlgorithmsEnabled` 向下兼容老旧 SHA-1/CBC 设备。
- **全内存私钥编解码与口令保护**：支持 PKCS#1、PKCS#8（含 AES-256-CBC 加密）与 OpenSSH（含/不含 Passphrase）真实推导公钥与指纹；敏感口令使用后物理清零。
- **SOCKS5 与 SFTP 断点续传校验**：支持本地/远程/动态端口转发与 SFTP 大文件 `RESUME` 前 `InputStream.skip(offset)` 偏移校验。

### 3.2 维度二：终端模拟器核心引擎与高吞吐渲染
- **有状态 UTF-8 复用解码与分片协作锁 (`TerminalParser.kt` / `TerminalBuffer.kt`)**：内置可复用 `ByteBuffer`/`CharBuffer` 的 `CharsetDecoder` 增量解码与残余字节缓冲，并将 `onDecodedText` 接入异步队列化 `AsciinemaRecorder`；将粗粒度内置锁改造为支持 `hasQueuedLockWaiters()` 探测的 `ReentrantLock` 协作锁并辅以 `snapshotViewport` 短超时 `tryLock` 防主线程卡顿，在 `State.NORMAL` 新增连续可打印 ASCII 批写入快路径（`writeAsciiSpanLocked`）与 `UnicodeWidth` ASCII 快路径，大流量每 512 字符与长扫描每 512 行主动协同让锁让渡 UI VSync 取帧，且 `onBell`/`onResponse` 回调全面移出缓冲锁外；新增 `getTailText(80)` 精准抽取末尾快照。
- **紧凑原始数组行存储与零分配视口 (`TerminalBuffer.kt` / `TerminalView.kt`)**：
  - 将 `TerminalLine` 从传统 11 字段 `TerminalCell` 对象数组重构为 5 组扁平原始数组（`chars`/`surrogates`/`fgColors`/`bgColors`/`styleBits`），配合 `CircularLineBuffer` 与 `TerminalLinePool` 行池化复用，`reset()` 与 `snapshotViewport` 退化为 `Arrays.fill` / `System.arraycopy`，稳态大幅削减 ART GC 扫堆压力；
  - `onDraw` 结合 256 色静态 LUT 与尾部空白列裁剪合并同行同色背景 `drawRect` 与 Run 合并文本绘制，并将正则高亮（带步数熔断防 ReDoS）下沉至后台单线程去重队列、`LruCache` 仅在主线程做 O(1) 查表，支持双指捏合缩放延后重排（`onScaleEnd` / 120ms 防抖）及基于行有序游标的 `O(log N)` 搜索高亮；后台搜索基于 `snapshotNonBlankSearchLines()` 在 `Dispatchers.Default` 异步执行且不抢夺用户视口滚动。
- **Termux 同款无联想输入法与 Gboard 兼容**：默认 `EN` 模式使用 `InputType.TYPE_NULL` + `IME_FLAG_FORCE_ASCII` 消除英文联想与候选缓冲，同时兼容 Gboard 工具栏 `📋` 粘贴、`performContextMenuAction`/`commitContent` 与多行 Bracketed Paste 安全包装；底栏左侧 `KEYBOARD` 按钮合并单击显隐与长按 `EN / 中/EN` 模式切换，多标签页关闭按钮热区扩大至 `36.dp`。

### 3.3 维度三：Android 系统特性与进程级后台保活
- **进程级 `BastionTermApplication` 托管与 `specialUse` 前台服务**：会话管理器由 `Application` 单例持久化托管并在独立进程周期内维持状态回调；Android 16 环境下使用 `specialUse` 前台服务 + `WakeLock`/`WifiLock` 双锁保活。
- **Keystore AES-256-GCM 密文快照与 LMKD 冷启动恢复 (`SessionRecoveryStore.kt`)**：使用硬件 Keystore AES-256-GCM 在 `Dispatchers.IO` 防抖异步落盘；进程被系统回收重启后异步在只读历史标签页恢复尾行输出并展示“一键重连全部/清理快照”操作栏，禁止未授权静默重连。

### 3.4 维度四：Compose UI/UX 核心铁律
- **UI 防变形铁律 (AGENTS.md 第 7.1 节)**：所有处于 `Surface`、`Box` 或微标容器内的 `Text`，强制显式指定：
  ```kotlin
  maxLines = 1,
  softWrap = false,
  ```
  同行左侧动态文本必须声明 `weight(1f, fill = false)` 与 `TextOverflow.Ellipsis`，严防汉字换行撑破容器。
- **UX 防误触断开铁律 (AGENTS.md 第 7.2 节)**：
  - 单会话关闭（标签页小 `×`、菜单关闭项）强制弹出二次确认；
  - 活跃连接高危警告：目标会话为 `Connected` 状态时，弹窗以警示色彩醒目标注，提示正在运行的程序将被终止；
  - 重新连接、批量全部关闭、返回退出应用均有显式前置确认弹窗。

### 3.5 维度五：数据持久化、导入与加解密安全
- **SQLCipher 统一 Raw Key 规格与交互式容灾恢复 (`AppDatabase.java`)**：启动时通过 `Dispatchers.IO` 异步解封数据库，统一探测标准 Raw Key 并支持旧版 32B PBKDF2 数据库在线 `PRAGMA rekey` 升级；遇硬件密钥失效或坏库立即暂停启动并挂起 `DatabaseRecoveryScreen`，严禁静默覆盖丢库。
- **Room 2.8.5 拓扑级联恢复与 `@Transaction` 事务**：导出 `schemas/` 供升级留痕；`.btvault` 同步先对自引用文件夹与跨节点跳板机进行拓扑排序并清洗悬空外键，再在原子事务中 `@Upsert` 写入。
- **兼容 XML 流式大小上限防线**：保留 XXE 强防御并改用流式 `readBoundedBytes` 严控 10MB 体积上限防内存放大攻击。
- **.btvault 56 字节 Header AAD 认证绑定**：Argon2id (64MB/4轮) 派生密钥，AEAD 密文绑定 Header AAD，任何文件头篡改均在解密时被算法硬件级阻断。

---

## 4. 开发者 SOP 与版本控制流程

由于工程引入了**编译期 Git Commit Hash (40 位 SHA-1 + 7 位短哈希) 及精确秒级构建时间 (`buildTime`) 注入机制**：

### 4.1 “提交即定型，构建即印鉴” (Commit Before Build) 流程
```
[功能开发 / 缺陷修复] 
       ↓
[本地单元测试与静态检查] (./gradlew testDebugUnitTest)
       ↓
[清理临时补丁/过渡 Markdown] (删除项目根目录下 *patch*.md 等过程文件)
       ↓
[重新生成全量 Codebase 导出] (powershell -ExecutionPolicy Bypass -File scripts/export_codebase_for_ai.ps1)
       ↓
[Git Commit 生成版本指纹] (git add . && git commit -m "...")
       ↓
[Gradle 编译打包并自动注入指纹] (./gradlew assembleRelease)
       ↓
[真机部署与关于弹窗诊断验证] (adb install ...)
```

### 4.2 诊断与版本追溯机制
- 在 App 主页菜单「关于软件与版本」可查看 40 位 SHA-1 与秒级构建时间；
- 严禁将带有 `(dirty)` 标识的构建产物作为测试交付包或正式发布物；
- **版本号与 Build 号管理机制**：
  - 当前采用**“版本号手动更新、Build 号自动递增”**策略：在 `version.properties` 中通过 `overrideVersionName` 手动维护 `versionName`（如 `0.1.0`），同时保持 `overrideVersionCode` 注释，由 `computeAppVersion()` 基于 `baseVersionCode` 与 Git 提交数自动递增 `versionCode`（工作区 dirty 时额外 `+1`）；
  - 若注释 `overrideVersionName` 则切回 patch 位自动 `+1` 模式，也可通过 `-PversionName` / `-PversionCode` 或环境变量显式覆写。

---

## 5. 阶段性里程碑与后续演进路线图 (Phase 4 已交付 & Phase 5+ 展望)

> **Phase 3 已完成交付**：Hilt 2.60.1 + `:core:domain`/`:core:data` Clean Architecture 架构落地、`SftpFileManagerDialog` 远程文件管理、SSH/SOCKS5 端口转发持久化与运行时控制抽屉、`BiometricPrompt` 生物识别隐私锁与敏感凭据门控、消费端 ProGuard 与 `-PsplitAbi=true` ABI 拆分构建优化。
>
> **Phase 4 已完成交付**：
> 1. **纯 Kotlin Mosh SSP 引擎与网络漫游**：SSH 安全引导启动 `mosh-server new`，BouncyCastle `OCBBlockCipher` 实现 AES-128-OCB3 加解密，零代码生成依赖 Protobuf2 + 2MB 解压上限防御，`DatagramChannel` 支持 Wi-Fi ↔ 5G 切换自动重绑定，并在 `TerminalView` 中提供轻量预测回显渲染。
> 2. **USB OTG 串口 / Telnet (含 TLS) / 本地沙盒 Shell**：集成 `usb-serial-for-android:3.12.0` 与 Room 持久化扩展字段，支持设备扫描、VID/PID/SN 绑定与 Android 16 显式权限交互；支持 RFC IAC/NAWS/TTYPE Telnet 及可选 TLS（轻量警告横幅不阻塞接入）与 `/system/bin/sh -i` 沙盒 Shell；非 SSH2 会话自动收起/禁用 SFTP 与端口转发入口。
> 3. **平板大屏折叠双栏工作台 & TopAppBar RTT HUD**：基于 `WindowLayoutMetrics` (`>= 840.dp`) 实现可折叠 340dp 主机资产栏 + 终端工作区，并在 TopAppBar 嵌入严格遵守单行铁律的 `TerminalRttHudPill` 实时状态胶囊与诊断详情窗。

> **v0.1.3 专项安全加固、网络低延迟与全链路性能优化**：
> - **P0–P3 全链路安全审计整改**：锁屏提升为不可取消独立全屏 `Dialog` 并借助 `WindowInspector` 全应用窗口强制同步 `FLAG_SECURE`；SAF 抑锁窗口改用 `MonotonicClock` 30s 有界计时；主机编辑/全局设置生物识别开关强制鉴权；SFTP 路径遍历校验拦截 `..` 与控制字符；SOCKS5 阻断 IPv4/IPv6 通配符绑定并限流并发数；SQLCipher 原始密钥与 SSH 私钥口令消除多余中间 `String` 分配并即时物理擦除；Mosh 实装 64 位抗重放滑窗；高亮正则加装步数熔断防 ReDoS；修复 Bracketed Paste / OSC 0/2 控制序列与 Bidi 字符注入，后台协程定时清理 24h 过期临时导出缓存，仅保留私钥复制 `EXTRA_IS_SENSITIVE`。
> - **终端输入体验、网络交互延迟与全链路性能优化**：分离搜索主动跳转与后台输出重算并锚定匹配索引、打通搜索栏与终端双向 IME 焦点切换；默认 `EN` 模式切换为 Termux 同款 `TYPE_NULL` 并补全 Gboard 剪贴板粘贴分发；`ExtraKeysBar` 左侧键盘键合并 `EN / 中/EN` 长按切换；重构 `TerminalLine` 扁平原始数组存储、非阻塞 `tryLock` 视口采样、`getTailText(80)` 容灾精准截尾、256 色静态 LUT、`onDraw` 尾部空白裁剪、后台单线程异步正则高亮与双指捏合缩放延后重排，并将 `WindowInsets.ime` 与 `AndroidView` 回调隔离开来消除动画期整页重组；新增全局可配 `terminalMaxScrollbackLines`（2K/5K/10K/20K）与 `LazyColumn` 虚拟化全量编辑器；网络层启用 SSH 低延迟 Socket 工厂（`TCP_NODELAY`/`IPTOS_LOWDELAY`/64KB RCVBUF）、写操作合并队列、16KB Telnet 读缓冲，以及在前/后台保活脉冲中跳过活跃流量窗口内的同步 `sendKeepAlive` 探测；异步化 `AsciinemaRecorder` 写入与冷启动/列表页后台 IO 检查。

> **v0.1.4 全量依赖安全升级与 biometric-compose 1.4.0 迁移**：
> - 升级 `sqlcipher-android` `4.22.0`（SQLite 3.55.0、`sqlcipher_export()` 竞态与 `rekey` 错误处理修复）、`mwiede:jsch` `2.28.10`（包长限制、私钥 `0600`、算法强校验与 `known_hosts` 通配符修复）、Gradle `9.9.4`、AGP `9.5.3`、KSP `2.3.16`、Compose BOM `2026.12.00`、Hilt `2.61`、`core-ktx` `1.20.0`、`activity-compose` `1.13.1` 与 CI `actions/checkout@v7`（Kotlin 维持 `2.4.21`，因 Hilt `2.61` 内置 `kotlin-metadata-jvm` 最高支持 Kotlin `2.4.0` metadata）。
> - 升级 `androidx.biometric` / `biometric-compose` 至 `1.4.0`：在 `:core:designsystem` 封装轻量 `rememberBiometricAuthenticator()`（单次消费回调与防重入），全量替换 5 处业务调用点；移除 `BiometricPromptGateway` / `LocalBiometricPromptGateway` / `FragmentActivityBiometricGateway` 与 `androidx.fragment:fragment-ktx`，将 `MainActivity` 迁回 `ComponentActivity`。
> - **Room 3.x (`androidx.room3` `3.0.3`) 评估记录**：本次维持 Room `2.8.5` 不变。`:core:database` 当前全为 Java 源码（`room.generateKotlin=false`）且依赖 `SupportOpenHelperFactory` / `getOpenHelper()` / `androidx.room.withTransaction`，Room 3 需迁离 `SupportSQLite` 改用 `SQLCipherDriver` 并整体重写为 Kotlin + 协程、回归加密老库升级迁移，已排期为独立专项任务。

### Phase 5+ 远期展望
1. **Room 3.x (`androidx.room3`) 架构迁移专项**：评估将 `:core:database` 从 Java + `SupportOpenHelperFactory` 迁移至 Kotlin + `SQLCipherDriver` + Room 3 事务 API，配套老版本 SQLCipher 加密库覆盖升级真机回归测试。
2. **多终端分屏并排 (Split Panes) 与广播输入**：在折叠屏/平板右侧终端工作区内支持水平/垂直分屏，实时同屏比对多节点日志。
3. **硬件安全密钥 (FIDO2 / PIV / YubiKey NFC/USB) SSH 硬件签名扩展**：支持无需导出私钥的硬件安全令牌 SSH 认证与主机指纹签章。
4. **UI 与平台 API 现代化清理（Compose BOM `2026.12.00` / Material 3 `1.5.0` / `compileSdk 37.1` 弃用迁移）**：
   以下编译期软弃用告警（`w:`）在 `v0.1.0` 阶段暂保持稳定不改动，待后续版本集中迁移并完成真机交互回归测试：
   - **`TextFieldState` / `OutputTransformation` / `OutlinedSecureTextField` 迁移**（替换旧 `String`/`TextFieldValue` 重载与 `VisualTransformation`/`PasswordVisualTransformation`）：
     - `:feature:hosts`：`AddOrEditHostDialog.kt`（L807 密码框，需兼顾共享凭据只读联动）、`CredentialsManagementDialog.kt`（L1023、L1310，需兼顾 `BiometricPrompt` 解锁明文查看）、`HostMiscDialogs.kt`（L113、L135、L208、L361，主密码与确认框联动）、`HostListScreen.kt`（L131 清理未使用的 `PasswordVisualTransformation` 导入）；
     - `:feature:terminal`：`TerminalScreen.kt`（L1480 认证密码框、L1635 搜索框）、`TerminalBufferEditorDialog.kt`（L167、L185 `TransformedText`/`OffsetMapping` 搜索高亮，L505 查找框，L767 富文本主编辑器，需重点回归搜索着色与 `TextRange` 光标跳转）。
   - **Material 3 `1.5.0` `SliderState` 迁移**（替换 `Slider(value, onValueChange, ...)`，需妥善处理外部联动与防回环）：
     - `:feature:hosts`：`AddOrEditHostDialog.kt`（L1579、L1617、L1728 字号/列宽双向联动与保活间隔）、`BatchEditHostsDialog.kt`（L903、L935、L1026）、`GlobalSettingsDialog.kt`（L407、L481）；
     - `:feature:terminal`：`TerminalScreen.kt`（L1367、L1383、L1428）。
   - **Material 3 `1.5.0` `rememberBottomSheetState` 迁移**（替换 `rememberModalBottomSheetState(..., skipPartiallyExpanded = true)`）：
     - `:feature:terminal`：`BatchCommandBottomSheet.kt`（L100）、`ExtraKeysCustomizationSheet.kt`（L82）、`SessionOverviewSheet.kt`（L74）、`TerminalContextMenuSheet.kt`（L67）、`TerminalPortForwardSheet.kt`（L79）；另清理 `TerminalScreen.kt`（L74）对应导入。
   - **图标与输入法软弃用收敛**：
     - `:feature:terminal`：`SftpFileManagerDialog.kt`（L37、L582 将 `Icons.Filled.InsertDriveFile` 迁移至 `Icons.AutoMirrored.Filled.InsertDriveFile`）；
     - `:feature:terminal`：`BatchCommandBottomSheet.kt`（L554）与 `TerminalView.kt`（L1474）的 `InputMethodManager.SHOW_IMPLICIT` 统一收敛为 `0` 或纯 `WindowInsetsController.show(WindowInsets.Type.ime())`。
