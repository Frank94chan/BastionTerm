package io.github.frank94chan.bastionterm.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayRefreshRatePlannerTest {

    @Test
    fun `filters out modes with different physical resolution when selecting up to 185Hz`() {
        val current1440p120 = DisplayModeCandidate(
            modeId = 1,
            physicalWidth = 1440,
            physicalHeight = 3200,
            refreshRateHz = 120f,
            alternativeRefreshRatesHz = listOf(60f, 120f)
        )
        val lowRes185 = DisplayModeCandidate(
            modeId = 99,
            physicalWidth = 1080,
            physicalHeight = 2400,
            refreshRateHz = 185f,
            alternativeRefreshRatesHz = listOf(60f, 120f, 185f)
        )
        val sameRes144 = DisplayModeCandidate(
            modeId = 2,
            physicalWidth = 1440,
            physicalHeight = 3200,
            refreshRateHz = 144f,
            alternativeRefreshRatesHz = listOf(60f, 90f, 120f, 144f)
        )

        val decision = DisplayRefreshRatePlanner.plan(
            currentMode = current1440p120,
            allModes = listOf(current1440p120, lowRes185, sameRes144),
            hasArrSupport = true,
            suggestedHighHz = 120f,
            policy = RefreshRatePolicy.ADAPTIVE_VRR
        )

        assertEquals(2, decision.preferredDisplayModeId)
        assertEquals(144f, decision.viewCeilingHz, 0.01f)
        assertEquals(0f, decision.preferredRefreshRateHz, 0.01f)
        assertTrue(decision.boostOnTouch)
        assertTrue(decision.powerSavingsBalanced)
        assertEquals(listOf(60f, 90f, 120f, 144f), decision.capability.supportedRatesHz)
    }

    @Test
    fun `supports full 60 to 185Hz range across adaptive, lock max, and 60Hz power save policies`() {
        val mode60 = DisplayModeCandidate(1, 1080, 2400, 60f)
        val mode120 = DisplayModeCandidate(2, 1080, 2400, 120f)
        val mode165 = DisplayModeCandidate(3, 1080, 2400, 165f)
        val mode185 = DisplayModeCandidate(4, 1080, 2400, 185f, listOf(60f, 90f, 120f, 144f, 165f, 185f))
        val modes = listOf(mode60, mode120, mode165, mode185)

        val adaptive = DisplayRefreshRatePlanner.plan(
            currentMode = mode120,
            allModes = modes,
            hasArrSupport = true,
            suggestedHighHz = 185f,
            policy = RefreshRatePolicy.ADAPTIVE_VRR
        )
        assertEquals(4, adaptive.preferredDisplayModeId)
        assertEquals(185f, adaptive.viewCeilingHz, 0.01f)
        assertEquals(0f, adaptive.preferredRefreshRateHz, 0.01f)
        assertTrue(adaptive.capability.formatShortBadge().contains("60-185Hz ARR"))

        val locked = DisplayRefreshRatePlanner.plan(
            currentMode = mode120,
            allModes = modes,
            hasArrSupport = true,
            suggestedHighHz = 185f,
            policy = RefreshRatePolicy.LOCK_MAX
        )
        assertEquals(4, locked.preferredDisplayModeId)
        assertEquals(185f, locked.preferredRefreshRateHz, 0.01f)
        assertEquals(185f, locked.viewCeilingHz, 0.01f)
        assertFalse(locked.powerSavingsBalanced)

        val powerSave = DisplayRefreshRatePlanner.plan(
            currentMode = mode185,
            allModes = modes,
            hasArrSupport = true,
            suggestedHighHz = 185f,
            policy = RefreshRatePolicy.POWER_SAVE_60HZ
        )
        assertEquals(1, powerSave.preferredDisplayModeId)
        assertEquals(60f, powerSave.preferredRefreshRateHz, 0.01f)
        assertEquals(60f, powerSave.viewCeilingHz, 0.01f)
        assertFalse(powerSave.boostOnTouch)
        assertTrue(powerSave.powerSavingsBalanced)
    }

    @Test
    fun `handles 60Hz-only panels cleanly and propagates runtime display info to diagnostics`() {
        val mode60 = DisplayModeCandidate(1, 1080, 1920, 60f)
        val decision = DisplayRefreshRatePlanner.plan(
            currentMode = mode60,
            allModes = listOf(mode60),
            hasArrSupport = false,
            suggestedHighHz = 60f,
            policy = RefreshRatePolicy.ADAPTIVE_VRR
        )

        assertEquals(60f, decision.viewCeilingHz, 0.01f)
        assertEquals("60Hz 硬件原生", decision.capability.formatShortBadge())

        AppVersion.updateRuntimeDisplayInfo(
            badge = "60-185Hz ARR · 当前 165Hz",
            summary = "Compose Canvas + 硬件加速 (60-185Hz ARR)",
            maxRefreshRateHz = 240f
        )
        assertEquals(185f, AppVersion.runtimeMaxRefreshRateHz, 0.01f)
        assertTrue(AppVersion.getDiagnosticInfo().contains("60-185Hz ARR"))
    }
}
