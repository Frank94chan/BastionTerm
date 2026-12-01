package io.github.frank94chan.bastionterm.feature.terminal

import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalScrollMath
import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalScrollMathTest {

    @Test
    fun `decomposePixelOffset splits integer lines and sub-line pixels accurately`() {
        val res = TerminalScrollMath.decomposePixelOffset(
            targetPx = 125f,
            charHeightPx = 50f,
            maxLineOffset = 10
        )
        assertEquals(2, res.lineOffset)
        assertEquals(25f, res.subLinePx, 0.01f)
        assertEquals(125f, res.clampedPx, 0.01f)
    }

    @Test
    fun `decomposePixelOffset clamps at zero and max lines without sub-line remainder`() {
        val bottom = TerminalScrollMath.decomposePixelOffset(-40f, 50f, 10)
        assertEquals(0, bottom.lineOffset)
        assertEquals(0f, bottom.subLinePx, 0.01f)
        assertEquals(0f, bottom.clampedPx, 0.01f)

        val top = TerminalScrollMath.decomposePixelOffset(999f, 50f, 10)
        assertEquals(10, top.lineOffset)
        assertEquals(0f, top.subLinePx, 0.01f)
        assertEquals(500f, top.clampedPx, 0.01f)
    }

    @Test
    fun `combineFlingVelocity stacks same-direction velocity and discards opposite residual`() {
        val stacked = TerminalScrollMath.combineFlingVelocity(
            newVelocityY = 4000f,
            residualVelocityY = 2000f,
            maxVelocityPx = 10000f,
            residualCarryFactor = 0.85f
        )
        assertEquals(5700f, stacked, 0.01f)

        val reversed = TerminalScrollMath.combineFlingVelocity(
            newVelocityY = -3000f,
            residualVelocityY = 2000f,
            maxVelocityPx = 10000f
        )
        assertEquals(-3000f, reversed, 0.01f)

        val capped = TerminalScrollMath.combineFlingVelocity(
            newVelocityY = 9000f,
            residualVelocityY = 5000f,
            maxVelocityPx = 10000f
        )
        assertEquals(10000f, capped, 0.01f)
    }

    @Test
    fun `scrollbar geometry and thumb drag round-trip between top and bottom`() {
        val viewHeight = 1000f
        val maxScrollPx = 5000f
        val geomAtBottom = TerminalScrollMath.computeScrollbarGeometry(
            scrollOffsetPx = 0f,
            maxScrollPx = maxScrollPx,
            visibleRows = 25,
            totalLines = 125,
            viewHeight = viewHeight,
            minThumbHeightPx = 60f
        )
        assertEquals(200f, geomAtBottom.thumbHeight, 0.01f)
        assertEquals(800f, geomAtBottom.thumbTop, 0.01f)

        val topPx = TerminalScrollMath.thumbYToScrollOffsetPx(
            touchY = 100f,
            viewHeight = viewHeight,
            thumbHeight = geomAtBottom.thumbHeight,
            maxScrollPx = maxScrollPx
        )
        assertEquals(5000f, topPx, 0.01f)

        val bottomPx = TerminalScrollMath.thumbYToScrollOffsetPx(
            touchY = 900f,
            viewHeight = viewHeight,
            thumbHeight = geomAtBottom.thumbHeight,
            maxScrollPx = maxScrollPx
        )
        assertEquals(0f, bottomPx, 0.01f)
    }
}
