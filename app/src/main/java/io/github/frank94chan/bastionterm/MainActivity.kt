package io.github.frank94chan.bastionterm

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.view.inspector.WindowInspector
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import io.github.frank94chan.bastionterm.core.designsystem.adaptive.rememberAppWidthSizeClass
import io.github.frank94chan.bastionterm.core.designsystem.adaptive.shouldEnableDualPane
import io.github.frank94chan.bastionterm.core.designsystem.adaptive.shouldLockPortraitOrientation
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalBiometricPromptGateway
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalIsAppLocked
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalSecureScreenProtection
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.domain.model.DatabaseSessionState
import io.github.frank94chan.bastionterm.core.model.AppVersion
import io.github.frank94chan.bastionterm.core.model.HostKeyVerificationRequest
import io.github.frank94chan.bastionterm.core.model.ThemeMode
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import io.github.frank94chan.bastionterm.display.DisplayRefreshRateController
import io.github.frank94chan.bastionterm.feature.hosts.ui.HostListScreen
import io.github.frank94chan.bastionterm.feature.terminal.ui.ExtraKeysCustomizationSheet
import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalScreen
import io.github.frank94chan.bastionterm.security.FragmentActivityBiometricGateway
import io.github.frank94chan.bastionterm.ui.lock.AppLockOverlay
import io.github.frank94chan.bastionterm.ui.lock.AppLockViewModel
import io.github.frank94chan.bastionterm.ui.theme.BastionTermTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val mainViewModel: MainViewModel by viewModels()
    private val appLockViewModel: AppLockViewModel by viewModels()
    private var refreshRateController: DisplayRefreshRateController? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mainViewModel.setIncomingUri(intent.data?.toString())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 绑定应用编译版本、Generated 构建时间与 Git 提交元数据
        AppVersion.init(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            buildTime = getString(R.string.app_build_time),
            gitCommit = BuildConfig.GIT_COMMIT,
            gitCommitShort = BuildConfig.GIT_COMMIT_SHORT,
            isDirty = BuildConfig.GIT_DIRTY
        )

        // 激活自适应高刷新率 (60Hz–185Hz ARR / VRR)
        DisplayRefreshRateController(this).also {
            refreshRateController = it
            it.register()
            it.applyPolicy(mainViewModel.settings.value.refreshRatePolicy)
        }
        applyDeviceOrientationPolicy(
            smallestScreenWidthDp = resources.configuration.smallestScreenWidthDp,
            lockPhonePortraitEnabled = mainViewModel.settings.value.lockPhonePortraitEnabled
        )

        if (savedInstanceState == null) {
            mainViewModel.setIncomingUri(intent?.data?.toString())
        }

        val sessionManager = mainViewModel.sessionManager

        setContent {
            val currentSettings by mainViewModel.settings.collectAsState()
            val configuration = LocalConfiguration.current
            val dbInitState by mainViewModel.databaseState.collectAsState()
            val activeHostKeyPrompt by mainViewModel.activeHostKeyPrompt.collectAsState()
            val activeSerialSelectionPrompt by mainViewModel.activeSerialSelectionPrompt.collectAsState()
            val incomingUriString by mainViewModel.incomingUri.collectAsState()
            val isInTerminalView by mainViewModel.isInTerminalView.collectAsState()
            val showGlobalExtraKeysCustomizationSheet by mainViewModel.showGlobalExtraKeysSheet.collectAsState()
            val appLockState by appLockViewModel.uiState.collectAsState()

            LaunchedEffect(currentSettings.refreshRatePolicy) {
                refreshRateController?.applyPolicy(currentSettings.refreshRatePolicy)
            }

            LaunchedEffect(configuration.smallestScreenWidthDp, currentSettings.lockPhonePortraitEnabled) {
                applyDeviceOrientationPolicy(
                    smallestScreenWidthDp = configuration.smallestScreenWidthDp,
                    lockPhonePortraitEnabled = currentSettings.lockPhonePortraitEnabled
                )
            }

            val biometricGateway = remember(this@MainActivity) {
                FragmentActivityBiometricGateway(this@MainActivity)
            }

            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (currentSettings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            // 响应式应用全局防录屏/防截屏安全策略 (FLAG_SECURE；锁屏状态下强制防截屏或跟随安全配置)
            val effectiveSecureScreen = currentSettings.secureScreenProtectionEnabled || appLockState.isLocked
            LaunchedEffect(effectiveSecureScreen) {
                applySecureScreenProtection(effectiveSecureScreen)
            }

            CompositionLocalProvider(
                LocalBiometricPromptGateway provides biometricGateway,
                LocalIsAppLocked provides appLockState.isLocked,
                LocalSecureScreenProtection provides effectiveSecureScreen
            ) {
                BastionTermTheme(
                    themeMode = currentSettings.themeMode,
                    dynamicColor = currentSettings.dynamicColorEnabled,
                    amoledDark = currentSettings.amoledDarkEnabled
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (val state = dbInitState) {
                                is DatabaseSessionState.Loading -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator()
                                            Text(
                                                text = "正在解锁硬件加密资产库...",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                is DatabaseSessionState.RecoveryRequired -> {
                                    DatabaseRecoveryScreen(
                                        errorMessage = state.message,
                                        isKeystoreError = state.isKeystoreError,
                                        onRetry = { mainViewModel.retryDatabaseUnlock() },
                                        onQuarantineAndReset = { resetMasterKey ->
                                            mainViewModel.quarantineAndResetDatabase(resetMasterKey)
                                        }
                                    )
                                }

                                is DatabaseSessionState.Ready -> {
                                    LaunchedEffect(state) {
                                        mainViewModel.restoreColdSnapshotsIfNeeded()
                                    }

                                    val widthSizeClass = rememberAppWidthSizeClass()
                                    val isDualPaneMode = shouldEnableDualPane(
                                        widthSizeClass = widthSizeClass,
                                        smallestScreenWidthDp = configuration.smallestScreenWidthDp,
                                        tabletDualPaneEnabled = currentSettings.tabletDualPaneEnabled
                                    )
                                    var isSidebarExpanded by remember { mutableStateOf(true) }

                                    val liveSessions = sessionManager.getLiveSessions()
                                    val liveSessionsCount = liveSessions.size
                                    val liveSessionSummary = (sessionManager.activeSession?.takeIf { it.isLiveConnection }
                                        ?: liveSessions.firstOrNull())?.let {
                                        "${it.displayTitle} (${it.displaySubtitle})"
                                    }
                                    val handleConfirmExitAction: (Boolean) -> Unit = { keepInBackground ->
                                        if (keepInBackground) {
                                            moveTaskToBack(true)
                                        } else {
                                            mainViewModel.closeAllSessionsAndStopService()
                                            finishAffinity()
                                        }
                                    }

                                    // 紧凑单栏模式下且处于终端视图、未锁屏时，系统返回键返回到主机列表 (保持活跃会话后台运行，自动关闭 Error 会话)
                                    BackHandler(enabled = !isDualPaneMode && isInTerminalView && !appLockState.isLocked) {
                                        mainViewModel.returnFromTerminalToHostList()
                                    }

                                    if (isDualPaneMode) {
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            AnimatedVisibility(visible = isSidebarExpanded || sessionManager.sessions.isEmpty()) {
                                                Row(modifier = Modifier.width(340.dp).fillMaxHeight()) {
                                                    HostListScreen(
                                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                                        activeSessionsCount = liveSessionsCount,
                                                        activeSessionSummary = liveSessionSummary,
                                                        isHostInActiveSession = { hostId ->
                                                            sessionManager.isHostInLiveSession(hostId)
                                                        },
                                                        onReturnToTerminal = null,
                                                        onConfirmExitAction = handleConfirmExitAction,
                                                        onConnectReady = { ready ->
                                                            mainViewModel.connectResolved(ready)
                                                        },
                                                        onConnectBatchReady = { resolutions ->
                                                            mainViewModel.connectResolvedBatch(resolutions)
                                                        },
                                                        initialImportUri = if (!appLockState.isLocked) incomingUriString else null,
                                                        onOpenExtraKeysCustomization = {
                                                            mainViewModel.setShowGlobalExtraKeysSheet(true)
                                                        }
                                                    )
                                                    VerticalDivider(
                                                        color = MaterialTheme.colorScheme.outlineVariant,
                                                        thickness = 0.5.dp
                                                    )
                                                }
                                            }

                                            if (sessionManager.sessions.isNotEmpty()) {
                                                TerminalScreen(
                                                    onBack = {
                                                        sessionManager.closeActiveSessionIfError()
                                                        isSidebarExpanded = true
                                                    },
                                                    onAddNewSession = { isSidebarExpanded = true },
                                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                                    isDualPaneMode = true,
                                                    isSidebarExpanded = isSidebarExpanded,
                                                    onToggleSidebar = { isSidebarExpanded = !isSidebarExpanded }
                                                )
                                            } else {
                                                DualPaneEmptyWorkspacePlaceholder(
                                                    onExpandSidebar = { isSidebarExpanded = true },
                                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                                )
                                            }
                                        }
                                    } else if (isInTerminalView && sessionManager.sessions.isNotEmpty()) {
                                        TerminalScreen(
                                            onBack = { mainViewModel.returnFromTerminalToHostList() },
                                            onAddNewSession = { mainViewModel.returnFromTerminalToHostList() },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        HostListScreen(
                                            activeSessionsCount = liveSessionsCount,
                                            activeSessionSummary = liveSessionSummary,
                                            isHostInActiveSession = { hostId ->
                                                sessionManager.isHostInLiveSession(hostId)
                                            },
                                            onReturnToTerminal = {
                                                mainViewModel.setInTerminalView(true)
                                            },
                                            onConfirmExitAction = handleConfirmExitAction,
                                            onConnectReady = { ready ->
                                                mainViewModel.connectResolved(ready)
                                            },
                                            onConnectBatchReady = { resolutions ->
                                                mainViewModel.connectResolvedBatch(resolutions)
                                            },
                                            initialImportUri = if (!appLockState.isLocked) incomingUriString else null,
                                            onOpenExtraKeysCustomization = {
                                                mainViewModel.setShowGlobalExtraKeysSheet(true)
                                            }
                                        )
                                    }

                                    if (showGlobalExtraKeysCustomizationSheet) {
                                        ExtraKeysCustomizationSheet(
                                            initialRow1 = currentSettings.extraKeysRow1,
                                            initialRow2 = currentSettings.extraKeysRow2,
                                            onSave = { newRow1, newRow2 ->
                                                mainViewModel.saveExtraKeys(newRow1, newRow2)
                                            },
                                            onDismiss = { mainViewModel.setShowGlobalExtraKeysSheet(false) }
                                        )
                                    }
                                }
                            }

                            // 交互式 SSH 服务器 HostKey 指纹校验 & 串口 USB OTG 设备选择弹窗（未被锁屏遮挡时交互）
                            if (!appLockState.isLocked) {
                                activeHostKeyPrompt?.let { prompt ->
                                    HostKeyVerificationDialog(
                                        request = prompt.request,
                                        onTrust = { mainViewModel.respondToHostKeyPrompt(true) },
                                        onReject = { mainViewModel.respondToHostKeyPrompt(false) },
                                        onCopyFingerprint = { fp ->
                                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("SSH HostKey Fingerprint", fp))
                                            Toast.makeText(this@MainActivity, "已复制主机公钥指纹", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }

                                activeSerialSelectionPrompt?.let { prompt ->
                                    SerialDevicePickerDialog(
                                        devices = prompt.devices,
                                        onSelect = { device -> mainViewModel.respondToSerialSelection(device) },
                                        onDismiss = { mainViewModel.respondToSerialSelection(null) }
                                    )
                                }
                            }

                            // 全屏隐私应用锁覆盖层（独立全屏 Dialog 窗口置顶，阻断任何已打开 Dialog/Sheet 透视，并强制锁定 FLAG_SECURE）
                            if (appLockState.isLocked) {
                                Dialog(
                                    onDismissRequest = {},
                                    properties = DialogProperties(
                                        usePlatformDefaultWidth = false,
                                        decorFitsSystemWindows = false,
                                        dismissOnBackPress = false,
                                        dismissOnClickOutside = false
                                    )
                                ) {
                                    ApplySecureDialogWindowPolicy(forceSecure = true)
                                    BackHandler(enabled = true) {
                                        moveTaskToBack(true)
                                    }
                                    AppLockOverlay(
                                        uiState = appLockState,
                                        onRefreshAvailability = { appLockViewModel.refreshAvailability() },
                                        onAuthSucceeded = { appLockViewModel.onAuthenticationSucceeded() },
                                        onAuthError = { err -> appLockViewModel.onAuthenticationError(err) },
                                        onDisableLockWhenHardwareRemoved = {
                                            appLockViewModel.disableLockWhenHardwareRemoved()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshRateController?.applyPolicy(mainViewModel.settings.value.refreshRatePolicy)
        appLockViewModel.refreshAvailability()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshRateController?.applyPolicy(mainViewModel.settings.value.refreshRatePolicy)
        }
        val shouldSecure = mainViewModel.settings.value.secureScreenProtectionEnabled ||
            appLockViewModel.uiState.value.isLocked
        syncSecureFlagAcrossAppWindows(shouldSecure)
    }

    override fun onDestroy() {
        refreshRateController?.unregister()
        refreshRateController = null
        super.onDestroy()
    }

    /**
     * 普通直板手机与折叠屏外屏 (`smallestScreenWidthDp < 600dp`) 按全局开关强制竖屏锁定；
     * 平板及折叠屏展开大屏 (`>= 600dp`) 始终放开随系统自动旋转。
     */
    private fun applyDeviceOrientationPolicy(
        smallestScreenWidthDp: Int,
        lockPhonePortraitEnabled: Boolean
    ) {
        try {
            val target = if (
                shouldLockPortraitOrientation(
                    smallestScreenWidthDp = smallestScreenWidthDp,
                    lockPhonePortraitEnabled = lockPhonePortraitEnabled
                )
            ) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (requestedOrientation != target) {
                requestedOrientation = target
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    /**
     * 动态应用/清除窗口安全标志 (FLAG_SECURE)，并同步至同进程所有 Dialog/ModalBottomSheet 子窗口
     */
    private fun applySecureScreenProtection(enabled: Boolean) {
        try {
            if (enabled) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            syncSecureFlagAcrossAppWindows(enabled)
        } catch (e: Throwable) {
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun syncSecureFlagAcrossAppWindows(enabled: Boolean) {
        runCatching {
            val wm = windowManager ?: return
            for (rootView in WindowInspector.getGlobalWindowViews()) {
                val lp = rootView.layoutParams as? WindowManager.LayoutParams ?: continue
                val hasFlag = (lp.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
                if (hasFlag != enabled && rootView.isAttachedToWindow) {
                    val updated = WindowManager.LayoutParams().apply {
                        copyFrom(lp)
                        flags = if (enabled) {
                            lp.flags or WindowManager.LayoutParams.FLAG_SECURE
                        } else {
                            lp.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
                        }
                    }
                    wm.updateViewLayout(rootView, updated)
                }
            }
        }
    }
}

@Composable
private fun DatabaseRecoveryScreen(
    errorMessage: String,
    isKeystoreError: Boolean,
    onRetry: () -> Unit,
    onQuarantineAndReset: (resetMasterKey: Boolean) -> Unit
) {
    var showConfirmResetDialog by remember { mutableStateOf(false) }
    var alsoResetKeystoreKey by remember(isKeystoreError) { mutableStateOf(isKeystoreError) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isKeystoreError) Icons.Default.Lock else Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (isKeystoreError) "硬件密钥库解锁异常" else "加密数据库解锁失败",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = "为防止加密数据损坏或静默丢库，系统已暂停启动并保护原始数据库现场。您可以重试解锁，或在必要时将其隔离后从 .btvault 加密备份重新导入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("重试解锁", maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = { showConfirmResetDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("隔离并重建空库", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    if (showConfirmResetDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmResetDialog = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("确认隔离原库并新建空库？", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "系统将把原加密库重命名备份为 .corrupted.<时间戳>（保留文件现场），然后为您打开全新空数据库，方便进入主界面后导入 .btvault 备份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("同时重置硬件加密主密钥", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("当硬件 Keystore 失效时必须开启此项", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = alsoResetKeystoreKey,
                            onCheckedChange = { alsoResetKeystoreKey = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmResetDialog = false
                        onQuarantineAndReset(alsoResetKeystoreKey)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("确认重建", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmResetDialog = false }) {
                    Text("取消", maxLines = 1, softWrap = false)
                }
            }
        )
    }
}

@Composable
private fun HostKeyVerificationDialog(
    request: HostKeyVerificationRequest,
    onTrust: () -> Unit,
    onReject: () -> Unit,
    onCopyFingerprint: (String) -> Unit
) {
    val isChanged = request.isKeyChanged
    AlertDialog(
        onDismissRequest = onReject,
        icon = {
            Icon(
                imageVector = if (isChanged) Icons.Default.Warning else Icons.Default.Lock,
                contentDescription = null,
                tint = if (isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isChanged) "🚨 服务器公钥指纹已变更" else "确认 SSH 服务器公钥指纹",
                fontWeight = FontWeight.Bold,
                color = if (isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isChanged) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${request.hostname}:${request.port} (${request.keyType})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = if (isChanged) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                        )
                        if (isChanged) {
                            Text(
                                text = "本地 known_hosts 记录的指纹与当前远端返回不一致，存在中间人攻击 (MITM) 风险，已强制阻断直接建立连接！\n若确系重装系统导致的合法更换，请先前往「凭据与指纹管理 -> 主机指纹」删除旧记录后重连。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else {
                            Text(
                                text = "首次连接该主机 (TOFU 首次信任)。请核对以下服务器指纹确认无误后加入 known_hosts：",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isChanged && !request.existingFingerprint.isNullOrBlank()) {
                    Text(
                        text = "已保存的信任指纹 (known_hosts)：",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = request.existingFingerprint ?: "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = LocalSshColors.current.success,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Text(
                    text = "远端当前 SHA-256 指纹 (点击可复制)：",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    onClick = { onCopyFingerprint(request.sha256Fingerprint) },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = request.sha256Fingerprint,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = if (isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }

                if (request.md5Fingerprint.isNotBlank()) {
                    Text(
                        text = "MD5 校验值：${request.md5Fingerprint}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (isChanged) {
                Button(
                    onClick = onReject,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("安全阻断并断开", maxLines = 1, softWrap = false)
                }
            } else {
                Button(onClick = onTrust) {
                    Text("信任并继续连接", maxLines = 1, softWrap = false)
                }
            }
        },
        dismissButton = {
            if (!isChanged) {
                TextButton(onClick = onReject) {
                    Text("拒绝连接", maxLines = 1, softWrap = false)
                }
            }
        }
    )
}

@Composable
private fun DualPaneEmptyWorkspacePlaceholder(
    onExpandSidebar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(18.dp)
                        .size(36.dp)
                )
            }
            Text(
                text = "大屏双栏终端工作台",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "请在左侧资产列表中点击任意主机 (SSH / Mosh / Telnet / USB 串口 / 本地 Shell) 立即建立并发会话。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onExpandSidebar) {
                Text("查看左侧主机列表", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SerialDevicePickerDialog(
    devices: List<UsbSerialDeviceDescriptor>,
    onSelect: (UsbSerialDeviceDescriptor) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Default.Usb,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "选择 USB OTG 串口设备",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "检测到以下 USB 串口适配器，请选择本次需要打开的端口：",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                devices.forEach { dev ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(dev) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = dev.productName?.takeIf { it.isNotBlank() } ?: dev.label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SingleLineBadge(
                                    text = dev.driverName,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = "VID=${"%04X".format(dev.vendorId)} PID=${"%04X".format(dev.productId)} Port=${dev.portIndex}" +
                                    (dev.serialNumber?.let { " · SN=$it" } ?: ""),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}
