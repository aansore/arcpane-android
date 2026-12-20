package dev.arcpane.files.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arcpane.files.editor.hex.FilePagedByteSource
import dev.arcpane.files.editor.hex.HexDocumentEngine
import dev.arcpane.files.editor.text.EditorSession
import dev.arcpane.files.editor.text.VfsEditorBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class HexEditorUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val fileName: String = "",
    val schemeLabel: String = "",
    val fileLength: Long = 0L,
    val isReadOnly: Boolean = false,
    val bytesPerRow: Int = 16,
    val selectedOffset: Long? = null,
    val selectedByte: Int? = null,
    val pendingHighNibble: Int? = null,
    val isDirty: Boolean = false,
    val dirtyByteCount: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val revision: Int = 0,
    val scrollToRowRequest: Int? = null,
    val message: String? = null,
    val error: String? = null
)

class HexEditorViewModel(
    private val editorBridge: VfsEditorBridge
) : ViewModel() {

    private var session: EditorSession? = null
    private var engine: HexDocumentEngine? = null

    private val _uiState = MutableStateFlow(HexEditorUiState())
    val uiState: StateFlow<HexEditorUiState> = _uiState.asStateFlow()

    fun openFile(uri: String, forceReadOnly: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                engine?.close()
                val opened = editorBridge.openSession(uri, forceReadOnly)
                session = opened
                val hexEngine = withContext(Dispatchers.IO) {
                    HexDocumentEngine(
                        source = FilePagedByteSource(opened.stagedFile),
                        isReadOnly = opened.isReadOnly
                    )
                }
                engine = hexEngine
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        fileName = opened.originalNode.name,
                        schemeLabel = opened.originalNode.scheme.displayLabel,
                        fileLength = hexEngine.length,
                        isReadOnly = hexEngine.isReadOnly,
                        selectedOffset = if (hexEngine.length > 0) 0L else null,
                        selectedByte = if (hexEngine.length > 0) (hexEngine.readByte(0L).toInt() and 0xFF) else null,
                        pendingHighNibble = null,
                        isDirty = false,
                        dirtyByteCount = 0,
                        canUndo = false,
                        canRedo = false,
                        revision = it.revision + 1
                    )
                }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(isLoading = false, error = e.message ?: "Failed to open binary file")
                }
            }
        }
    }

    fun readRow(rowIndex: Int, bytesPerRow: Int): ByteArray {
        val e = engine ?: return ByteArray(0)
        val offset = rowIndex.toLong() * bytesPerRow
        return e.readRange(offset, bytesPerRow)
    }

    fun isOffsetDirty(offset: Long): Boolean = engine?.isOffsetDirty(offset) ?: false

    fun selectOffset(offset: Long) {
        val e = engine ?: return
        if (offset !in 0 until e.length) return
        val value = e.readByte(offset).toInt() and 0xFF
        _uiState.update {
            it.copy(selectedOffset = offset, selectedByte = value, pendingHighNibble = null)
        }
    }

    fun toggleBytesPerRow() {
        val next = if (_uiState.value.bytesPerRow == 16) 8 else 16
        val sel = _uiState.value.selectedOffset
        val targetRow = sel?.let { (it / next).toInt() }
        _uiState.update { it.copy(bytesPerRow = next, scrollToRowRequest = targetRow) }
    }

    fun inputHexNibble(nibble: Int) {
        val e = engine ?: return
        if (e.isReadOnly) return
        val offset = _uiState.value.selectedOffset ?: return
        val pending = _uiState.value.pendingHighNibble
        if (pending == null) {
            val currentLow = e.readByte(offset).toInt() and 0x0F
            val updated = ((nibble and 0x0F) shl 4) or currentLow
            e.writeByte(offset, updated.toByte())
            publishState(selectedOffset = offset, pendingHighNibble = nibble and 0x0F)
        } else {
            val updated = ((pending and 0x0F) shl 4) or (nibble and 0x0F)
            e.writeByte(offset, updated.toByte())
            val nextOffset = (offset + 1L).takeIf { it < e.length } ?: offset
            publishState(selectedOffset = nextOffset, pendingHighNibble = null)
        }
    }

    fun inputAsciiChar(ch: Char) {
        val e = engine ?: return
        if (e.isReadOnly) return
        val offset = _uiState.value.selectedOffset ?: return
        if (ch.code !in 0..0xFF) return
        e.writeByte(offset, ch.code.toByte())
        val nextOffset = (offset + 1L).takeIf { it < e.length } ?: offset
        publishState(selectedOffset = nextOffset, pendingHighNibble = null)
    }

    fun undo() {
        val edit = engine?.undo() ?: return
        publishState(selectedOffset = edit.offset, pendingHighNibble = null)
    }

    fun redo() {
        val edit = engine?.redo() ?: return
        publishState(selectedOffset = edit.offset, pendingHighNibble = null)
    }

    fun goToOffset(rawHex: String) {
        val e = engine ?: return
        val cleaned = rawHex.trim().removePrefix("0x").removePrefix("0X")
        val target = cleaned.toLongOrNull(16)
        if (target == null || target !in 0 until e.length) {
            _uiState.update { it.copy(error = "Offset out of range (0–${(e.length - 1).coerceAtLeast(0).toString(16).uppercase()})") }
            return
        }
        val row = (target / _uiState.value.bytesPerRow).toInt()
        _uiState.update {
            it.copy(
                selectedOffset = target,
                selectedByte = e.readByte(target).toInt() and 0xFF,
                pendingHighNibble = null,
                scrollToRowRequest = row
            )
        }
    }

    fun searchHex(query: String) {
        val e = engine ?: return
        val pattern = HexDocumentEngine.parseHexQuery(query)
        if (pattern == null) {
            _uiState.update { it.copy(error = "Invalid hex sequence (e.g. 4D 5A 90)") }
            return
        }
        viewModelScope.launch {
            val start = ((_uiState.value.selectedOffset ?: -1L) + 1L).coerceAtLeast(0L)
            val found = withContext(Dispatchers.IO) {
                e.searchHex(pattern, start) ?: e.searchHex(pattern, 0L)
            }
            if (found != null) {
                val row = (found / _uiState.value.bytesPerRow).toInt()
                _uiState.update {
                    it.copy(
                        selectedOffset = found,
                        selectedByte = e.readByte(found).toInt() and 0xFF,
                        scrollToRowRequest = row,
                        message = "Found at 0x${found.toString(16).uppercase()}"
                    )
                }
            } else {
                _uiState.update { it.copy(message = "Hex pattern not found") }
            }
        }
    }

    fun searchAscii(query: String) {
        val e = engine ?: return
        if (query.isEmpty()) return
        viewModelScope.launch {
            val start = ((_uiState.value.selectedOffset ?: -1L) + 1L).coerceAtLeast(0L)
            val found = withContext(Dispatchers.IO) {
                e.searchAscii(query, start, ignoreCase = true)
                    ?: e.searchAscii(query, 0L, ignoreCase = true)
            }
            if (found != null) {
                val row = (found / _uiState.value.bytesPerRow).toInt()
                _uiState.update {
                    it.copy(
                        selectedOffset = found,
                        selectedByte = e.readByte(found).toInt() and 0xFF,
                        scrollToRowRequest = row,
                        message = "Found at 0x${found.toString(16).uppercase()}"
                    )
                }
            } else {
                _uiState.update { it.copy(message = "ASCII string not found") }
            }
        }
    }

    fun save() {
        val currentSession = session ?: return
        val currentEngine = engine ?: return
        if (currentEngine.isReadOnly) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            try {
                val patchedFile = File(currentSession.stagedFile.parentFile, "${currentSession.stagedFile.name}.patched")
                withContext(Dispatchers.IO) {
                    currentEngine.writePatchedCopy(patchedFile)
                }
                editorBridge.saveSession(currentSession, patchedFile)
                withContext(Dispatchers.IO) {
                    patchedFile.copyTo(currentSession.stagedFile, overwrite = true)
                    patchedFile.delete()
                }
                currentEngine.close()
                engine = withContext(Dispatchers.IO) {
                    HexDocumentEngine(
                        source = FilePagedByteSource(currentSession.stagedFile),
                        isReadOnly = false
                    )
                }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDirty = false,
                        dirtyByteCount = 0,
                        canUndo = false,
                        canRedo = false,
                        revision = it.revision + 1,
                        message = "Saved to ${currentSession.originalNode.scheme.displayLabel}"
                    )
                }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(isSaving = false, error = "Save failed: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }
    }

    fun clearScrollRequest() {
        _uiState.update { it.copy(scrollToRowRequest = null) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    private fun publishState(selectedOffset: Long?, pendingHighNibble: Int?) {
        val e = engine ?: return
        val byteVal = selectedOffset?.takeIf { it in 0 until e.length }?.let { e.readByte(it).toInt() and 0xFF }
        _uiState.update {
            it.copy(
                selectedOffset = selectedOffset,
                selectedByte = byteVal,
                pendingHighNibble = pendingHighNibble,
                isDirty = e.isDirty,
                dirtyByteCount = e.dirtyByteCount,
                canUndo = e.canUndo,
                canRedo = e.canRedo,
                revision = it.revision + 1
            )
        }
    }

    override fun onCleared() {
        runCatching { engine?.close() }
        session?.let { editorBridge.cleanupSession(it) }
        super.onCleared()
    }
}
