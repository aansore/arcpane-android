package dev.arcpane.files.ui.explorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.arcpane.files.data.AppPreferences
import dev.arcpane.files.data.ThemeMode
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.root.RootStatus

@Composable
fun ExplorerDrawerContent(
    preferences: AppPreferences,
    rootStatus: RootStatus,
    connections: List<RemoteConnection>,
    onNavigate: (String) -> Unit,
    onToggleRoot: () -> Unit,
    onToggleHidden: () -> Unit,
    onThemeSelect: (ThemeMode) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit,
    onAddBookmark: () -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onAddConnection: () -> Unit,
    onEditConnection: (RemoteConnection) -> Unit,
    onDeleteConnection: (String) -> Unit,
    onConnectRemote: (RemoteConnection) -> Unit,
    onClearCache: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val storageRoot = ExplorerUiState.defaultStoragePath()
    ModalDrawerSheet(modifier = Modifier.width(304.dp)) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "ArcPane",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "v0.1.0 • Dual-Pane VFS Explorer",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider()

            // Storage Volumes
            DrawerSectionHeader("Storage")
            DrawerItemRow(
                icon = Icons.Filled.Smartphone,
                title = "Internal Storage",
                subtitle = storageRoot,
                onClick = { onNavigate(VfsUri.local(storageRoot)); onCloseDrawer() }
            )
            DrawerItemRow(
                icon = Icons.Filled.Download,
                title = "Downloads",
                subtitle = "$storageRoot/Download",
                onClick = { onNavigate(VfsUri.local("$storageRoot/Download")); onCloseDrawer() }
            )

            // Root Access
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Root Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = when (rootStatus) {
                                RootStatus.AVAILABLE -> "Root granted"
                                RootStatus.CHECKING -> "Detecting..."
                                RootStatus.UNAVAILABLE -> "Not rooted"
                                RootStatus.UNKNOWN -> "Unknown"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (rootStatus == RootStatus.AVAILABLE) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = preferences.rootEnabled, onCheckedChange = { onToggleRoot() })
            }
            if (preferences.rootEnabled && rootStatus == RootStatus.AVAILABLE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { onNavigate(VfsUri.root("/")); onCloseDrawer() }, label = { Text("/") })
                    AssistChip(onClick = { onNavigate(VfsUri.root("/system")); onCloseDrawer() }, label = { Text("/system") })
                    AssistChip(onClick = { onNavigate(VfsUri.root("/data")); onCloseDrawer() }, label = { Text("/data") })
                }
            }

            // Bookmarks
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawerSectionHeader("Bookmarks")
                TextButton(onClick = onAddBookmark) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pin")
                }
            }
            if (preferences.bookmarks.isEmpty()) {
                Text(
                    "No pinned folders yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                preferences.bookmarks.forEach { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(bm.uri); onCloseDrawer() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text(bm.uri, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemoveBookmark(bm.uri) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove bookmark", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Remote Connections
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawerSectionHeader("Remote (FTP/SMB/SFTP)")
                IconButton(onClick = onAddConnection, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = "Add connection")
                }
            }
            if (connections.isEmpty()) {
                Text(
                    "Tap + to add FTP, FTPS, SMB, or SFTP",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                connections.forEach { conn ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConnectRemote(conn); onCloseDrawer() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${conn.name} (${conn.protocol.label})", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text(conn.displayAddress(), style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onEditConnection(conn) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit", modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = { onDeleteConnection(conn.id) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            // Settings
            HorizontalDivider()
            DrawerSectionHeader("Settings")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Show hidden files", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = preferences.showHiddenFiles, onCheckedChange = { onToggleHidden() })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dynamic Color (M3)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = preferences.dynamicColor, onCheckedChange = onDynamicColorToggle)
            }
            Text("Theme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val label = when (mode) {
                        ThemeMode.OLED -> "OLED"
                        else -> mode.label
                    }
                    AssistChip(
                        onClick = { onThemeSelect(mode) },
                        label = {
                            Text(
                                text = if (preferences.themeMode == mode) "● $label" else label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }
            DrawerItemRow(
                icon = Icons.Filled.CleaningServices,
                title = "Clear external open cache",
                subtitle = "Remove staged remote/archive previews",
                onClick = onClearCache
            )
        }
    }
}

@Composable
private fun DrawerSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun DrawerItemRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
