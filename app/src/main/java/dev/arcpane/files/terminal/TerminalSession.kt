package dev.arcpane.files.terminal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

data class TerminalLine(
    val id: Long,
    val raw: String,
    val isCommand: Boolean = false
)

data class TerminalTabState(
    val id: String,
    val title: String,
    val cwd: String,
    val isRoot: Boolean,
    val isAlive: Boolean,
    val lines: List<TerminalLine> = emptyList(),
    val history: List<String> = emptyList()
)

/**
 * Persistent local shell session (`sh` or `su -mm`) with live stdout/stderr streaming,
 * bounded 2,000-line scrollback, automatic CWD tracking, history, and interrupt/restart support.
 */
class TerminalSession(
    val id: String = UUID.randomUUID().toString(),
    initialDir: String,
    val startAsRoot: Boolean
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private var nextLineId = 1L

    private val _state = MutableStateFlow(
        TerminalTabState(
            id = id,
            title = if (startAsRoot) "root#" else "sh$",
            cwd = initialDir.ifBlank { "/" },
            isRoot = startAsRoot,
            isAlive = false
        )
    )
    val state: StateFlow<TerminalTabState> = _state.asStateFlow()

    private val cwdSentinel = "__ARCPANE_CWD__:"

    fun start() {
        if (process != null) return
        scope.launch {
            val safeDir = File(_state.value.cwd).takeIf { it.exists() && it.isDirectory }
                ?: File("/storage/emulated/0").takeIf { it.exists() }
                ?: File("/")

            val launched = if (startAsRoot) {
                runCatching {
                    ProcessBuilder("su", "-mm")
                        .directory(safeDir)
                        .redirectErrorStream(true)
                        .apply {
                            environment()["TERM"] = "xterm-256color"
                            environment()["HOME"] = safeDir.absolutePath
                        }
                        .start()
                }.getOrElse {
                    runCatching {
                        ProcessBuilder("su")
                            .directory(safeDir)
                            .redirectErrorStream(true)
                            .start()
                    }.getOrNull()
                }
            } else {
                runCatching {
                    ProcessBuilder("/system/bin/sh")
                        .directory(safeDir)
                        .redirectErrorStream(true)
                        .apply {
                            environment()["TERM"] = "xterm-256color"
                            environment()["HOME"] = safeDir.absolutePath
                        }
                        .start()
                }.getOrNull()
            }

            if (launched == null) {
                appendLine("\u001B[31mFailed to launch ${if (startAsRoot) "root (su)" else "sh"} shell.\u001B[0m")
                _state.update { it.copy(isAlive = false) }
                return@launch
            }

            process = launched
            writer = BufferedWriter(OutputStreamWriter(launched.outputStream, Charsets.UTF_8))
            _state.update { it.copy(isAlive = true, cwd = safeDir.absolutePath) }

            val banner = if (startAsRoot) {
                "\u001B[36mArcPane Terminal [ROOT]\u001B[0m — ${safeDir.absolutePath}"
            } else {
                "\u001B[32mArcPane Terminal [sh]\u001B[0m — ${safeDir.absolutePath}"
            }
            appendLine(banner)

            readerJob = launch {
                runCatching {
                    BufferedReader(InputStreamReader(launched.inputStream, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.startsWith(cwdSentinel)) {
                                val nextCwd = line.removePrefix(cwdSentinel).trim()
                                if (nextCwd.isNotEmpty()) {
                                    _state.update { it.copy(cwd = nextCwd) }
                                }
                            } else {
                                appendLine(line)
                            }
                        }
                    }
                }
                _state.update { it.copy(isAlive = false) }
                appendLine("\u001B[33m[Process exited]\u001B[0m")
            }
        }
    }

    fun sendCommand(rawCommand: String) {
        val cmd = rawCommand.trimEnd()
        if (cmd.isEmpty()) return
        if (cmd == "clear") {
            clear()
            return
        }
        val prompt = if (_state.value.isRoot) "\u001B[31m#\u001B[0m" else "\u001B[32m$\u001B[0m"
        appendLine("$prompt $cmd", isCommand = true)
        _state.update { s ->
            val nextHist = (s.history.filterNot { it == cmd } + cmd).takeLast(100)
            s.copy(history = nextHist)
        }
        scope.launch {
            val w = writer
            if (w == null || process?.isAlive != true) {
                appendLine("\u001B[31mSession is not running. Open a new tab or restart.\u001B[0m")
                return@launch
            }
            runCatching {
                w.write(cmd)
                w.newLine()
                // Track CWD cleanly after every command
                w.write("printf '$cwdSentinel%s\\n' \"\$PWD\"")
                w.newLine()
                w.flush()
            }.onFailure { err ->
                appendLine("\u001B[31mWrite failed: ${err.message}\u001B[0m")
            }
        }
    }

    fun sendInterrupt() {
        scope.launch {
            runCatching {
                writer?.let {
                    it.write("\u0003")
                    it.flush()
                }
                appendLine("^C")
            }
        }
    }

    suspend fun completeToken(prefix: String): List<String> = withContext(Dispatchers.IO) {
        val clean = prefix.trim()
        val cwdDir = File(_state.value.cwd)
        if (!cwdDir.isDirectory) return@withContext emptyList()
        val slash = clean.lastIndexOf('/')
        val searchDir: File
        val filePrefix: String
        val dirDisplay: String
        if (slash >= 0) {
            val dirPart = clean.substring(0, slash + 1)
            searchDir = if (dirPart.startsWith("/")) File(dirPart) else File(cwdDir, dirPart)
            filePrefix = clean.substring(slash + 1)
            dirDisplay = dirPart
        } else {
            searchDir = cwdDir
            filePrefix = clean
            dirDisplay = ""
        }
        val names = searchDir.listFiles()
            ?.filter { it.name.startsWith(filePrefix, ignoreCase = false) }
            ?.sortedBy { it.name.lowercase() }
            ?.take(8)
            ?.map { dirDisplay + it.name + if (it.isDirectory) "/" else "" }
            .orEmpty()
        names
    }

    fun clear() {
        _state.update { it.copy(lines = emptyList()) }
    }

    fun restart() {
        closeInternal()
        start()
    }

    fun plainOutput(): String = _state.value.lines.joinToString("\n") { AnsiParser.strip(it.raw) }

    fun close() {
        closeInternal()
        scope.cancel()
    }

    private fun closeInternal() {
        readerJob?.cancel()
        readerJob = null
        runCatching { writer?.close() }
        writer = null
        runCatching { process?.destroy() }
        process = null
    }

    private fun appendLine(raw: String, isCommand: Boolean = false) {
        val id = nextLineId++
        _state.update { s ->
            val next = if (s.lines.size >= MAX_LINES) {
                s.lines.drop(s.lines.size - MAX_LINES + 1) + TerminalLine(id, raw, isCommand)
            } else {
                s.lines + TerminalLine(id, raw, isCommand)
            }
            s.copy(lines = next)
        }
    }

    companion object {
        const val MAX_LINES = 2000
    }
}
