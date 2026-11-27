package io.github.frank94chan.bastionterm.core.designsystem.theme

import androidx.compose.runtime.Immutable
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import kotlin.math.pow

@Immutable
data class SelectionVisualColors(
    val fillArgb: Int,
    val edgeArgb: Int,
    val compositeBgArgb: Int,
    val isInverse: Boolean
)

/**
 * 终端 6 大配色方案定义（含 16 色 ANSI 基准调色板 + 语义前/背景 + 光标 + 选区色）
 * 同时供原生 TerminalView 高性能 ARGB Int 渲染与 Compose 设置预览复用。
 */
@Immutable
data class TerminalColorScheme(
    val name: String,
    val backgroundArgb: Int,
    val foregroundArgb: Int,
    val cursorArgb: Int,
    val selectionArgb: Int,
    val accentArgb: Int,
    val ansiPalette: IntArray
) {
    fun resolve256Color(index: Int): Int {
        if (index in 0..15) return ansiPalette[index]
        if (index in 16..231) {
            val code = index - 16
            val rIdx = code / 36
            val gIdx = (code / 6) % 6
            val bIdx = code % 6
            val r = if (rIdx == 0) 0 else 55 + rIdx * 40
            val g = if (gIdx == 0) 0 else 55 + gIdx * 40
            val b = if (bIdx == 0) 0 else 55 + bIdx * 40
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        if (index in 232..255) {
            val gray = 8 + (index - 232) * 10
            return (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
        }
        return foregroundArgb
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TerminalColorScheme) return false
        return name == other.name &&
            backgroundArgb == other.backgroundArgb &&
            foregroundArgb == other.foregroundArgb &&
            cursorArgb == other.cursorArgb &&
            selectionArgb == other.selectionArgb &&
            accentArgb == other.accentArgb &&
            ansiPalette.contentEquals(other.ansiPalette)
    }

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + backgroundArgb
        result = 31 * result + foregroundArgb
        result = 31 * result + cursorArgb
        result = 31 * result + selectionArgb
        result = 31 * result + accentArgb
        result = 31 * result + ansiPalette.contentHashCode()
        return result
    }
}

object TerminalColorSchemes {

    val CatppuccinMocha = TerminalColorScheme(
        name = "Catppuccin Mocha",
        backgroundArgb = 0xFF1E1E2E.toInt(),
        foregroundArgb = 0xFFCDD6F4.toInt(),
        cursorArgb = 0xFFF5E0DC.toInt(),
        selectionArgb = 0x9989B4FA.toInt(),
        accentArgb = 0xFF89B4FA.toInt(),
        ansiPalette = intArrayOf(
            0xFF45475A.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFBAC2DE.toInt(),
            0xFF585B70.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFA6ADC8.toInt()
        )
    )

    val Dracula = TerminalColorScheme(
        name = "Dracula",
        backgroundArgb = 0xFF282A36.toInt(),
        foregroundArgb = 0xFFF8F8F2.toInt(),
        cursorArgb = 0xFFFF79C6.toInt(),
        selectionArgb = 0x99BD93F9.toInt(),
        accentArgb = 0xFFBD93F9.toInt(),
        ansiPalette = intArrayOf(
            0xFF21222C.toInt(), 0xFFFF5555.toInt(), 0xFF50FA7B.toInt(), 0xFFF1FA8C.toInt(),
            0xFFBD93F9.toInt(), 0xFFFF79C6.toInt(), 0xFF8BE9FD.toInt(), 0xFFF8F8F2.toInt(),
            0xFF6272A4.toInt(), 0xFFFF6E6E.toInt(), 0xFF69FF94.toInt(), 0xFFFFFFA5.toInt(),
            0xFFD6ACFF.toInt(), 0xFFFF92DF.toInt(), 0xFFA4FFFF.toInt(), 0xFFFFFFFF.toInt()
        )
    )

    val OneDark = TerminalColorScheme(
        name = "One Dark",
        backgroundArgb = 0xFF282C34.toInt(),
        foregroundArgb = 0xFFABB2BF.toInt(),
        cursorArgb = 0xFF61AFEF.toInt(),
        selectionArgb = 0x9961AFEF.toInt(),
        accentArgb = 0xFF61AFEF.toInt(),
        ansiPalette = intArrayOf(
            0xFF282C34.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
            0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFABB2BF.toInt(),
            0xFF5C6370.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
            0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFFFFFFF.toInt()
        )
    )

    val Nord = TerminalColorScheme(
        name = "Nord",
        backgroundArgb = 0xFF2E3440.toInt(),
        foregroundArgb = 0xFFD8DEE9.toInt(),
        cursorArgb = 0xFF88C0D0.toInt(),
        selectionArgb = 0x9988C0D0.toInt(),
        accentArgb = 0xFF88C0D0.toInt(),
        ansiPalette = intArrayOf(
            0xFF3B4252.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
            0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF88C0D0.toInt(), 0xFFE5E9F0.toInt(),
            0xFF4C566A.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
            0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF8FBCBB.toInt(), 0xFFECEFF4.toInt()
        )
    )

    val SolarizedDark = TerminalColorScheme(
        name = "Solarized Dark",
        backgroundArgb = 0xFF002B36.toInt(),
        foregroundArgb = 0xFF93A1A1.toInt(),
        cursorArgb = 0xFF2AA198.toInt(),
        selectionArgb = 0x99268BD2.toInt(),
        accentArgb = 0xFF268BD2.toInt(),
        ansiPalette = intArrayOf(
            0xFF073642.toInt(), 0xFFDC322F.toInt(), 0xFF859900.toInt(), 0xFFB58900.toInt(),
            0xFF268BD2.toInt(), 0xFFD33682.toInt(), 0xFF2AA198.toInt(), 0xFFEEE8D5.toInt(),
            0xFF586E75.toInt(), 0xFFCB4B16.toInt(), 0xFF859900.toInt(), 0xFFB58900.toInt(),
            0xFF839496.toInt(), 0xFF6C71C4.toInt(), 0xFF93A1A1.toInt(), 0xFFFDF6E3.toInt()
        )
    )

    val TokyoNight = TerminalColorScheme(
        name = "Tokyo Night",
        backgroundArgb = 0xFF1A1B26.toInt(),
        foregroundArgb = 0xFFC0CAF5.toInt(),
        cursorArgb = 0xFF7AA2F7.toInt(),
        selectionArgb = 0x997AA2F7.toInt(),
        accentArgb = 0xFF7AA2F7.toInt(),
        ansiPalette = intArrayOf(
            0xFF15161E.toInt(), 0xFFF7768E.toInt(), 0xFF9ECE6A.toInt(), 0xFFE0AF68.toInt(),
            0xFF7AA2F7.toInt(), 0xFFBB9AF7.toInt(), 0xFF7DCFFF.toInt(), 0xFFA9B1D6.toInt(),
            0xFF414868.toInt(), 0xFFF7768E.toInt(), 0xFF9ECE6A.toInt(), 0xFFE0AF68.toInt(),
            0xFF7AA2F7.toInt(), 0xFFBB9AF7.toInt(), 0xFF7DCFFF.toInt(), 0xFFC0CAF5.toInt()
        )
    )

    val allSchemes: List<TerminalColorScheme> = listOf(
        CatppuccinMocha,
        Dracula,
        OneDark,
        Nord,
        SolarizedDark,
        TokyoNight
    )

    private val byName: Map<String, TerminalColorScheme> = allSchemes.associateBy { it.name }

    fun resolve(name: String?): TerminalColorScheme {
        if (name.isNullOrBlank()) return CatppuccinMocha
        return byName[name] ?: allSchemes.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            ?: CatppuccinMocha
    }

    fun swatchBaseColorArgb(style: SelectionHighlightStyle, scheme: TerminalColorScheme = CatppuccinMocha): Int {
        return when (style) {
            SelectionHighlightStyle.THEME_ACCENT -> scheme.accentArgb
            SelectionHighlightStyle.INVERSE -> scheme.foregroundArgb
            SelectionHighlightStyle.AMBER -> 0xFFF59E0B.toInt()
            SelectionHighlightStyle.EMERALD -> 0xFF10B981.toInt()
            SelectionHighlightStyle.CORAL -> 0xFFF43F5E.toInt()
        }
    }

    /**
     * Pure-Int ARGB resolver used by both native Canvas rendering and Compose preview components.
     */
    fun resolveSelectionVisuals(
        scheme: TerminalColorScheme,
        style: SelectionHighlightStyle,
        alphaPercent: Int
    ): SelectionVisualColors {
        val clampedAlpha = alphaPercent.coerceIn(35, 95)
        if (style == SelectionHighlightStyle.INVERSE) {
            val solidFg = (scheme.foregroundArgb and 0x00FF_FFFF) or 0xFF00_0000.toInt()
            val edge = (scheme.accentArgb and 0x00FF_FFFF) or 0xCC00_0000.toInt()
            return SelectionVisualColors(
                fillArgb = solidFg,
                edgeArgb = edge,
                compositeBgArgb = solidFg,
                isInverse = true
            )
        }
        val baseRgb = swatchBaseColorArgb(style, scheme) and 0x00FF_FFFF
        val alphaByte = ((clampedAlpha * 255) / 100).coerceIn(0, 255)
        val fillArgb = (alphaByte shl 24) or baseRgb
        val edgeArgb = (0xE0 shl 24) or baseRgb
        val compositeBg = blendArgbOver(scheme.backgroundArgb, fillArgb)
        return SelectionVisualColors(
            fillArgb = fillArgb,
            edgeArgb = edgeArgb,
            compositeBgArgb = compositeBg,
            isInverse = false
        )
    }

    fun pickContrastingForegroundArgb(
        originalFgArgb: Int,
        selectionVisuals: SelectionVisualColors,
        themeBackgroundArgb: Int
    ): Int {
        return pickContrastingForegroundArgb(
            originalFgArgb = originalFgArgb,
            compositeBgArgb = selectionVisuals.compositeBgArgb,
            themeBackgroundArgb = themeBackgroundArgb,
            isInverse = selectionVisuals.isInverse
        )
    }

    fun pickContrastingForegroundArgb(
        originalFgArgb: Int,
        compositeBgArgb: Int,
        themeBackgroundArgb: Int,
        isInverse: Boolean
    ): Int {
        val darkCandidate = if (argbRelativeLuminance(themeBackgroundArgb) < 0.2f) {
            themeBackgroundArgb or 0xFF00_0000.toInt()
        } else {
            0xFF111318.toInt()
        }
        val whiteCandidate = 0xFFFFFFFF.toInt()
        val pureBlackCandidate = 0xFF000000.toInt()

        if (!isInverse) {
            val currentRatio = argbContrastRatio(compositeBgArgb, originalFgArgb)
            if (currentRatio >= 4.0f) {
                return originalFgArgb
            }
        }

        val darkRatio = argbContrastRatio(compositeBgArgb, darkCandidate)
        val whiteRatio = argbContrastRatio(compositeBgArgb, whiteCandidate)
        if (darkRatio >= whiteRatio && darkRatio >= 4.5f) {
            return darkCandidate
        }
        if (whiteRatio >= 4.5f) {
            return whiteCandidate
        }
        val pureBlackRatio = argbContrastRatio(compositeBgArgb, pureBlackCandidate)
        return if (pureBlackRatio >= whiteRatio) pureBlackCandidate else whiteCandidate
    }

    fun blendArgbOver(baseOpaqueArgb: Int, overlayArgb: Int): Int {
        val alpha = (overlayArgb ushr 24) and 0xFF
        if (alpha >= 255) return overlayArgb or 0xFF00_0000.toInt()
        if (alpha <= 0) return baseOpaqueArgb or 0xFF00_0000.toInt()
        val invAlpha = 255 - alpha
        val r = (((overlayArgb ushr 16) and 0xFF) * alpha + ((baseOpaqueArgb ushr 16) and 0xFF) * invAlpha) / 255
        val g = (((overlayArgb ushr 8) and 0xFF) * alpha + ((baseOpaqueArgb ushr 8) and 0xFF) * invAlpha) / 255
        val b = ((overlayArgb and 0xFF) * alpha + (baseOpaqueArgb and 0xFF) * invAlpha) / 255
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun argbRelativeLuminance(argb: Int): Float {
        fun linearize(channel: Int): Float {
            val c = channel / 255f
            return if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        }
        val r = linearize((argb ushr 16) and 0xFF)
        val g = linearize((argb ushr 8) and 0xFF)
        val b = linearize(argb and 0xFF)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    fun argbContrastRatio(argb1: Int, argb2: Int): Float {
        val l1 = argbRelativeLuminance(argb1)
        val l2 = argbRelativeLuminance(argb2)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
