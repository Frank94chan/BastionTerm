package io.github.frank94chan.bastionterm.display

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import io.github.frank94chan.bastionterm.core.model.AppVersion
import io.github.frank94chan.bastionterm.core.model.DisplayModeCandidate
import io.github.frank94chan.bastionterm.core.model.DisplayRefreshRatePlanner
import io.github.frank94chan.bastionterm.core.model.RefreshRatePolicy
import io.github.frank94chan.bastionterm.core.model.WindowRefreshDecision

/**
 * Android 16+ (API 36+) Display 模式探测与 ARR/VRR 窗口调度器：
 * - 监听 DisplayManager.DisplayListener（外接显示器、折叠屏切换、系统刷新率变更）；
 * - 严格按同物理分辨率选模，打通 60Hz–185Hz 全档位窗口调度与版本诊断回显。
 */
class DisplayRefreshRateController(
    private val activity: Activity
) {
    private val displayManager = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentPolicy: RefreshRatePolicy = RefreshRatePolicy.ADAPTIVE_VRR
    private var isRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            if (displayId == resolveActiveDisplayId()) {
                applyPolicy(currentPolicy)
            }
        }

        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == resolveActiveDisplayId()) {
                applyPolicy(currentPolicy)
            }
        }
    }

    fun register() {
        if (!isRegistered && displayManager != null) {
            displayManager.registerDisplayListener(displayListener, mainHandler)
            isRegistered = true
        }
    }

    fun unregister() {
        if (isRegistered) {
            displayManager?.unregisterDisplayListener(displayListener)
            isRegistered = false
        }
    }

    fun applyPolicy(policy: RefreshRatePolicy): WindowRefreshDecision? {
        currentPolicy = policy
        return try {
            val display = resolveActiveDisplay() ?: return null
            val activeMode = display.mode ?: return null
            val supportedModes = display.supportedModes.orEmpty()

            val currentCandidate = toCandidate(activeMode)
            val allCandidates = supportedModes.map(::toCandidate)
            val hasArr = runCatching { display.hasArrSupport() }.getOrDefault(false)
            val suggestedHigh = runCatching {
                display.getSuggestedFrameRate(Display.FRAME_RATE_CATEGORY_HIGH)
            }.getOrNull()

            val decision = DisplayRefreshRatePlanner.plan(
                currentMode = currentCandidate,
                allModes = allCandidates,
                hasArrSupport = hasArr,
                suggestedHighHz = suggestedHigh,
                policy = policy
            )

            val window = activity.window
            val params = window.attributes
            val modeChanged = params.preferredDisplayModeId != decision.preferredDisplayModeId ||
                params.preferredRefreshRate != decision.preferredRefreshRateHz
            if (modeChanged) {
                params.preferredDisplayModeId = decision.preferredDisplayModeId
                params.preferredRefreshRate = decision.preferredRefreshRateHz
                window.attributes = params
            }
            runCatching {
                window.setFrameRateBoostOnTouchEnabled(decision.boostOnTouch)
                window.setFrameRatePowerSavingsBalanced(decision.powerSavingsBalanced)
            }

            AppVersion.updateRuntimeDisplayInfo(
                badge = decision.capability.formatShortBadge(),
                summary = decision.capability.formatDiagnosticSummary(),
                maxRefreshRateHz = decision.viewCeilingHz
            )
            decision
        } catch (e: Throwable) {
            android.util.Log.w("DisplayRefreshRate", "Failed to apply display policy: ${e.message}")
            null
        }
    }

    private fun resolveActiveDisplay(): Display? {
        return activity.display ?: displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
    }

    private fun resolveActiveDisplayId(): Int {
        return resolveActiveDisplay()?.displayId ?: Display.DEFAULT_DISPLAY
    }

    private fun toCandidate(mode: Display.Mode): DisplayModeCandidate {
        val altRates = runCatching { mode.alternativeRefreshRates.toList() }.getOrDefault(emptyList())
        return DisplayModeCandidate(
            modeId = mode.modeId,
            physicalWidth = mode.physicalWidth,
            physicalHeight = mode.physicalHeight,
            refreshRateHz = mode.refreshRate,
            alternativeRefreshRatesHz = altRates
        )
    }
}
