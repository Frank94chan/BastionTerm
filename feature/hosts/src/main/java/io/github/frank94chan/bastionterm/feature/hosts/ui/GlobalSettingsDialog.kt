package io.github.frank94chan.bastionterm.feature.hosts.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.frank94chan.bastionterm.core.designsystem.components.SingleLineBadge
import io.github.frank94chan.bastionterm.core.designsystem.security.LocalBiometricPromptGateway
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorSchemes
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AppVersion
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.RefreshRatePolicy
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import io.github.frank94chan.bastionterm.core.model.TerminalScrollbackDefaults
import io.github.frank94chan.bastionterm.core.model.ThemeMode

/**
 * 全屏全局设置与偏好设置中心
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalSettingsDialog(
    onDismiss: () -> Unit,
    onOpenExtraKeysCustomization: (() -> Unit)? = null,
    viewModel: GlobalSettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settingsFlow.collectAsState()
    val availableFonts by viewModel.availableFonts.collectAsState()
    val biometricGateway = LocalBiometricPromptGateway.current
    val dialogContext = LocalContext.current

    var font by remember(settings.defaultFont) { mutableStateOf(settings.defaultFont) }
    var fontSizeSp by remember(settings.defaultFontSizeSp) { mutableFloatStateOf(settings.defaultFontSizeSp.toFloat()) }
    var colorScheme by remember(settings.defaultColorScheme) { mutableStateOf(settings.defaultColorScheme) }
    var columns by remember(settings.defaultColumns) { mutableIntStateOf(settings.defaultColumns) }
    var keepAlive by remember(settings.defaultKeepAliveSeconds) { mutableIntStateOf(settings.defaultKeepAliveSeconds) }
    var backspaceMode by remember(settings.defaultBackspaceMode) { mutableStateOf(settings.defaultBackspaceMode) }
    var haptic by remember(settings.hapticFeedbackEnabled) { mutableStateOf(settings.hapticFeedbackEnabled) }
    var blinking by remember(settings.cursorBlinkingEnabled) { mutableStateOf(settings.cursorBlinkingEnabled) }
    var secureScreen by remember(settings.secureScreenProtectionEnabled) { mutableStateOf(settings.secureScreenProtectionEnabled) }
    var biometricLockEnabled by remember(settings.biometricLockEnabled) { mutableStateOf(settings.biometricLockEnabled) }
    var biometricTimeoutSeconds by remember(settings.biometricTimeoutSeconds) { mutableIntStateOf(settings.biometricTimeoutSeconds) }
    var biometricProtectSecrets by remember(settings.biometricProtectSecrets) { mutableStateOf(settings.biometricProtectSecrets) }
    var themeMode by remember(settings.themeMode) { mutableStateOf(settings.themeMode) }
    var dynamicColor by remember(settings.dynamicColorEnabled) { mutableStateOf(settings.dynamicColorEnabled) }
    var amoledDark by remember(settings.amoledDarkEnabled) { mutableStateOf(settings.amoledDarkEnabled) }
    var showRttHud by remember(settings.showRttHudEnabled) { mutableStateOf(settings.showRttHudEnabled) }
    var tabletDualPane by remember(settings.tabletDualPaneEnabled) { mutableStateOf(settings.tabletDualPaneEnabled) }
    var lockPhonePortrait by remember(settings.lockPhonePortraitEnabled) { mutableStateOf(settings.lockPhonePortraitEnabled) }
    var selectionStyle by remember(settings.selectionHighlightStyle) { mutableStateOf(settings.selectionHighlightStyle) }
    var selectionAlphaPercent by remember(settings.selectionHighlightAlphaPercent) { mutableIntStateOf(settings.selectionHighlightAlphaPercent) }
    var antiIdleMode by remember(settings.antiIdleMode) { mutableStateOf(settings.antiIdleMode) }
    var antiIdleIntervalSeconds by remember(settings.antiIdleIntervalSeconds) { mutableIntStateOf(settings.antiIdleIntervalSeconds) }
    var antiIdleCustomString by remember(settings.antiIdleCustomString) { mutableStateOf(settings.antiIdleCustomString) }
    var autoReconnectOnNetworkDrop by remember(settings.autoReconnectOnNetworkDrop) { mutableStateOf(settings.autoReconnectOnNetworkDrop) }
    var autoReconnectMaxAttempts by remember(settings.autoReconnectMaxAttempts) { mutableIntStateOf(settings.autoReconnectMaxAttempts) }
    var refreshRatePolicy by remember(settings.refreshRatePolicy) { mutableStateOf(settings.refreshRatePolicy) }
    var maxScrollbackLines by remember(settings.terminalMaxScrollbackLines) {
        mutableIntStateOf(TerminalScrollbackDefaults.sanitize(settings.terminalMaxScrollbackLines))
    }

    fun triggerSave() {
        viewModel.updateSettings(
            settings.copy(
                defaultFont = font,
                defaultFontSizeSp = fontSizeSp.toInt(),
                defaultColorScheme = colorScheme,
                defaultColumns = columns,
                defaultRows = settings.defaultRows,
                terminalMaxScrollbackLines = TerminalScrollbackDefaults.sanitize(maxScrollbackLines),
                defaultKeepAliveSeconds = keepAlive,
                defaultBackspaceMode = backspaceMode,
                hapticFeedbackEnabled = haptic,
                cursorBlinkingEnabled = blinking,
                secureScreenProtectionEnabled = secureScreen,
                biometricLockEnabled = biometricLockEnabled,
                biometricTimeoutSeconds = biometricTimeoutSeconds,
                biometricProtectSecrets = biometricProtectSecrets,
                themeMode = themeMode,
                dynamicColorEnabled = dynamicColor,
                amoledDarkEnabled = amoledDark,
                showRttHudEnabled = showRttHud,
                tabletDualPaneEnabled = tabletDualPane,
                lockPhonePortraitEnabled = lockPhonePortrait,
                selectionHighlightStyle = selectionStyle,
                selectionHighlightAlphaPercent = selectionAlphaPercent.coerceIn(35, 95),
                antiIdleMode = antiIdleMode,
                antiIdleIntervalSeconds = antiIdleIntervalSeconds.coerceIn(15, 1800),
                antiIdleCustomString = antiIdleCustomString,
                autoReconnectOnNetworkDrop = autoReconnectOnNetworkDrop,
                autoReconnectMaxAttempts = autoReconnectMaxAttempts.coerceIn(1, 10),
                refreshRatePolicy = refreshRatePolicy
            )
        )
    }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = "全局偏好设置",
                    subtitle = "自定义默认终端字体、配色方案及交互偏好",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("完成", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 0. 外观与对比度 (Material Design 3)
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "外观与对比度 (Material 3)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                        }

                        Text(
                            text = "主题模式",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        val themeOptions = listOf(
                            ThemeMode.SYSTEM to "跟随系统",
                            ThemeMode.LIGHT to "浅色模式",
                            ThemeMode.DARK to "深色模式"
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            themeOptions.forEachIndexed { index, (mode, label) ->
                                SegmentedButton(
                                    selected = themeMode == mode,
                                    onClick = {
                                        themeMode = mode
                                        triggerSave()
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = themeOptions.size)
                                ) {
                                    Text(label, maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("动态壁纸取色 (Material You)", fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("根据 Android 16 系统壁纸调色板自动适配界面颜色", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = dynamicColor,
                                onCheckedChange = {
                                    dynamicColor = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.85f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AMOLED 纯黑底色", fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("在深色模式下将背景设为完全纯黑 (#000000) 以节约电量", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = amoledDark,
                                onCheckedChange = {
                                    amoledDark = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.85f)
                            )
                        }
                    }
                }

                // 1 & 2 合并：终端视觉与排版设置（独立边框子组件 + 底部统一实时终端模拟器）
                val fontPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        viewModel.importCustomFont(uri.toString())
                            .onSuccess { imported ->
                                font = imported.name
                                Toast.makeText(dialogContext, "成功导入字体「${imported.name}」", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { t ->
                                Toast.makeText(dialogContext, "字体导入失败: ${t.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                    } else {
                        viewModel.onSafPickerFinished()
                    }
                }
                val previewScheme = remember(colorScheme) { TerminalColorSchemes.resolve(colorScheme) }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("终端视觉与排版设置", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("字体、字号、配色与复制选区高亮统一实时预览", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        // 子组件 1：等宽字体选择 + 等高导入按钮
                        CompactSettingSubCard(title = "等宽字体") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                availableFonts.forEach { fontItem ->
                                    val isSelected = font == fontItem.name
                                    CompactOptionChip(
                                        selected = isSelected,
                                        label = if (fontItem.isCustom) "${fontItem.name} (已导入)" else fontItem.name,
                                        onClick = {
                                            font = fontItem.name
                                            triggerSave()
                                        },
                                        onTrailingClick = if (fontItem.isCustom) {
                                            {
                                                if (viewModel.deleteCustomFont(fontItem.name)) {
                                                    if (font == fontItem.name) {
                                                        font = TerminalFontDefaults.SYSTEM_MONOSPACE
                                                    }
                                                }
                                            }
                                        } else null
                                    )
                                }

                                CompactOptionChip(
                                    selected = false,
                                    label = "导入 .ttf/.otf",
                                    leadingIcon = Icons.Default.Add,
                                    accentBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    accentTextColor = MaterialTheme.colorScheme.primary,
                                    onClick = {
                                        viewModel.prepareSafPicker()
                                        fontPickerLauncher.launch(
                                            arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype", "application/octet-stream")
                                        )
                                    }
                                )
                            }
                        }

                        // 子组件 2：基准字号
                        CompactSettingSubCard(
                            title = "默认基准字号",
                            trailingBadge = {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "${fontSizeSp.toInt()} sp",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        ) {
                            Slider(
                                value = fontSizeSp,
                                onValueChange = {
                                    fontSizeSp = it
                                    triggerSave()
                                },
                                valueRange = 9f..24f,
                                steps = 14,
                                modifier = Modifier.height(28.dp)
                            )
                        }

                        // 子组件 3：全局配色方案
                        CompactSettingSubCard(title = "配色方案") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                TerminalColorSchemes.allSchemes.forEach { scheme ->
                                    CompactOptionChip(
                                        selected = colorScheme == scheme.name,
                                        label = scheme.name,
                                        leadingDotColor = Color(scheme.accentArgb),
                                        onClick = {
                                            colorScheme = scheme.name
                                            triggerSave()
                                        }
                                    )
                                }
                            }
                        }

                        // 子组件 4：复制选区高亮样式 + 不透明度
                        CompactSettingSubCard(
                            title = "复制选区高亮",
                            trailingBadge = if (selectionStyle != SelectionHighlightStyle.INVERSE) {
                                {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "透明度 $selectionAlphaPercent%",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            } else null
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                SelectionHighlightStyle.entries.forEach { styleOption ->
                                    val swatchColor = Color(TerminalColorSchemes.swatchBaseColorArgb(styleOption, previewScheme))
                                    CompactOptionChip(
                                        selected = selectionStyle == styleOption,
                                        label = styleOption.label,
                                        leadingDotColor = swatchColor,
                                        onClick = {
                                            selectionStyle = styleOption
                                            triggerSave()
                                        }
                                    )
                                }
                            }

                            if (selectionStyle != SelectionHighlightStyle.INVERSE) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Slider(
                                    value = selectionAlphaPercent.toFloat(),
                                    onValueChange = {
                                        selectionAlphaPercent = it.toInt()
                                        triggerSave()
                                    },
                                    valueRange = 35f..95f,
                                    steps = 11,
                                    modifier = Modifier.height(26.dp)
                                )
                            }
                        }

                        // 统一紧跟的实时终端模拟器（反映字体/字号/ANSI 配色/复制高亮）
                        TerminalAppearanceSimulatorBox(
                            colorSchemeName = colorScheme,
                            fontName = font,
                            fontSizeSp = fontSizeSp,
                            selectionStyle = selectionStyle,
                            selectionAlphaPercent = selectionAlphaPercent
                        )
                    }
                }

                // 3. 退格键与心跳保活
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LocalSshColors.current.info.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp), tint = LocalSshColors.current.info)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("键盘退格与连接保活", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("解决不同 Unix/Linux 发行版退格乱码与断连问题", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text("默认退格键模式 (Backspace Key)：", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(4.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactOptionChip(
                                selected = backspaceMode == BackspaceMode.DEL_ASCII_127,
                                label = "标准 DEL (^?)",
                                onClick = {
                                    backspaceMode = BackspaceMode.DEL_ASCII_127
                                    triggerSave()
                                }
                            )
                            CompactOptionChip(
                                selected = backspaceMode == BackspaceMode.CTRL_H_ASCII_8,
                                label = "兼容 Ctrl+H (^H)",
                                onClick = {
                                    backspaceMode = BackspaceMode.CTRL_H_ASCII_8
                                    triggerSave()
                                }
                            )
                            CompactOptionChip(
                                selected = backspaceMode == BackspaceMode.AUTO_ADAPT,
                                label = "智能自适应",
                                onClick = {
                                    backspaceMode = BackspaceMode.AUTO_ADAPT
                                    triggerSave()
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text("默认 Keep-Alive 心跳保活间隔：", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(4.dp))

                        val keepAlives = listOf(5, 10, 15, 30, 60)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            keepAlives.forEach { sec ->
                                CompactOptionChip(
                                    selected = keepAlive == sec,
                                    label = "${sec} 秒",
                                    onClick = {
                                        keepAlive = sec
                                        triggerSave()
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text("VTY 防空闲踢线 (Anti-Idle) 全局默认：", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                        Text("网络设备（如华为 MA5800 / VRP）无输入超时会主动踢线，按需开启 PTY 保活字节", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AntiIdleMode.entries.forEach { modeOption ->
                                CompactOptionChip(
                                    selected = antiIdleMode == modeOption,
                                    label = modeOption.label,
                                    onClick = {
                                        antiIdleMode = modeOption
                                        triggerSave()
                                    }
                                )
                            }
                        }

                        if (antiIdleMode != AntiIdleMode.PROTOCOL_ONLY) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("防空闲触发间隔：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(4.dp))
                            val antiIdleIntervals = listOf(60, 120, 180, 300)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                antiIdleIntervals.forEach { sec ->
                                    CompactOptionChip(
                                        selected = antiIdleIntervalSeconds == sec,
                                        label = "${sec} 秒",
                                        onClick = {
                                            antiIdleIntervalSeconds = sec
                                            triggerSave()
                                        }
                                    )
                                }
                            }
                        }

                        if (antiIdleMode == AntiIdleMode.CUSTOM_STRING) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = antiIdleCustomString,
                                onValueChange = {
                                    antiIdleCustomString = it
                                    triggerSave()
                                },
                                label = { Text("自定义防呆字符 (支持 \\n / \\r / \\0 / \\x00)", fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("断网 / 后台中断自动静默重连", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("网络切换或意外断链后按退避间隔自动重建连接", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = autoReconnectOnNetworkDrop,
                                onCheckedChange = {
                                    autoReconnectOnNetworkDrop = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.85f)
                            )
                        }

                        if (autoReconnectOnNetworkDrop) {
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(3, 5, 8).forEach { count ->
                                    CompactOptionChip(
                                        selected = autoReconnectMaxAttempts == count,
                                        label = "最多 $count 次",
                                        onClick = {
                                            autoReconnectMaxAttempts = count
                                            triggerSave()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. 触感与动画效果
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LocalSshColors.current.warning.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(16.dp), tint = LocalSshColors.current.warning)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("触感与视觉动效", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("提升日常按键交互与终端可读性", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("虚拟按键触感震动反馈", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("在点击终端 ExtraKeys 辅助栏时触发微弱震动", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = haptic,
                                onCheckedChange = {
                                    haptic = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.75f),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("终端光标平滑呼吸闪烁", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("使光标呈现平滑周期性闪烁，增强定位", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = blinking,
                                onCheckedChange = {
                                    blinking = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.75f),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("终端顶栏 RTT 与协议 HUD", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("在终端顶栏紧凑显示协议类型、往返延迟或串口波特率胶囊", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = showRttHud,
                                onCheckedChange = {
                                    showRttHud = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.75f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("宽屏/平板可折叠双栏工作台", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("平板或折叠屏展开 (>= 600dp 且宽度 >= 840dp) 时并排显示主机与终端", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = tabletDualPane,
                                onCheckedChange = {
                                    tabletDualPane = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.75f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("普通手机强制锁定竖屏", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                Text("忽略系统自动旋转（仅平板或折叠屏展开大屏允许自由横屏与双栏）", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = lockPhonePortrait,
                                onCheckedChange = {
                                    lockPhonePortrait = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.75f)
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "屏幕刷新率调度 (60–185Hz)",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                                )
                                SingleLineBadge(
                                    text = AppVersion.runtimeDisplayBadge,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Text(
                                text = refreshRatePolicy.description,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val policies = RefreshRatePolicy.entries
                                policies.forEachIndexed { idx, policy ->
                                    SegmentedButton(
                                        selected = refreshRatePolicy == policy,
                                        onClick = {
                                            refreshRatePolicy = policy
                                            triggerSave()
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = policies.size)
                                    ) {
                                        Text(
                                            text = policy.label,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "终端历史缓存行数 (Scrollback)",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                                )
                                SingleLineBadge(
                                    text = "$maxScrollbackLines 行",
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "控制新建终端会话可回滚与提取的最大历史行数（更高行数略增内存占用）",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val options = TerminalScrollbackDefaults.PRESET_OPTIONS
                                options.forEachIndexed { idx, preset ->
                                    SegmentedButton(
                                        selected = maxScrollbackLines == preset,
                                        onClick = {
                                            maxScrollbackLines = preset
                                            triggerSave()
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
                                    ) {
                                        Text(
                                            text = "${preset / 1000}K",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. 隐私与屏幕防窥保护 (FLAG_SECURE)
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("隐私与屏幕防窥保护 (FLAG_SECURE)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("防止系统截屏、屏幕录制及多任务卡片预览泄露会话信息", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "禁止截屏与屏幕录制",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (secureScreen) LocalSshColors.current.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (secureScreen) "高安全保护" else "允许截屏",
                                            fontSize = 10.sp,
                                            color = if (secureScreen) LocalSshColors.current.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    "开启后，系统将全面拦截针对本应用的录屏、截屏及最近任务卡片预览，保护主机、凭据与终端数据隐私。\n（注：密码输入项无论此开关开启与否，均始终受独立安全键盘防窥保护）",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 15.sp
                                )
                            }
                            Switch(
                                checked = secureScreen,
                                onCheckedChange = {
                                    secureScreen = it
                                    triggerSave()
                                },
                                modifier = Modifier.scale(0.75f),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.error,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 生物识别与设备凭据应用锁
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "生物识别 / 设备凭据应用锁",
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        SingleLineBadge(
                                            text = if (biometricLockEnabled) "已启用" else "未启用",
                                            containerColor = if (biometricLockEnabled) {
                                                LocalSshColors.current.successContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            contentColor = if (biometricLockEnabled) {
                                                LocalSshColors.current.onSuccessContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Text(
                                        text = "冷启动或从后台切回超时后强制要求指纹/面容/设备解锁密码解锁",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 15.sp
                                    )
                                }
                                Switch(
                                    checked = biometricLockEnabled,
                                    onCheckedChange = { enable ->
                                        if (!enable) {
                                            if (biometricLockEnabled && biometricGateway?.canAuthenticate() == true) {
                                                biometricGateway.authenticate(
                                                    title = "关闭应用锁",
                                                    subtitle = "关闭生物识别/设备凭据应用锁需要验证您的身份",
                                                    onSuccess = {
                                                        biometricLockEnabled = false
                                                        triggerSave()
                                                    },
                                                    onError = { err ->
                                                        Toast.makeText(dialogContext, err, Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                            } else {
                                                biometricLockEnabled = false
                                                triggerSave()
                                            }
                                        } else {
                                            val canAuth = biometricGateway?.canAuthenticate()
                                                ?: viewModel.canUseBiometricOrDeviceCredential()
                                            if (canAuth) {
                                                biometricLockEnabled = true
                                                triggerSave()
                                            } else {
                                                Toast.makeText(
                                                    dialogContext,
                                                    "当前设备未配置锁屏密码或生物识别，请先在系统设置中添加",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.scale(0.75f)
                                )
                            }

                            if (biometricLockEnabled) {
                                Text(
                                    text = "后台超时重锁间隔：",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val timeoutOptions = listOf(
                                    0 to "立即 (0秒)",
                                    30 to "30 秒",
                                    60 to "1 分钟",
                                    300 to "5 分钟"
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    timeoutOptions.forEach { (sec, label) ->
                                        CompactOptionChip(
                                            selected = biometricTimeoutSeconds == sec,
                                            label = label,
                                            onClick = {
                                                biometricTimeoutSeconds = sec
                                                triggerSave()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "敏感明文与导出二次验证",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "查看保存的明文密码、导出明文私钥及导出 .btvault 加密备份前需通过生物识别确认",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 15.sp
                                )
                            }
                            Switch(
                                checked = biometricProtectSecrets,
                                onCheckedChange = { enable ->
                                    if (!enable) {
                                        if (biometricProtectSecrets && biometricGateway?.canAuthenticate() == true) {
                                            biometricGateway.authenticate(
                                                title = "关闭敏感信息二次验证",
                                                subtitle = "关闭明文凭据与备份导出二次验证需要验证身份",
                                                onSuccess = {
                                                    biometricProtectSecrets = false
                                                    triggerSave()
                                                },
                                                onError = { err ->
                                                    Toast.makeText(dialogContext, err, Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        } else {
                                            biometricProtectSecrets = false
                                            triggerSave()
                                        }
                                    } else {
                                        val canAuth = biometricGateway?.canAuthenticate()
                                            ?: viewModel.canUseBiometricOrDeviceCredential()
                                        if (canAuth) {
                                            biometricProtectSecrets = true
                                            triggerSave()
                                        } else {
                                            Toast.makeText(
                                                dialogContext,
                                                "当前设备未配置锁屏密码或生物识别，无法开启敏感项二次校验",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                modifier = Modifier.scale(0.75f)
                            )
                        }
                    }
                }

                // 6. 虚拟按键栏排版与自定义 (ExtraKeys)
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LocalSshColors.current.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = LocalSshColors.current.accent
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("虚拟按键栏排版 (ExtraKeys)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("自定义第一行与第二行按键的顺序、跨行分布与显隐", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "第一行: 已启用 ${settings.extraKeysRow1.size} 个按键 (前 ${minOf(settings.extraKeysRow1.size, 8)} 个手机竖屏自适应首屏展示)",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "第二行: 已启用 ${settings.extraKeysRow2.size} 个按键 (尺寸与第一行严格同步对齐)",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.resetExtraKeysToDefault()
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("重置为默认布局", fontSize = 12.sp)
                            }

                            if (onOpenExtraKeysCustomization != null) {
                                Button(
                                    onClick = onOpenExtraKeysCustomization,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LocalSshColors.current.accent,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("自定义排版", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 7. 后台长连接保活与系统权限
                val context = androidx.compose.ui.platform.LocalContext.current
                var isIgnoringBattery by remember { mutableStateOf(io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.isIgnoringBatteryOptimizations(context)) }
                var isNotificationGranted by remember { mutableStateOf(io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.isNotificationPermissionGranted(context)) }
                var showOemGuideDialog by remember { mutableStateOf(false) }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LocalSshColors.current.success.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    androidx.compose.material.icons.Icons.Default.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = LocalSshColors.current.success
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("后台长连接保活与系统权限", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("防止切至后台或锁屏时 SSH 会话被系统休眠中断", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 电池优化状态行
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "电池优化白名单 (无限制后台)",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (isIgnoringBattery) LocalSshColors.current.successContainer else MaterialTheme.colorScheme.errorContainer,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isIgnoringBattery) "已豁免" else "受限",
                                            fontSize = 10.sp,
                                            color = if (isIgnoringBattery) LocalSshColors.current.success else MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text("允许应用在息屏和后台持续持有 Socket 与 CPU 唤醒锁", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!isIgnoringBattery) {
                                Button(
                                    onClick = {
                                        io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.requestIgnoreBatteryOptimizations(context)
                                        isIgnoringBattery = io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.isIgnoringBatteryOptimizations(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("申请白名单", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 通知权限状态行
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "前台常驻通知权限",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (isNotificationGranted) LocalSshColors.current.successContainer else MaterialTheme.colorScheme.errorContainer,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isNotificationGranted) "已授权" else "未开启",
                                            fontSize = 10.sp,
                                            color = if (isNotificationGranted) LocalSshColors.current.success else MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text("Android 16 前台保活服务常驻通知显示", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!isNotificationGranted) {
                                Button(
                                    onClick = {
                                        io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.openNotificationSettings(context)
                                        isNotificationGranted = io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.isNotificationPermissionGranted(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LocalSshColors.current.warning,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("去开启通知", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 厂商系统防杀指南按钮
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { showOemGuideDialog = true },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(
                                    androidx.compose.material.icons.Icons.Default.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("查看本机系统后台防杀指南", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (showOemGuideDialog) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showOemGuideDialog = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    androidx.compose.material.icons.Icons.Default.Security,
                                    contentDescription = null,
                                    tint = LocalSshColors.current.success,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("系统后台保活锁定指南", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        text = {
                            Column {
                                Text(
                                    text = io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.getOemKeepAliveGuide(),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "提示：国内定制系统（如 ColorOS、HyperOS、OriginOS 等）策略激进，将应用在多任务中锁定并关闭省电限制，可确保断线重连与后台 Socket 零休眠。",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.5.sp
                                )
                            }
                        },
                        confirmButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = {
                                        io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.openAppSettings(context)
                                        showOemGuideDialog = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary)
                                ) {
                                    Text("应用详情页", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        io.github.frank94chan.bastionterm.feature.hosts.permission.KeepAlivePermissionHelper.openOemBatteryStrategySettings(context)
                                        showOemGuideDialog = false
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                    containerColor = LocalSshColors.current.success,
                                    contentColor = LocalSshColors.current.onSuccess
                                ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("直达深度省电配置", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { showOemGuideDialog = false }
                            ) {
                                Text("我知道了", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
