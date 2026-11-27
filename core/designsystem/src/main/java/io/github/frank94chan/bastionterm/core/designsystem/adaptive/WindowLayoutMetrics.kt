package io.github.frank94chan.bastionterm.core.designsystem.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

const val LARGE_SCREEN_SMALLEST_WIDTH_DP = 600
const val DUAL_PANE_WIDTH_DP = 840

enum class AppWidthSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

/**
 * 判断设备是否属于平板或折叠屏展开态大屏（最小宽度维度 `smallestScreenWidthDp >= 600dp`）。
 */
fun isLargeScreenDevice(smallestScreenWidthDp: Int): Boolean =
    smallestScreenWidthDp >= LARGE_SCREEN_SMALLEST_WIDTH_DP

/**
 * 普通直板手机（及折叠屏合盖外屏，`smallestScreenWidthDp < 600dp`）且开启保护开关时锁定为竖屏。
 */
fun shouldLockPortraitOrientation(
    smallestScreenWidthDp: Int,
    lockPhonePortraitEnabled: Boolean
): Boolean = lockPhonePortraitEnabled && !isLargeScreenDevice(smallestScreenWidthDp)

/**
 * 仅当设备本身为平板/折叠屏展开大屏（`smallestScreenWidthDp >= 600dp`）、窗口处于宽屏断点（`>= 840dp`）
 * 且开启双栏工作台时启用双栏布局，防止普通直板手机横屏时误触发大屏双栏界面。
 */
fun shouldEnableDualPane(
    widthSizeClass: AppWidthSizeClass,
    smallestScreenWidthDp: Int,
    tabletDualPaneEnabled: Boolean
): Boolean =
    tabletDualPaneEnabled &&
        widthSizeClass == AppWidthSizeClass.EXPANDED &&
        isLargeScreenDevice(smallestScreenWidthDp)

fun computeWidthSizeClass(widthDp: Dp): AppWidthSizeClass = when {
    widthDp >= DUAL_PANE_WIDTH_DP.dp -> AppWidthSizeClass.EXPANDED
    widthDp >= LARGE_SCREEN_SMALLEST_WIDTH_DP.dp -> AppWidthSizeClass.MEDIUM
    else -> AppWidthSizeClass.COMPACT
}

/**
 * 基于当前窗口容器宽度计算响应式布局断点：
 * `width >= 840.dp` 视为平板/折叠屏展开宽屏 (`EXPANDED`)，启用双栏工作台。
 */
@Composable
fun rememberAppWidthSizeClass(): AppWidthSizeClass {
    val containerSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val widthDp = with(density) { containerSize.width.toDp() }
    return computeWidthSizeClass(widthDp)
}
