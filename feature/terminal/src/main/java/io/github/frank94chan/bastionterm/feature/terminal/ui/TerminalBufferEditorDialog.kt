package io.github.frank94chan.bastionterm.feature.terminal.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.frank94chan.bastionterm.core.designsystem.security.ApplySecureDialogWindowPolicy
import io.github.frank94chan.bastionterm.core.designsystem.security.copySensitiveTextToClipboard
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.terminal.TerminalBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class BufferEditorMatch(
    val lineIndex: Int,
    val rangeInLine: IntRange
)

private class EditorRegexWorkLimitException : RuntimeException()

private class EditorBoundedCharSequence(
    private val delegate: CharSequence,
    private val maxReads: Int
) : CharSequence {
    private var reads = 0
    override val length: Int get() = delegate.length
    override fun get(index: Int): Char {
        if (++reads > maxReads) throw EditorRegexWorkLimitException()
        return delegate[index]
    }
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
        EditorBoundedCharSequence(delegate.subSequence(startIndex, endIndex), maxReads - reads)
    override fun toString(): String = delegate.toString()
}

private const val MAX_EDITOR_SEARCH_QUERY_LENGTH = 512
private const val MAX_EDITOR_SEARCH_LINE_CHARS = 4096
private const val MAX_EDITOR_REGEX_READS_PER_LINE = 40_000
private const val MAX_EDITOR_MATCH_COUNT = 5000

internal fun searchLogicalLines(
    lines: List<String>,
    query: String,
    isRegex: Boolean,
    caseSensitive: Boolean
): Pair<List<BufferEditorMatch>, Boolean> {
    if (query.isEmpty() || lines.isEmpty()) return Pair(emptyList(), false)
    val safeQuery = if (query.length > MAX_EDITOR_SEARCH_QUERY_LENGTH) {
        query.substring(0, MAX_EDITOR_SEARCH_QUERY_LENGTH)
    } else {
        query
    }
    val flags = if (caseSensitive) {
        0
    } else {
        java.util.regex.Pattern.CASE_INSENSITIVE or java.util.regex.Pattern.UNICODE_CASE
    }
    val pattern = try {
        val patternStr = if (isRegex) safeQuery else java.util.regex.Pattern.quote(safeQuery)
        java.util.regex.Pattern.compile(patternStr, flags)
    } catch (_: java.util.regex.PatternSyntaxException) {
        return Pair(emptyList(), true)
    }

    val matches = ArrayList<BufferEditorMatch>()
    for (lineIdx in lines.indices) {
        val rawLine = lines[lineIdx]
        if (rawLine.isEmpty()) continue
        val scanSlice = if (rawLine.length > MAX_EDITOR_SEARCH_LINE_CHARS) {
            rawLine.substring(0, MAX_EDITOR_SEARCH_LINE_CHARS)
        } else {
            rawLine
        }
        try {
            val matcher = pattern.matcher(EditorBoundedCharSequence(scanSlice, MAX_EDITOR_REGEX_READS_PER_LINE))
            while (matcher.find()) {
                val s = matcher.start()
                val e = matcher.end()
                if (e > s) {
                    matches.add(BufferEditorMatch(lineIndex = lineIdx, rangeInLine = s until e))
                    if (matches.size >= MAX_EDITOR_MATCH_COUNT) {
                        return Pair(matches, false)
                    }
                } else {
                    break
                }
            }
        } catch (_: EditorRegexWorkLimitException) {
            // Skip backtracking-heavy line cleanly without crashing search
        }
    }
    return Pair(matches, false)
}

internal fun normalizeSelectedLineRange(
    anchorStart: Int?,
    anchorEnd: Int?,
    lineCount: Int
): IntRange? {
    if (anchorStart == null || lineCount <= 0) return null
    val s = anchorStart.coerceIn(0, lineCount - 1)
    val e = (anchorEnd ?: anchorStart).coerceIn(0, lineCount - 1)
    return minOf(s, e)..maxOf(s, e)
}

/**
 * 虚拟化全量终端缓冲区提取与审阅编辑器：
 * 1. 打开时在 Dispatchers.Default 后台异步直出逻辑行列表，避免 Composition 主线程卡顿；
 * 2. 使用 LazyColumn 逐行虚拟化渲染并将行号 Gutter 与该行文本同 Row 绑定，彻底消除软折行高度错位与 5,036 行截断；
 * 3. 默认滚动定位至底部最新输出，支持万行 120Hz 流畅滚动与双指捏合缩放字号；
 * 4. 支持后台异步关键词/正则高亮定位、屏幕内原生划选复制、点击起止行范围选取与草稿编辑发送至终端。
 */
@Composable
fun TerminalBufferEditorDialog(
    buffer: TerminalBuffer,
    sessionTitle: String,
    onPasteToTerminal: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var totalCharCount by remember { mutableIntStateOf(0) }
    var maxApproxColUnits by remember { mutableIntStateOf(80) }
    var isLoadingLines by remember { mutableStateOf(true) }

    var editorFontSizeSp by remember { mutableFloatStateOf(12.5f) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var isWordWrap by remember { mutableStateOf(true) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    // 起止行区间选中状态
    var selectionAnchorStart by remember { mutableStateOf<Int?>(null) }
    var selectionAnchorEnd by remember { mutableStateOf<Int?>(null) }

    // 草稿微调发送弹窗状态
    var showDraftEditDialog by remember { mutableStateOf(false) }
    var draftEditText by remember { mutableStateOf("") }

    // 搜索状态
    var searchQuery by remember { mutableStateOf("") }
    var isRegexSearch by remember { mutableStateOf(false) }
    var isCaseSensitive by remember { mutableStateOf(false) }
    var searchMatches by remember { mutableStateOf<List<BufferEditorMatch>>(emptyList()) }
    var isRegexInvalid by remember { mutableStateOf(false) }
    var currentMatchIndex by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val horizontalScrollState = rememberScrollState()

    // 异步后台提取全量逻辑行并默认跳至底部最新输出
    LaunchedEffect(buffer) {
        isLoadingLines = true
        val snapshot = withContext(Dispatchers.Default) {
            val extracted = buffer.getLogicalLinesSnapshot(trimTrailingBlankLines = true)
            var chars = (extracted.size - 1).coerceAtLeast(0)
            var maxCols = 80
            for (line in extracted) {
                chars += line.length
                var lineCols = 0
                for (ch in line) {
                    lineCols += if (ch.code > 0x2E7F) 2 else 1
                }
                if (lineCols > maxCols) maxCols = lineCols
            }
            Triple(extracted, chars, maxCols)
        }
        lines = snapshot.first
        totalCharCount = snapshot.second
        maxApproxColUnits = snapshot.third
        isLoadingLines = false
        if (snapshot.first.isNotEmpty()) {
            listState.scrollToItem(snapshot.first.lastIndex)
        }
    }

    // 后台线程执行关键词/正则扫描
    LaunchedEffect(lines, searchQuery, isRegexSearch, isCaseSensitive) {
        if (searchQuery.isEmpty() || lines.isEmpty()) {
            searchMatches = emptyList()
            isRegexInvalid = false
            currentMatchIndex = 0
            return@LaunchedEffect
        }
        delay(120)
        val (found, invalid) = withContext(Dispatchers.Default) {
            searchLogicalLines(lines, searchQuery, isRegexSearch, isCaseSensitive)
        }
        searchMatches = found
        isRegexInvalid = invalid
        currentMatchIndex = if (found.isEmpty()) 0 else (found.size - 1)
        if (found.isNotEmpty()) {
            listState.scrollToItem(found.last().lineIndex)
        }
    }

    val safeMatchIndex = if (searchMatches.isEmpty()) -1 else currentMatchIndex.coerceIn(0, searchMatches.lastIndex)
    val matchesByLine = remember(searchMatches) {
        if (searchMatches.isEmpty()) {
            emptyMap()
        } else {
            val grouped = HashMap<Int, MutableList<Pair<Int, IntRange>>>()
            searchMatches.forEachIndexed { idx, match ->
                grouped.getOrPut(match.lineIndex) { ArrayList(2) }
                    .add(idx to match.rangeInLine)
            }
            grouped
        }
    }

    fun jumpToMatch(index: Int) {
        if (searchMatches.isEmpty()) return
        val wrapped = ((index % searchMatches.size) + searchMatches.size) % searchMatches.size
        currentMatchIndex = wrapped
        val targetLine = searchMatches[wrapped].lineIndex
        coroutineScope.launch {
            listState.animateScrollToItem(targetLine)
        }
    }

    val selectedRange = remember(selectionAnchorStart, selectionAnchorEnd, lines.size) {
        normalizeSelectedLineRange(selectionAnchorStart, selectionAnchorEnd, lines.size)
    }

    fun collectSelectedOrAllText(): String {
        val range = selectedRange
        return if (range != null) {
            lines.subList(range.first, range.last + 1).joinToString("\n")
        } else {
            lines.joinToString("\n")
        }
    }

    val matchBgColor = MaterialTheme.colorScheme.tertiaryContainer
    val matchFgColor = MaterialTheme.colorScheme.onTertiaryContainer
    val activeMatchBgColor = MaterialTheme.colorScheme.primary
    val activeMatchFgColor = MaterialTheme.colorScheme.onPrimary

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ApplySecureDialogWindowPolicy()
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "返回终端",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        Icons.Default.EditNote,
                                        contentDescription = null,
                                        tint = LocalSshColors.current.success,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "全量缓冲区编辑器",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = sessionTitle,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "• ${lines.size} 行 / $totalCharCount 字",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showSearchBar = !showSearchBar },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "搜索",
                                    tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    val allText = lines.joinToString("\n")
                                    copySensitiveTextToClipboard(
                                        context = context,
                                        label = "terminal_buffer",
                                        text = allText,
                                        isSensitive = false
                                    )
                                    Toast.makeText(context, "已复制全部文本 ($totalCharCount 字符)", Toast.LENGTH_SHORT).show()
                                },
                                enabled = lines.isNotEmpty(),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "复制全部",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "更多选项",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    if (showLineNumbers) "显示行号 (开启)" else "显示行号 (关闭)",
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 13.sp
                                                )
                                                if (showLineNumbers) {
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = LocalSshColors.current.success, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.FormatListNumbered, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        onClick = {
                                            showLineNumbers = !showLineNumbers
                                            showMoreMenu = false
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    if (isWordWrap) "自动折行 (开启)" else "自动折行 (关闭)",
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 13.sp
                                                )
                                                if (isWordWrap) {
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = LocalSshColors.current.success, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.WrapText, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        onClick = {
                                            isWordWrap = !isWordWrap
                                            showMoreMenu = false
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = { Text("跳至顶部 (第 1 行)", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp) },
                                        leadingIcon = {
                                            Icon(Icons.Default.VerticalAlignTop, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        enabled = lines.isNotEmpty(),
                                        onClick = {
                                            showMoreMenu = false
                                            coroutineScope.launch { listState.scrollToItem(0) }
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = { Text("跳至底部 (最新输出)", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp) },
                                        leadingIcon = {
                                            Icon(Icons.Default.VerticalAlignBottom, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        enabled = lines.isNotEmpty(),
                                        onClick = {
                                            showMoreMenu = false
                                            coroutineScope.launch { listState.scrollToItem(lines.lastIndex.coerceAtLeast(0)) }
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("放大字体 (+)", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                                Text(
                                                    "${String.format(java.util.Locale.US, "%.1f", (editorFontSizeSp + 1f).coerceAtMost(24f))} sp",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.ZoomIn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        onClick = {
                                            editorFontSizeSp = (editorFontSizeSp + 1f).coerceAtMost(24f)
                                            showMoreMenu = false
                                        },
                                        enabled = editorFontSizeSp < 24f
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("缩小字体 (-)", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                                Text(
                                                    "${String.format(java.util.Locale.US, "%.1f", (editorFontSizeSp - 1f).coerceAtLeast(7f))} sp",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.ZoomOut, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        onClick = {
                                            editorFontSizeSp = (editorFontSizeSp - 1f).coerceAtLeast(7f)
                                            showMoreMenu = false
                                        },
                                        enabled = editorFontSizeSp > 7f
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text("导出 / 分享 .txt 文件", color = LocalSshColors.current.warning, fontSize = 13.sp)
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Share, contentDescription = null, tint = LocalSshColors.current.warning)
                                        },
                                        enabled = lines.isNotEmpty(),
                                        onClick = {
                                            showMoreMenu = false
                                            shareBufferAsTextFile(context, sessionTitle, lines.joinToString("\n"))
                                        }
                                    )
                                }
                            }
                        }

                        // 展开的搜索栏
                        if (showSearchBar) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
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
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    text = "搜索文本或正则表达式...",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.outline,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            BasicTextField(
                                                value = searchQuery,
                                                onValueChange = { searchQuery = it },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    fontSize = 12.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Ascii,
                                                    capitalization = KeyboardCapitalization.None,
                                                    autoCorrectEnabled = false,
                                                    imeAction = ImeAction.Search
                                                ),
                                                keyboardActions = KeyboardActions(onSearch = { jumpToMatch(safeMatchIndex + 1) }),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = { searchQuery = "" },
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

                                Spacer(modifier = Modifier.width(6.dp))

                                FilterChip(
                                    selected = isRegexSearch,
                                    onClick = { isRegexSearch = !isRegexSearch },
                                    label = { Text(".*", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.height(36.dp)
                                )

                                Spacer(modifier = Modifier.width(4.dp))

                                FilterChip(
                                    selected = isCaseSensitive,
                                    onClick = { isCaseSensitive = !isCaseSensitive },
                                    label = { Text("Aa", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.height(36.dp)
                                )

                                if (searchQuery.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isRegexInvalid -> "正则无效"
                                            searchMatches.isEmpty() -> "0/0"
                                            else -> "${safeMatchIndex + 1}/${searchMatches.size}"
                                        },
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isRegexInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    IconButton(
                                        onClick = { jumpToMatch(safeMatchIndex - 1) },
                                        enabled = searchMatches.isNotEmpty(),
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.KeyboardArrowUp,
                                            contentDescription = "上一个匹配",
                                            tint = if (searchMatches.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { jumpToMatch(safeMatchIndex + 1) },
                                        enabled = searchMatches.isNotEmpty(),
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.KeyboardArrowDown,
                                            contentDescription = "下一个匹配",
                                            tint = if (searchMatches.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            if (selectedRange != null) {
                                val selectedLineCount = selectedRange.last - selectedRange.first + 1
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.clickable {
                                        selectionAnchorStart = null
                                        selectionAnchorEnd = null
                                    }
                                ) {
                                    Text(
                                        text = "已选 $selectedLineCount 行 (L${selectedRange.first + 1}-L${selectedRange.last + 1}) ×",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "点击行号选区 · 长按拖选文本",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (selectedRange != null) {
                                OutlinedButton(
                                    onClick = {
                                        val selected = collectSelectedOrAllText()
                                        copySensitiveTextToClipboard(
                                            context = context,
                                            label = "terminal_selection",
                                            text = selected,
                                            isSensitive = false
                                        )
                                        Toast.makeText(context, "已复制所选行内容", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("复制", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    draftEditText = if (selectedRange != null) {
                                        collectSelectedOrAllText()
                                    } else {
                                        lines.lastOrNull { it.isNotBlank() }.orEmpty()
                                    }
                                    showDraftEditDialog = true
                                },
                                enabled = lines.isNotEmpty(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("编辑发送", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                            }

                            if (selectedRange != null) {
                                Button(
                                    onClick = {
                                        val toSend = collectSelectedOrAllText()
                                        onPasteToTerminal(toSend)
                                        Toast.makeText(context, "已发送所选至终端", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("发送", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            val editorLineHeight = (editorFontSizeSp * 1.45f).sp
            val maxDigits = remember(lines.size) { lines.size.coerceAtLeast(1).toString().length }
            val gutterWidth = remember(maxDigits, editorFontSizeSp) {
                ((maxDigits * editorFontSizeSp * 0.65f) + 18f).dp.coerceAtLeast(38.dp)
            }
            val unwrappedMinWidthDp = remember(maxApproxColUnits, editorFontSizeSp) {
                (maxApproxColUnits * editorFontSizeSp * 0.62f + 24f).dp
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.size >= 2) {
                                    val zoom = event.calculateZoom()
                                    if (zoom != 1f) {
                                        editorFontSizeSp = (editorFontSizeSp * zoom).coerceIn(7f, 24f)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                when {
                    isLoadingLines -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            Text("正在提取终端缓冲区...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    lines.isEmpty() -> {
                        Text(
                            text = "终端缓冲区暂无内容",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    else -> {
                        SelectionContainer(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                items(
                                    count = lines.size,
                                    key = { it }
                                ) { idx ->
                                    val lineText = lines[idx]
                                    val isRowSelected = selectedRange != null && idx in selectedRange
                                    val rowMatches = matchesByLine[idx]
                                    val rowBg = if (isRowSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(rowBg),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        if (showLineNumbers) {
                                            Box(
                                                modifier = Modifier
                                                    .width(gutterWidth)
                                                    .background(
                                                        if (isRowSelected) {
                                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerLow
                                                        }
                                                    )
                                                    .clickable {
                                                        when {
                                                            selectionAnchorStart == null -> {
                                                                selectionAnchorStart = idx
                                                                selectionAnchorEnd = idx
                                                            }
                                                            selectionAnchorStart == idx && selectionAnchorEnd == idx -> {
                                                                selectionAnchorStart = null
                                                                selectionAnchorEnd = null
                                                            }
                                                            else -> {
                                                                selectionAnchorEnd = idx
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = (editorFontSizeSp * 0.90f).sp,
                                                    lineHeight = editorLineHeight,
                                                    color = if (isRowSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.outline
                                                    },
                                                    textAlign = TextAlign.End,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        val textDisplayModifier = if (isWordWrap) {
                                            Modifier
                                                .weight(1f)
                                                .padding(horizontal = 8.dp, vertical = 1.dp)
                                        } else {
                                            Modifier
                                                .weight(1f)
                                                .horizontalScroll(horizontalScrollState)
                                                .widthIn(min = unwrappedMinWidthDp)
                                                .padding(horizontal = 8.dp, vertical = 1.dp)
                                        }

                                        if (rowMatches.isNullOrEmpty()) {
                                            Text(
                                                text = lineText,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = editorFontSizeSp.sp,
                                                lineHeight = editorLineHeight,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                softWrap = isWordWrap,
                                                modifier = textDisplayModifier
                                            )
                                        } else {
                                            val annotated = buildAnnotatedString {
                                                append(lineText)
                                                for ((globalIdx, range) in rowMatches) {
                                                    val s = range.first.coerceIn(0, lineText.length)
                                                    val e = (range.last + 1).coerceIn(s, lineText.length)
                                                    if (e > s) {
                                                        val isActive = globalIdx == safeMatchIndex
                                                        addStyle(
                                                            style = SpanStyle(
                                                                background = if (isActive) activeMatchBgColor else matchBgColor,
                                                                color = if (isActive) activeMatchFgColor else matchFgColor
                                                            ),
                                                            start = s,
                                                            end = e
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = annotated,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = editorFontSizeSp.sp,
                                                lineHeight = editorLineHeight,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                softWrap = isWordWrap,
                                                modifier = textDisplayModifier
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

        if (showDraftEditDialog) {
            AlertDialog(
                onDismissRequest = { showDraftEditDialog = false },
                title = {
                    ApplySecureDialogWindowPolicy()
                    Text("编辑草稿并发送至终端", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false)
                },
                text = {
                    OutlinedTextField(
                        value = draftEditText,
                        onValueChange = { draftEditText = it },
                        minLines = 3,
                        maxLines = 10,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val payload = draftEditText
                            showDraftEditDialog = false
                            if (payload.isNotEmpty()) {
                                onPasteToTerminal(payload)
                                Toast.makeText(context, "已发送至终端", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        }
                    ) {
                        Text("发送至终端", maxLines = 1, softWrap = false)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                copySensitiveTextToClipboard(
                                    context = context,
                                    label = "terminal_draft",
                                    text = draftEditText,
                                    isSensitive = false
                                )
                                Toast.makeText(context, "已复制草稿", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("复制", maxLines = 1, softWrap = false)
                        }
                        TextButton(onClick = { showDraftEditDialog = false }) {
                            Text("取消", maxLines = 1, softWrap = false)
                        }
                    }
                }
            )
        }
    }
}

/**
 * 分享全量缓冲区文本为 .txt 文件
 */
private fun shareBufferAsTextFile(context: Context, sessionTitle: String, text: String) {
    try {
        val cleanName = sessionTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val fileName = "terminal_buffer_${cleanName}_${System.currentTimeMillis()}.txt"
        val logsDir = File(context.cacheDir, "logs").apply { if (!exists()) mkdirs() }
        // 自动清理超过 24 小时的历史明文终端导出缓存文件，防止敏感输出长期残留
        runCatching {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            logsDir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) {
                    f.delete()
                }
            }
        }
        val cacheFile = File(logsDir, fileName)
        cacheFile.writeText(text, Charsets.UTF_8)

        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Terminal Buffer - $sessionTitle")
            putExtra(Intent.EXTRA_TEXT, "BastionTerm 终端缓冲区导出 ($sessionTitle)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, "分享终端缓冲区文件"))
    } catch (e: Exception) {
        Toast.makeText(context, "导出分享失败: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
