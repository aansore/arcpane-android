package dev.arcpane.files.ui.explorer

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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.arcpane.files.data.SortField
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.MimeTypeResolver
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
    onEntryClick: (FileNode) -> Unit,
    onEntryLongClick: (FileNode) -> Unit,
    onRefresh: () -> Unit,
    onSortChange: (SortField, Boolean) -> Unit,
    onRangeSelectTo: (FileNode) -> Unit,
    onContextMenuAction: (FileNode, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isActive) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }

    var showSortMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .border(width = if (isActive) 1.5.dp else 0.75.dp, color = borderColor, shape = RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onActivate)
    ) {
        // Active Pane Header + Breadcrumbs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val crumbs = remember(pane.currentUri) { ExplorerLogic.buildBreadcrumbs(pane.currentUri) }
            val scrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically
            ) {
                crumbs.forEachIndexed { idx, seg ->
                    Text(
                        text = seg.label,
                        fontSize = if (showCompactDensity) 10.5.sp else 12.sp,
                        fontWeight = if (idx == crumbs.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (idx == crumbs.lastIndex) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                onActivate()
                                onBreadcrumbClick(seg.uri)
                            }
                            .padding(horizontal = 3.dp, vertical = 4.dp)
                    )
                    if (idx < crumbs.lastIndex) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            Box {
                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Filled.Sort, contentDescription = "Sort", modifier = Modifier.size(15.dp))
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    SortField.entries.forEach { field ->
                        DropdownMenuItem(
                            text = {
                                val arrow = if (pane.sortField == field) {
                                    if (pane.sortAscending) " ↑" else " ↓"
                                } else ""
                                Text("${field.label}$arrow")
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

            IconButton(onClick = onRefresh, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh", modifier = Modifier.size(15.dp))
            }
        }

        HorizontalDivider(thickness = 0.5.dp)

        // Content area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                pane.isLoading && visibleEntries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                }
                pane.error != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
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
                            text = "Empty folder",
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
                                dateFormat = dateFormat,
                                onClick = { onEntryClick(node) },
                                onLongClick = { onEntryLongClick(node) },
                                onRangeSelect = { onRangeSelectTo(node) },
                                onAction = { action -> onContextMenuAction(node, action) }
                            )
                            HorizontalDivider(
                                thickness = 0.4.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                            )
                        }
                    }
                }
            }
        }

        // Compact status footer
        val dirCount = visibleEntries.count { it.isDirectory }
        val fileCount = visibleEntries.size - dirCount
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (pane.isSelectionMode) "${pane.selectedUris.size} selected" else "$dirCount dir · $fileCount file",
                fontSize = 9.5.sp,
                color = if (pane.isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = pane.entries.firstOrNull()?.scheme?.displayLabel ?: "",
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    node: FileNode,
    isSelected: Boolean,
    compact: Boolean,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRangeSelect: () -> Unit,
    onAction: (String) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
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
                    horizontal = if (compact) 5.dp else 10.dp,
                    vertical = if (compact) 4.5.dp else 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnailOrIcon(node = node, isSelected = isSelected, compact = compact)
            Spacer(modifier = Modifier.width(if (compact) 6.dp else 10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (node.symlinkTarget != null) "${node.name} → ${node.symlinkTarget}" else node.name,
                    fontSize = if (compact) 11.5.sp else 13.5.sp,
                    fontWeight = if (node.isDirectory) FontWeight.Medium else FontWeight.Normal,
                    color = if (node.isHidden) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!node.isDirectory) {
                        Text(
                            text = ExplorerLogic.formatSize(node.size),
                            fontSize = if (compact) 9.sp else 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!compact && node.lastModified > 0L) {
                        Text(
                            text = dateFormat.format(Date(node.lastModified)),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (node.permissionsDisplay != null && (node.scheme == FileScheme.ROOT || !compact)) {
                        Text(
                            text = node.permissionsDisplay,
                            fontSize = if (compact) 8.5.sp else 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text("Select / Toggle") }, onClick = { showMenu = false; onAction("toggle") })
            DropdownMenuItem(text = { Text("Range select here") }, onClick = { showMenu = false; onRangeSelect() })
            if (!node.isDirectory) {
                DropdownMenuItem(text = { Text("Open in Text Editor") }, onClick = { showMenu = false; onAction("text") })
                DropdownMenuItem(text = { Text("Open in Hex Editor") }, onClick = { showMenu = false; onAction("hex") })
                DropdownMenuItem(text = { Text("Open With...") }, onClick = { showMenu = false; onAction("open_with") })
            }
            if (node.scheme == FileScheme.ARCHIVE) {
                DropdownMenuItem(text = { Text("Extract to other pane") }, onClick = { showMenu = false; onAction("extract_other") })
            } else if (!node.isDirectory && MimeTypeResolver.isBrowseableArchive(node.name)) {
                DropdownMenuItem(text = { Text("Extract all to current pane") }, onClick = { showMenu = false; onAction("extract_here") })
                DropdownMenuItem(text = { Text("Extract all to other pane") }, onClick = { showMenu = false; onAction("extract_all_other") })
            }
            if (!node.isReadOnly && node.scheme != FileScheme.ARCHIVE) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { showMenu = false; onAction("rename") })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { showMenu = false; onAction("delete") })
            }
            if (node.scheme == FileScheme.ROOT || node.scheme == FileScheme.LOCAL || node.scheme == FileScheme.SFTP) {
                DropdownMenuItem(text = { Text("Permissions (chmod)") }, onClick = { showMenu = false; onAction("chmod") })
            }
            DropdownMenuItem(text = { Text("Properties") }, onClick = { showMenu = false; onAction("properties") })
        }
    }
}

@Composable
private fun FileThumbnailOrIcon(node: FileNode, isSelected: Boolean, compact: Boolean) {
    val iconSize = if (compact) 22.dp else 30.dp
    if (isSelected) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = "Selected",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(iconSize)
        )
        return
    }
    if (node.scheme == FileScheme.LOCAL && MimeTypeResolver.isImage(node)) {
        AsyncImage(
            model = File(node.path),
            contentDescription = node.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(iconSize)
                .clip(RoundedCornerShape(4.dp))
        )
        return
    }
    val (icon, tint) = when {
        node.isDirectory -> Icons.Filled.Folder to Color(0xFFFBBF24)
        node.extension == "apk" -> Icons.Filled.Android to Color(0xFF4ADE80)
        MimeTypeResolver.isBrowseableArchive(node.name) -> Icons.Filled.FolderZip to Color(0xFFC084FC)
        node.mimeType.startsWith("image/") -> Icons.Filled.Image to Color(0xFF38BDF8)
        node.mimeType.startsWith("audio/") -> Icons.Filled.AudioFile to Color(0xFFFB7185)
        node.mimeType.startsWith("video/") -> Icons.Filled.VideoFile to Color(0xFFF97316)
        node.extension in setOf("kt", "java", "py", "js", "ts", "json", "xml", "yaml", "yml", "sh", "html", "css") ->
            Icons.Filled.Code to Color(0xFF2DD4BF)
        MimeTypeResolver.isLikelyText(node) -> Icons.Filled.Description to Color(0xFF93C5FD)
        else -> Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(iconSize)
    )
}
