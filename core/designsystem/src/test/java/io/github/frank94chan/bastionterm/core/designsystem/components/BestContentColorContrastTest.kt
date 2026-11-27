package io.github.frank94chan.bastionterm.core.designsystem.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class BestContentColorContrastTest {

    @Test
    fun testBestContentColorMeetsWcagAaAcrossFullSrgbSamples() {
        val sampleChannels = listOf(0, 32, 64, 96, 128, 160, 192, 224, 255)
        for (r in sampleChannels) {
            for (g in sampleChannels) {
                for (b in sampleChannels) {
                    val bg = Color(red = r / 255f, green = g / 255f, blue = b / 255f)
                    val fg = bg.bestContentColor()
                    val ratio = bg.contrastRatioWith(fg)
                    assertTrue(
                        "WCAG 2.1 AA >= 4.5:1 failed for rgb($r,$g,$b) -> fg=$fg ratio=$ratio",
                        ratio >= 4.5f
                    )
                }
            }
        }
    }

    @Test
    fun testResolveFolderBadgeColorsMeetsWcagAaContrast() {
        val surfaces = listOf(
            false to Color(0xFFF8FAFC), // Light card surface
            true to Color(0xFF1E293B)   // Dark card surface
        )
        val trickyHexSamples = listOf(
            Color(0xFFF9E2AF), // Bright pastel yellow
            Color(0xFFA6E3A1), // Bright pastel green
            Color(0xFF94E2D5), // Bright mint cyan
            Color(0xFFF59E0B), // Vivid amber
            Color(0xFF84CC16), // Vivid lime
            Color(0xFF06B6D4), // Vivid cyan
            Color(0xFFFFFF00), // Pure yellow
            Color(0xFF00FF00), // Pure green
            Color(0xFFFFFFFF), // White
            Color(0xFF000000)  // Black
        )

        for ((isDark, cardSurface) in surfaces) {
            for (raw in trickyHexSamples) {
                val resolved = resolveFolderBadgeColors(
                    rawAccent = raw,
                    cardSurface = cardSurface,
                    isDarkTheme = isDark
                )
                val ratio = resolved.textColor.contrastRatioWith(resolved.containerColor)
                assertTrue(
                    "Folder badge contrast < 4.5:1 for dark=$isDark raw=$raw -> ratio=$ratio",
                    ratio >= 4.5f
                )
            }
        }
    }
}
