package dev.arcpane.files.vfs.remote

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.UserInfo
import dev.arcpane.files.data.KnownHostsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Base64

data class HostKeyPromptRequest(
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val fingerprintMd5: String,
    val existingTrusted: SshHostKey? = null
) {
    val isMismatch: Boolean
        get() = existingTrusted != null
}

fun interface HostKeyPromptHandler {
    suspend fun prompt(request: HostKeyPromptRequest): Boolean
}

data class ActiveHostKeyPrompt(
    val request: HostKeyPromptRequest,
    val deferred: CompletableDeferred<Boolean>
)

/**
 * Coordinates interactive SFTP host key verification dialogs across Explorer and Remote Tester.
 */
class InteractiveHostKeyCoordinator : HostKeyPromptHandler {
    private val promptMutex = Mutex()
    private val _activePrompt = MutableStateFlow<ActiveHostKeyPrompt?>(null)
    val activePrompt: StateFlow<ActiveHostKeyPrompt?> = _activePrompt.asStateFlow()

    override suspend fun prompt(request: HostKeyPromptRequest): Boolean = promptMutex.withLock {
        val deferred = CompletableDeferred<Boolean>()
        _activePrompt.value = ActiveHostKeyPrompt(request, deferred)
        try {
            deferred.await()
        } finally {
            if (_activePrompt.value?.deferred === deferred) {
                _activePrompt.value = null
            }
        }
    }

    fun respond(accept: Boolean) {
        val current = _activePrompt.value ?: return
        _activePrompt.value = null
        current.deferred.complete(accept)
    }
}

/**
 * JSch HostKeyRepository implementing TOFU (Trust On First Use) with strict MITM mismatch prompts.
 * Used with JSch `StrictHostKeyChecking=yes`.
 */
class ArcPaneHostKeyRepository(
    private val targetHost: String,
    private val targetPort: Int,
    private val knownHostsRepo: KnownHostsRepository,
    private val promptHandler: HostKeyPromptHandler
) : HostKeyRepository {

    override fun check(host: String?, key: ByteArray?): Int {
        if (key == null || key.isEmpty()) return HostKeyRepository.NOT_INCLUDED
        val effectiveHost = host?.trim()?.ifBlank { targetHost } ?: targetHost
        return when (val result = knownHostsRepo.check(effectiveHost, targetPort, key)) {
            is HostKeyCheckResult.Match -> {
                knownHostsRepo.touchVerified(effectiveHost, targetPort)
                HostKeyRepository.OK
            }

            HostKeyCheckResult.Unknown -> {
                val entry = SshHostKey.fromRawKey(effectiveHost, targetPort, key)
                val accepted = runBlocking {
                    promptHandler.prompt(
                        HostKeyPromptRequest(
                            host = entry.host,
                            port = entry.port,
                            keyType = entry.keyType,
                            fingerprintSha256 = entry.fingerprintSha256,
                            fingerprintMd5 = entry.fingerprintMd5,
                            existingTrusted = null
                        )
                    )
                }
                if (accepted) {
                    knownHostsRepo.trust(entry)
                    HostKeyRepository.OK
                } else {
                    HostKeyRepository.NOT_INCLUDED
                }
            }

            is HostKeyCheckResult.Mismatch -> {
                val entry = SshHostKey.fromRawKey(effectiveHost, targetPort, key)
                val accepted = runBlocking {
                    promptHandler.prompt(
                        HostKeyPromptRequest(
                            host = entry.host,
                            port = entry.port,
                            keyType = entry.keyType,
                            fingerprintSha256 = entry.fingerprintSha256,
                            fingerprintMd5 = entry.fingerprintMd5,
                            existingTrusted = result.existing
                        )
                    )
                }
                if (accepted) {
                    knownHostsRepo.trust(entry)
                    HostKeyRepository.OK
                } else {
                    HostKeyRepository.CHANGED
                }
            }
        }
    }

    override fun add(hostkey: HostKey?, ui: UserInfo?) {
        val hk = hostkey ?: return
        val bytes = runCatching { Base64.getDecoder().decode(hk.key) }.getOrNull() ?: return
        val entry = SshHostKey.fromRawKey(hk.host ?: targetHost, targetPort, bytes)
        knownHostsRepo.trust(entry)
    }

    override fun remove(host: String?, type: String?) {
        if (host == null) knownHostsRepo.clearAll()
        else knownHostsRepo.remove(host, targetPort)
    }

    override fun remove(host: String?, type: String?, key: ByteArray?) {
        remove(host, type)
    }

    override fun getKnownHostsRepositoryID(): String = "arcpane_known_hosts"

    override fun getHostKey(): Array<HostKey> = getHostKey(null, null)

    override fun getHostKey(host: String?, type: String?): Array<HostKey> {
        return knownHostsRepo.keys.value
            .filter { host == null || it.host.equals(host, ignoreCase = true) || it.hostId.equals(host, ignoreCase = true) }
            .filter { type == null || it.keyType.equals(type, ignoreCase = true) }
            .mapNotNull { entry ->
                runCatching {
                    val bytes = Base64.getDecoder().decode(entry.publicKeyBase64)
                    HostKey(entry.hostId, bytes)
                }.getOrNull()
            }
            .toTypedArray()
    }
}
