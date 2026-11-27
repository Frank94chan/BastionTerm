package io.github.frank94chan.bastionterm.feature.terminal.font

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import io.github.frank94chan.bastionterm.core.designsystem.font.TerminalFontItem
import io.github.frank94chan.bastionterm.core.designsystem.font.TerminalFontRepository

typealias TerminalFontItem = TerminalFontItem

object FontManager {
    val BUILTIN_FONTS: List<TerminalFontItem>
        get() = TerminalFontRepository.BUILTIN_FONTS

    fun getTypeface(context: Context, fontName: String?): Typeface =
        TerminalFontRepository.getTypeface(context, fontName)

    fun importCustomFont(context: Context, uri: Uri, customName: String): TerminalFontItem =
        TerminalFontRepository.importCustomFont(context, uri, customName)

    fun deleteCustomFont(context: Context, fontName: String): Boolean =
        TerminalFontRepository.deleteCustomFont(context, fontName)

    fun getAvailableFonts(context: Context): List<TerminalFontItem> =
        TerminalFontRepository.getAvailableFonts(context)
}
