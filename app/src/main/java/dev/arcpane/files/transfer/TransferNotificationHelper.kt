package dev.arcpane.files.transfer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.arcpane.files.MainActivity
import dev.arcpane.files.R

object TransferNotificationHelper {
    const val CHANNEL_ID = "arcpane_transfers"
    const val NOTIFICATION_ID = 4101
    const val ACTION_CANCEL_ALL = "dev.arcpane.files.ACTION_CANCEL_ALL_TRANSFERS"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.transfer_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.transfer_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildProgressNotification(
        context: Context,
        activeTasks: List<TransferTask>
    ): Notification {
        ensureChannel(context)
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, TransferService::class.java).apply { action = ACTION_CANCEL_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primary = activeTasks.firstOrNull()
        val title = if (primary != null) {
            if (activeTasks.size > 1) "${primary.title} (+${activeTasks.size - 1} more)" else primary.title
        } else {
            "File operations active"
        }

        val speedText = primary?.let { formatSpeed(it.speedBytesPerSec) }.orEmpty()
        val remaining = primary?.remainingItems ?: 0
        val fileLabel = primary?.currentFile?.takeIf { it.isNotBlank() } ?: ""
        val contentText = buildString {
            if (fileLabel.isNotEmpty()) append(fileLabel)
            if (primary != null) {
                if (isNotEmpty()) append(" • ")
                append("${primary.progressPercent}%")
            }
            if (speedText.isNotEmpty()) {
                append(" • ")
                append(speedText)
            }
            if (remaining > 0) {
                append(" • $remaining left")
            }
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(contentText.ifEmpty { "Working..." })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, primary?.progressPercent ?: 0, primary == null || (primary.totalBytes == 0L && primary.totalItems == 0))
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
            .build()
    }

    @SuppressLint("MissingPermission")
    fun postNotification(context: Context, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        return when {
            bytesPerSec >= 1024L * 1024L -> "%.1f MB/s".format(bytesPerSec / (1024.0 * 1024.0))
            bytesPerSec >= 1024L -> "%.1f KB/s".format(bytesPerSec / 1024.0)
            else -> "$bytesPerSec B/s"
        }
    }
}
