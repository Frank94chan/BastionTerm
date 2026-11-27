package io.github.frank94chan.bastionterm.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Material Design 3 语义扩展色板：
 * 所有浅色/深色组合均满足 WCAG AA (>= 4.5:1) 对比度，防止文本、徽章、符号与背景产生视觉干扰。
 */
@Immutable
data class SshExtendedColors(
    val isDark: Boolean,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val codeSurface: Color,
    val onCodeSurface: Color,
    val subtleBorder: Color
)

val LightSshExtendedColors = SshExtendedColors(
    isDark = false,
    success = Color(0xFF146C2E),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFC4EED0),
    onSuccessContainer = Color(0xFF072711),
    warning = Color(0xFF8A5000),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFE0B2),
    onWarningContainer = Color(0xFF2D1600),
    info = Color(0xFF0B57D0),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFD3E3FD),
    onInfoContainer = Color(0xFF041E49),
    accent = Color(0xFF6750A4),
    accentContainer = Color(0xFFEADDFF),
    onAccentContainer = Color(0xFF21005D),
    codeSurface = Color(0xFFF1F3F8),
    onCodeSurface = Color(0xFF1A1C22),
    subtleBorder = Color(0xFFCAC4D0)
)

val DarkSshExtendedColors = SshExtendedColors(
    isDark = true,
    success = Color(0xFF6DD58C),
    onSuccess = Color(0xFF003915),
    successContainer = Color(0xFF0F5223),
    onSuccessContainer = Color(0xFFC4EED0),
    warning = Color(0xFFFFB74D),
    onWarning = Color(0xFF472A00),
    warningContainer = Color(0xFF663C00),
    onWarningContainer = Color(0xFFFFE0B2),
    info = Color(0xFFA8C7FA),
    onInfo = Color(0xFF062E6F),
    infoContainer = Color(0xFF0842A0),
    onInfoContainer = Color(0xFFD3E3FD),
    accent = Color(0xFFD0BCFF),
    accentContainer = Color(0xFF4F378B),
    onAccentContainer = Color(0xFFEADDFF),
    codeSurface = Color(0xFF14171F),
    onCodeSurface = Color(0xFFE3E7F0),
    subtleBorder = Color(0xFF44474F)
)

val LocalSshColors = staticCompositionLocalOf { LightSshExtendedColors }
