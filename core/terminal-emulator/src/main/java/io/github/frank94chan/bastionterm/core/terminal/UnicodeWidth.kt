package io.github.frank94chan.bastionterm.core.terminal

/**
 * Unicode 字符终端显示列宽计算工具 (Unicode Terminal Column Width / wcwidth)
 * 遵循 Unicode Standard Annex #11 (East Asian Width) 标准与 POSIX wcwidth 规范：
 * - 控制字符与零宽字符 / 组合字符: 宽度为 0
 * - 标准 ASCII、半角字符、拉丁字母、数字: 宽度为 1
 * - CJK 汉字、全角标点符号、日文假名、韩文音节、全角变体、常见终端 Emoji 与图形符号: 宽度为 2
 */
object UnicodeWidth {

    /**
     * 获取指定 Unicode CodePoint 的终端列宽（0, 1 或 2）
     */
    fun getCharWidth(codePoint: Int): Int {
        // 0. ASCII 可打印字符快路径（跳过 ICU 字符分类与 25+ 段宽字符区间检查）
        if (codePoint in 0x20..0x7E) {
            return 1
        }

        // 1. 空字符与控制字符
        if (codePoint == 0 || (codePoint in 1..31) || (codePoint in 0x7F..0x9F)) {
            return 0
        }

        // 2. 零宽与组合字符 (Combining Marks, Non-spacing marks, Format characters)
        val type = Character.getType(codePoint)
        if (type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.FORMAT.toInt()
        ) {
            if (codePoint != 0x00AD) { // Soft Hyphen
                return 0
            }
        }

        // 3. 全角 / CJK / 宽字符判定 (East Asian Wide / Fullwidth)
        if (isWide(codePoint)) {
            return 2
        }

        // 4. 标准单列宽字符
        return 1
    }

    /**
     * 判断 CodePoint 是否为双列宽字符 (Wide / Fullwidth)
     */
    fun isWide(codePoint: Int): Boolean {
        // CJK 统一表意文字主区 (CJK Unified Ideographs: 4E00..9FFF)
        if (codePoint in 0x4E00..0x9FFF) return true

        // CJK 统一表意文字扩展区 (Extension A ~ I)
        if (codePoint in 0x3400..0x4DBF) return true
        if (codePoint in 0x20000..0x2A6DF) return true
        if (codePoint in 0x2A700..0x2B73F) return true
        if (codePoint in 0x2B740..0x2B81F) return true
        if (codePoint in 0x2B820..0x2CEAF) return true
        if (codePoint in 0x2CEB0..0x2EBEF) return true
        if (codePoint in 0x30000..0x3134F) return true
        if (codePoint in 0x31350..0x323AF) return true

        // CJK 兼容表意文字 (Compatibility Ideographs)
        if (codePoint in 0xF900..0xFAFF) return true
        if (codePoint in 0x2F800..0x2FA1F) return true

        // CJK 符号和标点 (、。〈〉《》「」『』【】〔〕〖〗〜〸〹〺 等: 3000..303F)
        if (codePoint in 0x3000..0x303F) return true

        // 全角 ASCII 变体及全角符号 (！＂＃＄％＆＇（）＊＋，－．／０..９：；＜＝＞？＠Ａ..Ｚ［＼］＾＿｀ａ..ｚ｛｜｝～ 等: FF01..FF60, FFE0..FFE6)
        if (codePoint in 0xFF01..0xFF60) return true
        if (codePoint in 0xFFE0..0xFFE6) return true

        // 日文平假名与片假名 (Hiragana & Katakana: 3040..309F, 30A0..30FF, 31F0..31FF)
        if (codePoint in 0x3040..0x309F) return true
        if (codePoint in 0x30A0..0x30FF) return true
        if (codePoint in 0x31F0..0x31FF) return true

        // 韩文音节与谚文字母 (Hangul: AC00..D7AF, 1100..11FF, 3130..318F, A960..A97F, D7B0..D7FF)
        if (codePoint in 0xAC00..0xD7AF) return true
        if (codePoint in 0x1100..0x11FF) return true
        if (codePoint in 0x3130..0x318F) return true
        if (codePoint in 0xA960..0xA97F) return true
        if (codePoint in 0xD7B0..0xD7FF) return true

        // 中日韩部首与描述字符 (2E80..2EFF, 2F00..2FDF, 2FF0..2FFF)
        if (codePoint in 0x2E80..0x2EFF) return true
        if (codePoint in 0x2F00..0x2FDF) return true
        if (codePoint in 0x2FF0..0x2FFF) return true

        // 注音符号 (Bopomofo: 3100..312F, 31A0..31BF)
        if (codePoint in 0x3100..0x312F) return true
        if (codePoint in 0x31A0..0x31BF) return true

        // 封闭式中日韩文字和月份、中日韩兼容 (3200..32FF, 3300..33FF)
        if (codePoint in 0x3200..0x32FF) return true
        if (codePoint in 0x3300..0x33FF) return true

        // 彝文音节与部首 (A000..A4CF)
        if (codePoint in 0xA000..0xA4CF) return true

        // 杂项符号、Dingbats (如 ✔ \u2714, ✖ \u2716, ⚡ \u26A1, ★ \u2605, ⏳ \u23F3 等)
        if (codePoint in 0x2600..0x27BF) return true
        if (codePoint in 0x2B00..0x2BFF) return true
        if (codePoint in 0x2300..0x23FF) return true

        // Emoji 与扩展图形符号 (1F000..1FAFF)
        if (codePoint in 0x1F000..0x1FAFF) return true

        return false
    }
}
