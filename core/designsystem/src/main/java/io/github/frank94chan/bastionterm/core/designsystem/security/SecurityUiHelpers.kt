package io.github.frank94chan.bastionterm.core.designsystem.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

val LocalIsAppLocked = compositionLocalOf { false }
val LocalSecureScreenProtection = compositionLocalOf { false }

/**
 * 将 FLAG_SECURE 安全标志同步到当前独立 Dialog / AlertDialog / ModalBottomSheet 的底层 Window，
 * 避免仅对 Activity Window 设置 FLAG_SECURE 时子窗口被截屏/录屏绕过。
 */
@Composable
fun ApplySecureDialogWindowPolicy(forceSecure: Boolean = false) {
    val shouldSecure = forceSecure || LocalSecureScreenProtection.current
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        if (shouldSecure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/**
 * 复制敏感内容至系统剪贴板，强制标记 EXTRA_IS_SENSITIVE 防止系统剪贴板气泡明文预览及输入法采集历史。
 */
fun copySensitiveTextToClipboard(
    context: Context,
    label: String,
    text: String,
    isSensitive: Boolean = true
) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text)
    if (isSensitive) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    cm.setPrimaryClip(clip)
}
