package dev.arcpane.files.ui.explorer

import android.os.StatFs
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.arcpane.files.data.SortField
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.ui.theme.ArcStorageGradientDark
import dev.arcpane.files.ui.theme.ArcStorageGradientLight
import dev.arcpane.files.ui.theme.LocalArcPaneUiScale
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.VfsRecursiveSearch
import dev.arcpane.files.vfs.VfsUri
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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
    onScrollPositionChanged: (uri: String, index: Int, offset: Int) -> Unit,
    onContextMenuAction: (FileNode, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalArcStrings.current
    val uiScale = LocalArcPaneUiScale.current
    val fontScale = uiScale.fontScale
    val iconScale = uiScale.iconScale
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val headerBtnSize = ((if (showCompactDensity) 22f else 32f) * iconScale).coerceIn(20f, 38f).dp
    val headerIconSize = ((if (showCompactDensity) 13f else 18f) * iconScale).coerceIn(11f, 24f).dp
    val currentIsActive by rememberUpdatedState(isActive)
    val currentOnActivate by rememberUpdatedState(onActivate)
    val currentOnScrollChanged by rememberUpdatedState(onScrollPositionChanged)
    val borderColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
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

    val isSearchActive = pane.searchQuery.isNotBlank()
    val isCurrentDirLoaded = isSearchActive || pane.entriesLoadedForUri == pane.currentUri

    val showInlineStorage = !showCompactDensity &&
        (parsed.scheme == FileScheme.LOCAL || parsed.scheme == FileScheme.ROOT)
    val storageStats = remember(parsed.path, showInlineStorage) {
        if (!showInlineStorage) null
        else {
            val target = parsed.path.takeIf { File(it).exists() } ?: ExplorerUiState.defaultStoragePath()
            runCatching {
                val sf = StatFs(target)
                val total = sf.totalBytes
                val avail = sf.availableBytes
                val used = (total - avail).coerceAtLeast(0L)
                val fraction = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                Triple(used, total, fraction)
            }.getOrNull()
        }
    }

    val paneShape = if (showCompactDensity) RoundedCornerShape(12.dp) else RoundedCornerShape(0.dp)
    val baseModifier = modifier
        .fillMaxHeight()
        .let { m ->
            if (showCompactDensity) {
                m
                    .border(
                        width = if (isActive) 1.2.dp else 0.8.dp,
                        color = borderColor,
                        shape = paneShape
                    )
                    .clip(paneShape)
            } else {
                m
            }
        }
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

    Surface(
        shape = paneShape,
        color = if (showCompactDensity) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background,
        modifier = baseModifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Active top highlight strip only in dual-pane mode
            if (showCompactDensity) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(accentBarColor)
                )
            }

            // Path & Breadcrumb Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        when {
                            showCompactDensity && isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    )
                    .padding(
                        horizontal = if (showCompactDensity) 5.dp else 12.dp,
                        vertical = if (showCompactDensity) 3.dp else 7.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (showCompactDensity) 2.dp else 6.dp)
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
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.9.dp, badgeColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = parsed.scheme.displayLabel.uppercase(),
                        fontSize = ((if (showCompactDensity) 7.5f else 9.5f) * fontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = badgeColor,
                        modifier = Modifier.padding(
                            horizontal = if (showCompactDensity) 5.dp else 9.dp,
                            vertical = if (showCompactDensity) 1.5.dp else 3.dp
                        )
                    )
                }

                if (canGoUp) {
                    IconButton(onClick = { onActivate(); onUpClick() }, modifier = Modifier.size(headerBtnSize)) {
                        Icon(
                            Icons.Filled.ArrowUpward,
                            contentDescription = strings.up,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(headerIconSize)
                        )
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
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onActivate(); onBreadcrumbClick(seg.uri) }
                                .padding(
                                    horizontal = if (showCompactDensity) 3.dp else 4.dp,
                                    vertical = 2.dp
                                )
                        ) {
                            Text(
                                text = seg.label,
                                fontSize = ((if (showCompactDensity) 10f else 12.5f) * fontScale).sp,
                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isLast) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        if (!isLast) {
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(if (showCompactDensity) 11.dp else 14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(headerBtnSize)) {
                        Icon(
                            Icons.Filled.Sort,
                            contentDescription = strings.sort,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(headerIconSize)
                        )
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
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = strings.refresh,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(headerIconSize)
                    )
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

            // Inline Storage Progress Bar (single-pane local / root view)
            if (storageStats != null) {
                val (used, total, fraction) = storageStats
                val pctInt = (fraction * 100f).roundToInt()
                val gradientColors = if (isDark) ArcStorageGradientDark else ArcStorageGradientLight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = strings.storageBarLabel(
                            ExplorerLogic.formatSize(used),
                            ExplorerLogic.formatSize(total),
                            pctInt
                        ),
                        fontSize = (10.5f * fontScale).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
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
                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }

            // File list with per-URI scroll position preservation
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !isCurrentDirLoaded && pane.isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                    isSearchActive && pane.isSearching && visibleEntries.isEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = strings.searchingSubdirs,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    isSearchActive && !pane.isSearching && visibleEntries.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.searchNoResults,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    !isSearchActive && pane.error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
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
                    !isSearchActive && visibleEntries.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.emptyFolder,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        val datePattern = if (showCompactDensity) "yy-MM-dd HH:mm" else "yyyy-MM-dd HH:mm"
                        val dateFormat = remember(datePattern) { SimpleDateFormat(datePattern, Locale.US) }
                        key(pane.id, pane.currentUri, isSearchActive) {
                            val saved = if (isSearchActive) {
                                ScrollPosition()
                            } else {
                                pane.scrollPositions[pane.currentUri] ?: ScrollPosition()
                            }
                            val initIndex = if (visibleEntries.isEmpty()) 0 else saved.index.coerceIn(0, visibleEntries.lastIndex)
                            val initOffset = if (visibleEntries.isEmpty()) 0 else saved.offset.coerceAtLeast(0)
                            val listState = rememberLazyListState(
                                initialFirstVisibleItemIndex = initIndex,
                                initialFirstVisibleItemScrollOffset = initOffset
                            )
                            LaunchedEffect(listState, pane.id, pane.currentUri, isSearchActive) {
                                if (!isSearchActive) {
                                    snapshotFlow {
                                        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                                    }
                                        .distinctUntilChanged()
                                        .collect { (idx, off) ->
                                            if (pane.entriesLoadedForUri == pane.currentUri && visibleEntries.isNotEmpty()) {
                                                currentOnScrollChanged(pane.currentUri, idx, off)
                                            }
                                        }
                                }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = visibleEntries,
                                    key = { it.uri }
                                ) { node ->
                                    val isSelected = node.uri in pane.selectedUris
                                    val relSubdir = if (isSearchActive) {
                                        VfsRecursiveSearch.relativeParentPath(pane.currentUri, node.uri)
                                    } else {
                                        null
                                    }
                                    FileRow(
                                        node = node,
                                        isSelected = isSelected,
                                        compact = showCompactDensity,
                                        fontScale = fontScale,
                                        iconSizeDp = uiScale.iconSizeDp,
                                        dateFormat = dateFormat,
                                        relativeSubdir = relSubdir,
                                        onClick = { onEntryClick(node) },
                                        onLongClick = { onEntryLongClick(node) },
                                        onRangeSelect = { onRangeSelectTo(node) },
                                        onAction = { action -> onContextMenuAction(node, action) }
                                    )
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(
                                            alpha = if (showCompactDensity) 0.28f else 0.50f
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pane Footer Bar
            val dirCount = visibleEntries.count { it.isDirectory }
            val fileCount = visibleEntries.size - dirCount
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(
                        horizontal = if (showCompactDensity) 7.dp else 14.dp,
                        vertical = if (showCompactDensity) 2.5.dp else 5.dp
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pane.isSelectionMode) {
                        strings.selectedCountLabel(pane.selectedUris.size)
                    } else {
                        strings.dirFileCount(dirCount, fileCount)
                    },
                    fontSize = ((if (showCompactDensity) 8.5f else 10.5f) * fontScale).sp,
                    fontWeight = if (pane.isSelectionMode) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (pane.isSelectionMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${strings.sortLabel(pane.sortField)} ${if (pane.sortAscending) "↑" else "↓"}",
                    fontSize = ((if (showCompactDensity) 8.5f else 10.5f) * fontScale).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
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
    relativeSubdir: String? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRangeSelect: () -> Unit,
    onAction: (String) -> Unit
) {
    val strings = LocalArcStrings.current
    val density = LocalDensity.current
    var showMenu by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(Offset.Zero) }
    var rowHeightPx by remember { mutableIntStateOf(0) }

    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }

    val menuOffset = remember(pressOffset, rowHeightPx, density) {
        with(density) {
            DpOffset(
                x = pressOffset.x.toDp(),
                y = (pressOffset.y - rowHeightPx.toFloat()).toDp()
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { rowHeightPx = it.height }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (down != null) {
                            pressOffset = down.position
                        }
                    }
                }
            }
    ) {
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
                    start = if (compact) 5.dp else 14.dp,
                    end = if (compact) 2.dp else 6.dp,
                    top = if (compact) 4.dp else 10.dp,
                    bottom = if (compact) 4.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnailOrIcon(node = node, isSelected = isSelected, compact = compact, iconSizeDp = iconSizeDp)
            Spacer(modifier = Modifier.width(if (compact) 6.dp else 12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp)
            ) {
                Text(
                    text = if (node.symlinkTarget != null) "${node.name} → ${node.symlinkTarget}" else node.name,
                    fontSize = ((if (compact) 11f else 14f) * fontScale).sp,
                    fontWeight = if (node.isDirectory) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (node.isHidden) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!relativeSubdir.isNullOrBlank()) {
                    Text(
                        text = relativeSubdir,
                        fontSize = ((if (compact) 8f else 9.8f) * fontScale).sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (compact) {
                        if (!node.isDirectory) {
                            Text(
                                text = ExplorerLogic.formatSize(node.size),
                                fontSize = (8.5f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (node.permissionsDisplay != null && node.scheme == FileScheme.ROOT) {
                            PermissionPill(
                                text = node.permissionsDisplay,
                                compact = true,
                                highlight = true,
                                fontScale = fontScale
                            )
                        }
                    } else {
                        var hasMetaBefore = false
                        if (node.lastModified > 0L) {
                            Text(
                                text = dateFormat.format(Date(node.lastModified)),
                                fontSize = (10.5f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            hasMetaBefore = true
                        }
                        if (node.isDirectory && node.childCount != null) {
                            if (hasMetaBefore) MetaDot(fontScale)
                            Text(
                                text = strings.itemCount(node.childCount),
                                fontSize = (10.5f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            hasMetaBefore = true
                        } else if (!node.isDirectory) {
                            if (hasMetaBefore) MetaDot(fontScale)
                            Text(
                                text = ExplorerLogic.formatSize(node.size),
                                fontSize = (10.5f * fontScale).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            hasMetaBefore = true
                        }
                        if (node.permissionsDisplay != null) {
                            if (hasMetaBefore) MetaDot(fontScale)
                            PermissionPill(
                                text = node.permissionsDisplay,
                                compact = false,
                                highlight = node.scheme == FileScheme.ROOT,
                                fontScale = fontScale
                            )
                        }
                    }
                }
            }
            val rowIconScale = (iconSizeDp / 24f).coerceIn(0.65f, 1.75f)
            IconButton(
                onClick = { onLongClick(); showMenu = true },
                modifier = Modifier.size((if (compact) 20f else 32f).dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = strings.actions,
                    modifier = Modifier.size(((if (compact) 13f else 18f) * rowIconScale).coerceIn(11f, 24f).dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            offset = menuOffset
        ) {
            DropdownMenuItem(text = { Text(strings.ctxSelectToggle) }, onClick = { showMenu = false; onAction("toggle") })
            DropdownMenuItem(text = { Text(strings.ctxRangeSelect) }, onClick = { showMenu = false; onRangeSelect() })
            if (node.isDirectory && (node.scheme == FileScheme.LOCAL || node.scheme == FileScheme.ROOT)) {
                DropdownMenuItem(text = { Text(strings.ctxOpenTerminalHere) }, onClick = { showMenu = false; onAction("terminal") })
            }
            if (!node.isDirectory && MimeTypeResolver.mediaKind(node) != null) {
                DropdownMenuItem(text = { Text(strings.ctxOpenMediaPlayer) }, onClick = { showMenu = false; onAction("media") })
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
private fun MetaDot(fontScale: Float) {
    Text(
        text = "·",
        fontSize = (10.5f * fontScale).sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    )
}

@Composable
private fun PermissionPill(
    text: String,
    compact: Boolean,
    highlight: Boolean,
    fontScale: Float
) {
    val borderColor = if (highlight) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    }
    val bgColor = if (highlight) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)
    }
    val textColor = if (highlight) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.8.dp, borderColor)
    ) {
        Text(
            text = text,
            fontSize = ((if (compact) 7.5f else 9.2f) * fontScale).sp,
            fontFamily = FontFamily.Monospace,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (compact) 4.dp else 7.dp,
                vertical = if (compact) 0.5.dp else 1.5.dp
            )
        )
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
    val boxSize = (if (compact) iconSizeDp else iconSizeDp + 10f).dp
    val iconSize = (boxSize.value * (if (compact) 0.62f else 0.58f)).dp
    val corner = (boxSize.value * 0.28f).dp
    if (isSelected) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(boxSize)
                .clip(RoundedCornerShape(corner))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(corner))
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
    val canThumbDirectly = (node.scheme == FileScheme.LOCAL ||
        (node.scheme == FileScheme.ROOT && runCatching { File(node.path).canRead() }.getOrDefault(false))) &&
        MimeTypeResolver.isImage(node) && node.extension != "svg"
    if (canThumbDirectly) {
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
