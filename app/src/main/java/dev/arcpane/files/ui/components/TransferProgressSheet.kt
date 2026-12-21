package dev.arcpane.files.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.arcpane.files.transfer.TransferNotificationHelper
import dev.arcpane.files.transfer.TransferStatus
import dev.arcpane.files.transfer.TransferTask
import dev.arcpane.files.ui.explorer.ExplorerLogic
import dev.arcpane.files.ui.i18n.LocalArcStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferProgressSheet(
    tasks: List<TransferTask>,
    onCancelTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.transfersTitle(tasks.size), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onClearFinished) {
                    Text(strings.clearFinished)
                }
            }
            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))

            if (tasks.isEmpty()) {
                Text(
                    strings.noTransferTasks,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items = tasks, key = { it.id }) { task ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (task.isActive) {
                                    IconButton(onClick = { onCancelTask(task.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.Close, contentDescription = strings.cancel, modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    Text(
                                        text = strings.transferStatusLabel(task.status),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (task.status) {
                                            TransferStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                                            TransferStatus.FAILED -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            if (task.isActive) {
                                LinearProgressIndicator(
                                    progress = { task.progressFraction },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                )
                                val speed = TransferNotificationHelper.formatSpeed(task.speedBytesPerSec)
                                Text(
                                    text = buildString {
                                        if (task.currentFile.isNotEmpty()) append("${task.currentFile} • ")
                                        append("${task.progressPercent}%")
                                        if (speed.isNotEmpty()) append(" • $speed")
                                        append(" • ${strings.transferLeftCount(task.remainingItems)}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (task.errorMessage != null) {
                                Text(
                                    text = task.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else if (task.totalBytes > 0L) {
                                Text(
                                    text = ExplorerLogic.formatSize(task.bytesTransferred),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
