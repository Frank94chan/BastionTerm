package io.github.frank94chan.bastionterm.core.model

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 纯 Kotlin 的显示模式描述与 60-185Hz 刷新率调度规划器：
 * - 严格在同一物理分辨率 (physicalWidth x physicalHeight) 内选择刷新率模式，避免误切分辨率；
 * - 兼容现代 ARR / LTPO 的 alternativeRefreshRates 无缝变帧档位与离散高刷模式；
 * - 支持 60Hz 至 185Hz 全区间动态投票与策略切换。
 */
data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRateHz: Float,
    val alternativeRefreshRatesHz: List<Float> = emptyList()
)

data class DisplayRefreshCapability(
    val currentRefreshRateHz: Float,
    val minSupportedHz: Float,
    val maxSupportedHz: Float,
    val supportedRatesHz: List<Float>,
    val hasArrSupport: Boolean,
    val activePolicy: RefreshRatePolicy
) {
    fun formatShortBadge(): String {
        val minInt = minSupportedHz.roundToInt()
        val maxInt = maxSupportedHz.roundToInt()
        val curInt = currentRefreshRateHz.roundToInt()
        if (activePolicy == RefreshRatePolicy.POWER_SAVE_60HZ) {
            return "60Hz 省电锁定 (硬件峰值 ${maxInt}Hz)"
        }
        val tech = if (hasArrSupport) "ARR" else "VRR"
        return if (maxInt > minInt) {
            if (activePolicy == RefreshRatePolicy.LOCK_MAX) {
                "${minInt}-${maxInt}Hz $tech · 锁定 ${maxInt}Hz"
            } else {
                "${minInt}-${maxInt}Hz $tech · 当前 ${curInt}Hz"
            }
        } else {
            "${curInt}Hz 硬件原生"
        }
    }

    fun formatDiagnosticSummary(): String {
        val ratesText = supportedRatesHz.joinToString("/") { "${it.roundToInt()}Hz" }
        val arrLabel = if (hasArrSupport) "ARR支持" else "模式切换"
        return "Compose Canvas + 硬件加速 (${formatShortBadge()} | $arrLabel | 档位: $ratesText | 策略: ${activePolicy.label})"
    }
}

data class WindowRefreshDecision(
    val preferredDisplayModeId: Int,
    val preferredRefreshRateHz: Float,
    val viewCeilingHz: Float,
    val boostOnTouch: Boolean,
    val powerSavingsBalanced: Boolean,
    val capability: DisplayRefreshCapability
)

object DisplayRefreshRatePlanner {

    const val MIN_SUPPORTED_HZ = 60f
    const val MAX_SUPPORTED_HZ = 185f
    private const val RATE_EPSILON_HZ = 0.5f

    fun plan(
        currentMode: DisplayModeCandidate,
        allModes: List<DisplayModeCandidate>,
        hasArrSupport: Boolean,
        suggestedHighHz: Float?,
        policy: RefreshRatePolicy
    ): WindowRefreshDecision {
        val sameResolutionModes = allModes.filter {
            it.physicalWidth == currentMode.physicalWidth &&
                it.physicalHeight == currentMode.physicalHeight
        }.ifEmpty { listOf(currentMode) }

        val validModes = sameResolutionModes.filter {
            it.refreshRateHz in (MIN_SUPPORTED_HZ - RATE_EPSILON_HZ)..(MAX_SUPPORTED_HZ + RATE_EPSILON_HZ)
        }.ifEmpty { listOf(currentMode) }

        val ratePool = mutableListOf<Float>()
        for (mode in validModes) {
            if (mode.refreshRateHz in (MIN_SUPPORTED_HZ - RATE_EPSILON_HZ)..(MAX_SUPPORTED_HZ + RATE_EPSILON_HZ)) {
                ratePool += mode.refreshRateHz
            }
            for (alt in mode.alternativeRefreshRatesHz) {
                if (alt in (MIN_SUPPORTED_HZ - RATE_EPSILON_HZ)..(MAX_SUPPORTED_HZ + RATE_EPSILON_HZ)) {
                    ratePool += alt
                }
            }
        }
        if (suggestedHighHz != null &&
            suggestedHighHz in (MIN_SUPPORTED_HZ - RATE_EPSILON_HZ)..(MAX_SUPPORTED_HZ + RATE_EPSILON_HZ)
        ) {
            // Only honor suggestedHighHz when it stays within hardware mode bounds or ARR is active.
            val hardwarePeak = ratePool.maxOrNull() ?: currentMode.refreshRateHz
            if (hasArrSupport || suggestedHighHz <= hardwarePeak + RATE_EPSILON_HZ) {
                ratePool += suggestedHighHz
            }
        }

        val sortedRates = deduplicateRates(ratePool.ifEmpty { listOf(currentMode.refreshRateHz) })
        val minHz = sortedRates.first().coerceIn(MIN_SUPPORTED_HZ, MAX_SUPPORTED_HZ)
        val maxHz = sortedRates.last().coerceIn(minHz, MAX_SUPPORTED_HZ)

        val highestMode = validModes.maxWithOrNull(
            compareBy<DisplayModeCandidate>(
                { modePeakHz(it) },
                { it.refreshRateHz },
                { it.alternativeRefreshRatesHz.size }
            )
        ) ?: currentMode

        val sixtyHzMode = validModes.minByOrNull { abs(it.refreshRateHz - MIN_SUPPORTED_HZ) } ?: currentMode

        val selectedMode: DisplayModeCandidate
        val preferredRefreshRate: Float
        val viewCeilingHz: Float
        val boostOnTouch: Boolean
        val powerSavingsBalanced: Boolean

        when (policy) {
            RefreshRatePolicy.POWER_SAVE_60HZ -> {
                selectedMode = sixtyHzMode
                preferredRefreshRate = if (sixtyHzMode.refreshRateHz <= MIN_SUPPORTED_HZ + RATE_EPSILON_HZ) {
                    sixtyHzMode.refreshRateHz
                } else {
                    MIN_SUPPORTED_HZ
                }
                viewCeilingHz = MIN_SUPPORTED_HZ
                boostOnTouch = false
                powerSavingsBalanced = true
            }
            RefreshRatePolicy.LOCK_MAX -> {
                selectedMode = highestMode
                preferredRefreshRate = maxHz
                viewCeilingHz = maxHz
                boostOnTouch = true
                powerSavingsBalanced = false
            }
            RefreshRatePolicy.ADAPTIVE_VRR -> {
                selectedMode = highestMode
                // Leaving preferredRefreshRate = 0f avoids pinning ARR/LTPO panels to a single fixed rate
                // when idle, while preferredDisplayModeId keeps the high-Hz-capable resolution mode selected.
                preferredRefreshRate = if (hasArrSupport || highestMode.alternativeRefreshRatesHz.size > 1) {
                    0f
                } else {
                    maxHz
                }
                viewCeilingHz = maxHz
                boostOnTouch = true
                powerSavingsBalanced = true
            }
        }

        val capability = DisplayRefreshCapability(
            currentRefreshRateHz = currentMode.refreshRateHz.coerceIn(MIN_SUPPORTED_HZ, MAX_SUPPORTED_HZ),
            minSupportedHz = minHz,
            maxSupportedHz = maxHz,
            supportedRatesHz = sortedRates,
            hasArrSupport = hasArrSupport,
            activePolicy = policy
        )

        return WindowRefreshDecision(
            preferredDisplayModeId = selectedMode.modeId,
            preferredRefreshRateHz = preferredRefreshRate,
            viewCeilingHz = viewCeilingHz,
            boostOnTouch = boostOnTouch,
            powerSavingsBalanced = powerSavingsBalanced,
            capability = capability
        )
    }

    private fun modePeakHz(mode: DisplayModeCandidate): Float {
        val altPeak = mode.alternativeRefreshRatesHz
            .filter { it <= MAX_SUPPORTED_HZ + RATE_EPSILON_HZ }
            .maxOrNull() ?: 0f
        return maxOf(
            mode.refreshRateHz.coerceAtMost(MAX_SUPPORTED_HZ),
            altPeak.coerceAtMost(MAX_SUPPORTED_HZ)
        )
    }

    private fun deduplicateRates(rates: List<Float>): List<Float> {
        val sorted = rates.map { it.coerceIn(MIN_SUPPORTED_HZ, MAX_SUPPORTED_HZ) }.sorted()
        val deduped = mutableListOf<Float>()
        for (rate in sorted) {
            if (deduped.isEmpty() || abs(rate - deduped.last()) >= 1.0f) {
                deduped += rate
            } else {
                deduped[deduped.lastIndex] = maxOf(deduped.last(), rate)
            }
        }
        return deduped
    }
}
