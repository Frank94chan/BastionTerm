package io.github.frank94chan.bastionterm.feature.hosts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.usecase.DeleteSnippetUseCase
import io.github.frank94chan.bastionterm.core.domain.usecase.SaveSnippetUseCase
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.Snippet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HighlightRulesViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val rulesFlow: StateFlow<List<HighlightRule>> = settingsRepository.highlightRulesFlow

    fun saveRules(rules: List<HighlightRule>) {
        settingsRepository.saveHighlightRules(rules)
    }
}

@HiltViewModel
class SnippetsManagementViewModel @Inject constructor(
    private val saveSnippetUseCase: SaveSnippetUseCase,
    private val deleteSnippetUseCase: DeleteSnippetUseCase
) : ViewModel() {
    fun saveSnippet(snippet: Snippet) {
        viewModelScope.launch {
            runCatching { saveSnippetUseCase(snippet) }
        }
    }

    fun deleteSnippet(snippet: Snippet) {
        viewModelScope.launch {
            deleteSnippetUseCase(snippet)
        }
    }
}
