package io.github.frank94chan.bastionterm.feature.terminal.ui

import android.view.KeyEvent
import io.github.frank94chan.bastionterm.core.terminal.KeyMapper

/**
 * Pure state coordinator for soft/hardware keyboard input in [TerminalView].
 *
 * Keeps IME composing buffers, raw ASCII mode (`forceAsciiInput`), modifier combinations
 * (`Ctrl`/`Alt`), and special key ordering (`Enter`/`Tab`/`Del`) consistent and testable.
 */
internal class TerminalInputHandler(
    private val sendRaw: (String) -> Unit,
    private val getBackspaceSequence: () -> String,
    private val getArrowSequence: (keyCode: Int) -> String?,
    private val isCtrlActive: () -> Boolean,
    private val isAltActive: () -> Boolean,
    private val onModifiersConsumed: () -> Unit,
    private val onBeforeSend: () -> Unit = {}
) {

    companion object {
        /**
         * 清洗剪贴板粘贴文本：移除 ESC (\u001B)、C1 控制字符 (\u0080..\u009F，含 \u009B CSI)
         * 以及除 \t / \n / \r 以外的 C0 控制字符，彻底阻断 Bracketed Paste (\u001B[201~) 逃逸与控制序列注入。
         */
        fun sanitizeClipboardPasteText(raw: String): String {
            if (raw.isEmpty()) return raw
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                val code = ch.code
                val isAllowedControl = ch == '\t' || ch == '\n' || ch == '\r'
                val isDangerousControl = (code < 0x20 && !isAllowedControl) ||
                    code == 0x7F ||
                    code in 0x80..0x9F
                if (!isDangerousControl) {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        /**
         * 判断来自 IME `commitText` 的多字符内容是否属于粘贴场景（如 Gboard 剪贴板建议胶囊点击提交的多行文本或含控制序列文本）。
         * 命中时应交由安全粘贴链路清洗并按需包装 Bracketed Paste，避免多行文本直接逐行执行。
         */
        fun shouldTreatCommitAsPaste(raw: CharSequence?): Boolean {
            if (raw == null || raw.length <= 1) return false
            for (i in 0 until raw.length) {
                val ch = raw[i]
                val code = ch.code
                if (ch == '\n' || ch == '\r' || code == 0x1B || code == 0x7F || code in 0x80..0x9F || (code < 0x20 && ch != '\t')) {
                    return true
                }
            }
            return false
        }
    }

    sealed interface ActionResult {
        data object Handled : ActionResult
        data object DelegateToEditable : ActionResult
        data object Ignored : ActionResult
    }

    fun sendWithModifiers(raw: String) {
        if (raw.isEmpty()) return
        onBeforeSend()
        val ctrl = isCtrlActive()
        val alt = isAltActive()
        if ((ctrl || alt) && raw.length == 1) {
            val ch = raw[0]
            val payload = if (ctrl) KeyMapper.ctrl(ch) else KeyMapper.alt(raw)
            sendRaw(payload)
            onModifiersConsumed()
            return
        }
        sendRaw(raw)
    }

    fun handleCommitText(text: CharSequence?): Boolean {
        if (text.isNullOrEmpty()) return false
        sendWithModifiers(text.toString())
        return true
    }

    /**
     * Handles `setComposingText`:
     * - When `Ctrl`/`Alt` is latched and a single character arrives, fires the modified sequence immediately.
     * - Otherwise delegates composing text to `Editable` (rendered live at cursor via overlay) until
     *   `commitText`/`finishComposingText` or control keys commit it once, avoiding double-send on IMEs
     *   that emit `setComposingText` followed by `commitText`.
     */
    fun handleSetComposingText(text: CharSequence?): ActionResult {
        if (text != null && text.length == 1 && (isCtrlActive() || isAltActive())) {
            sendWithModifiers(text.toString())
            return ActionResult.Handled
        }
        return ActionResult.DelegateToEditable
    }

    fun handleDeleteSurroundingText(beforeLength: Int, hasComposing: Boolean): ActionResult {
        if (hasComposing) {
            return ActionResult.DelegateToEditable
        }
        if (beforeLength > 0) {
            onBeforeSend()
            val seq = getBackspaceSequence()
            val payload = if (beforeLength == 1) seq else seq.repeat(beforeLength)
            sendRaw(payload)
            return ActionResult.Handled
        }
        return ActionResult.Ignored
    }

    fun handleKeyDown(
        keyCode: Int,
        unicodeChar: Int,
        isCtrlPressed: Boolean,
        hasComposing: Boolean,
        flushComposing: () -> Unit
    ): ActionResult {
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            if (hasComposing) {
                return ActionResult.DelegateToEditable
            }
            onBeforeSend()
            sendRaw(getBackspaceSequence())
            return ActionResult.Handled
        }

        // Flush any uncommitted IME composing text before dispatching control/navigation keys
        // so e.g. typing "ls" + Enter sends "ls\r" instead of "\r" followed by "ls".
        when (keyCode) {
            KeyEvent.KEYCODE_ENTER -> {
                flushComposing()
                onBeforeSend()
                sendRaw("\r")
                return ActionResult.Handled
            }
            KeyEvent.KEYCODE_TAB -> {
                flushComposing()
                onBeforeSend()
                sendRaw("\t")
                return ActionResult.Handled
            }
            KeyEvent.KEYCODE_ESCAPE -> {
                flushComposing()
                onBeforeSend()
                sendRaw("\u001B")
                return ActionResult.Handled
            }
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                val arrow = getArrowSequence(keyCode) ?: return ActionResult.Ignored
                flushComposing()
                onBeforeSend()
                sendRaw(arrow)
                return ActionResult.Handled
            }
        }

        if (unicodeChar != 0) {
            flushComposing()
            if (isCtrlPressed) {
                onBeforeSend()
                sendRaw(KeyMapper.ctrl(unicodeChar.toChar()))
                return ActionResult.Handled
            }
            sendWithModifiers(unicodeChar.toChar().toString())
            return ActionResult.Handled
        }
        return ActionResult.Ignored
    }
}
