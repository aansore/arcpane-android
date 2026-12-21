package dev.arcpane.files.ui.explorer

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.arcpane.files.data.SortField
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.ui.theme.LocalArcPaneUiScale
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.VfsUri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FilePane(
    pane: PaneState,
    visibleEntries: List<FileNode>,
    isActive: Boolean,
    showCompactDensity: Boolean,
    onActivate: () -> Unit,
    onBreadcrumbClick: (String) -> Unit,
    onUpClick: () -> Unit,
    onEntryClick: (FileNode) -> Unit,
    onEntryLongClick: (FileNode) -> Unit,
    onRefresh: () -> Unit,
    onSortChange: (SortField, Boolean) -> Unit,
    onRangeSelectTo: (FileNode) -> Unit,
    onContextMenuAction: (FileNode, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalArcStrings.current
    val uiScale = LocalArcPaneUiScale.current
    val fontScale = uiScale.fontScale
    val iconScale = uiScale.iconScale
    val headerBtnSize = (22f * iconScale).coerceIn(20f, 30f).dp
    val headerIconSize = (13f * iconScale).coerceIn(11f, 20f).dp
    val currentIsActive by rememberUpdatedState(isActive)
    val currentOnActivate by rememberUpdatedState(onActivate)
    val borderColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
        },
        label = "paneBorder"
    )
    val accentBarColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "paneAccent"
    )

    val parsed = remember(pane.currentUri) { VfsUri.parse(pane.currentUri) }
    val canGoUp = remember(pane.currentUri) { VfsUri.parent(pane.currentUri) != null }
    var showSortMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(11.dp),
        tonalElevation = if (isActive) 2.dp else 0.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxHeight()
            .border(
                width = if (isActive) 1.2.dp else 0.7.dp,
                color = borderColor,
                shape = RoundedCornerShape(11.dp)
            )
            .clip(RoundedCornerShape(11.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (!currentIsActive && event.changes.any { it.pressed }) {
                            currentOnActivate()
                        }
                    }
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Active top highlight strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(accentBarColor)
            )

            // Compact Pane Header: Protocol Pill + Up + Scrollable Breadcrumbs + Sort + Refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val badgeColor = when (parsed.scheme) {
                    FileScheme.ROOT -> Color(0xFFEF4444)
                    FileScheme.ARCHIVE -> Color(0xFFA855F7)
                    FileScheme.SFTP -> Color(0xFF14B8A6)
                    FileScheme.SMB -> Color(0xFFF59E0B)
                    FileScheme.FTP -> Color(0xFF3B82F6)
                    FileScheme.LOCAL -> MaterialTheme.colorScheme.primary
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp)
                ) {
                    Text(
                        text = parsed.scheme.displayLabel.uppercase(),
                        fontSize = (7.8f * fontScale).sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp)
                    )
                }

                if (canGoUp) {
                    IconButton(onClick = { onActivate(); onUpClick() }, modifier = Modifier.size(headerBtnSize)) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = strings.up, modifier = Modifier.size(headerIconSize))
                    }
                }

                val crumbs = remember(pane.currentUri) { ExplorerLogic.buildBreadcrumbs(pane.currentUri) }
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    crumbs.forEachIndexed { idx, seg ->
                        val isLast = idx == crumbs.lastIndex
                        Surface(
                            color = if (isLast) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                            shape = RoundedCornerShape(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .clickable { onActivate(); onBreadcrumbClick(seg.uri) }
                        ) {
                            Text(
                                text = seg.label,
                                fontSize = ((if (showCompactDensity) 10f else 11f) * fontScale).sp,
                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isLast) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        if (!isLast) {
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(10.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(headerBtnSize)) {
                        Icon(Icons.Filled.Sort, contentDescription = strings.sort, modifier = Modifier.size(headerIconSize))
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    val arrow = if (pane.sortField == field) {
                                        if (pane.sortAscending) " ↑" else " ↓"
                                    } else ""
                                    Text("${strings.sortLabel(field)}$arrow")
                                },
                                onClick = {
                                    showSortMenu = false
                                    val nextAsc = if (pane.sortField == field) !pane.sortAscending else true
                                    onSortChange(field, nextAsc)
                                }
                            )
                        }
                    }
                }

                IconButton(onClick = onRefresh, modifier = Modifier.size(headerBtnSize)) {
                    Icon(Icons.Filled.Refresh, contentDescription = strings.refresh, modifier = Modifier.size(headerIconSize))
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // File list
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    pane.isLoading && visibleEntries.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                    pane.error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = pane.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    visibleEntries.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.emptyFolder,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        val dateFormat = remember { SimpleDateFormat("yy-MM-dd HH:mm", Locale.US) }
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(
                                items = visibleEntries,
                                key = { it.uri }
                            ) { node ->
                                val isSelected = node.uri in pane.selectedUris
                                FileRow(
                                    node = node,
                                    isSelected = isSelected,
                                    compact = showCompactDensity,
                                    fontScale = fontScale,
                                    iconSizeDp = uiScale.iconSizeDp,
                                    dateFormat = dateFormat,
                                    onClick = { onEntryClick(node) },
                                    onLongClick = { onEntryLongClick(node) },
                                    onRangeSelect = { onRangeSelectTo(node) },
                                    onAction = { action -> onContextMenuAction(node, action) }
                                )
                                HorizontalDivider(
                                    thickness = 0.35.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                                )
                            }
                        }
                    }
                }
            }

            // Compact pane footer
            val dirCount = visibleEntries.count { it.isDirectory }
            val fileCount = visibleEntries.size - dirCount
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pane.isSelectionMode) strings.selectedCountLabel(pane.selectedUris.size) else strings.dirFileCount(dirCount, fileCount),
                    fontSize = (8.5f * fontScale).sp,
                    fontWeight = if (pane.isSelectionMode) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (pane.isSelectionMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${strings.sortLabel(pane.sortField)} ${if (pane.sortAscending) "↑" else "↓"}",
                    fontSize = (8.5f * fontScale).sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    node: FileNode,
    isSelected: Boolean,
    compact: Boolean,
    fontScale: Float,
    iconSizeDp: Float,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRangeSelect: () -> Unit,
    onAction: (String) -> Unit
) {
    val strings = LocalArcStrings.current
    var showMenu by remember { mutableStateOf(false) }

    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowBg)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        onLongClick()
                        showMenu = true
                    }
                )
                .padding(
                    start = if (compact) 5.dp else 8.dp,
                    end = 2.dp,
                    top = if (compact) 3.5.dp else 5.dp,
                    bottom = if (compact) 3.5.dp else 5.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnailOrIcon(node = node, isSelected = isSelected, compact = compact, iconSizeDp = iconSizeDp)
            Spacer(modifier = Modifier.width(if (compact) 6.dp else 9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (node.symlinkTarget != null) "${node.name} → ${node.symlinkTarget}" else node.name,
                    fontSize = ((if (compact) 11f else 12.5f) * fontScale).sp,
                    fontWeight = if (node.isDirectory) FontWeight.Medium else FontWeight.Normal,
                    color = if (node.isHidden) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!node.isDirectory) {
                        Text(
                            text = ExplorerLogic.formatSize(node.size),
                            fontSize = ((if (compact) 8.5f else 9.8f) * fontScale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!compact && node.lastModified > 0L) {
                        Text(
                            text = dateFormat.format(Date(node.lastModified)),
                            fontSize = (9.8f * fontScale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (node.permissionsDisplay != null && (node.scheme == FileScheme.ROOT || !compact)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(3.dp)
                        ) {
                            Text(
                                text = node.permissionsDisplay,
                                fontSize = ((if (compact) 7.5f else 8.8f) * fontScale).sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 2.5.dp, vertical = 0.5.dp)
                            )
                        }
                    }
                }
            }
            val rowIconScale = (iconSizeDp / 24f).coerceIn(0.65f, 1.75f)
            IconButton(
                onClick = { onLongClick(); showMenu = true },
                modifier = Modifier.size((if (compact) 20f else 26f).dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = strings.actions,
                    modifier = Modifier.size(((if (compact) 13f else 15f) * rowIconScale).coerceIn(11f, 22f).dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }

        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text(strings.ctxSelectToggle) }, onClick = { showMenu = false; onAction("toggle") })
            DropdownMenuItem(text = { Text(strings.ctxRangeSelect) }, onClick = { showMenu = false; onRangeSelect() })
            if (node.isDirectory && (node.scheme == FileScheme.LOCAL || node.scheme == FileScheme.ROOT)) {
                DropdownMenuItem(text = { Text(strings.ctxOpenTerminalHere) }, onClick = { showMenu = false; onAction("terminal") })
            }
            if (!node.isDirectory) {
                DropdownMenuItem(text = { Text(strings.ctxOpenTextEditor) }, onClick = { showMenu = false; onAction("text") })
                DropdownMenuItem(text = { Text(strings.ctxOpenHexEditor) }, onClick = { showMenu = false; onAction("hex") })
                DropdownMenuItem(text = { Text(strings.ctxOpenWith) }, onClick = { showMenu = false; onAction("open_with") })
            }
            if (node.scheme == FileScheme.ARCHIVE) {
                DropdownMenuItem(text = { Text(strings.ctxExtractOther) }, onClick = { showMenu = false; onAction("extract_other") })
            } else if (!node.isDirectory && MimeTypeResolver.isBrowseableArchive(node.name)) {
                DropdownMenuItem(text = { Text(strings.ctxExtractAllHere) }, onClick = { showMenu = false; onAction("extract_here") })
                DropdownMenuItem(text = { Text(strings.ctxExtractAllOther) }, onClick = { showMenu = false; onAction("extract_all_other") })
            }
            if (!node.isReadOnly && node.scheme != FileScheme.ARCHIVE) {
                DropdownMenuItem(text = { Text(strings.rename) }, onClick = { showMenu = false; onAction("rename") })
                DropdownMenuItem(text = { Text(strings.delete) }, onClick = { showMenu = false; onAction("delete") })
            }
            if (node.scheme == FileScheme.ROOT || node.scheme == FileScheme.LOCAL || node.scheme == FileScheme.SFTP) {
                DropdownMenuItem(text = { Text(strings.ctxPermissions) }, onClick = { showMenu = false; onAction("chmod") })
            }
            DropdownMenuItem(text = { Text(strings.ctxProperties) }, onClick = { showMenu = false; onAction("properties") })
        }
    }
}

@Composable
private fun FileThumbnailOrIcon(
    node: FileNode,
    isSelected: Boolean,
    compact: Boolean,
    iconSizeDp: Float
) {
    val strings = LocalArcStrings.current
    val boxSize = (if (compact) iconSizeDp else iconSizeDp + 4f).dp
    val iconSize = (boxSize.value * 0.62f).dp
    val corner = (boxSize.value * 0.28f).dp
    if (isSelected) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(boxSize)
                .clip(RoundedCornerShape(corner))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = strings.selected,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(iconSize)
            )
        }
        return
    }
    if (node.scheme == FileScheme.LOCAL && MimeTypeResolver.isImage(node)) {
        AsyncImage(
            model = File(node.path),
            contentDescription = node.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(boxSize)
                .clip(RoundedCornerShape(corner))
        )
        return
    }
    val (icon, tint) = when {
        node.isDirectory -> Icons.Filled.Folder to Color(0xFFFBBF24)
        node.extension == "apk" -> Icons.Filled.Android to Color(0xFF34D399)
        MimeTypeResolver.isBrowseableArchive(node.name) -> Icons.Filled.FolderZip to Color(0xFFC084FC)
        node.mimeType.startsWith("image/") -> Icons.Filled.Image to Color(0xFF38BDF8)
        node.mimeType.startsWith("audio/") -> Icons.Filled.AudioFile to Color(0xFFFB7185)
        node.mimeType.startsWith("video/") -> Icons.Filled.VideoFile to Color(0xFFF97316)
        node.extension in setOf("kt", "java", "py", "js", "ts", "json", "xml", "yaml", "yml", "sh", "html", "css") ->
            Icons.Filled.Code to Color(0xFF2DD4BF)
        MimeTypeResolver.isLikelyText(node) -> Icons.Filled.Description to Color(0xFF60A5FA)
        else -> Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(boxSize)
            .clip(RoundedCornerShape(corner))
            .background(tint.copy(alpha = 0.14f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
