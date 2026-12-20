package dev.arcpane.files.editor.hex

import java.io.Closeable
import java.io.File

data class HexByteEdit(
    val offset: Long,
    val oldValue: Byte,
    val newValue: Byte
)

/**
 * Paged Hex document engine featuring:
 * - 4KB on-demand page loading with bounded LRU clean-page cache
 * - Separate dirty-page overlay tracking edits without rewriting entire file in RAM
 * - Byte-level Undo / Redo stack
 * - Streaming cross-page Hex / ASCII search with overlap
 * - Safe chunked patch emission for VFS write-back
 */
class HexDocumentEngine(
    private val source: PagedByteSource,
    val isReadOnly: Boolean = false,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val maxCachedCleanPages: Int = DEFAULT_MAX_CACHED_PAGES
) : Closeable {

    val length: Long
        get() = source.length

    private val cleanCache = object : LinkedHashMap<Long, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?): Boolean {
            return size > maxCachedCleanPages
        }
    }

    private val dirtyPages = LinkedHashMap<Long, ByteArray>()
    private val undoStack = ArrayDeque<HexByteEdit>()
    private val redoStack = ArrayDeque<HexByteEdit>()

    private val dirtyOffsets = HashSet<Long>()

    val isDirty: Boolean
        get() = dirtyOffsets.isNotEmpty()

    val dirtyByteCount: Int
        get() = dirtyOffsets.size

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val cachedCleanPageCount: Int
        get() = cleanCache.size

    fun isOffsetDirty(offset: Long): Boolean = offset in dirtyOffsets

    @Synchronized
    fun readByte(offset: Long): Byte {
        require(offset in 0 until length) { "Offset $offset out of bounds (length=$length)" }
        val pageIndex = offset / pageSize
        val pageOffset = (offset % pageSize).toInt()
        val page = getPage(pageIndex)
        return page[pageOffset]
    }

    @Synchronized
    fun readRange(offset: Long, count: Int): ByteArray {
        if (offset < 0L || offset >= length || count <= 0) return ByteArray(0)
        val actualCount = minOf(count.toLong(), length - offset).toInt()
        val result = ByteArray(actualCount)
        var written = 0
        var cursor = offset
        while (written < actualCount) {
            val pageIndex = cursor / pageSize
            val inPageOffset = (cursor % pageSize).toInt()
            val page = getPage(pageIndex)
            val available = minOf(page.size - inPageOffset, actualCount - written)
            if (available <= 0) break
            System.arraycopy(page, inPageOffset, result, written, available)
            written += available
            cursor += available
        }
        return result
    }

    @Synchronized
    fun writeByte(offset: Long, newValue: Byte) {
        if (isReadOnly) {
            throw UnsupportedOperationException("Hex document is read-only")
        }
        require(offset in 0 until length) { "Offset $offset out of bounds (length=$length)" }
        val oldValue = readByte(offset)
        if (oldValue == newValue) return

        undoStack.addLast(HexByteEdit(offset, oldValue, newValue))
        redoStack.clear()
        applyByte(offset, newValue)
    }

    @Synchronized
    fun undo(): HexByteEdit? {
        if (undoStack.isEmpty()) return null
        val edit = undoStack.removeLast()
        redoStack.addLast(edit)
        applyByte(edit.offset, edit.oldValue)
        return edit
    }

    @Synchronized
    fun redo(): HexByteEdit? {
        if (redoStack.isEmpty()) return null
        val edit = redoStack.removeLast()
        undoStack.addLast(edit)
        applyByte(edit.offset, edit.newValue)
        return edit
    }

    /**
     * Streams page by page across page boundaries (with pattern overlap) to avoid OOM on large files.
     */
    @Synchronized
    fun searchHex(pattern: ByteArray, startOffset: Long = 0L): Long? {
        if (pattern.isEmpty() || startOffset >= length || length < pattern.size) return null
        val safeStart = startOffset.coerceAtLeast(0L)
        val overlap = pattern.size - 1
        val chunkSize = maxOf(pageSize * 4, pattern.size * 2)
        var cursor = safeStart

        while (cursor <= length - pattern.size) {
            val readLen = minOf(chunkSize.toLong() + overlap, length - cursor).toInt()
            val window = readRange(cursor, readLen)
            val idx = indexOfBytes(window, pattern)
            if (idx >= 0) {
                return cursor + idx
            }
            if (cursor + readLen >= length) break
            cursor += chunkSize
        }
        return null
    }

    @Synchronized
    fun searchAscii(query: String, startOffset: Long = 0L, ignoreCase: Boolean = true): Long? {
        if (query.isEmpty() || startOffset >= length) return null
        val needle = if (ignoreCase) query.lowercase().toByteArray(Charsets.ISO_8859_1)
        else query.toByteArray(Charsets.ISO_8859_1)
        if (!ignoreCase) return searchHex(needle, startOffset)

        val safeStart = startOffset.coerceAtLeast(0L)
        val overlap = needle.size - 1
        val chunkSize = maxOf(pageSize * 4, needle.size * 2)
        var cursor = safeStart

        while (cursor <= length - needle.size) {
            val readLen = minOf(chunkSize.toLong() + overlap, length - cursor).toInt()
            val window = readRange(cursor, readLen)
            for (i in 0 until window.size) {
                val c = window[i].toInt() and 0xFF
                if (c in 'A'.code..'Z'.code) {
                    window[i] = (c + 32).toByte()
                }
            }
            val idx = indexOfBytes(window, needle)
            if (idx >= 0) {
                return cursor + idx
            }
            if (cursor + readLen >= length) break
            cursor += chunkSize
        }
        return null
    }

    /**
     * Streams the original source into [destFile] with all dirty pages overlaid.
     */
    @Synchronized
    fun writePatchedCopy(destFile: File) {
        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            var offset = 0L
            while (offset < length) {
                val pageIndex = offset / pageSize
                val page = getPage(pageIndex)
                out.write(page)
                offset += page.size
            }
            out.flush()
        }
    }

    @Synchronized
    fun markSaved() {
        dirtyOffsets.clear()
        undoStack.clear()
        redoStack.clear()
    }

    private fun applyByte(offset: Long, value: Byte) {
        val pageIndex = offset / pageSize
        val pageOffset = (offset % pageSize).toInt()
        val dirtyPage = dirtyPages.getOrPut(pageIndex) {
            val base = cleanCache[pageIndex] ?: source.readPage(pageIndex * pageSize, pageSize)
            base.copyOf()
        }
        dirtyPage[pageOffset] = value

        // Compare against original clean byte to maintain accurate dirtyOffsets set
        val orig = cleanCache.getOrPut(pageIndex) { source.readPage(pageIndex * pageSize, pageSize) }
        if (orig[pageOffset] == value) {
            dirtyOffsets.remove(offset)
        } else {
            dirtyOffsets.add(offset)
        }
    }

    private fun getPage(pageIndex: Long): ByteArray {
        dirtyPages[pageIndex]?.let { return it }
        cleanCache[pageIndex]?.let { return it }
        val loaded = source.readPage(pageIndex * pageSize, pageSize)
        cleanCache[pageIndex] = loaded
        return loaded
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    override fun close() {
        source.close()
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 4096
        const val DEFAULT_MAX_CACHED_PAGES = 32

        /**
         * Parses hex strings like "4D 5A 90" or "4d5a90" into bytes.
         */
        fun parseHexQuery(raw: String): ByteArray? {
            val stripped = raw.replace(Regex("[\\s,:-]+"), "").trim()
            if (stripped.isEmpty() || stripped.length % 2 != 0) return null
            val out = ByteArray(stripped.length / 2)
            for (i in out.indices) {
                val hi = stripped[i * 2].digitToIntOrNull(16) ?: return null
                val lo = stripped[i * 2 + 1].digitToIntOrNull(16) ?: return null
                out[i] = ((hi shl 4) or lo).toByte()
            }
            return out
        }

        fun formatAsciiByte(b: Byte): Char {
            val v = b.toInt() and 0xFF
            return if (v in 0x20..0x7E) v.toChar() else '.'
        }
    }
}
