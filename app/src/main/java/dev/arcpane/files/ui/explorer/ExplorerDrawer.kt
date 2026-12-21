package dev.arcpane.files.ui.explorer

import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arcpane.files.BuildConfig
import dev.arcpane.files.data.AppLanguage
import dev.arcpane.files.data.AppPreferences
import dev.arcpane.files.data.ThemeMode
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.ui.theme.LocalArcPaneUiScale
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.root.RootStatus
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExplorerDrawerContent(
    preferences: AppPreferences,
    rootStatus: RootStatus,
    connections: List<RemoteConnection>,
    knownHostsCount: Int,
    onNavigate: (String) -> Unit,
    onOpenTerminal: (startAsRoot: Boolean) -> Unit,
    onToggleRoot: () -> Unit,
    onToggleHidden: () -> Unit,
    onLanguageSelect: (AppLanguage) -> Unit,
    onThemeSelect: (ThemeMode) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit,
    onUiFontScaleChange: (Float) -> Unit,
    onUiIconSizeChange: (Float) -> Unit,
    onAddBookmark: () -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onAddConnection: () -> Unit,
    onEditConnection: (RemoteConnection) -> Unit,
    onDeleteConnection: (String) -> Unit,
    onConnectRemote: (RemoteConnection) -> Unit,
    onOpenKnownHosts: () -> Unit,
    onClearCache: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val strings = LocalArcStrings.current
    val uiScale = LocalArcPaneUiScale.current
    val fontScale = uiScale.fontScale
    val iconScale = uiScale.iconScale
    val rowBoxSize = (26f * iconScale).coerceIn(20f, 36f).dp
    val rowIconSize = (15f * iconScale).coerceIn(12f, 22f).dp

    val storageRoot = ExplorerUiState.defaultStoragePath()
    val storageStats = remember(storageRoot) {
        runCatching {
            val sf = StatFs(storageRoot)
            val total = sf.totalBytes
            val avail = sf.availableBytes
            val used = (total - avail).coerceAtLeast(0L)
            Triple(used, total, if (total > 0) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f)
        }.getOrNull()
    }

    ModalDrawerSheet(
        modifier = Modifier.width(288.dp),
        drawerContainerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Branded Header Card with real storage meter
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ArcPane",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                    Text(
                        text = strings.drawerSubtitle,
                        fontSize = (9.5f * fontScale).sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    )
                    if (storageStats != null) {
                        val (used, total, fraction) = storageStats
                        Spacer(modifier = Modifier.height(2.dp))
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = strings.storageUsedFormat(ExplorerLogic.formatSize(used), ExplorerLogic.formatSize(total)),
                            fontSize = (9f * fontScale).sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // Storage & Local Terminal
            DrawerCard(title = strings.sectionWorkspace) {
                DrawerRow(
                    icon = Icons.Filled.Smartphone,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = strings.internalStorage,
                    subtitle = storageRoot,
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    onClick = { onNavigate(VfsUri.local(storageRoot)); onCloseDrawer() }
                )
                DrawerRow(
                    icon = Icons.Filled.Download,
                    iconTint = Color(0xFF34D399),
                    title = strings.downloads,
                    subtitle = "$storageRoot/Download",
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    onClick = { onNavigate(VfsUri.local("$storageRoot/Download")); onCloseDrawer() }
                )
                DrawerRow(
                    icon = Icons.Filled.Terminal,
                    iconTint = Color(0xFF2DD4BF),
                    title = strings.localTerminal,
                    subtitle = if (rootStatus == RootStatus.AVAILABLE && preferences.rootEnabled) {
                        strings.localTerminalRootSubtitle
                    } else {
                        strings.localTerminalSubtitle
                    },
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    onClick = {
                        onOpenTerminal(rootStatus == RootStatus.AVAILABLE && preferences.rootEnabled)
                        onCloseDrawer()
                    }
                )
            }

            // Root Access
            DrawerCard(title = strings.sectionRootAccess) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(rowBoxSize)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(rowIconSize))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(strings.rootMode, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = when (rootStatus) {
                                    RootStatus.AVAILABLE -> strings.rootGranted
                                    RootStatus.CHECKING -> strings.rootChecking
                                    RootStatus.UNAVAILABLE -> strings.rootUnavailable
                                    RootStatus.UNKNOWN -> strings.rootUnknown
                                },
                                fontSize = (9.5f * fontScale).sp,
                                color = if (rootStatus == RootStatus.AVAILABLE) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(checked = preferences.rootEnabled, onCheckedChange = { onToggleRoot() })
                }
                if (preferences.rootEnabled && rootStatus == RootStatus.AVAILABLE) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        AssistChip(onClick = { onNavigate(VfsUri.root("/")); onCloseDrawer() }, label = { Text("/", fontFamily = FontFamily.Monospace) })
                        AssistChip(onClick = { onNavigate(VfsUri.root("/system")); onCloseDrawer() }, label = { Text("/system", fontFamily = FontFamily.Monospace) })
                        AssistChip(onClick = { onNavigate(VfsUri.root("/data")); onCloseDrawer() }, label = { Text("/data", fontFamily = FontFamily.Monospace) })
                        AssistChip(
                            onClick = { onNavigate(VfsUri.root("$storageRoot/Android/data")); onCloseDrawer() },
                            label = { Text("Android/data", fontFamily = FontFamily.Monospace) }
                        )
                    }
                }
            }

            // Bookmarks
            DrawerCard(
                title = strings.sectionBookmarks,
                trailing = {
                    TextButton(onClick = onAddBookmark) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(strings.pin, fontSize = (10.5f * fontScale).sp)
                    }
                }
            ) {
                if (preferences.bookmarks.isEmpty()) {
                    Text(
                        strings.emptyBookmarksHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    preferences.bookmarks.forEach { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onNavigate(bm.uri); onCloseDrawer() }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(rowIconSize), tint = Color(0xFFFBBF24))
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(bm.uri, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onRemoveBookmark(bm.uri) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = strings.removeBookmark, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            // Remote Servers
            DrawerCard(
                title = strings.sectionRemote,
                trailing = {
                    IconButton(onClick = onAddConnection, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = strings.addConnection, modifier = Modifier.size(17.dp))
                    }
                }
            ) {
                if (connections.isEmpty()) {
                    Text(
                        strings.emptyRemoteHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    connections.forEach { conn ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onConnectRemote(conn); onCloseDrawer() }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(rowIconSize), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${conn.name} · ${conn.protocol.label}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(conn.displayAddress(), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onEditConnection(conn) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.Edit, contentDescription = strings.edit, modifier = Modifier.size(13.dp))
                            }
                            IconButton(onClick = { onDeleteConnection(conn.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = strings.delete, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
                DrawerRow(
                    icon = Icons.Filled.Key,
                    iconTint = Color(0xFF818CF8),
                    title = strings.trustedSshHosts,
                    subtitle = strings.trustedSshHostsSubtitle(knownHostsCount),
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    onClick = onOpenKnownHosts
                )
            }

            // Appearance & Settings (with language switcher, stepper buttons, unclipped sliders, and live preview)
            DrawerCard(
                title = strings.sectionAppearance,
                trailing = {
                    TextButton(
                        onClick = {
                            onUiFontScaleChange(AppPreferences.DEFAULT_UI_FONT_SCALE)
                            onUiIconSizeChange(AppPreferences.DEFAULT_UI_ICON_SIZE_DP)
                        }
                    ) {
                        Text(strings.reset, fontSize = (10f * fontScale).sp)
                    }
                }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(strings.languageLabel, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            val label = strings.languageLabel(lang)
                            AssistChip(
                                onClick = { onLanguageSelect(lang) },
                                label = {
                                    Text(
                                        text = if (preferences.language == lang) "● $label" else label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(rowIconSize))
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(strings.showHiddenFiles, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = preferences.showHiddenFiles, onCheckedChange = { onToggleHidden() })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.dynamicColor, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = preferences.dynamicColor, onCheckedChange = onDynamicColorToggle)
                }

                // Live preview strip showing exact icon box size & scaled text
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val previewBox = preferences.uiIconSizeDp.dp
                    val previewInner = (preferences.uiIconSizeDp * 0.62f).dp
                    val previewCorner = (preferences.uiIconSizeDp * 0.28f).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(previewBox)
                                .clip(RoundedCornerShape(previewCorner))
                                .background(Color(0xFFFBBF24).copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(previewInner)
                            )
                        }
                        Column {
                            Text(
                                text = strings.previewSampleFolder,
                                fontSize = (11f * fontScale).sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${preferences.uiIconSizeDp.roundToInt()} dp · ${(preferences.uiFontScale * 100f).roundToInt()}%",
                                fontSize = (8.8f * fontScale).sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Font size slider (75% - 125%) with tap steppers and unclipped touch area
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.fontSize, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${(preferences.uiFontScale * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onUiFontScaleChange(preferences.uiFontScale - 0.05f) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = strings.decreaseFont, modifier = Modifier.size(16.dp))
                        }
                        Slider(
                            value = preferences.uiFontScale,
                            onValueChange = onUiFontScaleChange,
                            valueRange = AppPreferences.MIN_UI_FONT_SCALE..AppPreferences.MAX_UI_FONT_SCALE,
                            steps = 9,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onUiFontScaleChange(preferences.uiFontScale + 0.05f) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = strings.increaseFont, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Icon size slider (16dp - 42dp) with tap steppers and unclipped touch area
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.iconSize, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${preferences.uiIconSizeDp.roundToInt()} dp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onUiIconSizeChange(preferences.uiIconSizeDp - 2f) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = strings.decreaseIcon, modifier = Modifier.size(16.dp))
                        }
                        Slider(
                            value = preferences.uiIconSizeDp,
                            onValueChange = onUiIconSizeChange,
                            valueRange = AppPreferences.MIN_UI_ICON_SIZE_DP..AppPreferences.MAX_UI_ICON_SIZE_DP,
                            steps = 12,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onUiIconSizeChange(preferences.uiIconSizeDp + 2f) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = strings.increaseIcon, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = strings.themeLabel(mode)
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
                DrawerRow(
                    icon = Icons.Filled.CleaningServices,
                    iconTint = Color(0xFFFB7185),
                    title = strings.clearExternalCache,
                    subtitle = strings.clearExternalCacheSubtitle,
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    onClick = onClearCache
                )
            }
        }
    }
}

@Composable
private fun DrawerCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun DrawerRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    boxSizeDp: Float,
    iconSizeDp: Float,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.5.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(boxSizeDp.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(iconTint.copy(alpha = 0.14f))
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(iconSizeDp.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
