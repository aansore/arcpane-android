package dev.arcpane.files.ui.explorer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.data.DefaultOpenRulesLogic
import dev.arcpane.files.ui.components.TransferProgressSheet
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.ui.theme.LocalArcPaneUiScale
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.MediaKind
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.root.RootStatus
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun ExplorerScreen(
    importedKeyPem: String?,
    openEditorTabsCount: Int,
    onClearImportedKey: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    onPickKeyFile: () -> Unit,
    onOpenTextEditor: (uri: String, readOnly: Boolean) -> Unit,
    onOpenEditorTabs: () -> Unit,
    onOpenHexEditor: (uri: String, readOnly: Boolean) -> Unit,
    onOpenMedia: (kind: MediaKind, playlist: List<FileNode>, startIndex: Int) -> Unit,
    onOpenTerminal: (initialDir: String, startAsRoot: Boolean, openNewTab: Boolean) -> Unit,
    viewModel: ExplorerViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalArcStrings.current
    val uiScale = LocalArcPaneUiScale.current
    val iconScale = uiScale.iconScale
    val topBarHeight = (48f + (iconScale - 1f).coerceAtLeast(0f) * 8f).dp
    val topBarBtnSize = (36f * iconScale).coerceIn(32f, 44f).dp
    val topBarIconSize = (20f * iconScale).coerceIn(16f, 26f).dp
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCreateFileMode by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileNode?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var showKnownHostsDialog by remember { mutableStateOf(false) }
    var showDefaultHandlersDialog by remember { mutableStateOf(false) }
    var editingConnection by remember { mutableStateOf<RemoteConnection?>(null) }

    val activePane = state.activePaneState
    val isDualPane = state.preferences.isDualPane
    val activeTaskCount = state.transferTasks.count { it.isActive }
    val rootActive = state.preferences.rootEnabled && state.rootStatus == RootStatus.AVAILABLE

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    BackHandler(
        enabled = drawerState.isOpen ||
            showSearch ||
            activePane.searchQuery.isNotEmpty() ||
            activePane.isSelectionMode ||
            activePane.backStack.isNotEmpty() ||
            VfsUri.parent(activePane.currentUri) != null
    ) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showSearch || activePane.searchQuery.isNotEmpty() -> {
                viewModel.updateSearch(state.activePane, "")
                showSearch = false
            }
            else -> viewModel.navigateBack(state.activePane)
        }
    }

    // Root Box places SnackbarHost ABOVE ModalNavigationDrawer so drawer scrim never hides notifications.
    Box(modifier = Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ExplorerDrawerContent(
                    preferences = state.preferences,
                    rootStatus = state.rootStatus,
                    connections = state.connections,
                    knownHostsCount = state.knownHosts.size,
                    defaultOpenRulesCount = state.preferences.defaultOpenRules.size,
                    onNavigate = { viewModel.navigateTo(state.activePane, it) },
                    onOpenTerminal = { startRoot ->
                        onOpenTerminal(viewModel.activeLocalDirForTerminal(), startRoot, false)
                    },
                    onToggleRoot = { viewModel.toggleRootMode() },
                    onToggleHidden = { viewModel.toggleShowHidden() },
                    onLanguageSelect = { viewModel.setLanguage(it) },
                    onThemeSelect = { viewModel.setThemeMode(it) },
                    onDynamicColorToggle = { viewModel.setDynamicColor(it) },
                    onUiFontScaleChange = { viewModel.setUiFontScale(it) },
                    onUiIconSizeChange = { viewModel.setUiIconSizeDp(it) },
                    onAddBookmark = { viewModel.addBookmarkForActivePane() },
                    onRemoveBookmark = { viewModel.removeBookmark(it) },
                    onAddConnection = {
                        editingConnection = null
                        viewModel.clearTestResult()
                        viewModel.clearDiscoveredShares()
                        onClearImportedKey()
                        showRemoteDialog = true
                    },
                    onEditConnection = {
                        editingConnection = it
                        viewModel.clearTestResult()
                        viewModel.clearDiscoveredShares()
                        onClearImportedKey()
                        showRemoteDialog = true
                    },
                    onDeleteConnection = { viewModel.deleteRemoteConnection(it) },
                    onConnectRemote = { viewModel.mountRemoteInActivePane(it) },
                    onOpenKnownHosts = { showKnownHostsDialog = true },
                    onOpenDefaultHandlers = { showDefaultHandlersDialog = true },
                    onClearCache = { viewModel.clearExternalCache() },
                    onCloseDrawer = { scope.launch { drawerState.close() } }
                )
            }
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .height(topBarHeight)
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.size(topBarBtnSize)
                                ) {
                                    Icon(
                                        Icons.Filled.Menu,
                                        contentDescription = strings.menu,
                                        modifier = Modifier.size((21f * iconScale).coerceIn(17f, 26f).dp)
                                    )
                                }
                                Text(
                                    text = "ArcPane",
                                    fontSize = (17f * uiScale.fontScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp)
                                )
                                if (openEditorTabsCount > 0) {
                                    IconButton(
                                        onClick = onOpenEditorTabs,
                                        modifier = Modifier.size(topBarBtnSize)
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                ) {
                                                    Text("$openEditorTabsCount", fontSize = 8.sp)
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Filled.EditNote, contentDescription = strings.openEditorTabs, modifier = Modifier.size(topBarIconSize))
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onOpenTerminal(viewModel.activeLocalDirForTerminal(), rootActive, false)
                                    },
                                    modifier = Modifier.size(topBarBtnSize)
                                ) {
                                    Icon(Icons.Filled.Terminal, contentDescription = strings.terminal, modifier = Modifier.size(topBarIconSize))
                                }
                                IconButton(
                                    onClick = {
                                        if (showSearch) {
                                            viewModel.updateSearch(state.activePane, "")
                                        }
                                        showSearch = !showSearch
                                    },
                                    modifier = Modifier.size(topBarBtnSize)
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = strings.search,
                                        tint = if (showSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(topBarIconSize)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleDualPane() },
                                    modifier = Modifier.size(topBarBtnSize)
                                ) {
                                    Icon(
                                        imageVector = if (isDualPane) Icons.Filled.ViewStream else Icons.Filled.ViewColumn,
                                        contentDescription = strings.toggleDualSinglePane,
                                        modifier = Modifier.size(topBarIconSize)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleTransferSheet(true) },
                                    modifier = Modifier.size(topBarBtnSize)
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (activeTaskCount > 0) {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                ) {
                                                    Text("$activeTaskCount", fontSize = 8.sp)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.SyncAlt, contentDescription = strings.transfers, modifier = Modifier.size(topBarIconSize))
                                    }
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        }
                    }
                },
                bottomBar = {
                    AnimatedContent(
                        targetState = activePane.isSelectionMode,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "bottomBarMode"
                    ) { selectionMode ->
                        if (selectionMode) {
                            SelectionActionBar(
                                selectedCount = activePane.selectedUris.size,
                                fontScale = uiScale.fontScale,
                                onSelectAll = { viewModel.selectAll(state.activePane) },
                                onInvert = { viewModel.invertSelection(state.activePane) },
                                onCompress = { showCompressDialog = true },
                                onCopyOther = { viewModel.copySelectedToOtherPane() },
                                onMoveOther = { viewModel.moveSelectedToOtherPane() },
                                onDelete = { showDeleteConfirm = true },
                                onClear = { viewModel.clearSelection(state.activePane) }
                            )
                        } else {
                            MtQuickActionBar(
                                isDualPane = isDualPane,
                                fontScale = uiScale.fontScale,
                                onCopyOther = { viewModel.copySelectedToOtherPane() },
                                onMoveOther = { viewModel.moveSelectedToOtherPane() },
                                onSync = { viewModel.syncOtherPaneToActive() },
                                onSwap = { viewModel.swapPanes() },
                                onNewFolder = { showCreateFileMode = false; showCreateDialog = true },
                                onNewFile = { showCreateFileMode = true; showCreateDialog = true },
                                onSelectAll = { viewModel.selectAll(state.activePane) }
                            )
                        }
                    }
                }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    if (state.showStoragePermissionBanner) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    strings.storagePermissionBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRequestStoragePermission) {
                                    Text(strings.grant, fontSize = (11f * uiScale.fontScale).sp)
                                }
                            }
                        }
                    }

                    // Beautified Midnight Steel Capsule Recursive Search Bar
                    AnimatedVisibility(visible = showSearch) {
                        val borderTint = if (searchFocused || activePane.searchQuery.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, borderTint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (activePane.searchQuery.isEmpty()) {
                                        Text(
                                            text = strings.filterPlaceholder,
                                            fontSize = (12.5f * uiScale.fontScale).sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            maxLines = 1
                                        )
                                    }
                                    BasicTextField(
                                        value = activePane.searchQuery,
                                        onValueChange = { viewModel.updateSearch(state.activePane, it) },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = (12.5f * uiScale.fontScale).sp
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { searchFocused = it.isFocused }
                                    )
                                }
                                if (activePane.searchQuery.isNotBlank()) {
                                    if (activePane.isSearching) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 1.8.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = strings.searchResultCount(activePane.searchResults.size, activePane.searchTruncated),
                                            fontSize = (9.5f * uiScale.fontScale).sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.updateSearch(state.activePane, "") },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = strings.clearSearch,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                                Text(
                                    text = strings.cancel,
                                    fontSize = (11.5f * uiScale.fontScale).sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            viewModel.updateSearch(state.activePane, "")
                                            showSearch = false
                                        }
                                        .padding(horizontal = 5.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    val leftVisible = remember(
                        state.leftPane.entries,
                        state.leftPane.searchQuery,
                        state.leftPane.searchResults,
                        state.leftPane.sortField,
                        state.leftPane.sortAscending,
                        state.preferences.showHiddenFiles
                    ) {
                        if (state.leftPane.searchQuery.isNotBlank()) {
                            ExplorerLogic.filterAndSort(
                                state.leftPane.searchResults,
                                showHidden = true,
                                query = "",
                                sortField = state.leftPane.sortField,
                                ascending = state.leftPane.sortAscending
                            )
                        } else {
                            ExplorerLogic.filterAndSort(
                                state.leftPane.entries,
                                state.preferences.showHiddenFiles,
                                query = "",
                                sortField = state.leftPane.sortField,
                                ascending = state.leftPane.sortAscending
                            )
                        }
                    }
                    val rightVisible = remember(
                        state.rightPane.entries,
                        state.rightPane.searchQuery,
                        state.rightPane.searchResults,
                        state.rightPane.sortField,
                        state.rightPane.sortAscending,
                        state.preferences.showHiddenFiles
                    ) {
                        if (state.rightPane.searchQuery.isNotBlank()) {
                            ExplorerLogic.filterAndSort(
                                state.rightPane.searchResults,
                                showHidden = true,
                                query = "",
                                sortField = state.rightPane.sortField,
                                ascending = state.rightPane.sortAscending
                            )
                        } else {
                            ExplorerLogic.filterAndSort(
                                state.rightPane.entries,
                                state.preferences.showHiddenFiles,
                                query = "",
                                sortField = state.rightPane.sortField,
                                ascending = state.rightPane.sortAscending
                            )
                        }
                    }

                    val handleContextAction: (PaneId, FileNode, String) -> Unit = { paneId, node, action ->
                        viewModel.setActivePane(paneId)
                        when (action) {
                            "toggle" -> viewModel.toggleSelection(paneId, node.uri)
                            "media" -> viewModel.openNodeInBuiltInMedia(paneId, node, onOpenMedia)
                            "text" -> onOpenTextEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
                            "hex" -> onOpenHexEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
                            "open_with" -> viewModel.showOpenWith(node)
                            "terminal" -> onOpenTerminal(
                                node.path,
                                node.scheme == FileScheme.ROOT || rootActive,
                                true
                            )
                            "extract_other" -> {
                                val parsed = VfsUri.parse(node.uri)
                                val container = parsed.archiveContainerUri
                                if (container != null) {
                                    viewModel.extractArchive(
                                        archiveContainerUri = container,
                                        destDirUri = state.otherPaneState.currentUri,
                                        selectedInnerPaths = listOf(parsed.path)
                                    )
                                }
                            }
                            "extract_here" -> viewModel.extractArchive(node.uri, state.activePaneState.currentUri)
                            "extract_all_other" -> viewModel.extractArchive(node.uri, state.otherPaneState.currentUri)
                            "rename" -> renameTarget = node
                            "delete" -> {
                                viewModel.clearSelection(paneId)
                                viewModel.toggleSelection(paneId, node.uri)
                                showDeleteConfirm = true
                            }
                            "chmod" -> viewModel.showChmod(node)
                            "properties" -> viewModel.showProperties(node)
                        }
                    }

                    if (isDualPane) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilePane(
                                pane = state.leftPane,
                                visibleEntries = leftVisible,
                                isActive = state.activePane == PaneId.LEFT,
                                showCompactDensity = true,
                                onActivate = { viewModel.setActivePane(PaneId.LEFT) },
                                onBreadcrumbClick = { viewModel.navigateTo(PaneId.LEFT, it) },
                                onUpClick = { viewModel.navigateUp(PaneId.LEFT) },
                                onEntryClick = { viewModel.onEntryClick(PaneId.LEFT, it, onOpenTextEditor, onOpenHexEditor, onOpenMedia) },
                                onEntryLongClick = { viewModel.setActivePane(PaneId.LEFT) },
                                onRefresh = { viewModel.refreshPane(PaneId.LEFT) },
                                onSortChange = { f, asc -> viewModel.setSort(PaneId.LEFT, f, asc) },
                                onRangeSelectTo = { viewModel.rangeSelectTo(PaneId.LEFT, it.uri) },
                                onScrollPositionChanged = { uri, idx, off -> viewModel.saveScrollPosition(PaneId.LEFT, uri, idx, off) },
                                onContextMenuAction = { node, action -> handleContextAction(PaneId.LEFT, node, action) },
                                modifier = Modifier.weight(1f)
                            )
                            FilePane(
                                pane = state.rightPane,
                                visibleEntries = rightVisible,
                                isActive = state.activePane == PaneId.RIGHT,
                                showCompactDensity = true,
                                onActivate = { viewModel.setActivePane(PaneId.RIGHT) },
                                onBreadcrumbClick = { viewModel.navigateTo(PaneId.RIGHT, it) },
                                onUpClick = { viewModel.navigateUp(PaneId.RIGHT) },
                                onEntryClick = { viewModel.onEntryClick(PaneId.RIGHT, it, onOpenTextEditor, onOpenHexEditor, onOpenMedia) },
                                onEntryLongClick = { viewModel.setActivePane(PaneId.RIGHT) },
                                onRefresh = { viewModel.refreshPane(PaneId.RIGHT) },
                                onSortChange = { f, asc -> viewModel.setSort(PaneId.RIGHT, f, asc) },
                                onRangeSelectTo = { viewModel.rangeSelectTo(PaneId.RIGHT, it.uri) },
                                onScrollPositionChanged = { uri, idx, off -> viewModel.saveScrollPosition(PaneId.RIGHT, uri, idx, off) },
                                onContextMenuAction = { node, action -> handleContextAction(PaneId.RIGHT, node, action) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        val pane = state.activePaneState
                        val visible = if (pane.id == PaneId.LEFT) leftVisible else rightVisible
                        FilePane(
                            pane = pane,
                            visibleEntries = visible,
                            isActive = true,
                            showCompactDensity = false,
                            onActivate = {},
                            onBreadcrumbClick = { viewModel.navigateTo(pane.id, it) },
                            onUpClick = { viewModel.navigateUp(pane.id) },
                            onEntryClick = { viewModel.onEntryClick(pane.id, it, onOpenTextEditor, onOpenHexEditor, onOpenMedia) },
                            onEntryLongClick = {},
                            onRefresh = { viewModel.refreshPane(pane.id) },
                            onSortChange = { f, asc -> viewModel.setSort(pane.id, f, asc) },
                            onRangeSelectTo = { viewModel.rangeSelectTo(pane.id, it.uri) },
                            onScrollPositionChanged = { uri, idx, off -> viewModel.saveScrollPosition(pane.id, uri, idx, off) },
                            onContextMenuAction = { node, action -> handleContextAction(pane.id, node, action) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Overlay SnackbarHost outside ModalNavigationDrawer so messages always appear above open drawer.
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 64.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary
            )
        }
    }

    // Dialogs & Sheets
    if (showCreateDialog) {
        TextInputDialog(
            title = if (showCreateFileMode) strings.newFile else strings.newFolder,
            label = if (showCreateFileMode) strings.fileName else strings.folderName,
            confirmLabel = strings.create,
            onConfirm = { name ->
                if (showCreateFileMode) viewModel.createFile(state.activePane, name)
                else viewModel.createFolder(state.activePane, name)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    renameTarget?.let { node ->
        TextInputDialog(
            title = strings.renameTitle(node.name),
            initialValue = node.name,
            confirmLabel = strings.rename,
            onConfirm = { newName ->
                viewModel.renameNode(state.activePane, node, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = strings.deleteSelectedTitle,
            message = strings.deleteSelectedMessage(activePane.selectedUris.size),
            confirmLabel = strings.delete,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteSelected(state.activePane)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (showCompressDialog) {
        val defaultZip = VfsUri.name(activePane.currentUri).ifBlank { "archive" } + ".zip"
        CompressZipDialog(
            defaultName = defaultZip,
            onConfirm = { zipName, preset, pass ->
                showCompressDialog = false
                viewModel.compressSelectedToZip(zipName, preset, pass)
            },
            onDismiss = { showCompressDialog = false }
        )
    }

    state.conflictPrompt?.let { prompt ->
        ConflictDialog(
            request = prompt.request,
            onDecision = { viewModel.resolveConflict(it) }
        )
    }

    state.passwordPrompt?.let { prompt ->
        PasswordPromptDialog(
            title = strings.archivePasswordTitle(VfsUri.name(prompt.containerUri)),
            onSubmit = { viewModel.submitArchivePassword(it) },
            onDismiss = { viewModel.dismissArchivePassword() }
        )
    }

    state.propertyNode?.let { node ->
        PropertiesDialog(
            node = node,
            calculatedSize = state.propertyCalculatedSize,
            onDismiss = { viewModel.dismissProperties() }
        )
    }

    state.chmodNode?.let { node ->
        ChmodDialog(
            node = node,
            onApply = { viewModel.applyChmod(node, it) },
            onDismiss = { viewModel.dismissChmod() }
        )
    }

    state.openWithNode?.let { node ->
        OpenWithSheet(
            node = node,
            resolvedApps = state.openWithResolvedApps,
            currentDefault = DefaultOpenRulesLogic.findRule(state.preferences.defaultOpenRules, node.extension),
            onOpenBuiltIn = { targetType, saveAsDefault ->
                viewModel.openWithBuiltInChoice(
                    paneId = state.activePane,
                    node = node,
                    targetType = targetType,
                    saveAsDefault = saveAsDefault,
                    onOpenTextEditor = onOpenTextEditor,
                    onOpenHexEditor = onOpenHexEditor,
                    onOpenMedia = onOpenMedia
                )
            },
            onOpenExternalApp = { app, saveAsDefault ->
                viewModel.openExternalDirect(
                    node = node,
                    targetPackage = app.packageName,
                    targetActivity = app.activityName,
                    appLabel = app.label,
                    saveAsDefault = saveAsDefault,
                    useChooser = false
                )
            },
            onOpenExternalCategory = { cat, saveAsDefault ->
                viewModel.openExternalDirect(
                    node = node,
                    category = cat,
                    saveAsDefault = saveAsDefault,
                    useChooser = true
                )
            },
            onClearDefault = { viewModel.clearDefaultOpenRule(node.extension) },
            onDismiss = { viewModel.dismissOpenWith() }
        )
    }

    if (showDefaultHandlersDialog) {
        DefaultOpenRulesDialog(
            rules = state.preferences.defaultOpenRules,
            onRemove = { viewModel.clearDefaultOpenRule(it) },
            onClearAll = { viewModel.clearAllDefaultOpenRules() },
            onDismiss = { showDefaultHandlersDialog = false }
        )
    }

    if (showRemoteDialog) {
        RemoteConnectionDialog(
            existing = editingConnection,
            importedPrivateKey = importedKeyPem,
            discoveredShares = state.discoveredShares,
            isDiscoveringShares = state.isDiscoveringShares,
            shareDiscoveryError = state.shareDiscoveryError,
            onDiscoverShares = { viewModel.discoverSmbShares(it) },
            onPickKeyFile = onPickKeyFile,
            onTest = { viewModel.testRemoteConnection(it) },
            isTesting = state.isTestingConnection,
            testResult = state.testResult,
            onSave = { conn ->
                viewModel.saveRemoteConnection(conn)
                viewModel.clearDiscoveredShares()
                showRemoteDialog = false
                onClearImportedKey()
            },
            onDismiss = {
                viewModel.clearDiscoveredShares()
                showRemoteDialog = false
                onClearImportedKey()
            }
        )
    }

    if (showKnownHostsDialog) {
        KnownHostsDialog(
            keys = state.knownHosts,
            onRemove = { host, port -> viewModel.removeKnownHost(host, port) },
            onClearAll = { viewModel.clearAllKnownHosts() },
            onDismiss = { showKnownHostsDialog = false }
        )
    }

    if (state.showTransferSheet) {
        TransferProgressSheet(
            tasks = state.transferTasks,
            onCancelTask = { viewModel.cancelTransfer(it) },
            onClearFinished = { viewModel.clearFinishedTransfers() },
            onDismiss = { viewModel.toggleTransferSheet(false) }
        )
    }
}

@Composable
private fun MtQuickActionBar(
    isDualPane: Boolean,
    fontScale: Float,
    onCopyOther: () -> Unit,
    onMoveOther: () -> Unit,
    onSync: () -> Unit,
    onSwap: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onSelectAll: () -> Unit
) {
    val strings = LocalArcStrings.current
    var showNewMenu by remember { mutableStateOf(false) }
    val dockShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.99f)
                    )
                )
            )
            .border(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f), dockShape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickActionButton(Icons.Filled.ContentCopy, strings.actionCopyToOther, fontScale, onCopyOther, enabled = isDualPane)
            QuickActionButton(Icons.AutoMirrored.Filled.DriveFileMove, strings.actionMoveToOther, fontScale, onMoveOther, enabled = isDualPane)
            QuickActionButton(Icons.Filled.Sync, strings.actionSync, fontScale, onSync, enabled = isDualPane)
            QuickActionButton(Icons.Filled.SwapHoriz, strings.actionSwap, fontScale, onSwap, enabled = isDualPane)
            Box {
                QuickActionButton(
                    icon = Icons.Filled.Add,
                    label = strings.actionNew,
                    fontScale = fontScale,
                    onClick = { showNewMenu = true },
                    highlighted = true
                )
                DropdownMenu(
                    expanded = showNewMenu,
                    onDismissRequest = { showNewMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.newFolder) },
                        onClick = { showNewMenu = false; onNewFolder() }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.newFile) },
                        onClick = { showNewMenu = false; onNewFile() }
                    )
                }
            }
            QuickActionButton(Icons.Filled.SelectAll, strings.actionSelect, fontScale, onSelectAll)
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    fontScale: Float,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onCompress: () -> Unit,
    onCopyOther: () -> Unit,
    onMoveOther: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit
) {
    val strings = LocalArcStrings.current
    val dockShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    Surface(
        shape = dockShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 5.dp, bottom = 6.dp, start = 4.dp, end = 4.dp)
        ) {
            Text(
                text = strings.selectedCountLabel(selectedCount),
                fontSize = (9.5f * fontScale).sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 3.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickActionButton(Icons.Filled.SelectAll, strings.actionAll, fontScale, onSelectAll)
                QuickActionButton(Icons.Filled.FlipToFront, strings.actionInvert, fontScale, onInvert)
                QuickActionButton(Icons.Filled.ContentCopy, strings.actionCopyToOther, fontScale, onCopyOther)
                QuickActionButton(Icons.AutoMirrored.Filled.CompareArrows, strings.actionMoveToOther, fontScale, onMoveOther)
                QuickActionButton(Icons.Filled.FolderZip, strings.actionZip, fontScale, onCompress)
                QuickActionButton(Icons.Filled.Delete, strings.actionDel, fontScale, onDelete)
                QuickActionButton(Icons.Filled.Deselect, strings.done, fontScale, onClear)
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    fontScale: Float,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false
) {
    val primary = MaterialTheme.colorScheme.primary
    val tint = when {
        highlighted -> primary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
    }
    val iconScale = LocalArcPaneUiScale.current.iconScale
    val iconDp = (20f * iconScale).coerceIn(15f, 25f).dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        if (highlighted) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(primary.copy(alpha = 0.20f))
                    .border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(iconDp),
                    tint = primary
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(iconDp),
                    tint = tint
                )
            }
        }
        Text(
            text = label,
            fontSize = (9.5f * fontScale).sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = tint
        )
    }
}
