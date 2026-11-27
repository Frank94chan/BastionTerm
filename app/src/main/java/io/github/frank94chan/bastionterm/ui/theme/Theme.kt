package io.github.frank94chan.bastionterm.ui.theme

import androidx.compose.runtime.Composable
import io.github.frank94chan.bastionterm.core.designsystem.theme.SshClientTheme
import io.github.frank94chan.bastionterm.core.model.ThemeMode

@Composable
fun BastionTermTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    amoledDark: Boolean = false,
    content: @Composable () -> Unit
) {
    SshClientTheme(
        themeMode = themeMode,
        dynamicColor = dynamicColor,
        amoledDark = amoledDark,
        content = content
    )
}
