package dev.arcpane.files.terminal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class TerminalTabState(
    val id: String,
    val title: String,
    val cwd: String,
    val isRoot: Boolean,
    val isAlive: Boolean,
    val exitCode: Int? = null,
    val snapshot: TerminalScreenSnapshot
)

/**
 * Interactive PTY-backed terminal session combining [PtyBackend], [ShellLaunchBuilder],
 * and [VtTerminalEmulator]. Supports full VT100/xterm TUI apps (`vim`, `top`, `less`, `htop`),
 * proper job control (`Ctrl+C`/`Ctrl+D`), dynamic `TIOCSWINSZ` resize, and scrollback.
 */
class TerminalSession(
    val id: String = UUID.randomUUID().toString(),
    private val initialDir: String,
    val startAsRoot: Boolean,
    private val appFilesDir: String? = null,
    private val backend: PtyBackend = NativePtyBackend,
    initialRows: Int = 24,
    initialCols: Int = 80,
    private val startupCdDelayMs: Long = 250L
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()

    @Volatile
    private var handle: PtyHandle? = null

    @Volatile
    private var closing = false

    @Volatile
    private var currentRows = initialRows.coerceIn(2, 500)

    @Volatile
    private var currentCols = initialCols.coerceIn(10, 500)

    private var readerJob: Job? = null
    private var waiterJob: Job? = null
    private var startTimeMs = 0L

    private val emulator = VtTerminalEmulator(
        initialRows = currentRows,
        initialCols = currentCols,
        onDeviceResponse = { reply -> writeBytes(reply) }
    )

    private val _state = MutableStateFlow(
        TerminalTabState(
            id = id,
            title = if (startAsRoot) "root#" else "sh$",
            cwd = initialDir.ifBlank { "/" },
            isRoot = startAsRoot,
            isAlive = false,
            exitCode = null,
            snapshot = emulator.snapshot()
        )
    )
    val state: StateFlow<TerminalTabState> = _state.asStateFlow()

    fun start() {
        if (handle != null || readerJob?.isActive == true) return
        closing = false
        scope.launch {
            if (!backend.isAvailable) {
                val reason = backend.unavailableReason ?: "libarcpane_pty.so failed to load"
                emulator.feedText("\u001B[31mNative PTY unavailable: $reason\u001B[0m\r\n")
                publishState(isAlive = false)
                return@launch
            }

            val spec = ShellLaunchBuilder.build(
                requestedDir = initialDir,
                appFilesDir = appFilesDir,
                startAsRoot = startAsRoot
            )

            val spawned = runCatching {
                backend.createSubprocess(
                    cmd = spec.executable,
                    cwd = spec.launchCwd,
                    args = spec.args,
                    envVars = spec.envVars,
                    rows = currentRows,
                    cols = currentCols
                )
            }.getOrElse { err ->
                emulator.feedText(
                    "\u001B[31mFailed to launch ${if (startAsRoot) "root (su)" else "sh"} PTY: ${err.message}\u001B[0m\r\n"
                )
                publishState(isAlive = false)
                return@launch
            }

            if (closing) {
                runCatching { backend.sendSignal(spawned, SIGKILL) }
                runCatching { backend.close(spawned) }
                return@launch
            }

            handle = spawned
            startTimeMs = System.currentTimeMillis()
            val displayCwd = spec.postLaunchCd ?: spec.launchCwd
            _state.update {
                it.copy(
                    cwd = displayCwd,
                    isAlive = true,
                    exitCode = null,
                    snapshot = emulator.snapshot()
                )
            }

            readerJob = scope.launch {
                val buf = ByteArray(4096)
                var lastPublishMs = 0L
                var pendingPublish = false
                while (isActive && !closing) {
                    val h = handle ?: break
                    val n = backend.read(h, buf, 0, buf.size)
                    if (n > 0) {
                        emulator.feed(buf, n)
                        val now = System.currentTimeMillis()
                        if (n < buf.size || now - lastPublishMs >= 16L) {
                            publishState(isAlive = handle != null)
                            lastPublishMs = now
                            pendingPublish = false
                        } else {
                            pendingPublish = true
                        }
                    } else if (n == 0) {
                        if (pendingPublish) {
                            publishState(isAlive = handle != null)
                            lastPublishMs = System.currentTimeMillis()
                            pendingPublish = false
                        }
                    } else {
                        break
                    }
                }
                if (pendingPublish) {
                    publishState(isAlive = false)
                }
            }

            waiterJob = scope.launch {
                val code = runCatching { backend.waitFor(spawned) }.getOrDefault(-1)
                val elapsed = System.currentTimeMillis() - startTimeMs
                if (!closing) {
                    // Allow reader loop a brief moment to drain trailing buffered bytes
                    delay(40)
                    handle = null
                    runCatching { backend.close(spawned) }
                    emulator.feedText("\r\n\u001B[33m[Process exited (code $code)]\u001B[0m\r\n")
                    if (startAsRoot && elapsed < 2000L && code != 0) {
                        emulator.feedText(
                            "\u001B[33mHint: Root shell exited early. Ensure Magisk/KernelSU/APatch granted su permission to ArcPane.\u001B[0m\r\n"
                        )
                    }
                    publishState(isAlive = false, exitCode = code)
                }
            }

            if (spec.postLaunchCd != null) {
                scope.launch {
                    delay(startupCdDelayMs)
                    if (!closing && handle == spawned) {
                        writeText("cd ${ShellLaunchBuilder.shellSingleQuote(spec.postLaunchCd)}\r")
                    }
                }
            }
        }
    }

    fun writeBytes(data: ByteArray) {
        if (data.isEmpty()) return
        scope.launch {
            val h = handle ?: return@launch
            synchronized(writeLock) {
                runCatching { backend.write(h, data, 0, data.size) }
            }
        }
    }

    fun writeText(text: String) {
        if (text.isEmpty()) return
        writeBytes(text.toByteArray(Charsets.UTF_8))
    }

    fun pasteText(text: String) {
        if (text.isEmpty()) return
        val normalized = text.replace("\r\n", "\r").replace('\n', '\r')
        val payload = if (emulator.snapshot().bracketedPaste) {
            "\u001B[200~$normalized\u001B[201~"
        } else {
            normalized
        }
        writeText(payload)
    }

    fun sendKey(key: TerminalKey) {
        val bytes = TerminalKeyEncoder.encodeKey(key, emulator.snapshot().applicationCursorKeys)
        writeBytes(bytes)
    }

    fun sendCtrl(ch: Char) {
        val bytes = TerminalKeyEncoder.encodeCtrlChar(ch) ?: return
        writeBytes(bytes)
        if (ch.uppercaseChar() == 'C') {
            val h = handle ?: return
            scope.launch { runCatching { backend.sendSignal(h, SIGINT) } }
        }
    }

    fun sendAlt(ch: Char) {
        writeBytes(TerminalKeyEncoder.encodeAltChar(ch))
    }

    fun sendSignal(signal: Int) {
        val h = handle ?: return
        scope.launch { runCatching { backend.sendSignal(h, signal) } }
    }

    fun resize(rows: Int, cols: Int) {
        val safeRows = rows.coerceIn(2, 500)
        val safeCols = cols.coerceIn(10, 500)
        if (safeRows == currentRows && safeCols == currentCols) return
        currentRows = safeRows
        currentCols = safeCols
        emulator.resize(safeRows, safeCols)
        val h = handle
        if (h != null) {
            scope.launch { runCatching { backend.setWindowSize(h, safeRows, safeCols) } }
        }
        publishState(isAlive = h != null)
    }

    fun clear() {
        emulator.clearAll()
        publishState(isAlive = handle != null)
    }

    fun restart() {
        closeInternal()
        emulator.clearAll()
        publishState(isAlive = false, exitCode = null)
        start()
    }

    fun plainOutput(): String = emulator.plainText()

    fun close() {
        closeInternal()
        scope.cancel()
    }

    private fun closeInternal() {
        closing = true
        val h = handle
        handle = null
        readerJob?.cancel()
        readerJob = null
        waiterJob?.cancel()
        waiterJob = null
        if (h != null) {
            runCatching { backend.sendSignal(h, SIGHUP) }
            runCatching { backend.close(h) }
        }
    }

    private fun publishState(isAlive: Boolean, exitCode: Int? = _state.value.exitCode) {
        val snap = emulator.snapshot()
        val displayTitle = if (snap.title.isNotBlank()) snap.title else if (startAsRoot) "root#" else "sh$"
        _state.update {
            it.copy(
                title = displayTitle,
                isAlive = isAlive,
                exitCode = exitCode,
                snapshot = snap
            )
        }
    }

    companion object {
        const val SIGHUP = 1
        const val SIGINT = 2
        const val SIGKILL = 9
    }
}
