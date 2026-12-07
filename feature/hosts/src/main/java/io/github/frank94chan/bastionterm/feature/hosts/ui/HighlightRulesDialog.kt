package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.toColorInt
import io.github.frank94chan.bastionterm.core.designsystem.components.bestContentColor
import io.github.frank94chan.bastionterm.core.designsystem.components.rememberParsedColor
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import java.util.UUID
import java.util.regex.Pattern

/**
 * 全屏关键词与正则文本高亮规则管理中心（支持分组筛选与全屏操作）
 */
@Composable
fun HighlightRulesDialog(
    onDismiss: () -> Unit,
    viewModel: HighlightRulesViewModel = hiltViewModel()
) {
    val initialRules by viewModel.rulesFlow.collectAsState()
    val rules = remember(initialRules) { mutableStateListOf(*initialRules.toTypedArray()) }
    val customGroups = remember { mutableStateListOf<String>() }
    var selectedGroup by remember { mutableStateOf("全部") }
    var editingRule by remember { mutableStateOf<HighlightRule?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var newGroupNameInput by remember { mutableStateOf("") }
    var ruleToDelete by remember { mutableStateOf<HighlightRule?>(null) }

    // 动态响应式计算所有分组列表（确保即时自动生成新分组按钮并避免频繁无谓重组计算）
    val allGroups = remember(rules.toList(), customGroups.toList()) {
        val ruleGroups = rules.map { it.groupName.trim() }
            .filter { it.isNotBlank() && it != "默认分组" }
        val combined = (ruleGroups + customGroups).distinct()
        listOf("全部", "默认分组") + combined
    }

    val displayedRules = remember(rules.toList(), selectedGroup) {
        if (selectedGroup == "全部") {
            rules.toList()
        } else {
            rules.filter { it.groupName.ifBlank { "默认分组" } == selectedGroup }
        }
    }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = "关键词与正则高亮",
                    subtitle = "实时匹配终端输出并进行动态高亮渲染",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                editingRule = null
                                showEditDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("添加规则", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                // 分组横向筛选栏（全量对齐 30dp CompactOptionChip）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    allGroups.forEach { grp ->
                        CompactOptionChip(
                            selected = selectedGroup == grp,
                            label = grp,
                            onClick = { selectedGroup = grp }
                        )
                    }

                    // + 新建分组 快捷芯片（等高 30dp）
                    CompactOptionChip(
                        selected = false,
                        label = "新建分组",
                        leadingIcon = Icons.Default.Add,
                        accentBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        accentTextColor = MaterialTheme.colorScheme.primary,
                        onClick = {
                            newGroupNameInput = ""
                            showCreateGroupDialog = true
                        }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (displayedRules.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.Highlight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(64.dp)
                            )
                            Text("当前分组无高亮规则，点击右上角添加", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayedRules, key = { it.id }, contentType = { "highlight_card" }) { rule ->
                            val index = rules.indexOfFirst { it.id == rule.id }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    // 头部：紧凑开关、规则名、徽章、编辑删除
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Switch(
                                            checked = rule.isEnabled,
                                            onCheckedChange = { checked ->
                                                if (index >= 0) {
                                                    rules[index] = rules[index].copy(isEnabled = checked)
                                                    viewModel.saveRules(rules.toList())
                                                }
                                            },
                                            modifier = Modifier.scale(0.72f),
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                        )

                                        Spacer(modifier = Modifier.width(4.dp))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = rule.name,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                color = if (rule.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )

                                            // 分组徽章
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = rule.groupName.ifBlank { "默认分组" },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }

                                            if (rule.isRegex) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = LocalSshColors.current.accent.copy(alpha = 0.2f)
                                                ) {
                                                    Text(
                                                        text = "REGEX",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = LocalSshColors.current.accent,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            if (rule.isCaseSensitive) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = LocalSshColors.current.warning.copy(alpha = 0.2f)
                                                ) {
                                                    Text(
                                                        text = "Aa",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = LocalSshColors.current.warning,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                editingRule = rule
                                                showEditDialog = true
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "编辑",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { ruleToDelete = rule },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "删除",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // 模式渲染框
                                    val parsedFg = rememberParsedColor(rule.fgColorHex, MaterialTheme.colorScheme.onSurface)
                                    val parsedBg = rememberParsedColor(rule.bgColorHex, Color.Transparent)

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "模式:",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.outline,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = parsedBg,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = rule.pattern,
                                                    fontSize = 12.sp,
                                                    color = parsedFg,
                                                    fontWeight = if (rule.isBold) FontWeight.Bold else FontWeight.Normal,
                                                    textDecoration = if (rule.isUnderline) TextDecoration.Underline else TextDecoration.None,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 新建分组弹窗
    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            icon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("新建规则分组", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("输入分组名称，如: 系统日志、网络监控、数据库操作", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = newGroupNameInput,
                        onValueChange = { newGroupNameInput = it },
                        placeholder = { Text("分组名称", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newGroupNameInput.trim()
                        if (trimmed.isNotBlank() && trimmed != "全部" && trimmed != "默认分组") {
                            if (!customGroups.contains(trimmed)) {
                                customGroups.add(trimmed)
                            }
                            selectedGroup = trimmed
                        }
                        showCreateGroupDialog = false
                    },
                    enabled = newGroupNameInput.trim().isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("创建", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    }

    // 新增/编辑规则弹窗
    if (showEditDialog) {
        EditHighlightRuleDialog(
            rule = editingRule,
            defaultGroup = selectedGroup,
            existingGroups = allGroups.filter { it != "全部" },
            onDismiss = { showEditDialog = false },
            onSave = { savedRule ->
                val existingIndex = rules.indexOfFirst { it.id == savedRule.id }
                if (existingIndex >= 0) {
                    rules[existingIndex] = savedRule
                } else {
                    rules.add(savedRule)
                }
                val grp = savedRule.groupName.trim().ifBlank { "默认分组" }
                if (grp != "默认分组" && !customGroups.contains(grp)) {
                    customGroups.add(grp)
                }
                selectedGroup = grp
                viewModel.saveRules(rules.toList())
                showEditDialog = false
            }
        )
    }

    // 删除规则确认
    if (ruleToDelete != null) {
        AlertDialog(
            onDismissRequest = { ruleToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("删除高亮规则") },
            text = { Text("确定要删除规则「${ruleToDelete?.name}」吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        ruleToDelete?.let { target ->
                            rules.removeAll { it.id == target.id }
                            viewModel.saveRules(rules.toList())
                        }
                        ruleToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("确认删除", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { ruleToDelete = null }) { Text("取消") }
            }
        )
    }
}

/**
 * 修复排版与渲染错误后的高亮规则编辑/新建全屏页面
 * 全面适配三大金刚导航栏与输入法上边界自适应，使用显式标题标签彻底杜绝输入框与文本重叠
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditHighlightRuleDialog(
    rule: HighlightRule?,
    defaultGroup: String = "默认分组",
    existingGroups: List<String> = listOf("默认分组"),
    onDismiss: () -> Unit,
    onSave: (HighlightRule) -> Unit
) {
    var name by remember { mutableStateOf(rule?.name ?: "") }
    var groupName by remember { mutableStateOf(rule?.groupName ?: if (defaultGroup != "全部") defaultGroup else "默认分组") }
    var pattern by remember { mutableStateOf(rule?.pattern ?: "") }
    var isRegex by remember { mutableStateOf(rule?.isRegex ?: true) }
    var isCaseSensitive by remember { mutableStateOf(rule?.isCaseSensitive ?: false) }
    var fgColorHex by remember { mutableStateOf(rule?.fgColorHex ?: "#FF1744") }
    var bgColorHex by remember { mutableStateOf(rule?.bgColorHex) }
    var isBold by remember { mutableStateOf(rule?.isBold ?: true) }
    var isUnderline by remember { mutableStateOf(rule?.isUnderline ?: false) }

    var showCustomFgDialog by remember { mutableStateOf(false) }
    var customFgInput by remember { mutableStateOf(fgColorHex) }

    var showCustomBgDialog by remember { mutableStateOf(false) }
    var customBgInput by remember { mutableStateOf(bgColorHex ?: "") }
    var showFullRegexDialog by remember { mutableStateOf(false) }

    // 丰富高亮前景色系（更亮眼、荧光、霓虹、高对比色彩）
    val presetFgColors = listOf(
        // 鲜亮红 / 霓虹粉红
        "#FF1744" to "荧光亮红",
        "#F38BA8" to "珊瑚绯红",
        "#FF5252" to "炽热火红",
        "#FF4081" to "霓虹玫粉",
        "#F7768E" to "东京粉红",
        "#FF6090" to "芭比亮粉",

        // 耀眼橙 / 柠檬金黄
        "#FF9100" to "电光耀橙",
        "#FAB387" to "暖落日橙",
        "#FFAB00" to "金耀暖黄",
        "#FFEA00" to "柠檬高光黄",
        "#F9E2AF" to "琥珀奶油黄",
        "#E5C07B" to "复古麦黄",

        // 极客绿 / 翡翠青绿
        "#00E676" to "荧光翠绿",
        "#50FA7B" to "极客亮绿",
        "#76FF03" to "激光霓虹绿",
        "#A6E3A1" to "春日嫩绿",
        "#69F0AE" to "薄荷青绿",
        "#73DACA" to "青碧玉绿",

        // 赛博青 / 冰晶天蓝
        "#00E5FF" to "赛博青蓝",
        "#00B0FF" to "电光湛蓝",
        "#80D8FF" to "极光冰蓝",
        "#89B4FA" to "天幕亮蓝",
        "#38BDF8" to "晴空晴蓝",
        "#94E2D5" to "碧海青",

        // 炫彩紫 / 霓虹洋红
        "#D500F9" to "炫彩幻紫",
        "#BD93F9" to "极光亮紫",
        "#CBA6F7" to "薰衣草紫",
        "#E040FB" to "霓虹洋红",
        "#BB9AF7" to "夜幕柔紫",

        // 纯净黑白灰
        "#FFFFFF" to "纯净高光白",
        "#E2E8F0" to "冰晶浅白",
        "#94A3B8" to "中性银灰"
    )

    // 丰富高亮背景底色（沉浸深色底 + 鲜明警示高亮底色）
    val presetBgColors = listOf(
        // 无底色
        null to "无背景",

        // 沉浸深底色 (Subtle Dark)
        "#450A0A" to "暗夜深红",
        "#422006" to "焦糖深橙",
        "#3B2D05" to "沉香深黄",
        "#052E16" to "墨翡深绿",
        "#083344" to "深海青蓝",
        "#172554" to "深空湛蓝",
        "#3B0764" to "暗夜幽紫",
        "#4A044E" to "深品红底",
        "#27272A" to "玄武深灰",

        // 亮色 / 高对比警示高亮底色 (Vibrant Badges)
        "#DC2626" to "警示鲜红",
        "#EA580C" to "炽焰亮橙",
        "#CA8A04" to "警示金黄",
        "#16A34A" to "通报翠绿",
        "#0891B2" to "高亮青蓝",
        "#2563EB" to "高亮皇家蓝",
        "#9333EA" to "耀眼极光紫",
        "#DB2777" to "亮丽洋红",
        "#E2E8F0" to "白昼高光底"
    )

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                val regexValidationError = remember(pattern, isRegex) {
                    if (!isRegex || pattern.isBlank()) null
                    else try {
                        Pattern.compile(pattern.trim())
                        null
                    } catch (e: Exception) {
                        e.localizedMessage ?: "正则表达式语法错误"
                    }
                }
                CompactDialogTopBar(
                    title = if (rule != null) "编辑高亮规则" else "添加高亮规则",
                    subtitle = if (rule != null) "修改关键词匹配与高亮色彩" else "配置新的终端关键词匹配规则",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                val newRule = HighlightRule(
                                    id = rule?.id ?: UUID.randomUUID().toString(),
                                    name = name.trim().ifBlank { "高亮规则" },
                                    groupName = groupName.trim().ifBlank { "默认分组" },
                                    pattern = pattern.trim(),
                                    isRegex = isRegex,
                                    isCaseSensitive = isCaseSensitive,
                                    fgColorHex = fgColorHex,
                                    bgColorHex = bgColorHex,
                                    isBold = isBold,
                                    isUnderline = isUnderline,
                                    isEnabled = rule?.isEnabled ?: true
                                )
                                onSave(newRule)
                            },
                            enabled = pattern.isNotBlank() && regexValidationError == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("保存规则", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // 1. 规则名称
                Text(
                    text = "规则名称 *",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("如: 关键错误日志 / 成功提示", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 2. 所属分组
                Text(
                    text = "所属分组",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    placeholder = { Text("如: 系统日志 / 运维 / 开发调试", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )

                if (existingGroups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        existingGroups.forEach { grp ->
                            CompactOptionChip(
                                selected = groupName == grp,
                                label = grp,
                                onClick = { groupName = grp }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 3. 匹配表达式/关键词
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isRegex) "匹配正则表达式 *" else "匹配普通关键词文本 *",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = { showFullRegexDialog = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            Icons.Default.Fullscreen,
                            contentDescription = "全屏查看",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("放大完整编辑", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                }
                val patternSyntaxError = remember(pattern, isRegex) {
                    val trimmed = pattern.trim()
                    when {
                        trimmed.length > 512 -> "表达式长度不能超过 512 个字符"
                        !isRegex || trimmed.isEmpty() -> null
                        else -> try {
                            Pattern.compile(trimmed)
                            null
                        } catch (e: Exception) {
                            "正则语法无效: ${e.localizedMessage ?: "请检查括号或转义符"}"
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    isError = patternSyntaxError != null,
                    supportingText = patternSyntaxError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    },
                    placeholder = {
                        Text(
                            if (isRegex) "如: \\b(ERROR|FATAL|EXCEPTION)\\b" else "如: ERROR",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.outline
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = LocalSshColors.current.success
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showFullRegexDialog = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Fullscreen,
                                contentDescription = "展开查看/编辑完整表达式",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = LocalSshColors.current.success,
                        unfocusedTextColor = LocalSshColors.current.success
                    )
                )

                if (showFullRegexDialog) {
                    FullRegexExpressionDialog(
                        initialPattern = pattern,
                        isRegex = isRegex,
                        onDismiss = { showFullRegexDialog = false },
                        onConfirm = { updated ->
                            pattern = updated
                            showFullRegexDialog = false
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 4. 匹配与排版选项
                Text("匹配与排版选项", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(5.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompactOptionChip(
                        selected = isRegex,
                        label = "正则匹配",
                        accentBorderColor = if (isRegex) LocalSshColors.current.accent else null,
                        accentTextColor = if (isRegex) LocalSshColors.current.accent else null,
                        onClick = { isRegex = !isRegex }
                    )
                    CompactOptionChip(
                        selected = isCaseSensitive,
                        label = "区分大小写",
                        accentBorderColor = if (isCaseSensitive) LocalSshColors.current.warning else null,
                        accentTextColor = if (isCaseSensitive) LocalSshColors.current.warning else null,
                        onClick = { isCaseSensitive = !isCaseSensitive }
                    )
                    CompactOptionChip(
                        selected = isBold,
                        label = "粗体展示",
                        onClick = { isBold = !isBold }
                    )
                    CompactOptionChip(
                        selected = isUnderline,
                        label = "下划线",
                        accentBorderColor = if (isUnderline) LocalSshColors.current.info else null,
                        accentTextColor = if (isUnderline) LocalSshColors.current.info else null,
                        onClick = { isUnderline = !isUnderline }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 5. 文字前景色选取
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("文字前景色（高亮亮色）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text(
                        text = "当前: $fgColorHex",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetFgColors.forEach { (colorHex, name) ->
                        val isSelected = fgColorHex.equals(colorHex, ignoreCase = true)
                        val colorParsed = rememberParsedColor(colorHex, MaterialTheme.colorScheme.onSurface)

                        Surface(
                            shape = CircleShape,
                            color = colorParsed,
                            border = BorderStroke(if (isSelected) 3.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                            shadowElevation = if (isSelected) 4.dp else 0.dp,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { fgColorHex = colorHex }
                        ) {
                            if (isSelected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = name,
                                        tint = colorParsed.bestContentColor(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 自定义色值按钮
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                customFgInput = fgColorHex
                                showCustomFgDialog = true
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Palette,
                                contentDescription = "自定义前景色",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 6. 背景底色选取
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("背景底色（深色沉浸 / 亮色警示）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (bgColorHex != null) "当前: $bgColorHex" else "当前: 无底色",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetBgColors.forEach { (colorHex, label) ->
                        val isSelected = (bgColorHex == null && colorHex == null) || (bgColorHex != null && bgColorHex.equals(colorHex, ignoreCase = true))
                        val bgParsed = rememberParsedColor(colorHex, Color.Transparent)

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { bgColorHex = colorHex }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (colorHex != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(bgParsed)
                                            .border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                }
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    // 自定义底色
                    val isCustomSelected = bgColorHex != null && presetBgColors.none { it.first.equals(bgColorHex, ignoreCase = true) }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCustomSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, if (isCustomSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                customBgInput = bgColorHex ?: ""
                                showCustomBgDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Palette,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "自定义底色",
                                fontSize = 11.5.sp,
                                color = if (isCustomSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isCustomSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 7. 实时效果预览卡片
                val parsedFg = rememberParsedColor(fgColorHex, MaterialTheme.colorScheme.error)
                val parsedBg = rememberParsedColor(bgColorHex, Color.Transparent)

                Text("终端实时渲染效果预览", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "[10:30:15] [systemd] Service worker starting...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[10:30:16] [event] ",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = parsedBg,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = pattern.ifBlank { "MATCHED_TEXT" },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                    color = parsedFg,
                                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                                    textDecoration = if (isUnderline) TextDecoration.Underline else TextDecoration.None,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "in proc",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "[10:30:17] [worker] Connection established.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // 自定义前景色弹窗
    if (showCustomFgDialog) {
        var customFgError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showCustomFgDialog = false },
            icon = { Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("自定义文字前景色", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("请输入 6 位 Hex 颜色代码（支持格式如 #FF007F 或 FF007F）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = customFgInput,
                        onValueChange = {
                            customFgInput = it
                            customFgError = null
                        },
                        isError = customFgError != null,
                        supportingText = customFgError?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) } },
                        placeholder = { Text("#FF1744", color = MaterialTheme.colorScheme.outline) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = customFgInput.trim()
                        val formatted = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
                        try {
                            formatted.toColorInt()
                            fgColorHex = formatted.uppercase()
                            showCustomFgDialog = false
                        } catch (_: Exception) {
                            customFgError = "Hex 颜色格式非法，请输入如 #FF1744"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("应用", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomFgDialog = false }) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    }

    // 自定义背景底色弹窗
    if (showCustomBgDialog) {
        var customBgError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showCustomBgDialog = false },
            icon = { Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("自定义背景底色", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("请输入 6 位 Hex 颜色代码（支持格式如 #172554 或 172554，留空则为无背景）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = customBgInput,
                        onValueChange = {
                            customBgInput = it
                            customBgError = null
                        },
                        isError = customBgError != null,
                        supportingText = customBgError?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) } },
                        placeholder = { Text("#450A0A 或 留空", color = MaterialTheme.colorScheme.outline) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = customBgInput.trim()
                        if (trimmed.isEmpty()) {
                            bgColorHex = null
                            showCustomBgDialog = false
                        } else {
                            val formatted = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
                            try {
                                formatted.toColorInt()
                                bgColorHex = formatted.uppercase()
                                showCustomBgDialog = false
                            } catch (_: Exception) {
                                customBgError = "Hex 颜色格式非法，请输入如 #450A0A"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("应用", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomBgDialog = false }) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    }
}

/**
 * 放大展开查看与编辑完整正则表达式的大文本弹窗
 * 支持超长复杂表达式多行展示、快捷正则符号插入、语法说明、复制与清空
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullRegexExpressionDialog(
    initialPattern: String,
    isRegex: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var patternText by remember { mutableStateOf(initialPattern) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemClipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager

    val quickTokens = listOf(
        "\\b" to "单词边界",
        "|" to "或条件",
        ".*" to "任意字符",
        "[0-9]+" to "纯数字",
        "[a-zA-Z]+" to "纯字母",
        "(?i)" to "忽略大小写",
        "^" to "行首",
        "$" to "行尾",
        "\\s+" to "空白符",
        "\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}" to "IPv4",
        "(?:...)" to "非捕获分组"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isRegex) "正则表达式完整编辑" else "关键词匹配文本完整编辑",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "支持多行超长文本完整查看与快捷符号插入",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = patternText,
                    onValueChange = { patternText = it },
                    placeholder = {
                        Text(
                            text = if (isRegex) "在此输入或粘贴完整正则表达式，如：\n\\b(ERROR|FATAL|EXCEPTION|CRITICAL)\\b" else "输入关键词文本",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.outline,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
                    minLines = 6,
                    maxLines = 12,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        color = LocalSshColors.current.success,
                        lineHeight = 20.sp
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = LocalSshColors.current.success,
                        unfocusedTextColor = LocalSshColors.current.success
                    )
                )

                // 快捷正则符号插入栏
                if (isRegex) {
                    Text("快捷符号插入:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickTokens.forEach { (token, desc) ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { patternText += token }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = token,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = desc,
                                        fontSize = 9.5.sp,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }
                }

                // 辅助操作：清空与复制
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { patternText = "" },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("清空", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(
                        onClick = {
                            systemClipboard.setPrimaryClip(android.content.ClipData.newPlainText("regex_pattern", patternText))
                            android.widget.Toast.makeText(context, "已复制到剪贴板", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("复制", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(patternText)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("完成并应用", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("取消", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp)
    )
}
