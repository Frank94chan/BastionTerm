package io.github.frank94chan.bastionterm.feature.terminal.ui

import kotlin.math.floor

/**
 * 终端视口滚动的纯数学辅助计算：
 * - 亚行像素偏移拆解（整数行 + 亚行像素余数）
 * - 连续同向甩动的速度叠加与限幅
 * - 右侧快滑条几何尺寸与触控比例映射
 */
internal object TerminalScrollMath {

    data class LineOffsetDecomposition(
        val lineOffset: Int,
        val subLinePx: Float,
        val clampedPx: Float
    )

    data class ScrollbarGeometry(
        val thumbTop: Float,
        val thumbHeight: Float
    )

    fun decomposePixelOffset(
        targetPx: Float,
        charHeightPx: Float,
        maxLineOffset: Int
    ): LineOffsetDecomposition {
        if (charHeightPx <= 0f || maxLineOffset <= 0) {
            return LineOffsetDecomposition(lineOffset = 0, subLinePx = 0f, clampedPx = 0f)
        }
        val maxPx = maxLineOffset * charHeightPx
        val clampedPx = targetPx.coerceIn(0f, maxPx)
        val lineOffset = floor((clampedPx / charHeightPx).toDouble()).toInt().coerceIn(0, maxLineOffset)
        val subLinePx = if (lineOffset >= maxLineOffset || clampedPx <= 0f) {
            0f
        } else {
            (clampedPx - lineOffset * charHeightPx).coerceIn(0f, charHeightPx)
        }
        return LineOffsetDecomposition(
            lineOffset = lineOffset,
            subLinePx = subLinePx,
            clampedPx = clampedPx
        )
    }

    fun combineFlingVelocity(
        newVelocityY: Float,
        residualVelocityY: Float,
        maxVelocityPx: Float,
        residualCarryFactor: Float = 0.85f
    ): Float {
        val sameDirection = residualVelocityY != 0f && (residualVelocityY * newVelocityY > 0f)
        val combined = if (sameDirection) {
            newVelocityY + residualVelocityY * residualCarryFactor
        } else {
            newVelocityY
        }
        return combined.coerceIn(-maxVelocityPx, maxVelocityPx)
    }

    fun computeScrollbarGeometry(
        scrollOffsetPx: Float,
        maxScrollPx: Float,
        visibleRows: Int,
        totalLines: Int,
        viewHeight: Float,
        minThumbHeightPx: Float
    ): ScrollbarGeometry {
        if (viewHeight <= 0f || totalLines <= 0 || maxScrollPx <= 0f) {
            return ScrollbarGeometry(thumbTop = 0f, thumbHeight = viewHeight.coerceAtLeast(0f))
        }
        val thumbHeight = ((visibleRows.toFloat() / totalLines.toFloat()) * viewHeight)
            .coerceIn(minThumbHeightPx.coerceAtMost(viewHeight), viewHeight)
        val maxTravel = (viewHeight - thumbHeight).coerceAtLeast(0f)
        val clampedPx = scrollOffsetPx.coerceIn(0f, maxScrollPx)
        val topRatio = (maxScrollPx - clampedPx) / maxScrollPx
        return ScrollbarGeometry(
            thumbTop = (topRatio * maxTravel).coerceIn(0f, maxTravel),
            thumbHeight = thumbHeight
        )
    }

    fun thumbYToScrollOffsetPx(
        touchY: Float,
        viewHeight: Float,
        thumbHeight: Float,
        maxScrollPx: Float
    ): Float {
        if (maxScrollPx <= 0f || viewHeight <= 0f) return 0f
        val maxTravel = (viewHeight - thumbHeight).coerceAtLeast(1f)
        val halfThumb = thumbHeight / 2f
        val ratioFromTop = ((touchY - halfThumb) / maxTravel).coerceIn(0f, 1f)
        return ((1f - ratioFromTop) * maxScrollPx).coerceIn(0f, maxScrollPx)
    }
}
