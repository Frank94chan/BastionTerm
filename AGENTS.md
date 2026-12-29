# AGENTS.md - 开发流程 SOP 规范

> **核心原则**：**先澄清与设计再编码（Design Before Code）**；**提交即定型，构建即印鉴（Commit Before Build）**。默认需求不明确，必须经需求文档与详细设计审阅确认后再实现；仅在用户明确声明版本号变更时于 Clean Commit 后直接编译 Release APK，其余时候仅完成测试验证、全量导出与 Git 提交，严禁静默编译 APK 或将带 `(dirty)` 标识的安装包用于交付。

## 1. 研发前置门禁与双流模式

### 1.1 需求澄清与双文档门禁（默认不明确原则）
- **默认假设**：AI Agent 必须默认用户初始提出的需求描述存在细节缺失、边界未定或潜在冲突，严禁跳过需求分析直接修改业务代码。
- **标准前置流程**：
  1. **需求分析与澄清提问**：结合代码库现状充分分析模糊点、边界条件及与现有规范的冲突，主动向用户提问澄清。
  2. **需求文档确认**：在 `docs/requirements/YYYY-MM-DD-<topic>.md` 生成结构化需求文档，交由用户确认。
  3. **详细设计文档与矛盾审阅**：基于已确认的需求文档，在 `docs/design/YYYY-MM-DD-<topic>.md` 编写详细设计；设计过程中必须充分审阅需求内容中的矛盾、遗漏边界与不确定点并再次向用户提问澄清，待定稿确认后再开始编码。
  4. **编码门禁与豁免**：需求与设计双文档未定稿确认前严禁修改实现代码；仅当用户在对话中**明确指令跳过文档流程**时，方可豁免。
- **本地留存与隔离**：`docs/`（含 `docs/requirements/`、`docs/design/`）仅作为本地持久工程文档留存，由 `.gitignore` 整目录忽略（**不被 Git 追踪**），并在 `scripts/export_codebase_for_ai.ps1` 中排除出 `AI_CODEBASE_REVIEW_EXPORT.md`。

### 1.2 双流收尾模式
- **日常验证流（未声明版本号变更 —— 默认）**：完成实现、测试验证、清理临时文件、更新全量导出并 `git commit` 后即收尾结束，**跳过所有 APK 编译（`assembleDebug` / `assembleRelease`）与 `adb install`**。仅当用户在对话中显式点名要求手动编译 Debug 包调试时，才允许作为受控例外执行 `./gradlew assembleDebug`。
- **版本发布流（明确声明版本号变更）**：由 AI 按用户声明在导出与提交前同步更新 `version.properties`，完成测试、全量导出与 Clean Git Commit（保证 `GIT_DIRTY=false`）后，**直接执行 `./gradlew assembleRelease` 编译 Release APK（跳过 Debug APK）** 并输出产物路径，不自动执行 `adb install`。

## 2. 标准开发流程 (SOP)

0. **需求澄清与双文档定稿**：按第 1.1 节完成需求分析提问、需求文档确认及详细设计审阅定稿（用户显式豁免除外）。
1. **编码与本地检查**：
   - 涉及源码、资源或 Gradle/构建配置变更时，必须先通过单测与 Lint 检查，严禁带编译或测试错误提交：
     ```bash
     ./gradlew clean test --warning-mode all
     ./gradlew lintDebug --continue
     ```
   - 仅涉及纯流程文档、`.gitignore` 或导出脚本改动（无源码与构建配置变化）时，可跳过耗时 Gradle 全量测试与 Lint，执行对应脚本与规则校验（必要时可按需强跑）。
   - 若本次用户声明了版本号变更，在执行导出与提交前由 AI 按声明同步更新 `version.properties`。
2. **清理临时文件与更新导出**：
   - 删除所有 `*patch*.md`、过渡草稿等临时文件（根目录仅保留持久文档 `README.md`、`USER_MANUAL.md`、`THIRD_PARTY_NOTICES.md`、`Project_Development_Plan.md`、`AGENTS.md`、`AI_CODEBASE_REVIEW_EXPORT.md` 与 `LICENSE`；**本地 `docs/` 目录严禁当作临时文件清理**）。
   - 变更验证通过后，更新全量导出文件：
     ```powershell
     powershell -ExecutionPolicy Bypass -File scripts/export_codebase_for_ai.ps1
     ```
3. **Git 提交（构建前置步骤）**：核对工作区并提交，确保 `git status --porcelain` 输出为空（`docs/` 已被 `.gitignore` 忽略，不计入脏工作区）：
   ```bash
   git status --short && git add . && git commit -m "<type>(<scope>): <subject>"
   ```
4. **条件式编译打包（仅声明版本号变更时执行）**：
   - **未声明版本号变更**：到此流程结束，禁止自动编译任何 APK。
   - **已声明版本号变更**：构建时自动注入 `GIT_COMMIT`、`GIT_COMMIT_SHORT`、`GIT_DIRTY` 与 `BUILD_TIME`，在 Clean Commit 后**直接编译 Release APK（跳过 Debug APK）** 并输出产物路径：
     - Release：`./gradlew assembleRelease`（按 ABI 拆包加 `-PsplitAbi=true`；本地无签名配置仅验证时加 `-PallowUnsignedRelease=true`）
     - 产物位置：`app/build/outputs/apk/release/`
5. **可选手动安装与版本对齐验证**：仅按需手动安装 Release APK 进行真机核验（不自动触发）：
   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk && adb shell am start -n io.github.frank94chan.bastionterm/.MainActivity
   ```
   在 App 主页右上角菜单「关于软件与版本」核对版本号、Commit Hash 与构建时间。
6. **打标归档（发版）**：`git tag -a vX.Y.Z -m "<message>" && git push origin main --tags`

## 3. 版本号控制 (`version.properties`)

- **版本号手动、Build 号自动（当前配置）**：在 `version.properties` 中设置 `overrideVersionName` 手动管理 `versionName`（声明升版时更新），同时保持 `overrideVersionCode` 注释，由 `computeAppVersion()` 基于 `baseVersionCode` 与 Git 提交数/工作区状态自动递增 `versionCode`。
- **全自动递增**：注释掉 `overrideVersionName` 后，基于 `baseVersionName` 与 `baseCommit`，存在提交累积或未提交改动时，patch 位与 `versionCode` 均自动 `+1`。
- **全手动锁定**：同时通过 `version.properties`（`overrideVersionCode`）、环境变量（`APP_VERSION_NAME` / `APP_VERSION_CODE`）或 Gradle 参数（`-PversionName=x.y.z -PversionCode=n`）覆写。

## 4. Git 提交规范 (Conventional Commits)

- **格式**：`<type>(<scope>): <subject>`
- **type**：`feat` | `fix` | `ui` | `refactor` | `perf` | `docs` | `test` | `build` | `ci` | `chore`
- **scope**：`hosts` | `terminal` | `sftp` | `sync` | `security` | `core`

## 5. AI Agent 流程纪律

- **先问清再设计、双确认再编码**：默认用户需求不明确，必须严格执行「分析并提问澄清 -> 需求文档确认 -> 详细设计文档并审阅矛盾提问 -> 定稿后编码」流程（除非用户明确指示豁免）。
- **禁止静默编译 APK**：未声明版本号变更时，仅完成测试/验证、清理、更新 `AI_CODEBASE_REVIEW_EXPORT.md` 与 `git commit`，不得自动触发 APK 编译；仅当用户明确声明版本号变更时，在导出与 Clean Commit 后**直接编译 Release APK（跳过 Debug APK）** 并输出产物路径（仅在用户显式点名要求时才手动执行 `./gradlew assembleDebug`）。
- **标准闭环顺序**：完成修改并验证通过后，必须按「（若改版本号则先更新 `version.properties`）-> 测试/验证 -> 清理临时文件 -> 更新 `AI_CODEBASE_REVIEW_EXPORT.md` -> `git commit` ->（仅版本变更时）编译 Release APK」顺序执行或引导操作。
- 绝不在测试或 Lint 未通过的情况下提交或生成交付产物。

## 6. 多模块架构与安全红线

- `:core:model` 与 `:core:domain` 保持纯 Kotlin / JVM 边界，严禁引入 Android SDK 依赖或绕过 Repository/UseCase 直接访问 Room `AppDatabase`。
- SQLCipher 加密数据库与硬件 Keystore 主密钥异常时严禁静默降级明文或覆盖原库，必须挂起恢复引导流程，并在使用完敏感密码/私钥明文后立即物理擦除内存。

## 7. UI/UX 核心铁律

### 7.1 UI 防变形铁律
- 所有处于 `Surface`、`Box` 或微标（Badge/Chip/Tag/RTT HUD）容器内的文本，必须显式声明 `maxLines = 1` 与 `softWrap = false`（优先复用 `SingleLineBadge`）；同行左侧动态文本须配置 `Modifier.weight(1f, fill = false)` 与 `TextOverflow.Ellipsis`，杜绝中文换行撑破卡片或顶栏布局。

### 7.2 UX 防误触断开铁律
- 单会话关闭、活跃连接重连、全部批量关闭以及终端内返回退出应用均严禁静默执行，必须弹出显式二次确认弹窗；目标会话处于活跃连接状态时须以警示色彩明确提示正在运行的程序将被终止（可复用 `ActiveSessionConfirmDialog`）。
