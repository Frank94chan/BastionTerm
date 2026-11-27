package io.github.frank94chan.bastionterm.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 适配 Android 16+ 的后台保活通知自愈广播接收器
 * 核心机制：当系统或用户手势触发通知移除 (deleteIntent) 时，
 * 若后台仍有已连接的 SSH 主机需要保活，立即拦截并秒级恢复常驻前台通知，确保保活通知绝无法被删除。
 */
class KeepAliveNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == TerminalSessionService.ACTION_NOTIFICATION_DISMISSED) {
            TerminalSessionService.restoreNotification(context)
        }
    }
}
