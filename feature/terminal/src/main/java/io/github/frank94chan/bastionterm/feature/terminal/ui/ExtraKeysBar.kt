package io.github.frank94chan.bastionterm.feature.terminal.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.model.ExtraKeyDefaults
import io.github.frank94chan.bastionterm.core.terminal.KeyMapper

/**
 * 紧凑型虚拟扩展按键栏：
 * - 状态提升后的 Ctrl/Alt 修饰键直接与系统软键盘输入联动（按 Ctrl 后再按软键盘 c/l 可直接触发 ^C/^L）；
 * - 内置中/英 IME 快捷切换开关，支持 DECCKM 应用模式方向键。
 */
@Composable
fun ExtraKeysBar(
    onSendKey: (String) -> Unit,
    onToggleKeyboard: () -> Unit,
    ctrlActive: Boolean,
    altActive: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSnippets: (() -> Unit)? = null,
    onOpenBufferEditor: (() -> Unit)? = null,
    onOpenBatchCommand: (() -> Unit)? = null,
    keysRow1: List<String> = ExtraKeyDefaults.defaultRow1,
    keysRow2: List<String> = ExtraKeyDefaults.defaultRow2,
    onOpenCustomization: (() -> Unit)? = null,
    isKeyboardVisible: Boolean = false,
    forceAsciiInput: Boolean = true,
    onToggleForceAscii: (() -> Unit)? = null,
    applicationCursorKeys: Boolean = false,
    hapticFeedbackEnabled: Boolean = true
) {
    val hostView = LocalView.current
    val withHaptic: (() -> Unit) -> () -> Unit = { action ->
        {
            if (hapticFeedbackEnabled) {
                hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
            action()
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
        ) {
            val horizontalPadding = 4.dp
            val itemSpacing = 3.dp
            val availableWidth = maxWidth - (horizontalPadding * 2)

            val targetVisibleCount = minOf(keysRow1.size, 8).coerceAtLeast(1)
            val totalSpacing = itemSpacing * (targetVisibleCount - 1)
            val calculatedKeyWidth = (availableWidth - totalSpacing) / targetVisibleCount
            val keyWidth = if (availableWidth > 520.dp) 52.dp else calculatedKeyWidth.coerceAtLeast(34.dp)
            val keyHeight = 29.dp

            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding, vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                    ) {
                        for (keyId in keysRow1) {
                            RenderExtraKey(
                                keyId = keyId,
                                width = keyWidth,
                                height = keyHeight,
                                ctrlActive = ctrlActive,
                                altActive = altActive,
                                applicationCursorKeys = applicationCursorKeys,
                                onToggleCtrl = onToggleCtrl,
                                onToggleAlt = onToggleAlt,
                                isKeyboardVisible = isKeyboardVisible,
                                forceAsciiInput = forceAsciiInput,
                                onToggleForceAscii = onToggleForceAscii,
                                onSendKey = onSendKey,
                                onToggleKeyboard = onToggleKeyboard,
                                onOpenBufferEditor = onOpenBufferEditor,
                                onOpenSnippets = onOpenSnippets,
                                onOpenBatchCommand = onOpenBatchCommand,
                                withHaptic = withHaptic,
                                withLongPressHaptic = { action ->
                                    {
                                        if (hapticFeedbackEnabled) {
                                            hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        }
                                        action()
                                    }
                                }
                            )
                        }

                        if (onOpenCustomization != null) {
                            FunctionKeyButton(
                                onClick = withHaptic(onOpenCustomization),
                                width = keyWidth,
                                height = keyHeight,
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "按键栏排版",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    if (keysRow2.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                        ) {
                            for (keyId in keysRow2) {
                                RenderExtraKey(
                                    keyId = keyId,
                                    width = keyWidth,
                                    height = keyHeight,
                                    ctrlActive = ctrlActive,
                                    altActive = altActive,
                                    applicationCursorKeys = applicationCursorKeys,
                                    onToggleCtrl = onToggleCtrl,
                                    onToggleAlt = onToggleAlt,
                                    isKeyboardVisible = isKeyboardVisible,
                                    forceAsciiInput = forceAsciiInput,
                                    onToggleForceAscii = onToggleForceAscii,
                                    onSendKey = onSendKey,
                                    onToggleKeyboard = onToggleKeyboard,
                                    onOpenBufferEditor = onOpenBufferEditor,
                                    onOpenSnippets = onOpenSnippets,
                                    onOpenBatchCommand = onOpenBatchCommand,
                                    withHaptic = withHaptic,
                                    withLongPressHaptic = { action ->
                                        {
                                            if (hapticFeedbackEnabled) {
                                                hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            }
                                            action()
                                        }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RenderExtraKey(
    keyId: String,
    width: Dp,
    height: Dp,
    ctrlActive: Boolean,
    altActive: Boolean,
    applicationCursorKeys: Boolean,
    isKeyboardVisible: Boolean,
    forceAsciiInput: Boolean,
    onToggleForceAscii: (() -> Unit)?,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onSendKey: (String) -> Unit,
    onToggleKeyboard: () -> Unit,
    onOpenBufferEditor: (() -> Unit)?,
    onOpenSnippets: (() -> Unit)?,
    onOpenBatchCommand: (() -> Unit)?,
    withHaptic: (() -> Unit) -> () -> Unit,
    withLongPressHaptic: (() -> Unit) -> () -> Unit
) {
    when (keyId) {
        "KEYBOARD" -> {
            val shape = RoundedCornerShape(4.dp)
            val borderColor = if (isKeyboardVisible) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            }
            val containerColor = if (isKeyboardVisible) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
            Surface(
                shape = shape,
                color = containerColor,
                contentColor = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .clip(shape)
                    .combinedClickable(
                        onClick = withHaptic(onToggleKeyboard),
                        onLongClick = onToggleForceAscii?.let(withLongPressHaptic)
                    )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isKeyboardVisible) Icons.Default.KeyboardHide else Icons.Default.Keyboard,
                            contentDescription = if (isKeyboardVisible) "单击收起软键盘，长按切换中英文输入" else "单击唤起软键盘，长按切换中英文输入",
                            modifier = Modifier.size(13.5.dp)
                        )
                        Text(
                            text = if (forceAsciiInput) "EN" else "中",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        "BUFFER_EDITOR" -> {
            if (onOpenBufferEditor != null) {
                FunctionKeyButton(
                    onClick = withHaptic(onOpenBufferEditor),
                    width = width,
                    height = height,
                    borderColor = LocalSshColors.current.warning.copy(alpha = 0.6f),
                    contentColor = LocalSshColors.current.warning
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = "全量文本编辑器", modifier = Modifier.size(16.dp))
                }
            }
        }
        "SNIPPETS" -> {
            if (onOpenSnippets != null) {
                FunctionKeyButton(
                    onClick = withHaptic(onOpenSnippets),
                    width = width,
                    height = height,
                    borderColor = LocalSshColors.current.success.copy(alpha = 0.6f),
                    contentColor = LocalSshColors.current.success
                ) {
                    Text("</>", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
                }
            }
        }
        "BATCH_COMMAND" -> {
            if (onOpenBatchCommand != null) {
                FunctionKeyButton(
                    onClick = withHaptic(onOpenBatchCommand),
                    width = width,
                    height = height,
                    borderColor = LocalSshColors.current.accent.copy(alpha = 0.6f),
                    contentColor = LocalSshColors.current.accent
                ) {
                    Icon(Icons.Default.DynamicFeed, contentDescription = "批量发送命令", modifier = Modifier.size(15.dp))
                }
            }
        }

        "UP" -> KeyButton(label = "▲", width = width, height = height, onClick = withHaptic {
            onSendKey(if (applicationCursorKeys) "\u001BOA" else KeyMapper.KEY_UP)
        })
        "DOWN" -> KeyButton(label = "▼", width = width, height = height, onClick = withHaptic {
            onSendKey(if (applicationCursorKeys) "\u001BOB" else KeyMapper.KEY_DOWN)
        })
        "LEFT" -> KeyButton(label = "◀", width = width, height = height, onClick = withHaptic {
            onSendKey(if (applicationCursorKeys) "\u001BOD" else KeyMapper.KEY_LEFT)
        })
        "RIGHT" -> KeyButton(label = "▶", width = width, height = height, onClick = withHaptic {
            onSendKey(if (applicationCursorKeys) "\u001BOC" else KeyMapper.KEY_RIGHT)
        })

        "CTRL" -> ToggleKeyButton(label = "CTRL", isActive = ctrlActive, width = width, height = height, onToggle = withHaptic(onToggleCtrl))
        "ALT" -> ToggleKeyButton(label = "ALT", isActive = altActive, width = width, height = height, onToggle = withHaptic(onToggleAlt))

        "ESC" -> KeyButton(label = "ESC", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_ESC) })
        "TAB" -> KeyButton(label = "TAB", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_TAB) })
        "BKSP" -> KeyButton(label = "BKSP", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_BACKSPACE) })
        "CTRL_H" -> KeyButton(label = "^H", width = width, height = height, onClick = withHaptic { onSendKey("\u0008") })
        "CTRL_C" -> KeyButton(label = "^C", width = width, height = height, onClick = withHaptic { onSendKey("\u0003") })
        "CTRL_D" -> KeyButton(label = "^D", width = width, height = height, onClick = withHaptic { onSendKey("\u0004") })
        "CTRL_Z" -> KeyButton(label = "^Z", width = width, height = height, onClick = withHaptic { onSendKey("\u001A") })
        "CTRL_L" -> KeyButton(label = "^L", width = width, height = height, onClick = withHaptic { onSendKey("\u000C") })
        "HOME" -> KeyButton(label = "HOME", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_HOME) })
        "END" -> KeyButton(label = "END", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_END) })
        "PGUP" -> KeyButton(label = "PGUP", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_PAGE_UP) })
        "PGDN" -> KeyButton(label = "PGDN", width = width, height = height, onClick = withHaptic { onSendKey(KeyMapper.KEY_PAGE_DOWN) })

        else -> {
            val label = ExtraKeyDefaults.getDef(keyId).label
            KeyButton(label = label, width = width, height = height, onClick = withHaptic {
                var toSend = keyId
                if (ctrlActive && toSend.isNotEmpty()) {
                    toSend = KeyMapper.ctrl(toSend[0])
                    onToggleCtrl()
                } else if (altActive) {
                    toSend = KeyMapper.alt(toSend)
                    onToggleAlt()
                }
                onSendKey(toSend)
            })
        }
    }
}

@Composable
private fun FunctionKeyButton(
    onClick: () -> Unit,
    width: Dp,
    height: Dp,
    borderColor: Color,
    contentColor: Color,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .width(width)
            .height(height),
        contentPadding = PaddingValues(0.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        content()
    }
}

@Composable
private fun KeyButton(
    label: String,
    width: Dp,
    height: Dp,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .width(width)
            .height(height),
        contentPadding = PaddingValues(0.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ToggleKeyButton(
    label: String,
    isActive: Boolean,
    width: Dp,
    height: Dp,
    onToggle: () -> Unit
) {
    OutlinedButton(
        onClick = onToggle,
        modifier = Modifier
            .width(width)
            .height(height),
        contentPadding = PaddingValues(0.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        )
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
    }
}
