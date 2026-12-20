package dev.arcpane.files.editor.text

import java.io.File
import java.io.RandomAccessFile
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

data class ChunkRange(
    val index: Int,
    val startByte: Long,
    val endByte: Long,
    val firstLineOneBased: Int,
    val lineCount: Int
) {
    val lastLineOneBased: Int
        get() = firstLineOneBased + lineCount - 1
}

data class CrossChunkMatch(
    val chunkIndex: Int,
    val lineOneBased: Int,
    val preview: String
)

/**
 * Indexes a text file into newline-aligned chunks (default 256 KB) for O(chunk) memory editing
 * of multi-megabyte log/config/source files, supporting chunk overrides and byte-exact stitched writes.
 */
class ChunkedTextDocument(
    private val file: File,
    val chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES
) {
    val totalBytes: Long = file.length()
    val chunks: List<ChunkRange>
    val totalLines: Int

    private val dirtyOverrides = LinkedHashMap<Int, ByteArray>()

    init {
        val built = mutableListOf<ChunkRange>()
        var lineCounter = 1
        if (totalBytes <= 0L) {
            built += ChunkRange(0, 0L, 0L, 1, 1)
            lineCounter = 2
        } else {
            RandomAccessFile(file, "r").use { raf ->
                val buffer = ByteArray(minOf(maxOf(chunkSizeBytes, 64), 64 * 1024))
                var chunkStart = 0L
                var currentPos = 0L
                var linesInChunk = 0
                var lastByteWasNewline = true

                while (currentPos < totalBytes) {
                    val remainingInChunk = chunkSizeBytes - (currentPos - chunkStart)
                    val readTarget = if (remainingInChunk > 0L) {
                        minOf(buffer.size.toLong(), totalBytes - currentPos).toInt()
                    } else {
                        minOf(buffer.size.toLong(), totalBytes - currentPos).toInt()
                    }
                    raf.seek(currentPos)
                    val read = raf.read(buffer, 0, readTarget)
                    if (read <= 0) break

                    var splitOffset = -1
                    for (i in 0 until read) {
                        val b = buffer[i]
                        val bytePos = currentPos + i + 1
                        if (b == '\n'.code.toByte()) {
                            linesInChunk++
                            lastByteWasNewline = true
                            if (bytePos - chunkStart >= chunkSizeBytes && bytePos < totalBytes) {
                                splitOffset = i + 1
                                break
                            }
                        } else {
                            lastByteWasNewline = false
                        }
                    }

                    if (splitOffset > 0) {
                        val chunkEnd = currentPos + splitOffset
                        val count = linesInChunk.coerceAtLeast(1)
                        built += ChunkRange(
                            index = built.size,
                            startByte = chunkStart,
                            endByte = chunkEnd,
                            firstLineOneBased = lineCounter,
                            lineCount = count
                        )
                        lineCounter += count
                        chunkStart = chunkEnd
                        currentPos = chunkEnd
                        linesInChunk = 0
                        lastByteWasNewline = true
                    } else {
                        currentPos += read
                    }
                }

                // Final chunk
                if (chunkStart < totalBytes || built.isEmpty()) {
                    val count = (linesInChunk + if (!lastByteWasNewline) 1 else 0).coerceAtLeast(1)
                    built += ChunkRange(
                        index = built.size,
                        startByte = chunkStart,
                        endByte = totalBytes,
                        firstLineOneBased = lineCounter,
                        lineCount = count
                    )
                    lineCounter += count
                }
            }
        }
        chunks = built
        totalLines = (lineCounter - 1).coerceAtLeast(1)
    }

    val chunkCount: Int
        get() = chunks.size

    val isMultiChunk: Boolean
        get() = chunks.size > 1

    val hasDirtyChunks: Boolean
        get() = dirtyOverrides.isNotEmpty()

    fun isChunkDirty(index: Int): Boolean = index in dirtyOverrides

    fun loadChunkBytes(index: Int): ByteArray {
        require(index in chunks.indices) { "Chunk $index out of bounds" }
        dirtyOverrides[index]?.let { return it }
        val range = chunks[index]
        val len = (range.endByte - range.startByte).toInt()
        if (len <= 0) return ByteArray(0)
        val out = ByteArray(len)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(range.startByte)
            var total = 0
            while (total < len) {
                val r = raf.read(out, total, len - total)
                if (r < 0) break
                total += r
            }
            return if (total == len) out else out.copyOf(total)
        }
    }

    fun setChunkOverride(index: Int, bytes: ByteArray) {
        require(index in chunks.indices) { "Chunk $index out of bounds" }
        dirtyOverrides[index] = bytes
    }

    fun clearChunkOverride(index: Int) {
        dirtyOverrides.remove(index)
    }

    fun clearAllOverrides() {
        dirtyOverrides.clear()
    }

    fun findChunkForLine(oneBasedLine: Int): ChunkRange {
        val target = oneBasedLine.coerceIn(1, totalLines)
        return chunks.firstOrNull { target in it.firstLineOneBased..it.lastLineOneBased }
            ?: chunks.last()
    }

    fun searchAllChunks(
        query: String,
        encoding: SupportedEncoding,
        caseSensitive: Boolean,
        useRegex: Boolean,
        maxResults: Int = 200
    ): List<CrossChunkMatch> {
        if (query.isEmpty()) return emptyList()
        val flags = if (caseSensitive) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        val expr = if (useRegex) query else Pattern.quote(query)
        val pattern = try {
            Pattern.compile(expr, flags)
        } catch (_: PatternSyntaxException) {
            return emptyList()
        }

        val matches = mutableListOf<CrossChunkMatch>()
        for (chunk in chunks) {
            if (matches.size >= maxResults) break
            val decoded = TextEncoding.decode(loadChunkBytes(chunk.index), encoding).text
            val lines = decoded.split('\n')
            lines.forEachIndexed { localIdx, line ->
                if (matches.size >= maxResults) return@forEachIndexed
                if (pattern.matcher(line).find()) {
                    matches += CrossChunkMatch(
                        chunkIndex = chunk.index,
                        lineOneBased = chunk.firstLineOneBased + localIdx,
                        preview = line.take(100)
                    )
                }
            }
        }
        return matches
    }

    fun writeStitchedFile(destFile: File) {
        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            for (chunk in chunks) {
                val override = dirtyOverrides[chunk.index]
                if (override != null) {
                    out.write(override)
                } else {
                    val bytes = loadChunkBytes(chunk.index)
                    out.write(bytes)
                }
            }
            out.flush()
        }
    }

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES = 256 * 1024 // 256 KB
    }
}
