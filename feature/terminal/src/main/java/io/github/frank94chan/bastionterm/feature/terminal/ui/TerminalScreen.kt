package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.frank94chan.bastionterm.core.model.AppVersion
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.network.ssh.KeepAliveAntiIdlePolicy
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.frank94chan.bastionterm.core.designsystem.components.TerminalRttHudPill
import io.github.frank94chan.bastionterm.core.designsystem.components.TerminalTelemetryDetailDialog
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.security.copySensitiveTextToClipboard
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorSchemes
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TerminalScreen(
    onBack: () -> Unit,
    onAddNewSession: () -> Unit,
    modifier: Modifier = Modifier,
    isDualPaneMode: Boolean = false,
    isSidebarExpanded: Boolean = true,
    onToggleSidebar: (() -> Unit)? = null,
    viewModel: TerminalScreenViewModel = hiltViewModel()
) {
    val sessionManager = viewModel.sessionManager
    val snippets by viewModel.snippets.collectAsState()
    val highlightRules by viewModel.highlightRules.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val dialogState by viewModel.dialogState.collectAsState()

    val activeSession = sessionManager.activeSession

    // 若无任何会话，自动返回主机列表
    if (activeSession == null) {
        LaunchedEffect(Unit) {
            onBack()
        }
        return
    }

    var isSelectionActive by remember { mutableStateOf(false) }
    var selectedText by remember { mutableStateOf("") }
    var selectionStartPt by remember { mutableStateOf(android.graphics.PointF(0f, 0f)) }
    var terminalViewRef by remember { mutableStateOf<TerminalView?>(null) }
    val currentActiveSession by rememberUpdatedState(activeSession)
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemClipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager

    // 终端搜索状态
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isCaseSensitive by remember { mutableStateOf(false) }
    var isRegex by remember { mutableStateOf(false) }
    var searchMatches by remember { mutableStateOf<List<TerminalView.TerminalSearchMatch>>(emptyList()) }
    var currentMatchIndex by remember { mutableIntStateOf(-1) }
    var searchDebounceTrigger by remember { mutableLongStateOf(0L) }
    val searchRefreshQueued = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var forceAsciiInput by rememberSaveable { mutableStateOf(true) }

    val bellToneGenerator = remember {
        runCatching {
            android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 45)
        }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { bellToneGenerator?.release() }
        }
    }

    fun scheduleSearchRefresh(targetView: TerminalView) {
        if (isSearchActive && searchQuery.isNotEmpty() && searchRefreshQueued.compareAndSet(false, true)) {
            targetView.post {
                searchRefreshQueued.set(false)
                searchDebounceTrigger = System.currentTimeMillis()
            }
        }
    }

    suspend fun performSearch(
        query: String,
        caseSensitive: Boolean,
        isRegexMode: Boolean,
        scrollToMatch: Boolean
    ) {
        if (!isSearchActive || query.isEmpty()) {
            searchMatches = emptyList()
            currentMatchIndex = -1
            terminalViewRef?.searchMatches = emptyList()
            terminalViewRef?.currentSearchMatchIndex = -1
            return
        }
        val previousMatch = searchMatches.getOrNull(currentMatchIndex)
        val previousIndex = currentMatchIndex
        val bufferSnapshotTarget = activeSession.buffer
        val matches = withContext(Dispatchers.Default) {
            performTerminalSearch(bufferSnapshotTarget, query, caseSensitive, isRegexMode)
        }
        if (!isSearchActive || searchQuery != query) return
        searchMatches = matches
        terminalViewRef?.searchMatches = matches
        if (matches.isNotEmpty()) {
            val newIdx = TerminalSearchAnchor.resolveMatchIndex(
                newMatches = matches,
                previousMatch = previousMatch,
                previousIndex = previousIndex,
                preservePosition = !scrollToMatch
            )
            currentMatchIndex = newIdx
            terminalViewRef?.currentSearchMatchIndex = newIdx
            if (scrollToMatch && newIdx in matches.indices) {
                terminalViewRef?.scrollToLine(matches[newIdx].lineIndex)
            }
        } else {
            currentMatchIndex = -1
            terminalViewRef?.currentSearchMatchIndex = -1
        }
    }

    fun jumpToCurrentMatch() {
        if (currentMatchIndex in searchMatches.indices) {
            terminalViewRef?.scrollToLine(searchMatches[currentMatchIndex].lineIndex)
        }
    }

    fun goToNextMatch() {
        if (searchMatches.isEmpty()) return
        val nextIdx = (currentMatchIndex + 1) % searchMatches.size
        currentMatchIndex = nextIdx
        terminalViewRef?.currentSearchMatchIndex = nextIdx
        terminalViewRef?.scrollToLine(searchMatches[nextIdx].lineIndex)
    }

    fun goToPrevMatch() {
        if (searchMatches.isEmpty()) return
        val prevIdx = if (currentMatchIndex - 1 < 0) searchMatches.size - 1 else currentMatchIndex - 1
        currentMatchIndex = prevIdx
        terminalViewRef?.currentSearchMatchIndex = prevIdx
        terminalViewRef?.scrollToLine(searchMatches[prevIdx].lineIndex)
    }

    fun retryActiveSession(useReconnect: Boolean) {
        val errorState = activeSession.connectionState as? SshConnectionState.Error
        if (KeepAliveAntiIdlePolicy.shouldPromptCredentialsOnRetry(
                protocol = activeSession.host.protocol,
                authType = activeSession.identity.authType,
                failure = errorState?.throwable
            )
        ) {
            viewModel.updateDialogs { it.copy(showPasswordPromptDialog = true) }
            return
        }
        if (useReconnect) {
            sessionManager.reconnectSession(activeSession.id)
        } else {
            sessionManager.connectSession(activeSession) {
                terminalViewRef?.postInvalidate()
            }
        }
    }

    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeInsets = WindowInsets.ime
    val isImeVisibleFlag = WindowInsets.isImeVisible
    val isKeyboardVisible by remember(imeInsets, density, isImeVisibleFlag) {
        derivedStateOf { isImeVisibleFlag || imeInsets.getBottom(density) > 0 }
    }

    fun focusSearchInput() {
        terminalViewRef?.clearFocus()
        runCatching { searchFocusRequester.requestFocus() }
        keyboardController?.show()
    }

    fun closeSearchBar() {
        isSearchActive = false
        searchQuery = ""
        searchMatches = emptyList()
        currentMatchIndex = -1
        terminalViewRef?.searchMatches = emptyList()
        terminalViewRef?.currentSearchMatchIndex = -1
        focusManager.clearFocus()
        terminalViewRef?.requestFocus()
    }

    // 主动搜索导航（修改关键词、正则/大小写选项、开关搜索或切换标签页）才移动视口
    LaunchedEffect(searchQuery, isCaseSensitive, isRegex, isSearchActive, activeSession.id) {
        if (isSearchActive && searchQuery.isNotEmpty()) {
            kotlinx.coroutines.delay(180)
        }
        performSearch(
            query = searchQuery,
            caseSensitive = isCaseSensitive,
            isRegexMode = isRegex,
            scrollToMatch = isSearchActive && searchQuery.isNotEmpty()
        )
    }

    // 远端新输出仅静默重算高亮与总数，绝不抢夺用户当前视口滚动位置
    LaunchedEffect(searchDebounceTrigger) {
        if (searchDebounceTrigger != 0L && isSearchActive && searchQuery.isNotEmpty()) {
            kotlinx.coroutines.delay(250)
            performSearch(
                query = searchQuery,
                caseSensitive = isCaseSensitive,
                isRegexMode = isRegex,
                scrollToMatch = false
            )
        }
    }

    // 打开搜索栏时自动释放终端焦点并唤起搜索框输入法
    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            terminalViewRef?.clearFocus()
            kotlinx.coroutines.yield()
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    fun requestKeyboard() {
        focusManager.clearFocus()
        terminalViewRef?.showSoftKeyboard()
        keyboardController?.show()
    }

    fun toggleKeyboard() {
        if (isKeyboardVisible) {
            terminalViewRef?.hideSoftKeyboard()
            keyboardController?.hide()
        } else {
            focusManager.clearFocus()
            terminalViewRef?.showSoftKeyboard()
            keyboardController?.show()
        }
    }

    // 当连接建立成功时自动弹出键盘
    LaunchedEffect(activeSession.connectionState) {
        if (activeSession.connectionState is SshConnectionState.Connected && !isSearchActive) {
            requestKeyboard()
        }
    }

    val effectiveHighlightRules = remember(activeSession.host.highlightGroupName, highlightRules) {
        val group = activeSession.host.highlightGroupName?.trim()
        if (group.isNullOrBlank() || group == "全部" || group == "默认 / 全部高亮规则") {
            highlightRules
        } else {
            val filtered = highlightRules.filter { it.groupName.trim().equals(group, ignoreCase = true) }
            if (filtered.isNotEmpty()) filtered else highlightRules
        }
    }

    // 当切换活动 Tab 或底层 SshSession 建立时，刷新终端 View 绑定的 Session 与 Buffer 并挂载实时输出重绘监听
    val effectiveColorScheme = remember(activeSession.host.colorSchemeName, appSettings.defaultColorScheme) {
        activeSession.host.colorSchemeName.ifBlank {
            appSettings.defaultColorScheme
        }
    }

    DisposableEffect(activeSession.id) {
        val boundSession = activeSession
        boundSession.hasUnreadOutput = false
        boundSession.hasPendingBell = false
        onDispose {
            boundSession.onOutputReceived = null
            boundSession.parser.onBell = {
                if (sessionManager.activeSessionId != boundSession.id) {
                    boundSession.hasPendingBell = true
                }
            }
        }
    }

    LaunchedEffect(activeSession.id, activeSession.transport, effectiveHighlightRules, appSettings, effectiveColorScheme) {
        val boundSession = activeSession
        boundSession.parser.onBell = {
            if (currentActiveSession.id == boundSession.id) {
                if (appSettings.audibleBellEnabled) {
                    runCatching {
                        bellToneGenerator?.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 80)
                    }
                }
                if (appSettings.hapticFeedbackEnabled) {
                    terminalViewRef?.post {
                        terminalViewRef?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            } else {
                boundSession.hasPendingBell = true
            }
        }
        boundSession.onOutputReceived = {
            if (currentActiveSession.id == boundSession.id) {
                terminalViewRef?.let { tv ->
                    tv.requestTerminalRedraw()
                    scheduleSearchRefresh(tv)
                }
            }
        }
        terminalViewRef?.apply {
            buffer = activeSession.buffer
            transport = activeSession.transport
            predictedEchoOverlay = activeSession.moshPredictedEcho
            colorSchemeName = effectiveColorScheme
            customFontName = activeSession.host.customFont
            fontSizeSp = activeSession.fontSizeSp
            sizingMode = activeSession.sizingMode
            targetFixedColumns = activeSession.targetColumns
            backspaceMode = activeSession.backspaceMode
            cursorBlinkingEnabled = appSettings.cursorBlinkingEnabled
            terminalHapticFeedbackEnabled = appSettings.hapticFeedbackEnabled
            refreshRatePolicy = appSettings.refreshRatePolicy
            targetPeakRefreshRateHz = AppVersion.runtimeMaxRefreshRateHz
            this.forceAsciiInput = forceAsciiInput
            this.isCtrlActiveProvider = { ctrlActive }
            this.isAltActiveProvider = { altActive }
            this.onModifiersConsumed = {
                ctrlActive = false
                altActive = false
            }
            this.highlightRules = effectiveHighlightRules
            if (isSearchActive) {
                this.searchMatches = searchMatches
                this.currentSearchMatchIndex = currentMatchIndex
            }
            postInvalidateOnAnimation()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(), // 键盘弹出时平滑上移
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = activeSession.customLabel ?: activeSession.host.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (appSettings.showRttHudEnabled) {
                                TerminalRttHudPill(
                                    telemetry = activeSession.telemetry,
                                    isConnected = activeSession.connectionState is SshConnectionState.Connected,
                                    isConnecting = activeSession.connectionState is SshConnectionState.Connecting,
                                    onClick = {
                                        viewModel.updateDialogs { it.copy(showTelemetryDialog = true) }
                                    }
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (isDualPaneMode && onToggleSidebar != null) {
                            IconButton(onClick = onToggleSidebar) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = if (isSidebarExpanded) "收起主机边栏" else "展开主机边栏"
                                )
                            }
                        } else {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "返回主机列表"
                                )
                            }
                        }
                    },
                    actions = {
                        val isDisconnectedOrError = activeSession.connectionState is SshConnectionState.Disconnected ||
                            activeSession.connectionState is SshConnectionState.Error

                        // 1. 搜索终端内容
                        IconButton(onClick = {
                            if (isSearchActive) {
                                closeSearchBar()
                            } else {
                                isSearchActive = true
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = if (isSearchActive) "关闭查找栏" else "查找终端内容",
                                tint = if (isSearchActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // 2. 重新连接按钮（活跃连接点击提示二次确认，断开/异常时高亮提示）
                        IconButton(onClick = {
                            if (activeSession.connectionState is SshConnectionState.Connected ||
                                activeSession.connectionState is SshConnectionState.Connecting
                            ) {
                                viewModel.updateDialogs { it.copy(sessionToConfirmReconnect = activeSession) }
                            } else {
                                retryActiveSession(useReconnect = true)
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "重新连接",
                                tint = if (isDisconnectedOrError) LocalSshColors.current.warning else MaterialTheme.colorScheme.primary
                            )
                        }

                        // 3. 快捷操作面板（直达 SFTP / 端口转发 / 显示设置 / 复制粘贴等）
                        IconButton(onClick = {
                            viewModel.updateDialogs { it.copy(showContextMenuSheet = true) }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Widgets,
                                contentDescription = "快捷操作面板",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )

                // 搜索栏展开视图
                if (isSearchActive) {
                    TerminalSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        matchCount = searchMatches.size,
                        currentIndex = currentMatchIndex,
                        isCaseSensitive = isCaseSensitive,
                        onToggleCaseSensitive = { isCaseSensitive = !isCaseSensitive },
                        isRegex = isRegex,
                        onToggleRegex = { isRegex = !isRegex },
                        onJumpToCurrent = { jumpToCurrentMatch() },
                        onNext = { goToNextMatch() },
                        onPrev = { goToPrevMatch() },
                        onClose = { closeSearchBar() },
                        searchFocusRequester = searchFocusRequester,
                        onFocusSearchInput = { focusSearchInput() },
                        onSearchFieldFocused = { terminalViewRef?.clearFocus() }
                    )
                }

                // 多会话 Tab 标签页栏
                TerminalTabBar(
                    sessions = sessionManager.sessions,
                    activeSessionId = sessionManager.activeSessionId,
                    onSelectTab = { id -> sessionManager.switchTo(id) },
                    onCloseTab = { id ->
                        val target = sessionManager.sessions.find { it.id == id }
                        if (target != null) {
                            viewModel.updateDialogs { it.copy(sessionToConfirmClose = target) }
                        }
                    },
                    onAddNewTab = onAddNewSession,
                    onOpenOverview = { viewModel.updateDialogs { it.copy(showOverviewSheet = true) } }
                )
            }
        },
        bottomBar = {
            ExtraKeysBar(
                onSendKey = { key ->
                    focusManager.clearFocus()
                    terminalViewRef?.requestFocus()
                    terminalViewRef?.flushComposingText()
                    terminalViewRef?.scrollToBottom()
                    activeSession.transport?.write(key)
                },
                onToggleKeyboard = {
                    toggleKeyboard()
                },
                ctrlActive = ctrlActive,
                altActive = altActive,
                onToggleCtrl = { ctrlActive = !ctrlActive },
                onToggleAlt = { altActive = !altActive },
                isKeyboardVisible = isKeyboardVisible,
                forceAsciiInput = forceAsciiInput,
                onToggleForceAscii = {
                    forceAsciiInput = !forceAsciiInput
                    terminalViewRef?.forceAsciiInput = forceAsciiInput
                    terminalViewRef?.requestFocus()
                    android.widget.Toast.makeText(
                        context,
                        if (forceAsciiInput) "输入模式：EN 纯英文直出 (无联想)" else "输入模式：中/EN 混合输入",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                applicationCursorKeys = activeSession.buffer.applicationCursorKeys,
                onOpenSnippets = {
                    viewModel.updateDialogs { it.copy(showQuickSnippetsSheet = true) }
                },
                onOpenBufferEditor = {
                    viewModel.updateDialogs { it.copy(showBufferEditorDialog = true) }
                },
                onOpenBatchCommand = {
                    viewModel.updateDialogs { it.copy(showBatchCommandSheet = true) }
                },
                keysRow1 = appSettings.extraKeysRow1,
                keysRow2 = appSettings.extraKeysRow2,
                onOpenCustomization = { viewModel.updateDialogs { it.copy(showExtraKeysCustomizationSheet = true) } },
                hapticFeedbackEnabled = appSettings.hapticFeedbackEnabled
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            // 终端画布渲染视口
            val latestCtrlActive by rememberUpdatedState(ctrlActive)
            val latestAltActive by rememberUpdatedState(altActive)
            val isCtrlProvider = remember { { latestCtrlActive } }
            val isAltProvider = remember { { latestAltActive } }
            val modifiersConsumedCb = remember {
                {
                    ctrlActive = false
                    altActive = false
                }
            }
            val clearComposeFocusCb = remember(focusManager) { { focusManager.clearFocus() } }
            val dimensionsChangedCb = remember {
                { cols: Int, rows: Int, computedSp: Float ->
                    val s = currentActiveSession
                    if (s.currentCols != cols) s.currentCols = cols
                    if (s.currentRows != rows) s.currentRows = rows
                    if (kotlin.math.abs(s.fontSizeSp - computedSp) > 0.05f) {
                        s.fontSizeSp = computedSp
                    }
                }
            }
            val scrollStateChangedCb = remember {
                { lines: Int, px: Float ->
                    val s = currentActiveSession
                    s.scrollOffsetLines = lines
                    s.scrollOffsetPx = px
                }
            }
            AndroidView(
                factory = { ctx ->
                    TerminalView(ctx).apply {
                        buffer = activeSession.buffer
                        colorSchemeName = effectiveColorScheme
                        selectionHighlightStyle = appSettings.selectionHighlightStyle
                        selectionHighlightAlphaPercent = appSettings.selectionHighlightAlphaPercent
                        customFontName = activeSession.host.customFont
                        fontSizeSp = activeSession.fontSizeSp
                        sizingMode = activeSession.sizingMode
                        targetFixedColumns = activeSession.targetColumns
                        transport = activeSession.transport
                        predictedEchoOverlay = activeSession.moshPredictedEcho
                        backspaceMode = activeSession.backspaceMode
                        cursorBlinkingEnabled = appSettings.cursorBlinkingEnabled
                        terminalHapticFeedbackEnabled = appSettings.hapticFeedbackEnabled
                        refreshRatePolicy = appSettings.refreshRatePolicy
                        targetPeakRefreshRateHz = AppVersion.runtimeMaxRefreshRateHz
                        this.forceAsciiInput = forceAsciiInput
                        this.isCtrlActiveProvider = isCtrlProvider
                        this.isAltActiveProvider = isAltProvider
                        this.onModifiersConsumed = modifiersConsumedCb
                        this.highlightRules = effectiveHighlightRules
                        this.onRequestComposeClearFocus = clearComposeFocusCb

                        onSelectionChanged = { text, startPt, _, isActive ->
                            selectedText = text
                            selectionStartPt = startPt
                            isSelectionActive = isActive
                        }

                        onTerminalLongPress = { _, _ ->
                        }

                        val initialBoundSession = activeSession
                        initialBoundSession.onOutputReceived = {
                            if (currentActiveSession.id == initialBoundSession.id) {
                                requestTerminalRedraw()
                                scheduleSearchRefresh(this)
                            }
                        }

                        onDimensionsChangedListener = dimensionsChangedCb
                        onScrollStateChanged = scrollStateChangedCb
                        restoreScrollPosition(activeSession.scrollOffsetLines, activeSession.scrollOffsetPx)
                        tag = activeSession.id
                        terminalViewRef = this
                    }
                },
                update = { view ->
                    val isSessionSwitched = view.tag != activeSession.id
                    view.buffer = activeSession.buffer
                    view.colorSchemeName = effectiveColorScheme
                    view.selectionHighlightStyle = appSettings.selectionHighlightStyle
                    view.selectionHighlightAlphaPercent = appSettings.selectionHighlightAlphaPercent
                    view.customFontName = activeSession.host.customFont
                    view.sizingMode = activeSession.sizingMode
                    view.targetFixedColumns = activeSession.targetColumns
                    view.fontSizeSp = activeSession.fontSizeSp
                    view.transport = activeSession.transport
                    view.predictedEchoOverlay = activeSession.moshPredictedEcho
                    view.backspaceMode = activeSession.backspaceMode
                    view.cursorBlinkingEnabled = appSettings.cursorBlinkingEnabled
                    view.terminalHapticFeedbackEnabled = appSettings.hapticFeedbackEnabled
                    view.refreshRatePolicy = appSettings.refreshRatePolicy
                    view.targetPeakRefreshRateHz = AppVersion.runtimeMaxRefreshRateHz
                    view.forceAsciiInput = forceAsciiInput
                    view.isCtrlActiveProvider = isCtrlProvider
                    view.isAltActiveProvider = isAltProvider
                    view.onModifiersConsumed = modifiersConsumedCb
                    view.highlightRules = effectiveHighlightRules
                    view.onRequestComposeClearFocus = clearComposeFocusCb
                    view.searchMatches = searchMatches
                    view.currentSearchMatchIndex = currentMatchIndex
                    view.onScrollStateChanged = scrollStateChangedCb
                    if (isSessionSwitched) {
                        view.restoreScrollPosition(activeSession.scrollOffsetLines, activeSession.scrollOffsetPx)
                    }

                    if (isSessionSwitched || activeSession.onOutputReceived == null) {
                        view.tag = activeSession.id
                        view.onSelectionChanged = { text, startPt, _, isActive ->
                            selectedText = text
                            selectionStartPt = startPt
                            isSelectionActive = isActive
                        }
                        val boundSession = activeSession
                        boundSession.onOutputReceived = {
                            if (currentActiveSession.id == boundSession.id) {
                                view.requestTerminalRedraw()
                                scheduleSearchRefresh(view)
                            }
                        }
                    }
                    terminalViewRef = view
                },
                modifier = Modifier.fillMaxSize()
            )

            // LMKD 离线历史快照非破坏性恢复提示条
            if (activeSession.isRestoredSnapshot) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = LocalSshColors.current.infoContainer,
                    border = BorderStroke(0.5.dp, LocalSshColors.current.info.copy(alpha = 0.45f)),
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已恢复离线历史终端屏幕",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = LocalSshColors.current.onInfoContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "进程曾被系统回收，当前显示上次保留的最后输出",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalSshColors.current.onInfoContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = {
                                    io.github.frank94chan.bastionterm.feature.terminal.model.SessionRecoveryStore.clearSnapshots(context)
                                    sessionManager.closeSession(activeSession.id)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("清理", color = LocalSshColors.current.onInfoContainer, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    io.github.frank94chan.bastionterm.feature.terminal.model.SessionRecoveryStore.clearSnapshots(context)
                                    sessionManager.reconnectSession(activeSession.id)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LocalSshColors.current.info,
                                    contentColor = LocalSshColors.current.onInfo
                                )
                            ) {
                                Text("重连恢复", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // 终端选区悬浮操作工具栏 (复制所选 / 提取全量编辑器 / 粘贴 / 全选 / 取消)
            // LOW-T01: 根据选区起始手柄动态避让顶部 0~2 行，防止遮挡手柄
            val isHandleNearTop = isSelectionActive && selectionStartPt.y < with(density) { 140.dp.toPx() }
            TerminalSelectionToolbar(
                isVisible = isSelectionActive,
                selectedCharCount = selectedText.length,
                onCopySelected = {
                    val copied = terminalViewRef?.copySelectedText() ?: ""
                    if (copied.isNotEmpty()) {
                        copySensitiveTextToClipboard(context, "terminal_copy", copied, isSensitive = false)
                        android.widget.Toast.makeText(context, "已复制选中文本 (${copied.length} 字符)", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenFullBufferEditor = {
                    terminalViewRef?.clearSelection()
                    viewModel.updateDialogs { it.copy(showBufferEditorDialog = true) }
                },
                onPaste = {
                    val clip = systemClipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (!clip.isNullOrEmpty()) {
                        terminalViewRef?.pasteText(clip)
                        android.widget.Toast.makeText(context, "已粘贴剪贴板内容", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    terminalViewRef?.clearSelection()
                },
                onSelectAll = {
                    terminalViewRef?.selectAll()
                },
                onDismiss = {
                    terminalViewRef?.clearSelection()
                },
                modifier = Modifier
                    .align(if (isHandleNearTop) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(if (isHandleNearTop) androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp) else androidx.compose.foundation.layout.PaddingValues(top = 10.dp))
            )

            // 悬浮「回到底部」快速跳转胶囊
            val showJumpToBottom = activeSession.scrollOffsetLines > 3 &&
                !isSelectionActive &&
                !activeSession.buffer.isAlternateBufferActive &&
                activeSession.connectionState !is SshConnectionState.Error
            AnimatedVisibility(
                visible = showJumpToBottom,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
            ) {
                Surface(
                    onClick = { terminalViewRef?.smoothScrollToBottom() },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 6.dp,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "回到底部",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "回到底部",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 连接中浮层
            if (activeSession.connectionState is SshConnectionState.Connecting) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    tonalElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = (activeSession.connectionState as SshConnectionState.Connecting).message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 连接错误浮层
            if (activeSession.connectionState is SshConnectionState.Error) {
                val err = (activeSession.connectionState as SshConnectionState.Error).throwable
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("连接失败", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        }
                        Text(
                            text = err.localizedMessage ?: err.message ?: "网络超时或拒绝连接，请检查 IP/端口/密码",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "返回主机列表" to onBack,
                                "重试连接" to { retryActiveSession(useReconnect = false) }
                            ).forEach { (label, onClickAction) ->
                                Button(
                                    onClick = onClickAction,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 用户名/密码输入重试对话框（仅更新当前会话内存凭据，不覆盖数据库记录）
    if (dialogState.showPasswordPromptDialog) {
        TerminalPasswordDialog(
            host = activeSession.host,
            identity = activeSession.identity,
            onDismiss = { viewModel.updateDialogs { it.copy(showPasswordPromptDialog = false) } },
            onConfirm = { inputUsername, inputPassword ->
                activeSession.identity = activeSession.identity.copy(
                    username = inputUsername,
                    plainPassword = inputPassword
                )
                viewModel.updateDialogs { it.copy(showPasswordPromptDialog = false) }
                sessionManager.connectSession(activeSession) {
                    terminalViewRef?.postInvalidate()
                }
            }
        )
    }

    // 显示宽度与自适应调节对话框
    if (dialogState.showDisplaySettingsDialog) {
        DisplaySettingsDialog(
            sizingMode = activeSession.sizingMode,
            targetColumns = activeSession.targetColumns,
            fontSizeSp = activeSession.fontSizeSp,
            currentCols = activeSession.currentCols,
            currentRows = activeSession.currentRows,
            backspaceMode = activeSession.backspaceMode,
            colorSchemeName = effectiveColorScheme,
            selectionHighlightStyle = appSettings.selectionHighlightStyle,
            selectionHighlightAlphaPercent = appSettings.selectionHighlightAlphaPercent,
            onSizingModeChange = {
                activeSession.sizingMode = it
                terminalViewRef?.sizingMode = it
            },
            onTargetColumnsChange = {
                activeSession.targetColumns = it
                terminalViewRef?.targetFixedColumns = it
            },
            onFontSizeChange = {
                activeSession.fontSizeSp = it
                terminalViewRef?.fontSizeSp = it
            },
            onBackspaceModeChange = {
                activeSession.backspaceMode = it
                terminalViewRef?.backspaceMode = it
            },
            onSelectionHighlightChange = { style, alpha ->
                viewModel.updateSelectionHighlight(style, alpha)
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showDisplaySettingsDialog = false) } }
        )
    }

    // 虚拟按键栏排版自定义抽屉
    if (dialogState.showExtraKeysCustomizationSheet) {
        ExtraKeysCustomizationSheet(
            initialRow1 = appSettings.extraKeysRow1,
            initialRow2 = appSettings.extraKeysRow2,
            onSave = { newRow1, newRow2 ->
                viewModel.updateExtraKeysLayout(newRow1, newRow2)
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showExtraKeysCustomizationSheet = false) } }
        )
    }

    // 会话总览抽屉
    if (dialogState.showOverviewSheet) {
        SessionOverviewSheet(
            sessions = sessionManager.sessions,
            activeSessionId = sessionManager.activeSessionId,
            onSelectSession = { id -> sessionManager.switchTo(id) },
            onCloseSession = { id ->
                val target = sessionManager.sessions.find { it.id == id }
                if (target != null) {
                    viewModel.updateDialogs { it.copy(sessionToConfirmClose = target) }
                }
            },
            onDuplicateSession = { id -> sessionManager.duplicateSession(id) },
            onReconnectSession = { id ->
                val target = sessionManager.sessions.find { it.id == id }
                if (target?.connectionState is SshConnectionState.Connected ||
                    target?.connectionState is SshConnectionState.Connecting) {
                    viewModel.updateDialogs { it.copy(sessionToConfirmReconnect = target) }
                } else {
                    sessionManager.reconnectSession(id)
                }
            },
            onCloseAllSessions = {
                viewModel.updateDialogs { it.copy(showConfirmCloseAllDialog = true) }
            },
            onAddNewSession = onAddNewSession,
            onDismiss = { viewModel.updateDialogs { it.copy(showOverviewSheet = false) } }
        )
    }

    // 代码片段快捷选择抽屉
    if (dialogState.showQuickSnippetsSheet) {
        QuickSnippetSelectorBottomSheet(
            snippets = snippets,
            onSelectSnippet = { snippet ->
                terminalViewRef?.scrollToBottom()
                val lines = snippet.command.split("\n").map { it.trimEnd('\r') }
                scope.launch {
                    io.github.frank94chan.bastionterm.core.terminal.LogonScriptExecutor.executeScript(
                        lines = lines,
                        initialDelayMs = 0L,
                        onSend = { data -> activeSession.transport?.write(data) },
                        isSessionConnected = { activeSession.transport?.isConnected == true }
                    )
                }
                viewModel.updateDialogs { it.copy(showQuickSnippetsSheet = false) }
            },
            onInsertSnippet = { snippet ->
                terminalViewRef?.scrollToBottom()
                activeSession.transport?.write(snippet.command.replace("\r\n", "\n"))
                viewModel.updateDialogs { it.copy(showQuickSnippetsSheet = false) }
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showQuickSnippetsSheet = false) } }
        )
    }

    // 批量向多台活跃主机发送命令抽屉
    if (dialogState.showBatchCommandSheet) {
        BatchCommandBottomSheet(
            sessions = sessionManager.sessions,
            activeSessionId = sessionManager.activeSessionId,
            snippets = snippets,
            onSendBatchCommand = { targetIds, command, appendEnter ->
                val sent = sessionManager.sendBatchCommand(
                    targetSessionIds = targetIds,
                    command = command,
                    appendEnter = appendEnter
                )
                if (sent.isNotEmpty()) {
                    android.widget.Toast.makeText(
                        context,
                        "已向 ${sent.size} 台活跃主机批量发送命令",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showBatchCommandSheet = false) } }
        )
    }
    if (dialogState.showBufferEditorDialog) {
        TerminalBufferEditorDialog(
            buffer = activeSession.buffer,
            sessionTitle = activeSession.title,
            onPasteToTerminal = { textToSend ->
                val viewRef = terminalViewRef
                if (viewRef != null) {
                    viewRef.pasteText(textToSend)
                } else {
                    val sanitized = TerminalInputHandler.sanitizeClipboardPasteText(textToSend)
                    if (sanitized.isNotEmpty()) {
                        activeSession.transport?.write(sanitized)
                    }
                }
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showBufferEditorDialog = false) } }
        )
    }

    // SFTP 全屏文件管理器
    if (dialogState.showSftpDialog && activeSession.supportsSftp) {
        SftpFileManagerDialog(
            sessionId = activeSession.id,
            onDismiss = { viewModel.updateDialogs { it.copy(showSftpDialog = false) } }
        )
    }

    // 端口转发 / SOCKS5 实时控制抽屉
    if (dialogState.showPortForwardSheet && activeSession.supportsPortForwarding) {
        TerminalPortForwardSheet(
            sessionId = activeSession.id,
            onDismiss = { viewModel.updateDialogs { it.copy(showPortForwardSheet = false) } }
        )
    }

    // 实时通道质量诊断与协议参数详情对话框 (由 TopAppBar HUD Pill 触发)
    if (dialogState.showTelemetryDialog) {
        TerminalTelemetryDetailDialog(
            telemetry = activeSession.telemetry,
            subtitle = activeSession.displaySubtitle,
            isConnected = activeSession.connectionState is SshConnectionState.Connected,
            onDismiss = { viewModel.updateDialogs { it.copy(showTelemetryDialog = false) } }
        )
    }

    // 单会话断开/关闭二次确认弹窗 (防误触)
    dialogState.sessionToConfirmClose?.let { target ->
        ConfirmCloseSessionDialog(
            session = target,
            onConfirm = {
                val targetId = target.id
                viewModel.updateDialogs { it.copy(sessionToConfirmClose = null) }
                sessionManager.closeSession(targetId)
                if (sessionManager.sessions.isEmpty()) {
                    viewModel.updateDialogs { it.copy(showOverviewSheet = false) }
                    onBack()
                }
            },
            onDismiss = { viewModel.updateDialogs { it.copy(sessionToConfirmClose = null) } }
        )
    }

    // 活跃会话重新连接二次确认弹窗 (防误触断开正在运行的命令)
    dialogState.sessionToConfirmReconnect?.let { target ->
        ConfirmReconnectSessionDialog(
            session = target,
            onConfirm = {
                val targetId = target.id
                viewModel.updateDialogs { it.copy(sessionToConfirmReconnect = null) }
                sessionManager.reconnectSession(targetId)
            },
            onDismiss = { viewModel.updateDialogs { it.copy(sessionToConfirmReconnect = null) } }
        )
    }

    // 全部会话关闭二次确认弹窗 (防误触)
    if (dialogState.showConfirmCloseAllDialog) {
        val activeSessionsCount = sessionManager.getLiveSessions().size
        ConfirmCloseAllSessionsDialog(
            sessionsCount = sessionManager.sessions.size,
            activeSessionsCount = activeSessionsCount,
            onConfirm = {
                viewModel.updateDialogs {
                    it.copy(showConfirmCloseAllDialog = false, showOverviewSheet = false)
                }
                sessionManager.closeAllSessions()
                onBack()
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showConfirmCloseAllDialog = false) } }
        )
    }

    // 终端快捷上下文操作菜单
    if (dialogState.showContextMenuSheet) {
        TerminalContextMenuSheet(
            hasSelection = isSelectionActive && selectedText.isNotEmpty(),
            supportsSftp = activeSession.supportsSftp,
            supportsPortForwarding = activeSession.supportsPortForwarding,
            onOpenSftp = {
                viewModel.updateDialogs { it.copy(showSftpDialog = true) }
            },
            onOpenPortForward = {
                viewModel.updateDialogs { it.copy(showPortForwardSheet = true) }
            },
            onCopy = {
                val textToCopy = if (isSelectionActive && selectedText.isNotEmpty()) {
                    terminalViewRef?.copySelectedText() ?: ""
                } else {
                    activeSession.buffer.getAllText()
                }
                copySensitiveTextToClipboard(context, "terminal_copy", textToCopy, isSensitive = false)
                android.widget.Toast.makeText(context, "已复制内容 (${textToCopy.length} 字符)", android.widget.Toast.LENGTH_SHORT).show()
            },
            onOpenFullBufferEditor = {
                viewModel.updateDialogs { it.copy(showBufferEditorDialog = true) }
            },
            onPaste = {
                val clip = systemClipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                if (!clip.isNullOrEmpty()) {
                    val viewRef = terminalViewRef
                    if (viewRef != null) {
                        viewRef.pasteText(clip)
                    } else {
                        val sanitized = TerminalInputHandler.sanitizeClipboardPasteText(clip)
                        if (sanitized.isNotEmpty()) {
                            activeSession.transport?.write(sanitized)
                        }
                    }
                }
            },
            onSendCtrlC = {
                terminalViewRef?.scrollToBottom()
                activeSession.transport?.write("\u0003")
            },
            onClearScreen = {
                activeSession.buffer.clearScreen()
                terminalViewRef?.postInvalidate()
            },
            onOpenSearch = {
                isSearchActive = true
            },
            onOpenSnippets = {
                viewModel.updateDialogs { it.copy(showQuickSnippetsSheet = true) }
            },
            onOpenSettings = {
                viewModel.updateDialogs { it.copy(showDisplaySettingsDialog = true) }
            },
            onDismiss = { viewModel.updateDialogs { it.copy(showContextMenuSheet = false) } }
        )
    }
}

/**
 * 终端内代码片段快速选择与一键执行抽屉
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickSnippetSelectorBottomSheet(
    snippets: List<io.github.frank94chan.bastionterm.core.model.Snippet>,
    onSelectSnippet: (io.github.frank94chan.bastionterm.core.model.Snippet) -> Unit,
    onInsertSnippet: (io.github.frank94chan.bastionterm.core.model.Snippet) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }

    val allTags = remember(snippets) {
        snippets.flatMap { it.tags }.distinct().filter { it.isNotBlank() }
    }

    val filteredSnippets = remember(snippets, searchQuery, selectedTag) {
        snippets.filter { snippet ->
            val matchesSearch = snippet.title.contains(searchQuery, ignoreCase = true) ||
                    snippet.command.contains(searchQuery, ignoreCase = true) ||
                    snippet.description.contains(searchQuery, ignoreCase = true)
            val matchesTag = selectedTag == null || selectedTag in snippet.tags
            matchesSearch && matchesTag
        }
    }

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "快捷代码片段 (Snippets)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "点击直接发送执行",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalSshColors.current.success
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜索代码片段...", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )

            if (allTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    allTags.forEach { tag ->
                        val isSelected = selectedTag == tag
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTag = if (isSelected) null else tag },
                            label = { Text("#$tag", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredSnippets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("无匹配的代码片段", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                }
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredSnippets, key = { it.id }) { snippet ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSnippet(snippet) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = snippet.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = { onInsertSnippet(snippet) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.height(24.dp)
                                        ) {
                                            Text("仅插入", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                                        }
                                        Button(
                                            onClick = { onSelectSnippet(snippet) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = LocalSshColors.current.success,
                                                contentColor = LocalSshColors.current.onSuccess
                                            ),
                                            modifier = Modifier.height(24.dp)
                                        ) {
                                            Text("执行 ↵", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = snippet.command,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = LocalSshColors.current.success,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * 屏幕自适应与列数调节对话框
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplaySettingsDialog(
    sizingMode: TerminalSizingMode,
    targetColumns: Int,
    fontSizeSp: Float,
    currentCols: Int,
    currentRows: Int,
    backspaceMode: io.github.frank94chan.bastionterm.core.model.BackspaceMode,
    colorSchemeName: String = io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults.DEFAULT_COLOR_SCHEME,
    selectionHighlightStyle: SelectionHighlightStyle = SelectionHighlightStyle.THEME_ACCENT,
    selectionHighlightAlphaPercent: Int = 65,
    onSizingModeChange: (TerminalSizingMode) -> Unit,
    onTargetColumnsChange: (Int) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onBackspaceModeChange: (io.github.frank94chan.bastionterm.core.model.BackspaceMode) -> Unit,
    onSelectionHighlightChange: (SelectionHighlightStyle, Int) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("显示设置与自适应调节", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 当前状态小字展示
                Text(
                    text = "当前视口网格: ${currentCols} 列 × ${currentRows} 行 (基准字号: ${String.format(java.util.Locale.US, "%.1f", fontSizeSp)}sp)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 模式切换 Chip
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = sizingMode == TerminalSizingMode.AUTO_FREE_ZOOM,
                        onClick = { onSizingModeChange(TerminalSizingMode.AUTO_FREE_ZOOM) },
                        label = { Text("自适应自由缩放") },
                        leadingIcon = if (sizingMode == TerminalSizingMode.AUTO_FREE_ZOOM) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )

                    FilterChip(
                        selected = sizingMode == TerminalSizingMode.FIXED_COLUMNS,
                        onClick = { onSizingModeChange(TerminalSizingMode.FIXED_COLUMNS) },
                        label = { Text("锁定固定列数") },
                        leadingIcon = if (sizingMode == TerminalSizingMode.FIXED_COLUMNS) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }

                // 退格按键模式配置 (Backspace Mode)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("退格键序列模式 (Backspace Mode):", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = backspaceMode == io.github.frank94chan.bastionterm.core.model.BackspaceMode.DEL_ASCII_127,
                            onClick = { onBackspaceModeChange(io.github.frank94chan.bastionterm.core.model.BackspaceMode.DEL_ASCII_127) },
                            label = { Text("ASCII 127 (^?)") }
                        )
                        FilterChip(
                            selected = backspaceMode == io.github.frank94chan.bastionterm.core.model.BackspaceMode.CTRL_H_ASCII_8,
                            onClick = { onBackspaceModeChange(io.github.frank94chan.bastionterm.core.model.BackspaceMode.CTRL_H_ASCII_8) },
                            label = { Text("ASCII 8 (^H)") }
                        )
                        FilterChip(
                            selected = backspaceMode == io.github.frank94chan.bastionterm.core.model.BackspaceMode.AUTO_ADAPT,
                            onClick = { onBackspaceModeChange(io.github.frank94chan.bastionterm.core.model.BackspaceMode.AUTO_ADAPT) },
                            label = { Text("智能自适应") }
                        )
                    }
                }

                if (sizingMode == TerminalSizingMode.FIXED_COLUMNS) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("快捷固定列数:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(80, 100, 120, 132).forEach { cols ->
                                FilterChip(
                                    selected = targetColumns == cols,
                                    onClick = { onTargetColumnsChange(cols) },
                                    label = { Text("${cols}列") },
                                    leadingIcon = if (targetColumns == cols) {
                                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(12.dp)) }
                                    } else null
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("目标列数: $targetColumns", style = MaterialTheme.typography.bodySmall)
                            Slider(
                                value = targetColumns.toFloat(),
                                onValueChange = { onTargetColumnsChange(it.toInt()) },
                                valueRange = 40f..200f,
                                steps = 15,
                                modifier = Modifier.width(180.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("基准字号: ${fontSizeSp.toInt()} sp", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = fontSizeSp,
                            onValueChange = { onFontSizeChange(it) },
                            valueRange = 8f..32f,
                            steps = 23,
                            modifier = Modifier.width(180.dp)
                        )
                    }
                }

                // 复制选区高亮设置
                val resolvedScheme = remember(colorSchemeName) { TerminalColorSchemes.resolve(colorSchemeName) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("复制选区高亮样式:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SelectionHighlightStyle.entries.forEach { style ->
                            val swatchColor = androidx.compose.ui.graphics.Color(
                                TerminalColorSchemes.swatchBaseColorArgb(style, resolvedScheme)
                            )
                            FilterChip(
                                selected = selectionHighlightStyle == style,
                                onClick = { onSelectionHighlightChange(style, selectionHighlightAlphaPercent) },
                                leadingIcon = {
                                    Surface(
                                        shape = CircleShape,
                                        color = swatchColor,
                                        modifier = Modifier.size(9.dp)
                                    ) {}
                                },
                                label = { Text(style.label, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    if (selectionHighlightStyle != SelectionHighlightStyle.INVERSE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("选区不透明度: $selectionHighlightAlphaPercent%", style = MaterialTheme.typography.bodySmall)
                            Slider(
                                value = selectionHighlightAlphaPercent.toFloat(),
                                onValueChange = { onSelectionHighlightChange(selectionHighlightStyle, it.toInt()) },
                                valueRange = 35f..95f,
                                steps = 11,
                                modifier = Modifier.width(160.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("完成")
            }
        }
    )
}

/**
 * 终端内用户名与密码重试对话框（仅更新当前会话内存凭据，不覆盖数据库记录）
 */
@Composable
fun TerminalPasswordDialog(
    host: Host,
    identity: Identity,
    onDismiss: () -> Unit,
    onConfirm: (username: String, password: String) -> Unit
) {
    var username by remember(identity.id, identity.username) { mutableStateOf(identity.username) }
    var password by remember(identity.id, identity.username) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val trimmedUsername = username.trim()
    val hasExistingPassword = !identity.plainPassword.isNullOrEmpty()
    val isUsernameChanged = trimmedUsername != identity.username.trim()
    val canConfirm = trimmedUsername.isNotEmpty() &&
        (password.isNotEmpty() || (hasExistingPassword && isUsernameChanged))

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            ApplySecureDialogWindowPolicy(forceSecure = true)
            Text("输入 SSH 登录凭据", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "主机: ${host.label} (${host.hostname}:${host.port})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("登录用户名 *", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    placeholder = { Text("请输入 SSH 登录用户名", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (hasExistingPassword) "SSH 连接密码（仅改用户名时可留空）" else "SSH 连接密码 *",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = {
                        Text(
                            text = if (hasExistingPassword) "输入新密码（留空沿用当前密码）" else "请输入 SSH 登录密码",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "仅用于本次会话重连，不会修改本地已保存的凭据记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectivePassword = if (password.isNotEmpty()) password else (identity.plainPassword ?: "")
                    onConfirm(trimmedUsername, effectivePassword)
                },
                enabled = canConfirm
            ) {
                Text("连接", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}

/**
 * 终端历史缓冲区高效文本匹配算法
 */
fun performTerminalSearch(
    buffer: io.github.frank94chan.bastionterm.core.terminal.TerminalBuffer,
    query: String,
    caseSensitive: Boolean,
    isRegexMode: Boolean
): List<TerminalView.TerminalSearchMatch> {
    if (query.isEmpty()) return emptyList()
    val results = mutableListOf<TerminalView.TerminalSearchMatch>()
    val lines = buffer.snapshotNonBlankSearchLines()
    val flags = if (caseSensitive) 0 else java.util.regex.Pattern.CASE_INSENSITIVE
    val pattern = try {
        if (isRegexMode) {
            java.util.regex.Pattern.compile(query, flags)
        } else {
            java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(query), flags)
        }
    } catch (_: Exception) {
        return emptyList()
    }

    for (snap in lines) {
        val matcher = pattern.matcher(snap.text)
        while (matcher.find()) {
            val startChar = matcher.start()
            val endChar = matcher.end()
            if (startChar < snap.charCount) {
                val startCol = snap.colMap[startChar]
                val endCol = if (endChar - 1 < snap.charCount) {
                    snap.colEndMap[endChar - 1]
                } else {
                    snap.cols
                }
                results.add(TerminalView.TerminalSearchMatch(snap.lineIndex, startCol, endCol))
            }
        }
    }
    return results
}

internal object TerminalSearchAnchor {
    /**
     * 在匹配结果更新后计算稳态当前索引：
     * - [preservePosition] 为 true（如后台输出刷新）时，优先保持原匹配项所在位置不跳变；
     * - 列表缩水越界时钳位至有效区间，空列表返回 -1。
     */
    fun resolveMatchIndex(
        newMatches: List<TerminalView.TerminalSearchMatch>,
        previousMatch: TerminalView.TerminalSearchMatch?,
        previousIndex: Int,
        preservePosition: Boolean
    ): Int {
        if (newMatches.isEmpty()) return -1
        if (!preservePosition) {
            return if (previousMatch != null && newMatches.getOrNull(previousIndex) == previousMatch) {
                previousIndex
            } else {
                newMatches.lastIndex
            }
        }
        if (previousMatch != null) {
            if (newMatches.getOrNull(previousIndex) == previousMatch) {
                return previousIndex
            }
            val exactIndex = newMatches.indexOf(previousMatch)
            if (exactIndex >= 0) {
                return exactIndex
            }
        }
        return if (previousIndex >= 0) {
            previousIndex.coerceIn(0, newMatches.lastIndex)
        } else {
            newMatches.lastIndex
        }
    }
}

/**
 * 终端搜索控制栏组件
 */
@Composable
fun TerminalSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matchCount: Int,
    currentIndex: Int,
    isCaseSensitive: Boolean,
    onToggleCaseSensitive: () -> Unit,
    isRegex: Boolean,
    onToggleRegex: () -> Unit,
    onJumpToCurrent: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
    searchFocusRequester: FocusRequester,
    onFocusSearchInput: () -> Unit,
    onSearchFieldFocused: () -> Unit,
    modifier: Modifier = Modifier
) {
    val capsuleInteractionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 搜索输入框（点击胶囊内任意空白/图标区域均可立即捕捉焦点并拉起输入法）
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clickable(
                        interactionSource = capsuleInteractionSource,
                        indication = null,
                        onClick = onFocusSearchInput
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = LocalSshColors.current.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                "搜索终端内容...",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onNext() }),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        onSearchFieldFocused()
                                    }
                                }
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onQueryChange("")
                                onFocusSearchInput()
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "清空",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // 匹配计数标签（例如 3/18 或 0/0），点击可直接回跳到当前锚定匹配行
            if (query.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (matchCount > 0) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .clickable(enabled = matchCount > 0, onClick = onJumpToCurrent)
                ) {
                    Text(
                        text = if (matchCount > 0) "${currentIndex + 1}/$matchCount" else "0/0",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (matchCount > 0) LocalSshColors.current.warning else MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            // 大小写敏感切换按钮
            IconButton(
                onClick = onToggleCaseSensitive,
                modifier = Modifier.size(32.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (isCaseSensitive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Aa",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCaseSensitive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // 正则匹配切换按钮
            IconButton(
                onClick = onToggleRegex,
                modifier = Modifier.size(32.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (isRegex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = ".*",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRegex) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // 上一个匹配
            IconButton(
                onClick = onPrev,
                enabled = matchCount > 0,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = "上一个匹配",
                    tint = if (matchCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // 下一个匹配
            IconButton(
                onClick = onNext,
                enabled = matchCount > 0,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "下一个匹配",
                    tint = if (matchCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // 关闭搜索
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "关闭搜索",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * 单会话关闭/断开二次确认对话框 (防误触)
 */
@Composable
fun ConfirmCloseSessionDialog(
    session: TerminalSession,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val isActive = session.connectionState is SshConnectionState.Connected ||
            session.connectionState is SshConnectionState.Connecting
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.error else LocalSshColors.current.warning
            )
        },
        title = {
            Text(
                text = if (isActive) "断开并关闭 SSH 会话" else "关闭终端会话",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "确定要关闭会话「${session.displayTitle}」吗？",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "目标主机: ${session.identity.username}@${session.host.hostname}:${session.host.port}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val statusText = when (session.connectionState) {
                            is SshConnectionState.Connected -> "🟢 正在连接中 (运行中)"
                            is SshConnectionState.Connecting -> "🟡 正在握手连接..."
                            is SshConnectionState.Error -> "🔴 连接异常"
                            is SshConnectionState.Disconnected -> "⚪ 已断开连接"
                            else -> "⚪ 空闲状态"
                        }
                        Text(
                            text = "会话状态: $statusText",
                            fontSize = 12.sp,
                            color = when (session.connectionState) {
                                is SshConnectionState.Connected -> LocalSshColors.current.success
                                is SshConnectionState.Connecting -> LocalSshColors.current.warning
                                is SshConnectionState.Error -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                if (isActive) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "⚠️ 该节点目前保持活跃网络连接（或正在协商握手），关闭将立即终止网络通信并停止前台正在运行的命令或程序。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.error,
                                lineHeight = 16.sp
                            )
                        }
                    }
                } else {
                    Text(
                        text = "关闭后将清除该终端标签页及其回滚历史缓冲区。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(
                    text = if (isActive) "断开并关闭" else "确认关闭",
                    color = MaterialTheme.colorScheme.onError,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

/**
 * 批量关闭全部会话二次确认对话框 (防误触)
 */
@Composable
fun ConfirmCloseAllSessionsDialog(
    sessionsCount: Int,
    activeSessionsCount: Int = 0,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "批量关闭全部会话",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (activeSessionsCount > 0)
                        "检测到当前有 $sessionsCount 个 SSH 终端会话（其中 $activeSessionsCount 个处于活跃连接/连接中状态）。"
                    else
                        "检测到当前有 $sessionsCount 个 SSH 终端会话正在运行中。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (activeSessionsCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "⚠️ 此操作将立即强行断开 $activeSessionsCount 台活动主机的 SSH 连接，所有未保存的终端输出与前台运行任务将被永久终止。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.error,
                                lineHeight = 16.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "此操作将关闭全部终端标签页并清除对应的历史滚动缓冲区。",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("全部断开并关闭", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun ConfirmReconnectSessionDialog(
    session: TerminalSession,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = LocalSshColors.current.warning
            )
        },
        title = {
            Text(
                text = "重新连接会话确认",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "确定要重新连接「${session.displayTitle}」吗？",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = LocalSshColors.current.warningContainer,
                    border = BorderStroke(0.5.dp, LocalSshColors.current.warning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⚠️ 该节点目前保持活跃网络连接，重新连接将立即终止现有网络通信与正在运行的前台任务，并重新协商握手。",
                            fontSize = 11.5.sp,
                            color = LocalSshColors.current.warning,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalSshColors.current.warning,
                    contentColor = LocalSshColors.current.onWarning
                )
            ) {
                Text("确认重新连接", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

