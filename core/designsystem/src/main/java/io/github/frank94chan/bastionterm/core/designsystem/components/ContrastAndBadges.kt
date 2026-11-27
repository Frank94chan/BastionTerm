package io.github.frank94chan.bastionterm.core.designsystem.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 按 WCAG 2.1 相对亮度比 formula 计算双色对比度 (1.0f ~ 21.0f)。
 */
fun Color.contrastRatioWith(other: Color): Float {
    val l1 = luminance()
    val l2 = other.luminance()
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * 基于 WCAG 2.1 AA (>= 4.5:1) 最优数学对比度选择深色或纯白前景：
 * 优先在满足 >= 4.5:1 时选用柔和深墨黑 (#111318) 避免纯黑刺眼，极限中灰区兜底纯黑 (#000000) / 纯白 (#FFFFFF)
 * 确保全 sRGB 色域任意背景下均严格满足 >= 4.5:1 对比度要求。
 */
fun Color.bestContentColor(): Color {
    val softDarkInk = Color(0xFF111318)
    val lightInk = Color(0xFFFFFFFF)
    val softDarkContrast = contrastRatioWith(softDarkInk)
    val lightContrast = contrastRatioWith(lightInk)
    if (softDarkContrast >= lightContrast && softDarkContrast >= 4.5f) {
        return softDarkInk
    }
    if (lightContrast >= 4.5f) {
        return lightInk
    }
    val pureBlackInk = Color(0xFF000000)
    return if (contrastRatioWith(pureBlackInk) >= lightContrast) pureBlackInk else lightInk
}

/**
 * 将用户输入的任意十六进制色调整为在当前浅色/深色主题下高可读的文本/图标前景色。
 */
fun Color.adaptiveForeground(isDarkTheme: Boolean): Color {
    val lum = luminance()
    return when {
        !isDarkTheme && lum > 0.35f -> lerp(this, Color(0xFF111318), 0.52f)
        isDarkTheme && lum < 0.28f -> lerp(this, Color(0xFFFFFFFF), 0.55f)
        else -> this
    }
}

/**
 * 文件夹微标的主题自适应柔和色彩组合：保留色相辨识度同时抑制高饱和刺眼感，
 * 并保证文字对底色的对比度严格满足 WCAG AA (>= 4.5:1)。
 */
data class FolderBadgeVisualColors(
    val containerColor: Color,
    val borderColor: Color,
    val iconColor: Color,
    val textColor: Color
)

/**
 * 将任意高饱和或高亮度十六进制文件夹颜色收敛为护眼、低饱和的主题适配点缀色（纯 sRGB 运算，支持 JVM 单测）。
 */
fun Color.softenFolderAccent(isDarkTheme: Boolean): Color {
    val r = red.coerceIn(0f, 1f)
    val g = green.coerceIn(0f, 1f)
    val b = blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val l = (max + min) * 0.5f

    val s = if (d < 1e-5f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f)).coerceAtLeast(1e-5f)
    val h = when {
        d < 1e-5f -> 0f
        max == r -> ((g - b) / d + (if (g < b) 6f else 0f)) / 6f
        max == g -> ((b - r) / d + 2f) / 6f
        else -> ((r - g) / d + 4f) / 6f
    }

    val clampedS = minOf(s, if (isDarkTheme) 0.44f else 0.48f)
    val clampedL = if (isDarkTheme) l.coerceIn(0.64f, 0.76f) else l.coerceIn(0.32f, 0.44f)
    return hslToComposeColor(h, clampedS, clampedL, alpha)
}

private fun hslToComposeColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    if (s < 1e-5f) {
        return Color(red = l, green = l, blue = l, alpha = alpha)
    }
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    fun hueToChannel(tRaw: Float): Float {
        var t = tRaw
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }.coerceIn(0f, 1f)
    }
    return Color(
        red = hueToChannel(h + 1f / 3f),
        green = hueToChannel(h),
        blue = hueToChannel(h - 1f / 3f),
        alpha = alpha
    )
}

fun resolveFolderBadgeColors(
    rawAccent: Color,
    cardSurface: Color,
    isDarkTheme: Boolean
): FolderBadgeVisualColors {
    val softAccent = rawAccent.softenFolderAccent(isDarkTheme)
    val containerColor = lerp(cardSurface, softAccent, if (isDarkTheme) 0.16f else 0.10f)
    val borderColor = softAccent.copy(alpha = if (isDarkTheme) 0.30f else 0.26f)
    val anchorInk = if (isDarkTheme) Color(0xFFF1F5F9) else Color(0xFF111318)

    var readableText = softAccent
    if (readableText.contrastRatioWith(containerColor) < 4.5f) {
        for (step in 1..10) {
            val candidate = lerp(softAccent, anchorInk, step * 0.1f)
            if (candidate.contrastRatioWith(containerColor) >= 4.5f) {
                readableText = candidate
                break
            }
        }
        if (readableText.contrastRatioWith(containerColor) < 4.5f) {
            readableText = containerColor.bestContentColor()
        }
    }

    return FolderBadgeVisualColors(
        containerColor = containerColor,
        borderColor = borderColor,
        iconColor = softAccent,
        textColor = readableText
    )
}

@Composable
fun rememberSoftFolderAccent(hex: String?, fallback: Color): Color {
    val parsed = rememberParsedColor(hex, fallback)
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(parsed, isDarkTheme) {
        parsed.softenFolderAccent(isDarkTheme)
    }
}

@Composable
fun rememberParsedColor(hex: String?, fallback: Color): Color =
    remember(hex, fallback) {
        if (hex.isNullOrBlank()) return@remember fallback
        runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)
    }

/**
 * 严格遵循 AGENTS.md 7.1 单行微标铁律：
 * 内置 maxLines = 1、softWrap = false、overflow = TextOverflow.Ellipsis，杜绝中文折行撑破卡片。
 */
@Composable
fun SingleLineBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    borderColor: Color? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        contentColor = contentColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 严格遵循 AGENTS.md 7.2 活跃会话断开二次确认铁律的统一 M3 弹窗。
 */
@Composable
fun ActiveSessionConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            FilledTonalButton(
                onClick = onConfirm,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(confirmLabel, maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", maxLines = 1, softWrap = false)
            }
        }
    )
}
