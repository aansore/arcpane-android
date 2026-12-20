package dev.arcpane.files.editor.hex

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * Random-access byte source backing the Hex editor without loading the full file into memory.
 */
interface PagedByteSource : Closeable {
    val length: Long
    fun readPage(offset: Long, size: Int): ByteArray
}

class FilePagedByteSource(file: File) : PagedByteSource {
    private val raf = RandomAccessFile(file, "r")
    override val length: Long = raf.length()

    @Synchronized
    override fun readPage(offset: Long, size: Int): ByteArray {
        if (offset < 0L || offset >= length || size <= 0) return ByteArray(0)
        val count = minOf(size.toLong(), length - offset).toInt()
        val buf = ByteArray(count)
        raf.seek(offset)
        var readTotal = 0
        while (readTotal < count) {
            val r = raf.read(buf, readTotal, count - readTotal)
            if (r < 0) break
            readTotal += r
        }
        return if (readTotal == count) buf else buf.copyOf(readTotal)
    }

    @Synchronized
    override fun close() {
        raf.close()
    }
}

class ByteArrayPagedByteSource(private val data: ByteArray) : PagedByteSource {
    override val length: Long = data.size.toLong()

    override fun readPage(offset: Long, size: Int): ByteArray {
        if (offset < 0L || offset >= length || size <= 0) return ByteArray(0)
        val start = offset.toInt()
        val end = minOf(data.size, start + size)
        return data.copyOfRange(start, end)
    }

    override fun close() = Unit
}
