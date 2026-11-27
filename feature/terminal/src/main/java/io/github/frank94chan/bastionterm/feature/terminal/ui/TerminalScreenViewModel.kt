package io.github.frank94chan.bastionterm.feature.terminal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import io.github.frank94chan.bastionterm.core.model.Snippet
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class TerminalScreenDialogState(
    val showDisplaySettingsDialog: Boolean = false,
    val showOverviewSheet: Boolean = false,
    val showPasswordPromptDialog: Boolean = false,
    val showQuickSnippetsSheet: Boolean = false,
    val showBatchCommandSheet: Boolean = false,
    val showBufferEditorDialog: Boolean = false,
    val showExtraKeysCustomizationSheet: Boolean = false,
    val showContextMenuSheet: Boolean = false,
    val showSftpDialog: Boolean = false,
    val showPortForwardSheet: Boolean = false,
    val showTelemetryDialog: Boolean = false,
    val showConfirmCloseAllDialog: Boolean = false,
    val sessionToConfirmClose: TerminalSession? = null,
    val sessionToConfirmReconnect: TerminalSession? = null
)

@HiltViewModel
class TerminalScreenViewModel @Inject constructor(
    val sessionManager: TerminalSessionManager,
    private val settingsRepository: SettingsRepository,
    snippetRepository: SnippetRepository,
    private val appLockRepository: AppLockRepository
) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = settingsRepository.settingsFlow
    val highlightRules: StateFlow<List<HighlightRule>> = settingsRepository.highlightRulesFlow
    val snippets: StateFlow<List<Snippet>> = snippetRepository.observeAllSnippets()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _dialogState = MutableStateFlow(TerminalScreenDialogState())
    val dialogState: StateFlow<TerminalScreenDialogState> = _dialogState.asStateFlow()

    fun updateDialogs(transform: (TerminalScreenDialogState) -> TerminalScreenDialogState) {
        _dialogState.update(transform)
    }

    fun updateExtraKeysLayout(newRow1: List<String>, newRow2: List<String>) {
        val current = settingsRepository.getSettings()
        settingsRepository.saveSettings(
            current.copy(
                extraKeysRow1 = newRow1,
                extraKeysRow2 = newRow2
            )
        )
    }

    fun updateSelectionHighlight(style: SelectionHighlightStyle, alphaPercent: Int) {
        val current = settingsRepository.getSettings()
        settingsRepository.saveSettings(
            current.copy(
                selectionHighlightStyle = style,
                selectionHighlightAlphaPercent = alphaPercent.coerceIn(35, 95)
            )
        )
    }

    fun suppressNextBackgroundLock(suppress: Boolean) {
        appLockRepository.setSuppressNextBackgroundLock(suppress)
    }
}
