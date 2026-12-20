package dev.arcpane.files.vfs.root

import android.content.Intent
import android.os.IBinder
import com.topjohnwu.superuser.ipc.RootService
import com.topjohnwu.superuser.nio.FileSystemManager

/**
 * Isolated root IPC service exposing libsu's FileSystemManager to the app process.
 */
class ArcPaneRootService : RootService() {
    override fun onBind(intent: Intent): IBinder {
        return FileSystemManager.getService()
    }
}
