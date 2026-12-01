package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.frank94chan.bastionterm.core.designsystem.theme.LocalSshColors
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession

/**
 * 紧凑型多会话 Tab 标签页栏：
 * 在保持紧凑工具栏高度的同时，将新建/总览与单标签页关闭按钮的点击热区扩充至 >= 36dp，防误触切页。
 */
@Composable
fun TerminalTabBar(
    sessions: List<TerminalSession>,
    activeSessionId: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onAddNewTab: () -> Unit,
    onOpenOverview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (session in sessions) {
                    val isActive = session.id == activeSessionId
                    SessionTabItem(
                        session = session,
                        isActive = isActive,
                        totalTabsCount = sessions.size,
                        onSelect = { onSelectTab(session.id) },
                        onClose = { onCloseTab(session.id) }
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onAddNewTab),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新建标签页",
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(3.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onOpenOverview),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = "会话总览",
                    tint = colorScheme.onSurface,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun SessionTabItem(
    session: TerminalSession,
    isActive: Boolean,
    totalTabsCount: Int,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val sshColors = LocalSshColors.current
    val statusColor = when (session.connectionState) {
        is SshConnectionState.Connected -> sshColors.success
        is SshConnectionState.Connecting -> sshColors.warning
        is SshConnectionState.Error -> colorScheme.error
        else -> colorScheme.outline
    }

    val (minW, maxW) = when {
        totalTabsCount <= 1 -> 72.dp to 176.dp
        totalTabsCount == 2 -> 68.dp to 148.dp
        totalTabsCount == 3 -> 64.dp to 126.dp
        else -> 60.dp to 112.dp
    }

    val tabTitle = session.customLabel ?: session.host.label

    Surface(
        modifier = Modifier
            .height(36.dp)
            .widthIn(min = minW, max = maxW)
            .clip(RoundedCornerShape(6.dp))
            .clickable { onSelect() },
        shape = RoundedCornerShape(6.dp),
        color = if (isActive) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (isActive) colorScheme.primary else colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(start = if (totalTabsCount > 3) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )

            if (!isActive && session.hasBackgroundAlert) {
                Spacer(modifier = Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (session.hasPendingBell) sshColors.warning else colorScheme.primary
                        )
                )
            }

            Spacer(modifier = Modifier.width(5.dp))

            Text(
                text = tabTitle,
                fontSize = if (totalTabsCount > 3) 11.sp else 11.5.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            // 扩大独立关闭热区至 36x36dp，防止想关闭会话时误切到 Tab
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "关闭会话",
                    tint = if (isActive) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
