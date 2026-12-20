package dev.arcpane.files.ui.terminal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arcpane.files.terminal.TerminalSession
import dev.arcpane.files.terminal.TerminalTabState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TerminalUiState(
    val tabs: List<TerminalTabState> = emptyList(),
    val activeTabId: String? = null,
    val fontSizeSp: Float = 12.5f,
    val completions: List<String> = emptyList()
) {
    val activeTab: TerminalTabState?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
}

class TerminalViewModel : ViewModel() {
    private val sessions = LinkedHashMap<String, TerminalSession>()
    private val observers = HashMap<String, kotlinx.coroutines.Job>()

    private val _uiState = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    fun ensureInitialTab(initialDir: String, startAsRoot: Boolean) {
        if (sessions.isEmpty()) {
            openTab(initialDir, startAsRoot)
        }
    }

    fun openTab(initialDir: String, startAsRoot: Boolean) {
        val session = TerminalSession(initialDir = initialDir, startAsRoot = startAsRoot)
        sessions[session.id] = session
        session.start()

        val job = viewModelScope.launch {
            session.state.collect { tabState ->
                _uiState.update { state ->
                    val existingIdx = state.tabs.indexOfFirst { it.id == tabState.id }
                    val nextList = if (existingIdx >= 0) {
                        state.tabs.toMutableList().apply { set(existingIdx, tabState) }
                    } else {
                        state.tabs + tabState
                    }
                    state.copy(tabs = nextList)
                }
            }
        }
        observers[session.id] = job
        _uiState.update { it.copy(activeTabId = session.id, completions = emptyList()) }
    }

    fun selectTab(tabId: String) {
        if (tabId in sessions) {
            _uiState.update { it.copy(activeTabId = tabId, completions = emptyList()) }
        }
    }

    fun closeTab(tabId: String) {
        observers.remove(tabId)?.cancel()
        sessions.remove(tabId)?.close()
        _uiState.update { state ->
            val nextTabs = state.tabs.filterNot { it.id == tabId }
            val nextActive = if (state.activeTabId == tabId) nextTabs.lastOrNull()?.id else state.activeTabId
            state.copy(tabs = nextTabs, activeTabId = nextActive, completions = emptyList())
        }
    }

    fun sendCommand(command: String) {
        activeSession()?.sendCommand(command)
        _uiState.update { it.copy(completions = emptyList()) }
    }

    fun sendInterrupt() {
        activeSession()?.sendInterrupt()
    }

    fun clearActive() {
        activeSession()?.clear()
    }

    fun restartActive() {
        activeSession()?.restart()
    }

    fun requestCompletions(currentInput: String) {
        val session = activeSession() ?: return
        val lastToken = currentInput.substringAfterLast(' ')
        viewModelScope.launch {
            val results = session.completeToken(lastToken)
            _uiState.update { it.copy(completions = results) }
        }
    }

    fun clearCompletions() {
        _uiState.update { it.copy(completions = emptyList()) }
    }

    fun adjustFontSize(delta: Float) {
        _uiState.update { it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(9f, 22f)) }
    }

    fun activePlainOutput(): String = activeSession()?.plainOutput().orEmpty()

    private fun activeSession(): TerminalSession? {
        val id = _uiState.value.activeTabId ?: sessions.keys.firstOrNull()
        return id?.let { sessions[it] }
    }

    override fun onCleared() {
        observers.values.forEach { it.cancel() }
        sessions.values.forEach { it.close() }
        sessions.clear()
        super.onCleared()
    }
}
