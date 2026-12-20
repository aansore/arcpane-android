package dev.arcpane.files.data

import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.remote.HostKeyPromptHandler
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.remote.RemoteConnectionPool
import dev.arcpane.files.vfs.remote.RemoteConnectionTester
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Persists remote FTP/SMB/SFTP connections encrypted via Android Keystore AES-GCM
 * and keeps VfsRegistry + RemoteConnectionPool synchronized.
 */
class RemoteConnectionRepository(
    private val storageFile: File,
    private val cipher: CipherEngine,
    private val vfsRegistry: VfsRegistry,
    private val connectionPool: RemoteConnectionPool = RemoteConnectionPool(),
    private val knownHostsRepo: KnownHostsRepository? = null,
    private val hostKeyPromptHandler: HostKeyPromptHandler? = null
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _connections = MutableStateFlow<List<RemoteConnection>>(emptyList())
    val connections: StateFlow<List<RemoteConnection>> = _connections.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (!storageFile.exists()) {
            _connections.value = emptyList()
            return@withContext
        }
        val loaded = runCatching {
            val encoded = storageFile.readText(Charsets.UTF_8).trim()
            if (encoded.isEmpty()) emptyList()
            else {
                val plain = cipher.decrypt(encoded).decodeToString()
                json.decodeFromString<List<RemoteConnection>>(plain)
            }
        }.getOrDefault(emptyList())
        _connections.value = loaded
        syncRegistry(loaded)
    }

    suspend fun upsert(connection: RemoteConnection) {
        connectionPool.invalidate(connection.id)
        val current = _connections.value.toMutableList()
        val idx = current.indexOfFirst { it.id == connection.id }
        if (idx >= 0) current[idx] = connection else current.add(connection)
        saveAndSync(current)
    }

    suspend fun delete(connectionId: String) {
        connectionPool.invalidate(connectionId)
        val next = _connections.value.filterNot { it.id == connectionId }
        saveAndSync(next)
    }

    fun getById(connectionId: String): RemoteConnection? =
        _connections.value.firstOrNull { it.id == connectionId }

    private suspend fun saveAndSync(list: List<RemoteConnection>) = withContext(Dispatchers.IO) {
        storageFile.parentFile?.mkdirs()
        val encoded = cipher.encrypt(json.encodeToString(list).toByteArray(Charsets.UTF_8))
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        if (!tmp.renameTo(storageFile)) {
            tmp.copyTo(storageFile, overwrite = true)
            tmp.delete()
        }
        _connections.value = list
        syncRegistry(list)
    }

    private fun syncRegistry(list: List<RemoteConnection>) {
        vfsRegistry.clearRemotes()
        for (conn in list) {
            vfsRegistry.registerRemote(
                conn.id,
                RemoteConnectionTester.buildProvider(
                    connection = conn,
                    pool = connectionPool,
                    knownHostsRepo = knownHostsRepo,
                    hostKeyPromptHandler = hostKeyPromptHandler
                )
            )
        }
    }
}
