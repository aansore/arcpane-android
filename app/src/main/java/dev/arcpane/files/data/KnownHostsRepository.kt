package dev.arcpane.files.data

import dev.arcpane.files.vfs.remote.HostKeyCheckResult
import dev.arcpane.files.vfs.remote.SshHostKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64

/**
 * Persists trusted SFTP host keys (TOFU known_hosts store) with atomic JSON writes.
 */
class KnownHostsRepository(private val storageFile: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val lock = Any()
    private val _keys = MutableStateFlow<List<SshHostKey>>(emptyList())
    val keys: StateFlow<List<SshHostKey>> = _keys.asStateFlow()

    fun load() {
        synchronized(lock) {
            if (!storageFile.exists()) {
                _keys.value = emptyList()
                return
            }
            val parsed = runCatching {
                val raw = storageFile.readText(Charsets.UTF_8).trim()
                if (raw.isEmpty()) emptyList()
                else json.decodeFromString<List<SshHostKey>>(raw)
            }.getOrDefault(emptyList())
            _keys.value = parsed
        }
    }

    fun find(host: String, port: Int): SshHostKey? {
        val id = SshHostKey.canonicalHostId(host, port)
        return _keys.value.firstOrNull { it.hostId == id }
    }

    fun check(host: String, port: Int, keyBytes: ByteArray): HostKeyCheckResult {
        val existing = find(host, port) ?: return HostKeyCheckResult.Unknown
        val incomingB64 = Base64.getEncoder().encodeToString(keyBytes)
        return if (existing.publicKeyBase64 == incomingB64) {
            HostKeyCheckResult.Match(existing)
        } else {
            HostKeyCheckResult.Mismatch(existing)
        }
    }

    fun touchVerified(host: String, port: Int, nowMillis: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            val id = SshHostKey.canonicalHostId(host, port)
            val current = _keys.value
            val idx = current.indexOfFirst { it.hostId == id }
            if (idx < 0) return
            val updated = current.toMutableList()
            updated[idx] = updated[idx].copy(lastVerifiedAt = nowMillis)
            persistLocked(updated)
        }
    }

    fun trust(entry: SshHostKey) {
        synchronized(lock) {
            val updated = _keys.value.filterNot { it.hostId == entry.hostId } + entry
            persistLocked(updated)
        }
    }

    fun remove(host: String, port: Int) {
        synchronized(lock) {
            val id = SshHostKey.canonicalHostId(host, port)
            val updated = _keys.value.filterNot { it.hostId == id }
            persistLocked(updated)
        }
    }

    fun clearAll() {
        synchronized(lock) {
            persistLocked(emptyList())
        }
    }

    private fun persistLocked(list: List<SshHostKey>) {
        storageFile.parentFile?.mkdirs()
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tmp.writeText(json.encodeToString(list), Charsets.UTF_8)
        if (!tmp.renameTo(storageFile)) {
            tmp.copyTo(storageFile, overwrite = true)
            tmp.delete()
        }
        _keys.value = list
    }
}
