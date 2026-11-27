package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 全屏页面统一模态容器
 * 直接作为 Activity 视图树的一部分渲染，拥有与 HostListScreen 完全一致的 Window Insets（状态栏与导航栏管理），
 * 画面下边界严格止于系统导航栏（三大金刚按键/手势栏）上边界，在键盘弹出时自动将画面下边界自适应缩进至输入法上边界，并通过 BackHandler 统一拦截物理/手势返回键。
 */
@Composable
fun FullScreenDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    BackHandler(onBack = onDismissRequest)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        content()
    }
}
