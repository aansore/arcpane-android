package dev.arcpane.files.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arcpane.files.editor.text.ChunkedTextDocument
import dev.arcpane.files.editor.text.EditorSession
import dev.arcpane.files.editor.text.LineEnding
import dev.arcpane.files.editor.text.SupportedEncoding
import dev.arcpane.files.editor.text.SyntaxLanguage
import dev.arcpane.files.editor.text.TextBlockOperations
import dev.arcpane.files.editor.text.TextEncoding
import dev.arcpane.files.editor.text.VfsEditorBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

data class TextMatchRange(
    val start: Int,
    val end: Int
)

data class EditorTabUiState(
    val tabId: String,
    val fileUri: String,
    val fileName: String,
    val schemeLabel: String,
    val isReadOnly: Boolean,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val value: TextFieldValue = TextFieldValue(""),
    val encoding: SupportedEncoding = SupportedEncoding.UTF_8,
    val lineEnding: LineEnding = LineEnding.LF,
    val hadBom: Boolean = false,
    val language: SyntaxLanguage = SyntaxLanguage.PLAIN,
    val chunkIndex: Int = 0,
    val chunkCount: Int = 1,
    val chunkFirstLine: Int = 1,
    val chunkLastLine: Int = 1,
    val totalLines: Int = 1,
    val totalBytes: Long = 0L,
    val isDirty: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val matches: List<TextMatchRange> = emptyList(),
    val currentMatchIdx: Int = -1
)

data class TextEditorMultiUiState(
    val tabs: List<EditorTabUiState> = emptyList(),
    val activeTabId: String? = null,
    val fontSizeSp: Float = 13f,
    val wordWrap: Boolean = false,
    val showSearchBar: Boolean = false,
    val searchQuery: String = "",
    val replaceQuery: String = "",
    val caseSensitive: Boolean = false,
    val useRegex: Boolean = false,
    val message: String? = null,
    val error: String? = null
) {
    val activeTab: EditorTabUiState?
        get() = tabs.firstOrNull { it.tabId == activeTabId } ?: tabs.lastOrNull()
}

private class TabRuntime(
    val tabId: String,
    val session: EditorSession,
    val document: ChunkedTextDocument,
    val undoStack: ArrayDeque<TextFieldValue> = ArrayDeque(),
    val redoStack: ArrayDeque<TextFieldValue> = ArrayDeque(),
    var savedChunkText: String = "",
    var savedLineEnding: LineEnding = LineEnding.LF,
    var savedEncoding: SupportedEncoding = SupportedEncoding.UTF_8,
    var currentChunkRawBytes: ByteArray = ByteArray(0),
    var chunkDirty: Boolean = false
)

/**
 * Multi-tab, chunked-loading Text Editor ViewModel supporting continuous cross-line selection,
 * block operations (duplicate/indent/outdent/select-lines), Undo/Redo, encoding/EOL switching,
 * regex Find/Replace, and cross-chunk Go-to-Line.
 */
class TextEditorViewModel(
    private val editorBridge: VfsEditorBridge
) : ViewModel() {

    private val runtimes = LinkedHashMap<String, TabRuntime>()
    private val _uiState = MutableStateFlow(TextEditorMultiUiState())
    val uiState: StateFlow<TextEditorMultiUiState> = _uiState.asStateFlow()

    fun openOrFocusFile(
        uri: String,
        forceReadOnly: Boolean,
        initialFontSize: Float,
        initialWordWrap: Boolean
    ) {
        val existing = _uiState.value.tabs.firstOrNull { it.fileUri == uri }
        if (existing != null) {
            _uiState.update {
                it.copy(activeTabId = existing.tabId, fontSizeSp = initialFontSize, wordWrap = initialWordWrap)
            }
            return
        }

        val tabId = UUID.randomUUID().toString()
        val placeholder = EditorTabUiState(
            tabId = tabId,
            fileUri = uri,
            fileName = uri.substringAfterLast('/').substringAfterLast('!').ifBlank { "Untitled" },
            schemeLabel = "",
            isReadOnly = forceReadOnly,
            isLoading = true
        )
        _uiState.update {
            it.copy(
                tabs = it.tabs + placeholder,
                activeTabId = tabId,
                fontSizeSp = initialFontSize,
                wordWrap = initialWordWrap,
                error = null
            )
        }

        viewModelScope.launch {
            try {
                val session = editorBridge.openSession(uri, forceReadOnly)
                val doc = withContext(Dispatchers.IO) { ChunkedTextDocument(session.stagedFile) }
                val rawChunk0 = withContext(Dispatchers.IO) { doc.loadChunkBytes(0) }
                val detected = TextEncoding.detectEncoding(rawChunk0)
                val decoded = TextEncoding.decode(rawChunk0, detected)
                val range0 = doc.chunks.first()
                val lang = SyntaxLanguage.detectFromFileName(session.originalNode.name)

                val rt = TabRuntime(
                    tabId = tabId,
                    session = session,
                    document = doc,
                    savedChunkText = decoded.text,
                    savedLineEnding = decoded.lineEnding,
                    savedEncoding = decoded.encoding,
                    currentChunkRawBytes = rawChunk0
                )
                runtimes[tabId] = rt

                updateTab(tabId) {
                    it.copy(
                        fileName = session.originalNode.name,
                        schemeLabel = session.originalNode.scheme.displayLabel,
                        isReadOnly = session.isReadOnly,
                        isLoading = false,
                        value = TextFieldValue(decoded.text, TextRange(0)),
                        encoding = decoded.encoding,
                        lineEnding = decoded.lineEnding,
                        hadBom = decoded.hadBom,
                        language = lang,
                        chunkIndex = 0,
                        chunkCount = doc.chunkCount,
                        chunkFirstLine = range0.firstLineOneBased,
                        chunkLastLine = range0.lastLineOneBased,
                        totalLines = doc.totalLines,
                        totalBytes = doc.totalBytes,
                        isDirty = false,
                        canUndo = false,
                        canRedo = false
                    )
                }
            } catch (e: Throwable) {
                updateTab(tabId) { it.copy(isLoading = false) }
                _uiState.update {
                    it.copy(error = e.message ?: "Failed to open file")
                }
            }
        }
    }

    fun selectTab(tabId: String) {
        if (_uiState.value.tabs.any { it.tabId == tabId }) {
            _uiState.update { it.copy(activeTabId = tabId) }
            recomputeSearchMatches()
        }
    }

    fun closeTab(tabId: String) {
        runtimes.remove(tabId)?.let { rt ->
            editorBridge.cleanupSession(rt.session)
        }
        _uiState.update { state ->
            val nextTabs = state.tabs.filterNot { it.tabId == tabId }
            val nextActive = if (state.activeTabId == tabId) nextTabs.lastOrNull()?.tabId else state.activeTabId
            state.copy(tabs = nextTabs, activeTabId = nextActive)
        }
    }

    fun updateTextFieldValue(newValue: TextFieldValue) {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        if (tab.isReadOnly) {
            // Allow cursor / continuous selection changes even in read-only mode
            updateTab(tab.tabId) { it.copy(value = TextFieldValue(tab.value.text, newValue.selection, newValue.composition)) }
            return
        }
        val textChanged = newValue.text != tab.value.text
        if (textChanged) {
            pushUndo(rt, tab.value)
            rt.chunkDirty = true
        }
        val dirty = rt.chunkDirty || rt.document.hasDirtyChunks ||
            tab.lineEnding != rt.savedLineEnding ||
            tab.encoding != rt.savedEncoding
        updateTab(tab.tabId) {
            it.copy(
                value = newValue,
                isDirty = dirty,
                canUndo = rt.undoStack.isNotEmpty(),
                canRedo = rt.redoStack.isNotEmpty()
            )
        }
        if (textChanged && _uiState.value.showSearchBar && _uiState.value.searchQuery.isNotEmpty()) {
            recomputeSearchMatches()
        }
    }

    fun undo() {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        if (tab.isReadOnly || rt.undoStack.isEmpty()) return
        rt.redoStack.addLast(tab.value)
        val prev = rt.undoStack.removeLast()
        rt.chunkDirty = prev.text != rt.savedChunkText
        updateTab(tab.tabId) {
            it.copy(
                value = prev,
                isDirty = rt.chunkDirty || rt.document.hasDirtyChunks,
                canUndo = rt.undoStack.isNotEmpty(),
                canRedo = rt.redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        if (tab.isReadOnly || rt.redoStack.isEmpty()) return
        rt.undoStack.addLast(tab.value)
        val next = rt.redoStack.removeLast()
        rt.chunkDirty = next.text != rt.savedChunkText
        updateTab(tab.tabId) {
            it.copy(
                value = next,
                isDirty = rt.chunkDirty || rt.document.hasDirtyChunks,
                canUndo = rt.undoStack.isNotEmpty(),
                canRedo = rt.redoStack.isNotEmpty()
            )
        }
    }

    fun selectFullLines() {
        val tab = _uiState.value.activeTab ?: return
        val text = tab.value.text
        val range = TextBlockOperations.expandSelectionToFullLines(
            text,
            tab.value.selection.start,
            tab.value.selection.end
        )
        updateTab(tab.tabId) {
            it.copy(value = tab.value.copy(selection = TextRange(range.first, range.last)))
        }
    }

    fun duplicateSelectedLines() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isReadOnly) return
        val res = TextBlockOperations.duplicateSelectedLines(
            tab.value.text,
            tab.value.selection.start,
            tab.value.selection.end
        )
        updateTextFieldValue(TextFieldValue(res.text, TextRange(res.selectionStart, res.selectionEnd)))
    }

    fun indentSelectedLines() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isReadOnly) return
        val res = TextBlockOperations.indentLines(
            tab.value.text,
            tab.value.selection.start,
            tab.value.selection.end
        )
        updateTextFieldValue(TextFieldValue(res.text, TextRange(res.selectionStart, res.selectionEnd)))
    }

    fun outdentSelectedLines() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isReadOnly) return
        val res = TextBlockOperations.outdentLines(
            tab.value.text,
            tab.value.selection.start,
            tab.value.selection.end
        )
        updateTextFieldValue(TextFieldValue(res.text, TextRange(res.selectionStart, res.selectionEnd)))
    }

    fun replaceSelection(replacement: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isReadOnly) return
        val lo = minOf(tab.value.selection.start, tab.value.selection.end).coerceIn(0, tab.value.text.length)
        val hi = maxOf(tab.value.selection.start, tab.value.selection.end).coerceIn(0, tab.value.text.length)
        val nextText = tab.value.text.substring(0, lo) + replacement + tab.value.text.substring(hi)
        val cursor = lo + replacement.length
        updateTextFieldValue(TextFieldValue(nextText, TextRange(cursor)))
    }

    fun switchChunk(targetChunkIndex: Int) {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        val clamped = targetChunkIndex.coerceIn(0, rt.document.chunkCount - 1)
        if (clamped == tab.chunkIndex) return

        // Persist current chunk edits into Document overrides before moving
        commitCurrentChunkOverride(tab, rt)

        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { rt.document.loadChunkBytes(clamped) }
            val decoded = TextEncoding.decode(bytes, tab.encoding)
            val range = rt.document.chunks[clamped]
            rt.currentChunkRawBytes = bytes
            rt.savedChunkText = decoded.text
            rt.chunkDirty = rt.document.isChunkDirty(clamped)
            rt.undoStack.clear()
            rt.redoStack.clear()
            updateTab(tab.tabId) {
                it.copy(
                    value = TextFieldValue(decoded.text, TextRange(0)),
                    chunkIndex = clamped,
                    chunkFirstLine = range.firstLineOneBased,
                    chunkLastLine = range.lastLineOneBased,
                    isDirty = rt.document.hasDirtyChunks,
                    canUndo = false,
                    canRedo = false,
                    matches = emptyList(),
                    currentMatchIdx = -1
                )
            }
            if (_uiState.value.showSearchBar && _uiState.value.searchQuery.isNotEmpty()) {
                recomputeSearchMatches()
            }
        }
    }

    fun requestGoToLine(oneBasedLine: Int) {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        val targetRange = rt.document.findChunkForLine(oneBasedLine)
        if (targetRange.index != tab.chunkIndex) {
            commitCurrentChunkOverride(tab, rt)
            viewModelScope.launch {
                val bytes = withContext(Dispatchers.IO) { rt.document.loadChunkBytes(targetRange.index) }
                val decoded = TextEncoding.decode(bytes, tab.encoding)
                rt.currentChunkRawBytes = bytes
                rt.savedChunkText = decoded.text
                rt.chunkDirty = rt.document.isChunkDirty(targetRange.index)
                rt.undoStack.clear()
                rt.redoStack.clear()
                val offset = lineStartOffset(decoded.text, oneBasedLine - targetRange.firstLineOneBased)
                updateTab(tab.tabId) {
                    it.copy(
                        value = TextFieldValue(decoded.text, TextRange(offset)),
                        chunkIndex = targetRange.index,
                        chunkFirstLine = targetRange.firstLineOneBased,
                        chunkLastLine = targetRange.lastLineOneBased,
                        isDirty = rt.document.hasDirtyChunks,
                        canUndo = false,
                        canRedo = false
                    )
                }
            }
        } else {
            val offset = lineStartOffset(tab.value.text, oneBasedLine - tab.chunkFirstLine)
            updateTab(tab.tabId) {
                it.copy(value = tab.value.copy(selection = TextRange(offset)))
            }
        }
    }

    fun changeEncoding(encoding: SupportedEncoding) {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        if (!rt.chunkDirty && rt.currentChunkRawBytes.isNotEmpty()) {
            val decoded = TextEncoding.decode(rt.currentChunkRawBytes, encoding)
            rt.savedChunkText = decoded.text
            rt.savedEncoding = encoding
            updateTab(tab.tabId) {
                it.copy(
                    value = TextFieldValue(decoded.text, TextRange(0)),
                    encoding = encoding,
                    lineEnding = decoded.lineEnding,
                    hadBom = decoded.hadBom
                )
            }
            toast("Re-decoded as ${encoding.displayName}")
        } else {
            updateTab(tab.tabId) { it.copy(encoding = encoding, isDirty = true) }
            toast("Will save using ${encoding.displayName}")
        }
    }

    fun changeLineEnding(lineEnding: LineEnding) {
        val tab = _uiState.value.activeTab ?: return
        updateTab(tab.tabId) { it.copy(lineEnding = lineEnding, isDirty = true) }
        toast("Line ending set to ${lineEnding.label}")
    }

    fun changeLanguage(language: SyntaxLanguage) {
        val tab = _uiState.value.activeTab ?: return
        updateTab(tab.tabId) { it.copy(language = language) }
    }

    fun toggleWordWrap() {
        _uiState.update { it.copy(wordWrap = !it.wordWrap) }
    }

    fun adjustFontSize(delta: Float) {
        _uiState.update { it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(9f, 26f)) }
    }

    fun toggleSearchBar() {
        _uiState.update { it.copy(showSearchBar = !it.showSearchBar) }
    }

    fun updateSearchParams(
        query: String = _uiState.value.searchQuery,
        replace: String = _uiState.value.replaceQuery,
        caseSensitive: Boolean = _uiState.value.caseSensitive,
        useRegex: Boolean = _uiState.value.useRegex
    ) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                replaceQuery = replace,
                caseSensitive = caseSensitive,
                useRegex = useRegex
            )
        }
        recomputeSearchMatches()
    }

    fun jumpNextMatch() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.matches.isEmpty()) return
        val next = (tab.currentMatchIdx + 1) % tab.matches.size
        val m = tab.matches[next]
        updateTab(tab.tabId) {
            it.copy(currentMatchIdx = next, value = tab.value.copy(selection = TextRange(m.start, m.end)))
        }
    }

    fun jumpPrevMatch() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.matches.isEmpty()) return
        val prev = if (tab.currentMatchIdx <= 0) tab.matches.lastIndex else tab.currentMatchIdx - 1
        val m = tab.matches[prev]
        updateTab(tab.tabId) {
            it.copy(currentMatchIdx = prev, value = tab.value.copy(selection = TextRange(m.start, m.end)))
        }
    }

    fun replaceCurrent() {
        val s = _uiState.value
        val tab = s.activeTab ?: return
        if (tab.isReadOnly) return
        val match = tab.matches.getOrNull(tab.currentMatchIdx) ?: return
        val sub = tab.value.text.substring(match.start, match.end)
        val replaced = if (s.useRegex) {
            val pattern = compilePattern(s.searchQuery, s.caseSensitive, true) ?: return
            runCatching { pattern.matcher(sub).replaceFirst(s.replaceQuery) }.getOrDefault(s.replaceQuery)
        } else s.replaceQuery
        val nextText = tab.value.text.substring(0, match.start) + replaced + tab.value.text.substring(match.end)
        updateTextFieldValue(TextFieldValue(nextText, TextRange(match.start, match.start + replaced.length)))
        recomputeSearchMatches()
    }

    fun replaceAll() {
        val s = _uiState.value
        val tab = s.activeTab ?: return
        if (tab.isReadOnly || s.searchQuery.isEmpty()) return
        val pattern = compilePattern(s.searchQuery, s.caseSensitive, s.useRegex) ?: return
        val matcher = pattern.matcher(tab.value.text)
        val sb = StringBuffer()
        var count = 0
        while (matcher.find()) {
            count++
            if (s.useRegex) {
                runCatching { matcher.appendReplacement(sb, s.replaceQuery) }
                    .onFailure { matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(s.replaceQuery)) }
            } else {
                matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(s.replaceQuery))
            }
        }
        if (count > 0) {
            matcher.appendTail(sb)
            updateTextFieldValue(TextFieldValue(sb.toString(), TextRange(0)))
            recomputeSearchMatches()
            toast("Replaced $count occurrence(s)")
        } else {
            toast("No matches replaced")
        }
    }

    fun saveActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        val rt = runtimes[tab.tabId] ?: return
        if (tab.isReadOnly) return
        commitCurrentChunkOverride(tab, rt)

        viewModelScope.launch {
            updateTab(tab.tabId) { it.copy(isSaving = true) }
            try {
                val outFile = File(rt.session.stagedFile.parentFile, "${rt.session.stagedFile.name}.save")
                withContext(Dispatchers.IO) {
                    rt.document.writeStitchedFile(outFile)
                }
                editorBridge.saveSession(rt.session, outFile)
                withContext(Dispatchers.IO) {
                    outFile.copyTo(rt.session.stagedFile, overwrite = true)
                    outFile.delete()
                }
                rt.document.clearAllOverrides()
                rt.chunkDirty = false
                rt.savedChunkText = tab.value.text
                rt.savedLineEnding = tab.lineEnding
                rt.savedEncoding = tab.encoding
                updateTab(tab.tabId) {
                    it.copy(
                        isSaving = false,
                        isDirty = false,
                        canUndo = rt.undoStack.isNotEmpty(),
                        canRedo = rt.redoStack.isNotEmpty()
                    )
                }
                toast("Saved ${tab.fileName} to ${tab.schemeLabel}")
            } catch (e: Throwable) {
                updateTab(tab.tabId) { it.copy(isSaving = false) }
                _uiState.update { it.copy(error = "Save failed: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    fun hasAnyDirtyTabs(): Boolean = _uiState.value.tabs.any { it.isDirty }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    private fun commitCurrentChunkOverride(tab: EditorTabUiState, rt: TabRuntime) {
        if (!rt.chunkDirty && tab.encoding == rt.savedEncoding && tab.lineEnding == rt.savedLineEnding) {
            return
        }
        val includeBom = tab.chunkIndex == 0 && tab.hadBom
        val encoded = TextEncoding.encode(tab.value.text, tab.encoding, tab.lineEnding, includeBom)
        rt.document.setChunkOverride(tab.chunkIndex, encoded)
    }

    private fun recomputeSearchMatches() {
        val s = _uiState.value
        val tab = s.activeTab ?: return
        if (s.searchQuery.isEmpty()) {
            updateTab(tab.tabId) { it.copy(matches = emptyList(), currentMatchIdx = -1) }
            return
        }
        val pattern = compilePattern(s.searchQuery, s.caseSensitive, s.useRegex)
        if (pattern == null) {
            updateTab(tab.tabId) { it.copy(matches = emptyList(), currentMatchIdx = -1) }
            return
        }
        val matcher = pattern.matcher(tab.value.text)
        val found = mutableListOf<TextMatchRange>()
        while (matcher.find() && found.size < 1000) {
            if (matcher.end() > matcher.start()) {
                found += TextMatchRange(matcher.start(), matcher.end())
            } else {
                break
            }
        }
        val nextIdx = if (found.isNotEmpty()) 0 else -1
        updateTab(tab.tabId) {
            it.copy(matches = found, currentMatchIdx = nextIdx)
        }
    }

    private fun compilePattern(query: String, caseSensitive: Boolean, useRegex: Boolean): Pattern? {
        val flags = if (caseSensitive) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        val expr = if (useRegex) query else Pattern.quote(query)
        return try {
            Pattern.compile(expr, flags)
        } catch (_: PatternSyntaxException) {
            null
        }
    }

    private fun lineStartOffset(text: String, zeroBasedLine: Int): Int {
        if (zeroBasedLine <= 0) return 0
        var line = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                line++
                if (line == zeroBasedLine) return i + 1
            }
        }
        return text.length
    }

    private fun pushUndo(rt: TabRuntime, snapshot: TextFieldValue) {
        val last = rt.undoStack.lastOrNull()
        if (last != null && last.text == snapshot.text) return
        rt.undoStack.addLast(snapshot)
        while (rt.undoStack.size > 60) {
            rt.undoStack.removeFirst()
        }
        rt.redoStack.clear()
    }

    private fun toast(msg: String) {
        _uiState.update { it.copy(message = msg) }
    }

    private fun updateTab(tabId: String, transform: (EditorTabUiState) -> EditorTabUiState) {
        _uiState.update { state ->
            state.copy(tabs = state.tabs.map { if (it.tabId == tabId) transform(it) else it })
        }
    }

    override fun onCleared() {
        runtimes.values.forEach { editorBridge.cleanupSession(it.session) }
        runtimes.clear()
        super.onCleared()
    }
}
