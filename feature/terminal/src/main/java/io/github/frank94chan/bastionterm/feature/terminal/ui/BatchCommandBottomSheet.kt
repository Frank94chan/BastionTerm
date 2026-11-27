package io.github.frank94chan.bastionterm.feature.terminal.ui

import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors

/**
 * 批量向当前活跃（已建立连接）的多台主机发送命令抽屉
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchCommandBottomSheet(
    sessions: List<TerminalSession>,
    activeSessionId: String?,
    snippets: List<Snippet> = emptyList(),
    onSendBatchCommand: (targetSessionIds: Set<String>, command: String, appendEnter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 过滤出当前真实处于已连接状态的主机会话
    val connectedSessions = remember(sessions) {
        sessions.filter {
            it.connectionState is SshConnectionState.Connected &&
                    (it.transport == null || it.transport?.isConnected == true)
        }
    }

    var selectedSessionIds by remember(connectedSessions) {
        mutableStateOf(connectedSessions.map { it.id }.toSet())
    }

    var commandText by remember { mutableStateOf("") }
    var appendEnter by remember { mutableStateOf(true) }
    var selectedSnippetTitle by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // 头部标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DynamicFeed,
                        contentDescription = null,
                        tint = LocalSshColors.current.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "批量发送命令",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "活跃连接: ${connectedSessions.size} 台",
                        fontSize = 11.sp,
                        color = LocalSshColors.current.success,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .background(LocalSshColors.current.success.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (connectedSessions.isEmpty()) {
                // 无活跃连接提示卡片
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = LocalSshColors.current.warning,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "当前暂无已建立连接的活跃主机",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "批量发送命令仅面向已成功建立 SSH 连接的终端会话。请先在终端多标签页或主机列表中连接目标服务器。",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Text("返回终端", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // 中间可滑动内容区 (包含主机列表、Snippets 快速填入、命令输入框、追加回车开关)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    // 1. 目标主机选择区域
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "选择目标主机 (${selectedSessionIds.size}/${connectedSessions.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                selectedSessionIds = connectedSessions.map { it.id }.toSet()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text("全选", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(
                            onClick = {
                                val allIds = connectedSessions.map { it.id }.toSet()
                                selectedSessionIds = allIds - selectedSessionIds
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text("反选", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        if (activeSessionId != null && connectedSessions.any { it.id == activeSessionId }) {
                            TextButton(
                                onClick = {
                                    selectedSessionIds = setOf(activeSessionId)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("仅当前", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 主机多选列表
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    connectedSessions.forEach { session ->
                        val isSelected = session.id in selectedSessionIds
                        val isCurrentTab = session.id == activeSessionId

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedSessionIds = if (isSelected) {
                                        selectedSessionIds - session.id
                                    } else {
                                        selectedSessionIds + session.id
                                    }
                                },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedSessionIds = if (checked) {
                                            selectedSessionIds + session.id
                                        } else {
                                            selectedSessionIds - session.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary,
                                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                        uncheckedColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ),
                                    modifier = Modifier.size(24.dp)
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(LocalSshColors.current.success)
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = session.displayTitle,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isCurrentTab) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "当前会话",
                                                fontSize = 9.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(3.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = session.displaySubtitle,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2. 代码片段 (Snippets) 快速选择
                if (snippets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                tint = LocalSshColors.current.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "从代码片段 (Snippets) 选择",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (selectedSnippetTitle != null) {
                            TextButton(
                                onClick = {
                                    selectedSnippetTitle = null
                                    commandText = ""
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("清空", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // 水平滑动的常用代码片段标签
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        snippets.forEach { snippet ->
                            val isChosen = selectedSnippetTitle == snippet.title
                            FilterChip(
                                selected = isChosen,
                                onClick = {
                                    selectedSnippetTitle = snippet.title
                                    val cleaned = snippet.command.replace("\r\n", "\n").trimEnd('\r')
                                    commandText = cleaned
                                },
                                label = {
                                    Text(
                                        text = snippet.title,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LocalSshColors.current.success.copy(alpha = 0.2f),
                                    selectedLabelColor = LocalSshColors.current.success,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    borderColor = if (isChosen) LocalSshColors.current.success else MaterialTheme.colorScheme.outlineVariant,
                                    enabled = true,
                                    selected = isChosen
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                // 3. 命令输入区域
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "命令内容",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (commandText.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                commandText = ""
                                selectedSnippetTitle = null
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text("清空内容", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 命令输入视口：底层采用与终端一致的 VISIBLE_PASSWORD + FORCE_ASCII 配置，保留顶层数字行并强制纯英文
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(125.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, LocalSshColors.current.accent)
                ) {
                    val editorTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
                    val editorHintColor = MaterialTheme.colorScheme.outline.toArgb()
                    AndroidView(
                        factory = { ctx ->
                            object : android.widget.EditText(ctx) {
                                override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
                                    val conn = super.onCreateInputConnection(outAttrs) ?: return null
                                    outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
                                            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
                                            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                                            InputType.TYPE_TEXT_FLAG_MULTI_LINE
                                    outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE or
                                            EditorInfo.IME_FLAG_NO_FULLSCREEN or
                                            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                                            EditorInfo.IME_FLAG_FORCE_ASCII
                                    return conn
                                }
                            }.apply {
                                background = null
                                setPadding(32, 28, 32, 28)
                                setTextColor(editorTextColor)
                                setHintTextColor(editorHintColor)
                                hint = "请输入要批量发送的 Shell 命令（支持多行脚本或手写命令）..."
                                typeface = Typeface.MONOSPACE
                                textSize = 12f
                                gravity = Gravity.TOP or Gravity.START
                                isSingleLine = false
                                setHorizontallyScrolling(false)

                                addTextChangedListener(object : TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                                        val str = s?.toString() ?: ""
                                        if (str != commandText) {
                                            commandText = str
                                            if (selectedSnippetTitle != null) {
                                                selectedSnippetTitle = null
                                            }
                                        }
                                    }
                                    override fun afterTextChanged(s: Editable?) {}
                                })

                                post {
                                    requestFocus()
                                    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                                }
                            }
                        },
                        update = { editText ->
                            editText.setTextColor(editorTextColor)
                            editText.setHintTextColor(editorHintColor)
                            if (editText.text.toString() != commandText) {
                                editText.setText(commandText)
                                editText.setSelection(commandText.length)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4. 执行选项
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "自动追加回车 (Enter / \\r)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "发送后直接在远端执行；未勾选则仅填入输入行",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    Switch(
                        checked = appendEnter,
                        onCheckedChange = { appendEnter = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = LocalSshColors.current.accent,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 5. 底部固定操作按钮 (始终驻留在软键盘上方，绝不被输入法遮挡)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text("取消", fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        if (selectedSessionIds.isNotEmpty() && commandText.isNotBlank()) {
                            onSendBatchCommand(selectedSessionIds, commandText, appendEnter)
                            onDismiss()
                        }
                    },
                    enabled = selectedSessionIds.isNotEmpty() && commandText.isNotBlank(),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(42.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LocalSshColors.current.accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContentColor = MaterialTheme.colorScheme.outline
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (selectedSessionIds.isNotEmpty()) "批量发送 (${selectedSessionIds.size}台)" else "请选择目标主机",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
}
