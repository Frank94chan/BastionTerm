package io.github.frank94chan.bastionterm.feature.hosts.ui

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.frank94chan.bastionterm.core.model.ImportConflictStrategy
import io.github.frank94chan.bastionterm.core.model.ImportedSessionItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportPreviewDialog(
    initialItems: List<ImportedSessionItem>,
    onDismiss: () -> Unit,
    onConfirmImport: (items: List<ImportedSessionItem>, strategy: ImportConflictStrategy) -> Unit
) {
    val items = remember { mutableStateListOf(*initialItems.toTypedArray()) }
    var selectedStrategy by remember { mutableStateOf(ImportConflictStrategy.SKIP) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredItems = remember(items.toList(), searchQuery) {
        items.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                    it.hostname.contains(searchQuery, ignoreCase = true) ||
                    it.fullFolderPath.contains(searchQuery, ignoreCase = true)
        }
    }

    val selectedCount = items.count { it.isSelected }
    val uniqueFoldersCount = items.map { it.fullFolderPath }.filter { it != "未分组" }.distinct().size

    FullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CompactDialogTopBar(
                    title = "导入 XML 会话配置（兼容 SecureCRT）",
                    subtitle = "识别到 ${items.size} 台主机，${uniqueFoldersCount} 个文件夹分组",
                    onBack = onDismiss,
                    actions = {
                        Button(
                            onClick = { onConfirmImport(items.toList(), selectedStrategy) },
                            enabled = selectedCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                disabledContentColor = MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("确认导入 ($selectedCount)", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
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
                // 搜索过滤框
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索识别到的主机或分组...", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "清空", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = RoundedCornerShape(12.dp),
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

                // 全选与冲突处理栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            val targetState = selectedCount != items.size
                            for (i in items.indices) {
                                items[i] = items[i].copy(isSelected = targetState)
                            }
                        }
                    ) {
                        Checkbox(
                            checked = selectedCount == items.size && items.isNotEmpty(),
                            onCheckedChange = { checked ->
                                for (i in items.indices) {
                                    items[i] = items[i].copy(isSelected = checked)
                                }
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                checkmarkColor = MaterialTheme.colorScheme.surface
                            )
                        )
                        Text(
                            text = "全选 (${selectedCount}/${items.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // 冲突策略 Chip
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        CompactOptionChip(
                            selected = selectedStrategy == ImportConflictStrategy.SKIP,
                            label = "跳过同名",
                            onClick = { selectedStrategy = ImportConflictStrategy.SKIP }
                        )
                        CompactOptionChip(
                            selected = selectedStrategy == ImportConflictStrategy.KEEP_BOTH,
                            label = "保留两者",
                            accentBorderColor = if (selectedStrategy == ImportConflictStrategy.KEEP_BOTH) MaterialTheme.colorScheme.secondary else null,
                            accentTextColor = if (selectedStrategy == ImportConflictStrategy.KEEP_BOTH) MaterialTheme.colorScheme.secondary else null,
                            onClick = { selectedStrategy = ImportConflictStrategy.KEEP_BOTH }
                        )
                        CompactOptionChip(
                            selected = selectedStrategy == ImportConflictStrategy.OVERWRITE,
                            label = "覆盖",
                            accentBorderColor = if (selectedStrategy == ImportConflictStrategy.OVERWRITE) MaterialTheme.colorScheme.error else null,
                            accentTextColor = if (selectedStrategy == ImportConflictStrategy.OVERWRITE) MaterialTheme.colorScheme.error else null,
                            onClick = { selectedStrategy = ImportConflictStrategy.OVERWRITE }
                        )
                    }
                }

                // 主机列表
                if (filteredItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("未搜索到匹配的导入会话项", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredItems, key = { it.id }, contentType = { "import_item" }) { item ->
                            val originalIndex = items.indexOfFirst { it.id == item.id }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (item.isSelected) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, if (item.isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (originalIndex >= 0) {
                                            items[originalIndex] = items[originalIndex].copy(isSelected = !item.isSelected)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.isSelected,
                                        onCheckedChange = { checked ->
                                            if (originalIndex >= 0) {
                                                items[originalIndex] = items[originalIndex].copy(isSelected = checked)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.primary,
                                            checkmarkColor = MaterialTheme.colorScheme.surface
                                        )
                                    )

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = item.label,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )

                                            if (item.fullFolderPath != "未分组") {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(10.dp))
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text(
                                                            text = item.fullFolderPath,
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(2.dp))

                                        Text(
                                            text = "${item.username}@${item.hostname}:${item.port} (${item.protocol.name})",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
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
    }
}
