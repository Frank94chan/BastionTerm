package io.github.frank94chan.bastionterm.core.designsystem.adaptive

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutMetricsTest {

    @Test
    fun testPhoneVsLargeScreenOrientationAndDualPanePolicy() {
        // 标准直板手机（如 392dp x 851dp，横屏后宽 851dp）
        assertFalse(isLargeScreenDevice(392))
        assertTrue(shouldLockPortraitOrientation(smallestScreenWidthDp = 392, lockPhonePortraitEnabled = true))
        assertFalse(shouldLockPortraitOrientation(smallestScreenWidthDp = 392, lockPhonePortraitEnabled = false))

        // 即使直板手机关闭竖屏锁定并旋至 851dp 宽横屏，也绝不能触发平板双栏工作台
        assertEquals(AppWidthSizeClass.EXPANDED, computeWidthSizeClass(851.dp))
        assertFalse(
            shouldEnableDualPane(
                widthSizeClass = AppWidthSizeClass.EXPANDED,
                smallestScreenWidthDp = 392,
                tabletDualPaneEnabled = true
            )
        )

        // 折叠屏合盖外屏 (sw=360dp) 锁定竖屏；展开内屏 (sw=680dp, w=880dp) 解锁旋转并允许双栏
        assertTrue(shouldLockPortraitOrientation(smallestScreenWidthDp = 360, lockPhonePortraitEnabled = true))
        assertFalse(shouldLockPortraitOrientation(smallestScreenWidthDp = 680, lockPhonePortraitEnabled = true))
        assertTrue(
            shouldEnableDualPane(
                widthSizeClass = AppWidthSizeClass.EXPANDED,
                smallestScreenWidthDp = 680,
                tabletDualPaneEnabled = true
            )
        )

        // 平板大屏关闭双栏开关时也不应显示双栏
        assertFalse(
            shouldEnableDualPane(
                widthSizeClass = AppWidthSizeClass.EXPANDED,
                smallestScreenWidthDp = 800,
                tabletDualPaneEnabled = false
            )
        )
    }
}
