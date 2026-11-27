package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.font.TerminalFontRepository
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.designsystem.theme.SelectionVisualColors
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorScheme
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorSchemes
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults

@Composable
internal fun CompactSettingSubCard(
    title: String,
    trailingBadge: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                trailingBadge?.invoke()
            }
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
internal fun CompactOptionChip(
    selected: Boolean,
    label: String,
    enabled: Boolean = true,
    leadingDotColor: Color? = null,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color? = null,
    accentContainerColor: Color? = null,
    accentBorderColor: Color? = null,
    accentTextColor: Color? = null,
    trailingIcon: ImageVector = Icons.Default.Close,
    trailingContentDescription: String = "删除自定义字体",
    onTrailingClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        accentBorderColor != null -> accentBorderColor
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        accentContainerColor != null -> accentContainerColor
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val textColor = when {
        selected -> MaterialTheme.colorScheme.primary
        accentTextColor != null -> accentTextColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .height(30.dp)
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingDotColor != null) {
                Surface(
                    shape = CircleShape,
                    color = leadingDotColor,
                    modifier = Modifier.size(9.dp)
                ) {}
            }
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingIconTint ?: textColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
            if (onTrailingClick != null) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable(enabled = enabled, onClick = onTrailingClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = trailingContentDescription,
                        tint = textColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * 供批量编辑卡片使用的紧凑勾选头，避免原生 Checkbox 48dp 热区造成的行间过多空白。
 */
@Composable
internal fun BatchToggleHeaderRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier
                    .size(26.dp)
                    .scale(0.85f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing?.invoke()
    }
}

/**
 * 单机与批量脚本编辑共用的快捷宏控制按钮栏（全部采用 30dp CompactOptionChip）。
 */
@Composable
internal fun MacroControlChipsRow(onAppendMacro: (String) -> Unit) {
    val sshColors = LocalSshColors.current
    val macros = listOf(
        Triple("[SPACE]", "+ 空格翻页 [SPACE]", MaterialTheme.colorScheme.primary),
        Triple("[ENTER]", "+ 回车 [ENTER]", sshColors.success),
        Triple("[DELAY:1s]", "+ 延时1秒 [DELAY:1s]", sshColors.warning),
        Triple("[DELAY:2s]", "+ 延时2秒 [DELAY:2s]", sshColors.warning),
        Triple("^C", "+ 中断 ^C", MaterialTheme.colorScheme.error),
        Triple("^Z", "+ 退出 ^Z", MaterialTheme.colorScheme.error)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        macros.forEach { (macro, label, tint) ->
            CompactOptionChip(
                selected = false,
                label = label,
                accentContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                accentBorderColor = tint.copy(alpha = 0.5f),
                accentTextColor = tint,
                onClick = { onAppendMacro(macro) }
            )
        }
    }
}

/**
 * 全屏二级页面通用紧凑顶栏：固定最小内容高度 (48.dp)，消除不同页签有/无右侧按钮导致的顶栏高度跳变。
 */
@Composable
internal fun CompactDialogTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (actions != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        }
    }
}

/**
 * 通用紧凑带边框图标切换栏（支持单行等分如凭据中心 3 Tab，或 3 列网格如主机编辑 6 Tab），
 * 水平居中排版 Icon(14dp) + 文字，消除 Material 3 PrimaryTabRow 垂直堆叠造成的多余顶部空白。
 */
@Composable
internal fun CompactPillTabBar(
    tabs: List<Pair<String, ImageVector>>,
    selectedIndex: Int,
    columnsPerRow: Int = 3,
    onSelect: (Int) -> Unit,
    showBottomDivider: Boolean = true
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            tabs.chunked(columnsPerRow.coerceAtLeast(1)).forEachIndexed { rowIdx, rowTabs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowTabs.forEachIndexed { colIdx, (title, tabIcon) ->
                        val tabIndex = rowIdx * columnsPerRow + colIdx
                        val isSelected = selectedIndex == tabIndex
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onSelect(tabIndex) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = tabIcon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = title,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            if (showBottomDivider) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

/**
 * 便捷入口：直接根据配色方案名称、字体名称、字号与选区高亮配置解析并渲染实时终端模拟器。
 */
@Composable
internal fun TerminalAppearanceSimulatorBox(
    colorSchemeName: String,
    fontName: String?,
    fontSizeSp: Float,
    selectionStyle: SelectionHighlightStyle = SelectionHighlightStyle.THEME_ACCENT,
    selectionAlphaPercent: Int = 65
) {
    val context = LocalContext.current
    val effectiveFont = fontName?.takeIf { it.isNotBlank() } ?: TerminalFontDefaults.SYSTEM_MONOSPACE
    val scheme = remember(colorSchemeName) { TerminalColorSchemes.resolve(colorSchemeName) }
    val selectionVisuals = remember(scheme, selectionStyle, selectionAlphaPercent) {
        TerminalColorSchemes.resolveSelectionVisuals(
            scheme = scheme,
            style = selectionStyle,
            alphaPercent = selectionAlphaPercent
        )
    }
    val selectedFgColor = remember(scheme, selectionVisuals) {
        Color(
            TerminalColorSchemes.pickContrastingForegroundArgb(
                originalFgArgb = scheme.foregroundArgb,
                selectionVisuals = selectionVisuals,
                themeBackgroundArgb = scheme.backgroundArgb
            )
        )
    }
    val fontFamily = remember(effectiveFont) {
        FontFamily(TerminalFontRepository.getTypeface(context, effectiveFont))
    }

    TerminalAppearanceSimulatorPreview(
        scheme = scheme,
        fontFamily = fontFamily,
        fontLabel = effectiveFont,
        fontSizeSp = fontSizeSp,
        selectionVisuals = selectionVisuals,
        selectedFgColor = selectedFgColor
    )
}

@Composable
internal fun TerminalAppearanceSimulatorPreview(
    scheme: TerminalColorScheme,
    fontFamily: FontFamily,
    fontLabel: String,
    fontSizeSp: Float,
    selectionVisuals: SelectionVisualColors,
    selectedFgColor: Color
) {
    val bgColor = Color(scheme.backgroundArgb)
    val fgColor = Color(scheme.foregroundArgb)
    val cursorColor = Color(scheme.cursorArgb)
    val red = Color(scheme.ansiPalette[1])
    val green = Color(scheme.ansiPalette[2])
    val yellow = Color(scheme.ansiPalette[3])
    val blue = Color(scheme.ansiPalette[4])
    val magenta = Color(scheme.ansiPalette[5])
    val cyan = Color(scheme.ansiPalette[6])
    val dim = Color(scheme.ansiPalette[8])
    val headerBg = Color(scheme.ansiPalette[0])
    val fontSize = fontSizeSp.sp
    val lineHeight = (fontSizeSp * 1.26f).sp

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部极窄标题条 + 8 色 ANSI 调色预览圆点
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "zsh · ${scheme.name} · $fontLabel (${fontSizeSp.toInt()}sp)",
                    fontSize = 10.sp,
                    color = Color(scheme.ansiPalette[7]).copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(1, 2, 3, 4, 5, 6, 7, 8).forEach { idx ->
                        Surface(
                            shape = CircleShape,
                            color = Color(scheme.ansiPalette[idx]),
                            modifier = Modifier.size(7.dp)
                        ) {}
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = green, fontWeight = FontWeight.Bold)) { append("[frank@gw-core]") }
                        withStyle(SpanStyle(color = cyan)) { append(" ~/deploy") }
                        withStyle(SpanStyle(color = magenta)) { append(" (main*)") }
                        withStyle(SpanStyle(color = fgColor)) { append(" \$ systemctl status") }
                    },
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    softWrap = false
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = green, fontWeight = FontWeight.Bold)) { append("[OK]") }
                        withStyle(SpanStyle(color = fgColor)) { append(" sshd.service ") }
                        withStyle(SpanStyle(color = blue)) { append("active(running)") }
                        withStyle(SpanStyle(color = dim)) { append("  # 14:32:08") }
                    },
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    softWrap = false
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = yellow, fontWeight = FontWeight.Bold)) { append("[WARN]") }
                        withStyle(SpanStyle(color = fgColor)) { append(" vty-idle=") }
                        withStyle(SpanStyle(color = yellow)) { append("300s") }
                        withStyle(SpanStyle(color = dim)) { append(" | ") }
                        withStyle(SpanStyle(color = cyan)) { append("rtt=14.2ms") }
                        withStyle(SpanStyle(color = dim)) { append(" keepalive=") }
                        withStyle(SpanStyle(color = green)) { append("on") }
                    },
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    softWrap = false
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = red, fontWeight = FontWeight.Bold)) { append("[ERR]") }
                        withStyle(SpanStyle(color = fgColor)) { append(" eth0.104: flap recovered ") }
                        withStyle(SpanStyle(color = dim)) { append("loss=") }
                        withStyle(SpanStyle(color = green)) { append("0.0%") }
                    },
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    softWrap = false
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ping -c 4 ",
                        fontFamily = fontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = fgColor,
                        softWrap = false
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Color(selectionVisuals.compositeBgArgb), RoundedCornerShape(2.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height((fontSizeSp + 3f).dp)
                                .background(Color(selectionVisuals.edgeArgb))
                        )
                        Text(
                            text = "192.168.10.254",
                            fontFamily = fontFamily,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = FontWeight.Medium,
                            color = selectedFgColor,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height((fontSizeSp + 3f).dp)
                                .background(Color(selectionVisuals.edgeArgb))
                        )
                    }
                    Text(
                        text = " # ",
                        fontFamily = fontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = dim,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .width((fontSizeSp * 0.55f).dp)
                            .height((fontSizeSp + 2f).dp)
                            .background(cursorColor.copy(alpha = 0.85f), RoundedCornerShape(1.dp))
                    )
                }
            }
        }
    }
}

/**
 * 供单机编辑与批量编辑复用的 VTY 防空闲踢线 (Anti-Idle) 覆写选择器。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AntiIdleOverrideSelector(
    globalDefaultMode: AntiIdleMode,
    globalDefaultIntervalSeconds: Int,
    modeOverride: AntiIdleMode?,
    onModeOverrideChange: (AntiIdleMode?) -> Unit,
    intervalOverrideSeconds: Int?,
    onIntervalOverrideChange: (Int?) -> Unit,
    customStringOverride: String,
    onCustomStringOverrideChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "VTY 防空闲踢线 (Anti-Idle)",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "默认跟随全局（${globalDefaultMode.label}）；连接华为 MA5800 / 交换机等易踢线设备可按需开启 NUL 防空闲",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CompactOptionChip(
                selected = modeOverride == null,
                label = "跟随全局 (${globalDefaultMode.label})",
                onClick = { onModeOverrideChange(null) }
            )
            AntiIdleMode.entries.forEach { option ->
                CompactOptionChip(
                    selected = modeOverride == option,
                    label = option.label,
                    onClick = { onModeOverrideChange(option) }
                )
            }
        }

        if (modeOverride != null && modeOverride != AntiIdleMode.PROTOCOL_ONLY) {
            Text(
                "防空闲触发间隔（未指定则跟随全局 ${globalDefaultIntervalSeconds}s）",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CompactOptionChip(
                    selected = intervalOverrideSeconds == null,
                    label = "跟随全局",
                    onClick = { onIntervalOverrideChange(null) }
                )
                listOf(60, 120, 180, 300).forEach { sec ->
                    CompactOptionChip(
                        selected = intervalOverrideSeconds == sec,
                        label = "${sec}s",
                        onClick = { onIntervalOverrideChange(sec) }
                    )
                }
            }
        }

        if (modeOverride == AntiIdleMode.CUSTOM_STRING) {
            OutlinedTextField(
                value = customStringOverride,
                onValueChange = onCustomStringOverrideChange,
                label = { Text("自定义防呆字符（留空跟随全局，支持 \\n / \\r / \\0）", fontSize = 11.5.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
