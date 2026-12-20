package dev.arcpane.files.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private class FakePtyBackend : PtyBackend {
    override val isAvailable: Boolean = true
    override val unavailableReason: String? = null

    val readQueue = LinkedBlockingQueue<ByteArray>()
    val written = ByteArrayOutputStream()
    val signals = mutableListOf<Int>()
    val lastRows = AtomicInteger(0)
    val lastCols = AtomicInteger(0)
    private val exitLatch = CountDownLatch(1)
    private var exitCode = 0
    @Volatile
    private var closed = false

    override fun createSubprocess(
        cmd: String,
        cwd: String,
        args: Array<String>,
        envVars: Array<String>,
        rows: Int,
        cols: Int
    ): PtyHandle {
        lastRows.set(rows)
        lastCols.set(cols)
        readQueue.offer("READY_PROMPT$ ".toByteArray(Charsets.UTF_8))
        return PtyHandle(fd = 42, pid = 1234)
    }

    override fun read(handle: PtyHandle, buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) return -1
        val next = readQueue.poll(50, TimeUnit.MILLISECONDS) ?: return 0
        if (next.isEmpty()) return -1
        val count = minOf(next.size, length)
        System.arraycopy(next, 0, buffer, offset, count)
        return count
    }

    override fun write(handle: PtyHandle, data: ByteArray, offset: Int, length: Int): Int {
        synchronized(written) {
            written.write(data, offset, length)
        }
        return length
    }

    override fun setWindowSize(handle: PtyHandle, rows: Int, cols: Int) {
        lastRows.set(rows)
        lastCols.set(cols)
    }

    override fun sendSignal(handle: PtyHandle, signal: Int) {
        synchronized(signals) { signals.add(signal) }
    }

    override fun waitFor(handle: PtyHandle): Int {
        exitLatch.await(3, TimeUnit.SECONDS)
        return exitCode
    }

    override fun close(handle: PtyHandle) {
        closed = true
        exitLatch.countDown()
    }

    fun finishProcess(code: Int) {
        exitCode = code
        readQueue.offer(ByteArray(0))
        exitLatch.countDown()
    }
}

class TerminalSessionTest {
    private fun waitUntil(timeoutMs: Long = 2000L, predicate: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return true
            Thread.sleep(15)
        }
        return predicate()
    }

    @Test
    fun streamsOutputWritesInputResizesSignalsAndReportsExit() {
        val fake = FakePtyBackend()
        val session = TerminalSession(
            initialDir = "/",
            startAsRoot = false,
            backend = fake,
            initialRows = 24,
            initialCols = 80
        )
        try {
            session.start()
            assertTrue(waitUntil { session.state.value.isAlive && session.plainOutput().contains("READY_PROMPT") })

            session.writeText("echo hi\r")
            assertTrue(waitUntil {
                synchronized(fake.written) { fake.written.toString("UTF-8").contains("echo hi\r") }
            })

            session.resize(40, 120)
            assertTrue(waitUntil { fake.lastRows.get() == 40 && fake.lastCols.get() == 120 })

            session.sendCtrl('c')
            assertTrue(waitUntil {
                synchronized(fake.signals) { fake.signals.contains(TerminalSession.SIGINT) }
            })

            fake.finishProcess(0)
            assertTrue(waitUntil {
                val st = session.state.value
                !st.isAlive && st.exitCode == 0 && session.plainOutput().contains("Process exited (code 0)")
            })
            assertFalse(session.state.value.isAlive)
            assertEquals(0, session.state.value.exitCode)
        } finally {
            session.close()
        }
    }
}
