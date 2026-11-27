package io.github.frank94chan.bastionterm.feature.terminal.ui

/**
 * 终端视口尺寸与排版自适应模式
 */
enum class TerminalSizingMode {
    AUTO_FREE_ZOOM,  // 自由缩放：字号缩小时，列数自动增加，以充分利用整屏横向宽度
    FIXED_COLUMNS    // 固定列数自适应：设定固定列宽（如80/100/120/132/160列），字体大小自动缩放适配屏幕
}
