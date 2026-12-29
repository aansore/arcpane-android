package dev.arcpane.files.ui.explorer

import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronRight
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import dev.arcpane.files.ui.theme.ArcStorageGradientDark
import dev.arcpane.files.ui.theme.ArcStorageGradientLight
import dev.arcpane.files.ui.theme.ArcTeal
import dev.arcpane.files.ui.theme.LocalArcPaneUiScale
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.root.RootStatus
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExplorerDrawerContent(
    preferences: AppPreferences,
    rootStatus: RootStatus,
    connections: List<RemoteConnection>,
    knownHostsCount: Int,
    defaultOpenRulesCount: Int,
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
    onOpenDefaultHandlers: () -> Unit,
    onClearCache: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val strings = LocalArcStrings.current
    val uiScale = LocalArcPaneUiScale.current
    val fontScale = uiScale.fontScale
    val iconScale = uiScale.iconScale
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val rowBoxSize = (32f * iconScale).coerceIn(22f, 40f).dp
    val rowIconSize = (17f * iconScale).coerceIn(13f, 24f).dp
    val gradientColors = if (isDark) ArcStorageGradientDark else ArcStorageGradientLight
    val drawerBorder = MaterialTheme.colorScheme.outlineVariant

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
        modifier = Modifier.width(304.dp),
        drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
        drawerContainerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Unboxed Header: Bold ArcPane + outlined teal version pill + subtitle capsule
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ArcPane",
                        fontSize = (21f * fontScale).sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = (-0.3).sp
                    )
                    val versionAccent = if (isDark) ArcTeal else MaterialTheme.colorScheme.secondary
                    Surface(
                        color = versionAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.9.dp, versionAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            fontSize = (10.5f * fontScale).sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = versionAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.8.dp, drawerBorder.copy(alpha = 0.85f))
                ) {
                    Text(
                        text = strings.drawerSubtitle,
                        fontSize = (10.5f * fontScale).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Standalone Outlined Storage Card with cyan→teal gradient progress bar
            if (storageStats != null) {
                val (used, total, fraction) = storageStats
                val pctFormatted = String.format(Locale.US, "%.1f%%", fraction * 100f)
                OutlinedGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${ExplorerLogic.formatSize(used)} / ${ExplorerLogic.formatSize(total)}",
                                fontSize = (12.5f * fontScale).sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.storagePercentUsed(pctFormatted),
                                fontSize = (10.5f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(drawerBorder.copy(alpha = 0.55f))
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(Brush.horizontalGradient(gradientColors))
                                )
                            }
                        }
                    }
                }
            }

            // Section: Workspace (each entry in its own standalone outlined dark-glass card)
            DrawerSectionHeader(
                title = strings.sectionWorkspace,
                showDot = true,
                fontScale = fontScale
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                DrawerStandaloneRowCard(
                    icon = Icons.Filled.Smartphone,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = strings.internalStorage,
                    subtitle = storageRoot,
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    fontScale = fontScale,
                    showChevron = true,
                    onClick = { onNavigate(VfsUri.local(storageRoot)); onCloseDrawer() }
                )
                DrawerStandaloneRowCard(
                    icon = Icons.Filled.Download,
                    iconTint = Color(0xFF34D399),
                    title = strings.downloads,
                    subtitle = "$storageRoot/Download",
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    fontScale = fontScale,
                    onClick = { onNavigate(VfsUri.local("$storageRoot/Download")); onCloseDrawer() }
                )
                DrawerStandaloneRowCard(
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
                    fontScale = fontScale,
                    onClick = {
                        onOpenTerminal(rootStatus == RootStatus.AVAILABLE && preferences.rootEnabled)
                        onCloseDrawer()
                    }
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Section: Root Access
            DrawerSectionHeader(
                title = strings.sectionRootAccess,
                fontScale = fontScale
            )
            OutlinedGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(rowBoxSize)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF97316).copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = Color(0xFFFB923C),
                                    modifier = Modifier.size(rowIconSize)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    strings.rootMode,
                                    fontSize = (13f * fontScale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = when (rootStatus) {
                                        RootStatus.AVAILABLE -> strings.rootGranted
                                        RootStatus.CHECKING -> strings.rootChecking
                                        RootStatus.UNAVAILABLE -> strings.rootUnavailable
                                        RootStatus.UNKNOWN -> strings.rootUnknown
                                    },
                                    fontSize = (10f * fontScale).sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = preferences.rootEnabled,
                            onCheckedChange = { onToggleRoot() },
                            colors = arcSwitchColors()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Section: Bookmarks
            DrawerSectionHeader(
                title = strings.sectionBookmarks,
                leadingIcon = Icons.Filled.Star,
                fontScale = fontScale,
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onAddBookmark)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strings.pin,
                            fontSize = (11.5f * fontScale).sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
            if (preferences.bookmarks.isEmpty()) {
                OutlinedGlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            strings.emptyBookmarksHint,
                            fontSize = (11f * fontScale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    preferences.bookmarks.forEach { bm ->
                        OutlinedGlassCard(
                            onClick = { onNavigate(bm.uri); onCloseDrawer() }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Bookmark,
                                    contentDescription = null,
                                    modifier = Modifier.size(rowIconSize),
                                    tint = Color(0xFFFBBF24)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        bm.title,
                                        fontSize = (12.5f * fontScale).sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        bm.uri,
                                        fontSize = (10f * fontScale).sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveBookmark(bm.uri) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = strings.removeBookmark,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Section: Remote Connections
            DrawerSectionHeader(
                title = strings.sectionRemote,
                showDot = true,
                fontScale = fontScale,
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.9.dp, drawerBorder),
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(onClick = onAddConnection)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = strings.addConnection,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (connections.isEmpty()) {
                    OutlinedGlassCard {
                        Text(
                            strings.emptyRemoteHint,
                            fontSize = (11f * fontScale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    connections.forEach { conn ->
                        OutlinedGlassCard(
                            onClick = { onConnectRemote(conn); onCloseDrawer() }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Cloud,
                                    contentDescription = null,
                                    modifier = Modifier.size((rowIconSize.value + 3f).dp),
                                    tint = if (isDark) ArcTeal else MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${conn.name} · ${conn.protocol.label}",
                                        fontSize = (12.5f * fontScale).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        conn.displayAddress(),
                                        fontSize = (10f * fontScale).sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onEditConnection(conn) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = strings.edit,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteConnection(conn.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = strings.delete,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                DrawerStandaloneRowCard(
                    icon = Icons.Filled.Key,
                    iconTint = Color(0xFF818CF8),
                    title = strings.trustedSshHosts,
                    subtitle = strings.trustedSshHostsSubtitle(knownHostsCount),
                    boxSizeDp = rowBoxSize.value,
                    iconSizeDp = rowIconSize.value,
                    fontScale = fontScale,
                    onClick = onOpenKnownHosts
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Section: Appearance & Settings
            DrawerSectionHeader(
                title = strings.sectionAppearance,
                fontScale = fontScale,
                trailing = {
                    Text(
                        text = strings.reset,
                        fontSize = (11.5f * fontScale).sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                onUiFontScaleChange(AppPreferences.DEFAULT_UI_FONT_SCALE)
                                onUiIconSizeChange(AppPreferences.DEFAULT_UI_ICON_SIZE_DP)
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            )
            OutlinedGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    // Language selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            strings.languageLabel,
                            fontSize = (11f * fontScale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                OutlinedPillOption(
                                    label = strings.languageLabel(lang),
                                    selected = preferences.language == lang,
                                    fontScale = fontScale,
                                    onClick = { onLanguageSelect(lang) }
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
                            Icon(
                                Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(rowIconSize)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.showHiddenFiles, fontSize = (12.5f * fontScale).sp)
                        }
                        Switch(
                            checked = preferences.showHiddenFiles,
                            onCheckedChange = { onToggleHidden() },
                            colors = arcSwitchColors()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.dynamicColor, fontSize = (12.5f * fontScale).sp)
                        Switch(
                            checked = preferences.dynamicColor,
                            onCheckedChange = onDynamicColorToggle,
                            colors = arcSwitchColors()
                        )
                    }

                    // Live preview strip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.8.dp, drawerBorder.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val previewBox = preferences.uiIconSizeDp.dp
                        val previewInner = (preferences.uiIconSizeDp * 0.60f).dp
                        val previewCorner = (preferences.uiIconSizeDp * 0.28f).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                    fontSize = (11.5f * fontScale).sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${preferences.uiIconSizeDp.roundToInt()} dp · ${(preferences.uiFontScale * 100f).roundToInt()}%",
                                    fontSize = (9.5f * fontScale).sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Font size slider (75% - 125%)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(strings.fontSize, fontSize = (11f * fontScale).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${(preferences.uiFontScale * 100f).roundToInt()}%",
                                fontSize = (10f * fontScale).sp,
                                fontFamily = FontFamily.Monospace,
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

                    // Icon size slider (16dp - 42dp)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(strings.iconSize, fontSize = (11f * fontScale).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${preferences.uiIconSizeDp.roundToInt()} dp",
                                fontSize = (10f * fontScale).sp,
                                fontFamily = FontFamily.Monospace,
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

                    // Theme pill chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            OutlinedPillOption(
                                label = strings.themeLabel(mode),
                                selected = preferences.themeMode == mode,
                                fontScale = fontScale,
                                onClick = { onThemeSelect(mode) }
                            )
                        }
                    }

                    // Default Open Apps row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(onClick = onOpenDefaultHandlers)
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(rowBoxSize)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(rowIconSize)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                strings.defaultHandlersTitle,
                                fontSize = (12.5f * fontScale).sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                strings.defaultHandlersSubtitle(defaultOpenRulesCount),
                                fontSize = (10f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Clear cache row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(onClick = onClearCache)
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(rowBoxSize)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFB7185).copy(alpha = 0.14f))
                        ) {
                            Icon(
                                Icons.Filled.CleaningServices,
                                contentDescription = null,
                                tint = Color(0xFFFB7185),
                                modifier = Modifier.size(rowIconSize)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                strings.clearExternalCache,
                                fontSize = (12.5f * fontScale).sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                strings.clearExternalCacheSubtitle,
                                fontSize = (10f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun arcSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
)

@Composable
private fun DrawerSectionHeader(
    title: String,
    fontScale: Float,
    showDot: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = title,
                fontSize = (12f * fontScale).sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f)
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun OutlinedGlassCard(
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val mod = Modifier
        .fillMaxWidth()
        .clip(shape)
        .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = mod
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            content()
        }
    }
}

@Composable
private fun DrawerStandaloneRowCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    boxSizeDp: Float,
    iconSizeDp: Float,
    fontScale: Float,
    showChevron: Boolean = false,
    onClick: () -> Unit
) {
    OutlinedGlassCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(boxSizeDp.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconTint.copy(alpha = 0.14f))
                    .border(0.8.dp, iconTint.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(iconSizeDp.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = (13f * fontScale).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    fontSize = (10f * fontScale).sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showChevron) {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OutlinedPillOption(
    label: String,
    selected: Boolean,
    fontScale: Float,
    onClick: () -> Unit
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(0.9.dp, border),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                )
            }
            Text(
                text = label,
                fontSize = (10.5f * fontScale).sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1
            )
        }
    }
}
