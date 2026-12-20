package dev.arcpane.files.transfer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Foreground Service keeping long-running VFS transfers alive with live notification updates.
 */
class TransferService : Service() {
    private val transferEngine: TransferEngine by inject()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @OptIn(FlowPreview::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TransferNotificationHelper.ACTION_CANCEL_ALL) {
            transferEngine.cancelAll()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialActive = transferEngine.tasks.value.filter { it.isActive }
        val notification = TransferNotificationHelper.buildProgressNotification(this, initialActive)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                TransferNotificationHelper.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(TransferNotificationHelper.NOTIFICATION_ID, notification)
        }

        if (collectorJob == null) {
            collectorJob = serviceScope.launch {
                transferEngine.tasks
                    .sample(450L)
                    .collectLatest { tasks ->
                        val active = tasks.filter { it.isActive }
                        if (active.isEmpty()) {
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        } else {
                            TransferNotificationHelper.postNotification(
                                this@TransferService,
                                TransferNotificationHelper.buildProgressNotification(this@TransferService, active)
                            )
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun ensureStarted(context: Context) {
            val intent = Intent(context, TransferService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
