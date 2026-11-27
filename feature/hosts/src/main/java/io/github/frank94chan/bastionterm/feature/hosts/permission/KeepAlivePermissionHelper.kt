package io.github.frank94chan.bastionterm.feature.hosts.permission

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

/**
 * 后台保活与系统权限统一检测与引导管理类
 * 覆盖：
 * 1. 电池优化豁免 (Battery Optimization Whitelist / Doze Exemption)
 * 2. Android 13+ 常驻通知权限 (POST_NOTIFICATIONS)
 * 3. 厂商后台自启动与多任务锁定说明 (ColorOS / HyperOS / OriginOS / HarmonyOS / OneUI)
 */
object KeepAlivePermissionHelper {

    /**
     * 检测应用是否已加入电池优化白名单 (无限制后台运行)
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    /**
     * 检测通知权限是否已授权
     */
    fun isNotificationPermissionGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 调起系统「忽略电池优化」申请弹窗 (无限制后台)
     */
    fun requestIgnoreBatteryOptimizations(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // 降级跳转至电池优化总列表
            try {
                val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            } catch (_: Exception) {
                openAppSettings(context)
            }
        }
    }

    /**
     * 调起通知权限设置页
     */
    fun openNotificationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppSettings(context)
        }
    }

    /**
     * 跳转至系统应用详情设置页 (用于手动配置自启动、悬浮窗或耗电管理)
     */
    fun openAppSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    /**
     * 智能跳转至厂商专属「深度省电 / 神隐模式 / 后台高耗电」配置页
     * 绕过原生忽略电池优化的假豁免陷阱
     */
    fun openOemBatteryStrategySettings(context: Context): Boolean {
        val brand = getDeviceManufacturer()
        val intents = mutableListOf<Intent>()

        when {
            brand.contains("xiaomi") || brand.contains("redmi") -> {
                // 小米 MIUI / HyperOS 神隐模式 / 省电策略
                intents.add(Intent().apply {
                    component = ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                    putExtra("package_name", context.packageName)
                    putExtra("package_label", "BastionTerm")
                })
                intents.add(Intent().apply {
                    component = ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsContainerManagementActivity")
                })
            }
            brand.contains("vivo") || brand.contains("iqoo") -> {
                // vivo / iQOO OriginOS 后台高耗电管理
                intents.add(Intent().apply {
                    component = ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity")
                    putExtra("packagename", context.packageName)
                    putExtra("tabGoal", "HighPower")
                })
                intents.add(Intent().apply {
                    component = ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")
                })
            }
            brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme") -> {
                // OPPO / 一加 / 真我 ColorOS 耗电管理
                intents.add(Intent().apply {
                    component = ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")
                })
                intents.add(Intent().apply {
                    component = ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.floatwindow.FloatWindowListActivity")
                })
            }
            brand.contains("huawei") || brand.contains("honor") -> {
                // 华为 / 荣耀 HarmonyOS 应用启动管理
                intents.add(Intent().apply {
                    component = ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
                })
                intents.add(Intent().apply {
                    component = ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity")
                })
            }
            brand.contains("samsung") -> {
                // 三星后台用电限制
                intents.add(Intent().apply {
                    component = ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")
                })
            }
        }

        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
            }
        }

        // 默认降级跳转至系统应用详情页
        openAppSettings(context)
        return false
    }

    /**
     * 获取当前系统厂商类型
     */
    fun getDeviceManufacturer(): String {
        return "${Build.MANUFACTURER} (${Build.BRAND})".lowercase()
    }

    /**
     * 厂商保活指南与操作提示
     */
    fun getOemKeepAliveGuide(): String {
        val brand = getDeviceManufacturer()
        val guideBody = when {
            brand.contains("xiaomi") || brand.contains("redmi") ->
                "【小米 / 红米 HyperOS / MIUI 核心防杀】\n" +
                "1. 省电策略：前往「设置 -> 应用设置 -> 应用管理 -> BastionTerm -> 省电策略」，必须设为【无限制】（智能推荐会在 30 秒内冻结进程断网）\n" +
                "2. 允许自启动：开启「自启动」与「应用锁」\n" +
                "3. 多任务加锁：在多任务后台长按本应用卡片，点击小锁图标锁定。"

            brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme") ->
                "【OPPO / 一加 / 真我 ColorOS 核心防杀】\n" +
                "1. 允许完全后台行为：前往「设置 -> 应用 -> 应用管理 -> BastionTerm -> 耗电管理」，必须开启【允许完全后台行为】与【允许自启动】\n" +
                "2. 避免深度休眠：关闭「深度休眠优化」\n" +
                "3. 多任务加锁：多任务后台点击右上角三点，选择「锁定」。"

            brand.contains("vivo") || brand.contains("iqoo") ->
                "【vivo / iQOO OriginOS 核心防杀】\n" +
                "1. 后台高耗电：前往「设置 -> 电池 -> 后台高耗电管理」，务必勾选 BastionTerm 为【允许高耗电】（否则 30 秒限流断网）\n" +
                "2. 权限管理：开启「自启动」与「关联启动」\n" +
                "3. 多任务加锁：多任务卡片下拉加锁锁定。"

            brand.contains("huawei") || brand.contains("honor") ->
                "【华为 / 荣耀 HarmonyOS / MagicOS 核心防杀】\n" +
                "1. 应用启动管理：前往「设置 -> 电池 -> 应用启动管理」，找到 BastionTerm 关闭“自动管理”，务必手动开启全部三项：【允许自启动、允许关联启动、允许后台活动】\n" +
                "2. 多任务界面下拉加锁。"

            brand.contains("samsung") ->
                "【三星 OneUI 核心防杀】\n" +
                "1. 前往「设置 -> 应用程序 -> BastionTerm -> 电池」选择【不受限制】\n" +
                "2. 前往「设备照顾 -> 电池 -> 后台用电限制」将本应用加入「从不受休眠限制的应用程序」列表中。"

            else ->
                "【通用 Android 16 系统核心防杀】\n" +
                "1. 在系统应用设置中将电池模式设为【无限制 (Unrestricted)】\n" +
                "2. 开启常驻通知权限，保持前台服务持续运行\n" +
                "3. 多任务后台加锁避免被杀。"
        }

        return guideBody + "\n\n⚠️ 避坑提醒：仅在系统弹窗中允许“忽略电池优化”不够，必须确保上述厂商专属策略设为【无限制/允许后台】，否则系统会在 30 秒内切断网络防火墙。"
    }
}
