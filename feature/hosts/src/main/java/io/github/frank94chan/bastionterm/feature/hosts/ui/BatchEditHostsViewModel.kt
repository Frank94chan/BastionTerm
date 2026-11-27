package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.domain.usecase.BatchUpdateHostsUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveSnippetUseCase
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.FontOption
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Snippet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BatchEditHostsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val terminalFontGateway: TerminalFontGateway,
    private val batchUpdateHostsUseCase: BatchUpdateHostsUseCase,
    private val saveSnippetUseCase: SaveSnippetUseCase
) : ViewModel() {

    val settingsFlow: StateFlow<AppSettings> = settingsRepository.settingsFlow

    private val _availableFonts = MutableStateFlow(terminalFontGateway.getAvailableFonts())
    val availableFonts: StateFlow<List<FontOption>> = _availableFonts.asStateFlow()

    fun refreshFonts() {
        _availableFonts.value = terminalFontGateway.getAvailableFonts()
    }

    fun saveSnippet(snippet: Snippet) {
        viewModelScope.launch {
            runCatching { saveSnippetUseCase(snippet) }
        }
    }

    fun applyBatchUpdate(updatedHosts: List<Host>, onDone: () -> Unit) {
        viewModelScope.launch {
            batchUpdateHostsUseCase(updatedHosts)
            onDone()
        }
    }
}
