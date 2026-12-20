package dev.arcpane.files.vfs.remote

import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe expiring resource pool with idle TTL and health validation.
 * Used by RemoteConnectionPool to reuse FTP, SMB, and SFTP sessions cleanly.
 */
class ExpiringResourcePool<K : Any, V : Any>(
    private val idleTtlMillis: Long = 90_000L,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val isAlive: (V) -> Boolean,
    private val onClose: (V) -> Unit
) {
    private data class Entry<V>(
        val resource: V,
        @Volatile var lastUsedAt: Long
    )

    private val entries = ConcurrentHashMap<K, Entry<V>>()
    private val locks = ConcurrentHashMap<K, Any>()

    fun <R> withResource(
        key: K,
        factory: () -> V,
        block: (V) -> R
    ): R {
        evictExpired()
        val keyLock = locks.computeIfAbsent(key) { Any() }
        synchronized(keyLock) {
            var entry = entries[key]
            val now = clock()
            if (entry != null && (now - entry.lastUsedAt > idleTtlMillis || !safeAlive(entry.resource))) {
                entries.remove(key)
                safeClose(entry.resource)
                entry = null
            }
            val resource = entry?.resource ?: factory().also { created ->
                entries[key] = Entry(created, now)
            }
            return try {
                val result = block(resource)
                entries[key]?.lastUsedAt = clock()
                result
            } catch (e: Throwable) {
                if (!safeAlive(resource)) {
                    entries.remove(key)
                    safeClose(resource)
                }
                throw e
            }
        }
    }

    /**
     * Gets or creates a long-lived shared resource (e.g. an SFTP Session that multiplexes channels).
     */
    fun getOrCreate(key: K, factory: () -> V): V {
        evictExpired()
        val keyLock = locks.computeIfAbsent(key) { Any() }
        synchronized(keyLock) {
            val now = clock()
            val existing = entries[key]
            if (existing != null && now - existing.lastUsedAt <= idleTtlMillis && safeAlive(existing.resource)) {
                existing.lastUsedAt = now
                return existing.resource
            }
            if (existing != null) {
                entries.remove(key)
                safeClose(existing.resource)
            }
            val created = factory()
            entries[key] = Entry(created, now)
            return created
        }
    }

    fun invalidate(key: K) {
        val keyLock = locks.computeIfAbsent(key) { Any() }
        synchronized(keyLock) {
            entries.remove(key)?.let { safeClose(it.resource) }
        }
    }

    fun evictExpired() {
        val now = clock()
        for ((key, entry) in entries.entries) {
            if (now - entry.lastUsedAt > idleTtlMillis || !safeAlive(entry.resource)) {
                val keyLock = locks.computeIfAbsent(key) { Any() }
                synchronized(keyLock) {
                    val cur = entries[key]
                    if (cur === entry) {
                        entries.remove(key)
                        safeClose(cur.resource)
                    }
                }
            }
        }
    }

    fun closeAll() {
        for (key in entries.keys.toList()) {
            invalidate(key)
        }
    }

    fun size(): Int = entries.size

    private fun safeAlive(resource: V): Boolean = runCatching { isAlive(resource) }.getOrDefault(false)
    private fun safeClose(resource: V) {
        runCatching { onClose(resource) }
    }
}
