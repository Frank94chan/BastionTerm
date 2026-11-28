# AGENTS.md - 开发流程 SOP 规范

> **核心原则**：**Commit Before Build（提交即定型，构建即印鉴）**。所有交付产物必须可精确追溯至干净的 Git Commit，严禁将带 `(dirty)` 标识的安装包用于提测或发布。

## 1. 双轨构建模式

- **日常速调 (Dev Loop)**：允许带未提交修改编译，产物显示 `xxxxxxx (dirty)` 且 `versionCode` 自动 `+1`（未启用 `overrideVersionName` 时 patch 位同步 `+0.0.1`）。
- **提测/发版 (Release Loop)**：**必须先 Clean Commit**，保证 `GIT_DIRTY=false` 与纯净 Commit Hash。

## 2. 标准开发流程 (SOP)

1. **编码与本地检查**：完成改动后，必须先通过单测与 Lint 检查，严禁带编译或测试错误提交：
   ```bash
   ./gradlew clean test --warning-mode all
   ./gradlew lintDebug --continue
   ```
2. **清理临时文件与更新导出**：
   - 删除所有 `*patch*.md`、过渡草稿等临时文件（根目录仅保留持久文档 `README.md`、`USER_MANUAL.md`、`THIRD_PARTY_NOTICES.md`、`Project_Development_Plan.md`、`AGENTS.md`、`AI_CODEBASE_REVIEW_EXPORT.md` 与 `LICENSE`）。
   - 代码或配置变更验证通过后，更新全量导出文件：
     ```powershell
     powershell -ExecutionPolicy Bypass -File scripts/export_codebase_for_ai.ps1
     ```
3. **Git 提交（构建前置步骤）**：核对工作区并提交，确保 `git status --porcelain` 输出为空：
   ```bash
   git status --short && git add . && git commit -m "<type>(<scope>): <subject>"
   ```
4. **编译打包（自动注入版本元数据）**：构建时自动注入 `GIT_COMMIT`、`GIT_COMMIT_SHORT`、`GIT_DIRTY` 与 `BUILD_TIME`：
   - Debug：`./gradlew assembleDebug`（跳过单测可加 `-x test`）
   - Release：`./gradlew assembleRelease`（按 ABI 拆包加 `-PsplitAbi=true`；本地未签名验证加 `-PallowUnsignedRelease=true`）
5. **安装与版本对齐验证**：
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk && adb shell am start -n io.github.frank94chan.bastionterm/.MainActivity
   ```
   在 App 主页右上角菜单「关于软件与版本」核对 Commit Hash 与构建时间。
6. **打标归档（发版）**：`git tag -a vX.Y.Z -m "<message>" && git push origin main --tags`

## 3. 版本号控制 (`version.properties`)

- **版本号手动、Build 号自动（当前配置）**：在 `version.properties` 中设置 `overrideVersionName` 手动管理 `versionName`（发版时手动更新），同时保持 `overrideVersionCode` 注释，由 `computeAppVersion()` 基于 `baseVersionCode` 与 Git 提交数/工作区状态自动递增 `versionCode`。
- **全自动递增**：注释掉 `overrideVersionName` 后，基于 `baseVersionName` 与 `baseCommit`，存在提交累积或未提交改动时，patch 位与 `versionCode` 均自动 `+1`。
- **全手动锁定**：同时通过 `version.properties`（`overrideVersionCode`）、环境变量（`APP_VERSION_NAME` / `APP_VERSION_CODE`）或 Gradle 参数（`-PversionName=x.y.z -PversionCode=n`）覆写。

## 4. Git 提交规范 (Conventional Commits)

- **格式**：`<type>(<scope>): <subject>`
- **type**：`feat` | `fix` | `ui` | `refactor` | `perf` | `docs` | `test` | `build` | `ci` | `chore`
- **scope**：`hosts` | `terminal` | `sftp` | `sync` | `security` | `core`

## 5. AI Agent 流程纪律

- 完成修改并验证通过后，必须按「清理临时文件 -> 更新 `AI_CODEBASE_REVIEW_EXPORT.md` -> `git commit` -> 构建打包」顺序执行或引导操作。
- 绝不在测试未通过的情况下生成版本或交付产物。

## 6. 多模块架构与安全红线

- `:core:model` 与 `:core:domain` 保持纯 Kotlin / JVM 边界，严禁引入 Android SDK 依赖或绕过 Repository/UseCase 直接访问 Room `AppDatabase`。
- SQLCipher 加密数据库与硬件 Keystore 主密钥异常时严禁静默降级明文或覆盖原库，必须挂起恢复引导流程，并在使用完敏感密码/私钥明文后立即物理擦除内存。

## 7. UI/UX 核心铁律

### 7.1 UI 防变形铁律
- 所有处于 `Surface`、`Box` 或微标（Badge/Chip/Tag/RTT HUD）容器内的文本，必须显式声明 `maxLines = 1` 与 `softWrap = false`（优先复用 `SingleLineBadge`）；同行左侧动态文本须配置 `Modifier.weight(1f, fill = false)` 与 `TextOverflow.Ellipsis`，杜绝中文换行撑破卡片或顶栏布局。

### 7.2 UX 防误触断开铁律
- 单会话关闭、活跃连接重连、全部批量关闭以及终端内返回退出应用均严禁静默执行，必须弹出显式二次确认弹窗；目标会话处于活跃连接状态时须以警示色彩明确提示正在运行的程序将被终止（可复用 `ActiveSessionConfirmDialog`）。
