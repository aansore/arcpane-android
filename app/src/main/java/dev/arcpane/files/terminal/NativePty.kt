package dev.arcpane.files.terminal

/**
 * Low-level JNI bridge to `libarcpane_pty.so`.
 *
 * Loaded lazily inside `runCatching` so JVM unit tests and unsupported environments
 * degrade cleanly with an explicit diagnostic reason rather than crashing.
 */
object NativePty {
    val isLoaded: Boolean
    val loadError: String?

    init {
        var loaded = false
        var err: String? = null
        try {
            System.loadLibrary("arcpane_pty")
            loaded = true
        } catch (t: Throwable) {
            err = t.message ?: t::class.java.simpleName
        }
        isLoaded = loaded
        loadError = err
    }

    @JvmStatic
    external fun nativeCreateSubprocess(
        cmd: String,
        cwd: String,
        args: Array<String>,
        envVars: Array<String>,
        pidOut: IntArray,
        rows: Int,
        cols: Int
    ): Int

    @JvmStatic
    external fun nativeRead(fd: Int, buffer: ByteArray, offset: Int, length: Int): Int

    @JvmStatic
    external fun nativeWrite(fd: Int, buffer: ByteArray, offset: Int, length: Int): Int

    @JvmStatic
    external fun nativeSetWindowSize(fd: Int, rows: Int, cols: Int)

    @JvmStatic
    external fun nativeSendSignal(pid: Int, signal: Int)

    @JvmStatic
    external fun nativeWaitFor(pid: Int): Int

    @JvmStatic
    external fun nativeClose(fd: Int)
}

data class PtyHandle(val fd: Int, val pid: Int)

/**
 * Abstract PTY backend allowing JVM unit tests to substitute an in-memory fake.
 */
interface PtyBackend {
    val isAvailable: Boolean
    val unavailableReason: String?

    fun createSubprocess(
        cmd: String,
        cwd: String,
        args: Array<String>,
        envVars: Array<String>,
        rows: Int,
        cols: Int
    ): PtyHandle

    fun read(handle: PtyHandle, buffer: ByteArray, offset: Int, length: Int): Int
    fun write(handle: PtyHandle, data: ByteArray, offset: Int = 0, length: Int = data.size): Int
    fun setWindowSize(handle: PtyHandle, rows: Int, cols: Int)
    fun sendSignal(handle: PtyHandle, signal: Int)
    fun waitFor(handle: PtyHandle): Int
    fun close(handle: PtyHandle)
}

object NativePtyBackend : PtyBackend {
    override val isAvailable: Boolean get() = NativePty.isLoaded
    override val unavailableReason: String? get() = NativePty.loadError

    override fun createSubprocess(
        cmd: String,
        cwd: String,
        args: Array<String>,
        envVars: Array<String>,
        rows: Int,
        cols: Int
    ): PtyHandle {
        val pidOut = IntArray(1)
        val fd = NativePty.nativeCreateSubprocess(cmd, cwd, args, envVars, pidOut, rows, cols)
        if (fd < 0) {
            throw IllegalStateException("Failed to create PTY subprocess for '$cmd'")
        }
        return PtyHandle(fd = fd, pid = pidOut[0])
    }

    override fun read(handle: PtyHandle, buffer: ByteArray, offset: Int, length: Int): Int =
        NativePty.nativeRead(handle.fd, buffer, offset, length)

    override fun write(handle: PtyHandle, data: ByteArray, offset: Int, length: Int): Int =
        NativePty.nativeWrite(handle.fd, data, offset, length)

    override fun setWindowSize(handle: PtyHandle, rows: Int, cols: Int) {
        NativePty.nativeSetWindowSize(handle.fd, rows, cols)
    }

    override fun sendSignal(handle: PtyHandle, signal: Int) {
        NativePty.nativeSendSignal(handle.pid, signal)
    }

    override fun waitFor(handle: PtyHandle): Int = NativePty.nativeWaitFor(handle.pid)

    override fun close(handle: PtyHandle) {
        NativePty.nativeClose(handle.fd)
    }
}

enum class TerminalKey {
    UP,
    DOWN,
    LEFT,
    RIGHT,
    HOME,
    END,
    PAGE_UP,
    PAGE_DOWN,
    TAB,
    ESCAPE,
    BACKSPACE,
    ENTER,
    DELETE
}

object TerminalKeyEncoder {
    fun encodeKey(key: TerminalKey, applicationCursorKeys: Boolean): ByteArray {
        val seq = when (key) {
            TerminalKey.UP -> if (applicationCursorKeys) "\u001BOA" else "\u001B[A"
            TerminalKey.DOWN -> if (applicationCursorKeys) "\u001BOB" else "\u001B[B"
            TerminalKey.RIGHT -> if (applicationCursorKeys) "\u001BOC" else "\u001B[C"
            TerminalKey.LEFT -> if (applicationCursorKeys) "\u001BOD" else "\u001B[D"
            TerminalKey.HOME -> if (applicationCursorKeys) "\u001BOH" else "\u001B[H"
            TerminalKey.END -> if (applicationCursorKeys) "\u001BOF" else "\u001B[F"
            TerminalKey.PAGE_UP -> "\u001B[5~"
            TerminalKey.PAGE_DOWN -> "\u001B[6~"
            TerminalKey.TAB -> "\t"
            TerminalKey.ESCAPE -> "\u001B"
            TerminalKey.BACKSPACE -> "\u007F"
            TerminalKey.ENTER -> "\r"
            TerminalKey.DELETE -> "\u001B[3~"
        }
        return seq.toByteArray(Charsets.US_ASCII)
    }

    fun encodeCtrlChar(ch: Char): ByteArray? {
        return when (val code = ch.uppercaseChar().code) {
            in 'A'.code..'Z'.code -> byteArrayOf((code - 64).toByte())
            '['.code -> byteArrayOf(0x1B)
            '\\'.code -> byteArrayOf(0x1C)
            ']'.code -> byteArrayOf(0x1D)
            '^'.code -> byteArrayOf(0x1E)
            '_'.code -> byteArrayOf(0x1F)
            ' '.code, '@'.code -> byteArrayOf(0x00)
            else -> null
        }
    }

    fun encodeAltChar(ch: Char): ByteArray =
        byteArrayOf(0x1B) + ch.toString().toByteArray(Charsets.UTF_8)
}
