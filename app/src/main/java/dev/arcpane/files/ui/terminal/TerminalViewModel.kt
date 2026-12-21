package dev.arcpane.files.ui.terminal

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arcpane.files.terminal.TerminalKey
import dev.arcpane.files.terminal.TerminalSession
import dev.arcpane.files.terminal.TerminalTabState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TerminalCursorStyle {
    BLOCK,
    UNDERLINE,
    BAR
}

data class TerminalUiState(
    val tabs: List<TerminalTabState> = emptyList(),
    val activeTabId: String? = null,
    val fontSizeSp: Float = 11.5f,
    val cursorStyle: TerminalCursorStyle = TerminalCursorStyle.BLOCK
) {
    val activeTab: TerminalTabState?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
}

class TerminalViewModel(
    private val context: Context
) : ViewModel() {
    private val sessions = LinkedHashMap<String, TerminalSession>()
    private val observers = HashMap<String, Job>()

    private val _uiState = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    fun openOrFocusTab(initialDir: String, startAsRoot: Boolean, openNewTab: Boolean) {
        if (openNewTab || sessions.isEmpty()) {
            openTab(initialDir, startAsRoot)
        } else if (activeSession()?.state?.value?.isAlive == false) {
            restartActive()
        }
    }

    fun openTab(initialDir: String, startAsRoot: Boolean) {
        val session = TerminalSession(
            initialDir = initialDir,
            startAsRoot = startAsRoot,
            appFilesDir = context.filesDir.absolutePath
        )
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
        _uiState.update { it.copy(activeTabId = session.id) }
    }

    fun selectTab(tabId: String) {
        if (tabId in sessions) {
            _uiState.update { it.copy(activeTabId = tabId) }
        }
    }

    fun closeTab(tabId: String) {
        observers.remove(tabId)?.cancel()
        sessions.remove(tabId)?.close()
        _uiState.update { state ->
            val nextTabs = state.tabs.filterNot { it.id == tabId }
            val nextActive = if (state.activeTabId == tabId) nextTabs.lastOrNull()?.id else state.activeTabId
            state.copy(tabs = nextTabs, activeTabId = nextActive)
        }
    }

    fun writeBytes(data: ByteArray) {
        activeSession()?.writeBytes(data)
    }

    fun writeText(text: String) {
        activeSession()?.writeText(text)
    }

    fun pasteText(text: String) {
        activeSession()?.pasteText(text)
    }

    fun sendKey(key: TerminalKey) {
        activeSession()?.sendKey(key)
    }

    fun sendCtrl(ch: Char) {
        activeSession()?.sendCtrl(ch)
    }

    fun sendAlt(ch: Char) {
        activeSession()?.sendAlt(ch)
    }

    fun sendSignal(signal: Int) {
        activeSession()?.sendSignal(signal)
    }

    fun resizeActive(rows: Int, cols: Int) {
        activeSession()?.resize(rows, cols)
    }

    fun clearActive() {
        activeSession()?.clear()
    }

    fun restartActive() {
        activeSession()?.restart()
    }

    fun adjustFontSize(delta: Float) {
        _uiState.update { it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(8f, 22f)) }
    }

    fun setFontSizeSp(sizeSp: Float) {
        _uiState.update { it.copy(fontSizeSp = sizeSp.coerceIn(8f, 22f)) }
    }

    fun setCursorStyle(style: TerminalCursorStyle) {
        _uiState.update { it.copy(cursorStyle = style) }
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
