package dev.arcpane.files.vfs.root

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import com.topjohnwu.superuser.nio.FileSystemManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume

enum class RootStatus {
    UNKNOWN,
    CHECKING,
    AVAILABLE,
    UNAVAILABLE
}

/**
 * Manages libsu root shell lifecycle, silent root detection, and lazy ArcPaneRootService binding.
 */
class RootShellManager(private val context: Context) {
    private val _status = MutableStateFlow(RootStatus.UNKNOWN)
    val status: StateFlow<RootStatus> = _status.asStateFlow()

    private val bindMutex = Mutex()
    @Volatile
    private var fileSystemManager: FileSystemManager? = null

    suspend fun probeRoot(): Boolean = withContext(Dispatchers.IO) {
        _status.value = RootStatus.CHECKING
        val granted = runCatching {
            Shell.getShell().isRoot
        }.getOrDefault(false)
        _status.value = if (granted) RootStatus.AVAILABLE else RootStatus.UNAVAILABLE
        granted
    }

    fun isRootGranted(): Boolean = _status.value == RootStatus.AVAILABLE

    suspend fun ensureFileSystemManager(): FileSystemManager = bindMutex.withLock {
        fileSystemManager?.let { return@withLock it }
        if (!isRootGranted() && !probeRoot()) {
            throw IOException("Root access is not available on this device")
        }
        val manager = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<FileSystemManager> { cont ->
                val intent = Intent(context, ArcPaneRootService::class.java)
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                        if (service == null) {
                            if (cont.isActive) {
                                cont.resumeWith(Result.failure(IOException("Root service binder was null")))
                            }
                            return
                        }
                        runCatching { FileSystemManager.getRemote(service) }
                            .onSuccess { fs ->
                                fileSystemManager = fs
                                if (cont.isActive) cont.resume(fs)
                            }
                            .onFailure { err ->
                                if (cont.isActive) cont.resumeWith(Result.failure(err))
                            }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        fileSystemManager = null
                    }
                }
                RootService.bind(intent, connection)
                cont.invokeOnCancellation {
                    runCatching { RootService.unbind(connection) }
                }
            }
        }
        manager
    }

    suspend fun exec(vararg commands: String): Shell.Result = withContext(Dispatchers.IO) {
        Shell.cmd(*commands).exec()
    }

    suspend fun chmod(path: String, octalMode: Int): Boolean {
        val q = UnixStatParser.shellQuote(path)
        val oct = UnixStatParser.formatOctal(octalMode)
        val res = exec("chmod $oct $q")
        return res.isSuccess
    }

    suspend fun chown(path: String, uid: Int, gid: Int): Boolean {
        val q = UnixStatParser.shellQuote(path)
        val res = exec("chown $uid:$gid $q")
        return res.isSuccess
    }

    companion object {
        fun configureShellDefaults() {
            Shell.enableVerboseLogging = false
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setFlags(Shell.FLAG_MOUNT_MASTER or Shell.FLAG_REDIRECT_STDERR)
                    .setTimeout(10)
            )
        }
    }
}
