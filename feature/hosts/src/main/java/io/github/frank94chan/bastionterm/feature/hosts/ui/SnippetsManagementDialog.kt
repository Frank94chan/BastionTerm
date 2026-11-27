package io.github.frank94chan.bastionterm.feature.hosts.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.frank94chan.bastionterm.core.model.Snippet
import java.util.UUID
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors

/**
 * 全屏代码片段管理中心 (Snippets Management)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnippetsManagementDialog(
    snippets: List<Snippet>,
    onDismiss: () -> Unit,
    viewModel: SnippetsManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var editingSnippet by remember { mutableStateOf<Snippet?>(null) }
    var showAddOrEditDialog by remember { mutableStateOf(false) }
    var snippetToDelete by remember { mutableStateOf<Snippet?>(null) }

    val allTags = remember(snippets) {
        snippets.flatMap { it.tags }.distinct().filter { it.isNotBlank() }
    }

    val filteredSnippets = remember(snippets, searchQuery, selectedTag) {
        snippets.filter { snippet ->
            val matchesSearch = searchQuery.isBlank() ||
                    snippet.title.contains(searchQuery, ignoreCase = true) ||
                    snippet.command.contains(searchQuery, ignoreCase = true) ||
                    snippet.description.contains(searchQuery, ignoreCase = true) ||
                    snippet.tags.any { it.contains(searchQuery, ignoreCase = true) }
            val matchesTag = selectedTag == null || selectedTag in snippet.tags
            matchesSearch && matchesTag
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
                    title = "代码片段管理 (Snippets)",
                    subtitle = "共 ${snippets.size} 个常用命令与运维脚本",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                editingSnippet = null
                                showAddOrEditDialog = true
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
                            Text("新建片段", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // 搜索栏
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索代码片段标题、命令内容、说明或标签...", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "清空",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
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

                // 标签快速筛选栏
                if (allTags.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactOptionChip(
                            selected = selectedTag == null,
                            label = "全部 (${snippets.size})",
                            onClick = { selectedTag = null }
                        )

                        allTags.forEach { tag ->
                            val isSelected = selectedTag == tag
                            val count = snippets.count { tag in it.tags }
                            CompactOptionChip(
                                selected = isSelected,
                                label = "#$tag ($count)",
                                accentBorderColor = if (isSelected) LocalSshColors.current.accent else null,
                                accentTextColor = if (isSelected) LocalSshColors.current.accent else null,
                                onClick = { selectedTag = if (isSelected) null else tag }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                // 代码片段列表
                if (filteredSnippets.isEmpty()) {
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
                                Icons.Default.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(64.dp)
                            )
                            Text(
                                text = if (searchQuery.isNotBlank() || selectedTag != null) "未找到匹配的代码片段" else "暂无代码片段，点击右上角新建",
                                color = MaterialTheme.colorScheme.outline,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(filteredSnippets, key = { it.id }, contentType = { "snippet_card" }) { snippet ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(11.dp)) {
                                    // 标题栏与操作
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Code,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(10.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = snippet.title,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (snippet.description.isNotBlank()) {
                                                    Text(
                                                        text = snippet.description,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            // 复制按钮
                                            IconButton(
                                                onClick = {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    val clip = ClipData.newPlainText("snippet", snippet.command)
                                                    clipboard.setPrimaryClip(clip)
                                                    Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.ContentCopy,
                                                    contentDescription = "复制命令",
                                                    tint = LocalSshColors.current.info,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            // 编辑按钮
                                            IconButton(
                                                onClick = {
                                                    editingSnippet = snippet
                                                    showAddOrEditDialog = true
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    contentDescription = "编辑",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            // 删除按钮
                                            IconButton(
                                                onClick = { snippetToDelete = snippet },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "删除",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // 代码/命令高亮容器
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = snippet.command,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.5.sp,
                                            color = LocalSshColors.current.success,
                                            lineHeight = 17.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            maxLines = 6,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // 底部标签 Chip
                                    if (snippet.tags.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            snippet.tags.forEach { tag ->
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = LocalSshColors.current.accent.copy(alpha = 0.15f),
                                                    border = BorderStroke(0.5.dp, LocalSshColors.current.accent.copy(alpha = 0.4f))
                                                ) {
                                                    Text(
                                                        text = "#$tag",
                                                        fontSize = 11.sp,
                                                        color = LocalSshColors.current.accent,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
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
    }

    // 编辑/新建代码片段对话框
    if (showAddOrEditDialog) {
        EditSnippetDialog(
            snippet = editingSnippet,
            onDismiss = { showAddOrEditDialog = false },
            onSave = { saved ->
                viewModel.saveSnippet(saved)
                showAddOrEditDialog = false
            }
        )
    }

    // 删除确认对话框
    if (snippetToDelete != null) {
        AlertDialog(
            onDismissRequest = { snippetToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("删除代码片段") },
            text = { Text("确定要删除代码片段「${snippetToDelete?.title}」吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        snippetToDelete?.let { viewModel.deleteSnippet(it) }
                        snippetToDelete = null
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
                TextButton(onClick = { snippetToDelete = null }) { Text("取消") }
            }
        )
    }
}

/**
 * 全屏代码片段编辑/新建页面
 * 全面适配三大金刚导航栏与软键盘，使用显式标题杜绝输入框文字重叠
 */
@Composable
fun EditSnippetDialog(
    snippet: Snippet?,
    onDismiss: () -> Unit,
    onSave: (Snippet) -> Unit
) {
    var title by remember { mutableStateOf(snippet?.title ?: "") }
    var command by remember { mutableStateOf(snippet?.command ?: "") }
    var description by remember { mutableStateOf(snippet?.description ?: "") }
    var tagsString by remember { mutableStateOf(snippet?.tags?.joinToString(", ") ?: "") }

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = if (snippet != null) "编辑代码片段" else "新建代码片段",
                    subtitle = if (snippet != null) "修改常用指令与执行脚本模板" else "创建可复用的终端指令与登录脚本",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = {
                                val tags = tagsString.split(",", "，", " ").map { it.trim() }.filter { it.isNotBlank() }
                                val newSnippet = Snippet(
                                    id = snippet?.id ?: UUID.randomUUID().toString(),
                                    title = title.trim().ifBlank { "未命名代码片段" },
                                    command = command.replace("\r\n", "\n"),
                                    description = description.trim(),
                                    tags = tags,
                                    isMacro = snippet?.isMacro ?: false
                                )
                                onSave(newSnippet)
                            },
                            enabled = command.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("保存片段", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. 片段标题
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "片段标题 *",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("如: Docker 重启所有容器 / 交换机巡检", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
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
                }

                // 2. 执行命令 / 脚本内容
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "执行命令 / 脚本内容 *",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // 宏控制快捷插入栏 (复用共享 MacroControlChipsRow)
                    MacroControlChipsRow { macro ->
                        command = if (command.isEmpty()) {
                            macro
                        } else if (command.endsWith("\n")) {
                            command + macro
                        } else {
                            "$command\n$macro"
                        }
                    }

                    OutlinedTextField(
                        value = command,
                        onValueChange = { command = it },
                        placeholder = { Text("例如:\nsystem-view\ndisplay current-configuration\n[DELAY:1s]\n[SPACE]\n[ENTER]", color = MaterialTheme.colorScheme.outline) },
                        minLines = 5,
                        maxLines = 12,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = LocalSshColors.current.success
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false
                        ),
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

                    Text(
                        text = "💡 交换机/路由与自动化技巧：支持直接输入空行（发送回车）或空格行（发送空格）；针对 --More-- 分页，可直接插入 [SPACE] 宏翻页，或配合 [DELAY:1s] 延时等待长命令生成。",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp
                    )
                }

                // 3. 使用说明 / 备注
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "使用说明 / 备注 (可选)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        placeholder = { Text("简述此命令的作用、适用环境与注意事项", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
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

                // 4. 分类标签
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "分类标签 (可选)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = tagsString,
                        onValueChange = { tagsString = it },
                        placeholder = { Text("逗号分隔，如: 登录脚本, Docker, 常用, 运维", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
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
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
