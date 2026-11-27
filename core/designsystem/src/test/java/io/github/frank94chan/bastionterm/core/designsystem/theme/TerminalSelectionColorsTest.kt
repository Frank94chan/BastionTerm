package io.github.frank94chan.bastionterm.core.designsystem.theme

import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSelectionColorsTest {

    @Test
    fun `built-in scheme selectionArgb contrasts visibly against backgroundArgb`() {
        TerminalColorSchemes.allSchemes.forEach { scheme ->
            val composited = TerminalColorSchemes.blendArgbOver(scheme.backgroundArgb, scheme.selectionArgb)
            val deltaFromBg = TerminalColorSchemes.argbContrastRatio(scheme.backgroundArgb, composited)
            assertTrue(
                "Selection color on ${scheme.name} must stand out clearly from background (contrast=$deltaFromBg)",
                deltaFromBg >= 2.2f
            )
        }
    }

    @Test
    fun `selection foreground contrast stays high across all schemes and styles`() {
        val sampleAlphas = listOf(35, 65, 95)
        for (scheme in TerminalColorSchemes.allSchemes) {
            for (style in SelectionHighlightStyle.entries) {
                for (alpha in sampleAlphas) {
                    val visuals = TerminalColorSchemes.resolveSelectionVisuals(scheme, style, alpha)
                    val selectedFg = TerminalColorSchemes.pickContrastingForegroundArgb(
                        originalFgArgb = scheme.foregroundArgb,
                        selectionVisuals = visuals,
                        themeBackgroundArgb = scheme.backgroundArgb
                    )
                    val contrast = TerminalColorSchemes.argbContrastRatio(visuals.compositeBgArgb, selectedFg)
                    assertTrue(
                        "Contrast too low ($contrast) for ${scheme.name} style=$style alpha=$alpha",
                        contrast >= 4.0f
                    )
                }
            }
        }
    }

    @Test
    fun `inverse selection swaps bright foreground fill with dark background ink`() {
        val scheme = TerminalColorSchemes.CatppuccinMocha
        val visuals = TerminalColorSchemes.resolveSelectionVisuals(
            scheme = scheme,
            style = SelectionHighlightStyle.INVERSE,
            alphaPercent = 65
        )
        assertTrue(visuals.isInverse)
        assertEquals(scheme.foregroundArgb, visuals.fillArgb)
        val fg = TerminalColorSchemes.pickContrastingForegroundArgb(
            originalFgArgb = scheme.foregroundArgb,
            selectionVisuals = visuals,
            themeBackgroundArgb = scheme.backgroundArgb
        )
        assertEquals(scheme.backgroundArgb, fg)
    }

    @Test
    fun `alpha percent clamps cleanly to 35 to 95 range`() {
        val scheme = TerminalColorSchemes.OneDark
        val low = TerminalColorSchemes.resolveSelectionVisuals(scheme, SelectionHighlightStyle.AMBER, 10)
        val clampedLow = TerminalColorSchemes.resolveSelectionVisuals(scheme, SelectionHighlightStyle.AMBER, 35)
        assertEquals(clampedLow.fillArgb, low.fillArgb)

        val high = TerminalColorSchemes.resolveSelectionVisuals(scheme, SelectionHighlightStyle.AMBER, 100)
        val clampedHigh = TerminalColorSchemes.resolveSelectionVisuals(scheme, SelectionHighlightStyle.AMBER, 95)
        assertEquals(clampedHigh.fillArgb, high.fillArgb)
    }
}
