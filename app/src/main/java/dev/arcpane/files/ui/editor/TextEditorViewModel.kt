package dev.arcpane.files.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arcpane.files.editor.text.EditorSession
import dev.arcpane.files.editor.text.LineEnding
import dev.arcpane.files.editor.text.SupportedEncoding
import dev.arcpane.files.editor.text.SyntaxLanguage
import dev.arcpane.files.editor.text.TextDocumentEngine
import dev.arcpane.files.editor.text.TextEncoding
import dev.arcpane.files.editor.text.TextMatch
import dev.arcpane.files.editor.text.VfsEditorBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TextEditorUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val fileName: String = "",
    val fileUri: String = "",
    val schemeLabel: String = "",
    val isReadOnly: Boolean = false,
    val lines: List<String> = listOf(""),
    val revision: Int = 0,
    val encoding: SupportedEncoding = SupportedEncoding.UTF_8,
    val lineEnding: LineEnding = LineEnding.LF,
    val language: SyntaxLanguage = SyntaxLanguage.PLAIN,
    val fontSizeSp: Float = 13f,
    val wordWrap: Boolean = false,
    val isDirty: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val activeLineIndex: Int = -1,
    val showSearchBar: Boolean = false,
    val searchQuery: String = "",
    val replaceQuery: String = "",
    val caseSensitive: Boolean = false,
    val useRegex: Boolean = false,
    val matches: List<TextMatch> = emptyList(),
    val currentMatchIdx: Int = -1,
    val scrollToLineRequest: Int? = null,
    val message: String? = null,
    val error: String? = null
)

class TextEditorViewModel(
    private val editorBridge: VfsEditorBridge
) : ViewModel() {

    private val engine = TextDocumentEngine()
    private var session: EditorSession? = null
    private var rawBytes: ByteArray = ByteArray(0)

    private val _uiState = MutableStateFlow(TextEditorUiState())
    val uiState: StateFlow<TextEditorUiState> = _uiState.asStateFlow()

    fun openFile(uri: String, forceReadOnly: Boolean, initialFontSize: Float, initialWordWrap: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    fileUri = uri,
                    fontSizeSp = initialFontSize,
                    wordWrap = initialWordWrap
                )
            }
            try {
                val opened = editorBridge.openSession(uri, forceReadOnly)
                session = opened
                val bytes = withContext(Dispatchers.IO) { opened.stagedFile.readBytes() }
                rawBytes = bytes
                val detected = TextEncoding.detectEncoding(bytes)
                val decoded = TextEncoding.decode(bytes, detected)
                engine.loadText(decoded.text, decoded.encoding, decoded.lineEnding, decoded.hadBom)
                val lang = SyntaxLanguage.detectFromFileName(opened.originalNode.name)

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        fileName = opened.originalNode.name,
                        schemeLabel = opened.originalNode.scheme.displayLabel,
                        isReadOnly = opened.isReadOnly,
                        lines = engine.lines.toList(),
                        revision = it.revision + 1,
                        encoding = engine.encoding,
                        lineEnding = engine.lineEnding,
                        language = lang,
                        isDirty = false,
                        canUndo = false,
                        canRedo = false,
                        activeLineIndex = -1
                    )
                }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Failed to open file"
                    )
                }
            }
        }
    }

    fun selectLine(index: Int) {
        if (_uiState.value.isReadOnly) return
        _uiState.update { it.copy(activeLineIndex = index) }
    }

    fun clearActiveLine() {
        _uiState.update { it.copy(activeLineIndex = -1) }
    }

    fun updateLine(index: Int, text: String) {
        if (_uiState.value.isReadOnly) return
        val nextActive = engine.updateLine(index, text)
        publishEngineState(activeLineIndex = nextActive)
    }

    fun insertLineBelow(index: Int) {
        if (_uiState.value.isReadOnly) return
        val next = engine.insertLineBelow(index, "")
        publishEngineState(activeLineIndex = next)
    }

    fun deleteLine(index: Int) {
        if (_uiState.value.isReadOnly) return
        engine.deleteLine(index)
        publishEngineState(activeLineIndex = (index - 1).coerceAtLeast(0))
    }

    fun undo() {
        if (engine.undo()) publishEngineState()
    }

    fun redo() {
        if (engine.redo()) publishEngineState()
    }

    fun changeEncoding(encoding: SupportedEncoding) {
        if (!engine.isDirty && rawBytes.isNotEmpty()) {
            val decoded = TextEncoding.decode(rawBytes, encoding)
            engine.loadText(decoded.text, decoded.encoding, decoded.lineEnding, decoded.hadBom)
            publishEngineState(message = "Re-decoded as ${encoding.displayName}")
        } else {
            engine.setEncodingOnly(encoding)
            _uiState.update {
                it.copy(encoding = encoding, message = "Will save using ${encoding.displayName}")
            }
        }
    }

    fun changeLineEnding(lineEnding: LineEnding) {
        engine.setLineEnding(lineEnding)
        publishEngineState(message = "Line ending set to ${lineEnding.label}")
    }

    fun changeLanguage(language: SyntaxLanguage) {
        _uiState.update { it.copy(language = language) }
    }

    fun toggleWordWrap() {
        _uiState.update { it.copy(wordWrap = !it.wordWrap) }
    }

    fun adjustFontSize(delta: Float) {
        _uiState.update { it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(9f, 26f)) }
    }

    fun toggleSearchBar() {
        _uiState.update {
            val next = !it.showSearchBar
            it.copy(showSearchBar = next)
        }
    }

    fun updateSearchParams(
        query: String = _uiState.value.searchQuery,
        replace: String = _uiState.value.replaceQuery,
        caseSensitive: Boolean = _uiState.value.caseSensitive,
        useRegex: Boolean = _uiState.value.useRegex
    ) {
        val matches = engine.findAll(query, caseSensitive, useRegex)
        val firstIdx = if (matches.isNotEmpty()) 0 else -1
        _uiState.update {
            it.copy(
                searchQuery = query,
                replaceQuery = replace,
                caseSensitive = caseSensitive,
                useRegex = useRegex,
                matches = matches,
                currentMatchIdx = firstIdx,
                scrollToLineRequest = matches.getOrNull(firstIdx)?.lineIndex
            )
        }
    }

    fun jumpNextMatch() {
        val list = _uiState.value.matches
        if (list.isEmpty()) return
        val next = (_uiState.value.currentMatchIdx + 1) % list.size
        _uiState.update {
            it.copy(currentMatchIdx = next, scrollToLineRequest = list[next].lineIndex)
        }
    }

    fun jumpPrevMatch() {
        val list = _uiState.value.matches
        if (list.isEmpty()) return
        val prev = if (_uiState.value.currentMatchIdx <= 0) list.lastIndex else _uiState.value.currentMatchIdx - 1
        _uiState.update {
            it.copy(currentMatchIdx = prev, scrollToLineRequest = list[prev].lineIndex)
        }
    }

    fun replaceCurrent() {
        if (_uiState.value.isReadOnly) return
        val s = _uiState.value
        val match = s.matches.getOrNull(s.currentMatchIdx) ?: return
        if (engine.replaceMatch(match, s.searchQuery, s.replaceQuery, s.caseSensitive, s.useRegex)) {
            val refreshed = engine.findAll(s.searchQuery, s.caseSensitive, s.useRegex)
            val idx = if (refreshed.isEmpty()) -1 else s.currentMatchIdx.coerceAtMost(refreshed.lastIndex)
            _uiState.update {
                it.copy(
                    lines = engine.lines.toList(),
                    revision = it.revision + 1,
                    isDirty = engine.isDirty,
                    canUndo = engine.canUndo,
                    canRedo = engine.canRedo,
                    matches = refreshed,
                    currentMatchIdx = idx,
                    scrollToLineRequest = refreshed.getOrNull(idx)?.lineIndex
                )
            }
        }
    }

    fun replaceAll() {
        if (_uiState.value.isReadOnly) return
        val s = _uiState.value
        val count = engine.replaceAll(s.searchQuery, s.replaceQuery, s.caseSensitive, s.useRegex)
        if (count > 0) {
            publishEngineState(message = "Replaced $count occurrence(s)")
            updateSearchParams()
        } else {
            _uiState.update { it.copy(message = "No matches replaced") }
        }
    }

    fun requestGoToLine(oneBasedLine: Int) {
        val zeroBased = (oneBasedLine - 1).coerceIn(0, (engine.lineCount - 1).coerceAtLeast(0))
        _uiState.update { it.copy(scrollToLineRequest = zeroBased, activeLineIndex = if (it.isReadOnly) -1 else zeroBased) }
    }

    fun clearScrollRequest() {
        _uiState.update { it.copy(scrollToLineRequest = null) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    fun save() {
        val currentSession = session ?: return
        if (currentSession.isReadOnly) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            try {
                val encoded = engine.encodeBytes()
                withContext(Dispatchers.IO) {
                    currentSession.stagedFile.writeBytes(encoded)
                }
                editorBridge.saveSession(currentSession, currentSession.stagedFile)
                rawBytes = encoded
                engine.markSaved()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDirty = false,
                        canUndo = engine.canUndo,
                        canRedo = engine.canRedo,
                        message = "Saved to ${currentSession.originalNode.scheme.displayLabel}"
                    )
                }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = "Save failed: ${e.message ?: e.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    private fun publishEngineState(
        activeLineIndex: Int = _uiState.value.activeLineIndex,
        message: String? = null
    ) {
        _uiState.update {
            it.copy(
                lines = engine.lines.toList(),
                revision = it.revision + 1,
                encoding = engine.encoding,
                lineEnding = engine.lineEnding,
                isDirty = engine.isDirty,
                canUndo = engine.canUndo,
                canRedo = engine.canRedo,
                activeLineIndex = activeLineIndex,
                message = message ?: it.message
            )
        }
    }

    override fun onCleared() {
        session?.let { editorBridge.cleanupSession(it) }
        super.onCleared()
    }
}
