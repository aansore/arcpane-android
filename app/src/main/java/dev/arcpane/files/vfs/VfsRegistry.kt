package dev.arcpane.files.vfs

import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe registry resolving VFS URIs to their corresponding FileSystemProvider.
 */
class VfsRegistry {
    private val schemeProviders = ConcurrentHashMap<FileScheme, FileSystemProvider>()
    private val remoteProviders = ConcurrentHashMap<String, FileSystemProvider>()

    fun register(provider: FileSystemProvider) {
        schemeProviders[provider.scheme] = provider
    }

    fun registerRemote(connectionId: String, provider: FileSystemProvider) {
        remoteProviders[connectionId] = provider
    }

    fun unregisterRemote(connectionId: String) {
        remoteProviders.remove(connectionId)
    }

    fun clearRemotes() {
        remoteProviders.clear()
    }

    fun providerForUri(uri: String): FileSystemProvider {
        val parsed = VfsUri.parse(uri)
        return when (parsed.scheme) {
            FileScheme.LOCAL, FileScheme.ROOT, FileScheme.ARCHIVE -> {
                schemeProviders[parsed.scheme]
                    ?: throw IllegalStateException("No provider registered for scheme ${parsed.scheme}")
            }

            FileScheme.FTP, FileScheme.SMB, FileScheme.SFTP -> {
                val id = parsed.connectionId
                    ?: throw IllegalArgumentException("Missing connectionId in URI: $uri")
                remoteProviders[id]
                    ?: throw IllegalStateException("No remote provider registered for connection '$id'")
            }
        }
    }

    fun providerForScheme(scheme: FileScheme): FileSystemProvider? = schemeProviders[scheme]

    fun remoteProvider(connectionId: String): FileSystemProvider? = remoteProviders[connectionId]
}
