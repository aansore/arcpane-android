package dev.arcpane.files.ui.explorer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.ui.components.TransferProgressSheet
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.remote.RemoteConnection
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
    importedKeyPem: String?,
    onClearImportedKey: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    onPickKeyFile: () -> Unit,
    onOpenTextEditor: (uri: String, readOnly: Boolean) -> Unit,
    onOpenHexEditor: (uri: String, readOnly: Boolean) -> Unit,
    viewModel: ExplorerViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCreateFileMode by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileNode?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var editingConnection by remember { mutableStateOf<RemoteConnection?>(null) }

    val activePane = state.activePaneState
    val isDualPane = state.preferences.isDualPane
    val activeTaskCount = state.transferTasks.count { it.isActive }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    BackHandler(enabled = drawerState.isOpen || activePane.isSelectionMode || activePane.backStack.isNotEmpty() || VfsUri.parent(activePane.currentUri) != null) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            viewModel.navigateBack(state.activePane)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ExplorerDrawerContent(
                preferences = state.preferences,
                rootStatus = state.rootStatus,
                connections = state.connections,
                onNavigate = { viewModel.navigateTo(state.activePane, it) },
                onToggleRoot = { viewModel.toggleRootMode() },
                onToggleHidden = { viewModel.toggleShowHidden() },
                onThemeSelect = { viewModel.setThemeMode(it) },
                onDynamicColorToggle = { viewModel.setDynamicColor(it) },
                onAddBookmark = { viewModel.addBookmarkForActivePane() },
                onRemoveBookmark = { viewModel.removeBookmark(it) },
                onAddConnection = {
                    editingConnection = null
                    viewModel.clearTestResult()
                    onClearImportedKey()
                    showRemoteDialog = true
                },
                onEditConnection = {
                    editingConnection = it
                    viewModel.clearTestResult()
                    onClearImportedKey()
                    showRemoteDialog = true
                },
                onDeleteConnection = { viewModel.deleteRemoteConnection(it) },
                onConnectRemote = { viewModel.mountRemoteInActivePane(it) },
                onClearCache = { viewModel.clearExternalCache() },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ArcPane", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isDualPane) "DUAL" else "SINGLE",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = { viewModel.toggleDualPane() }) {
                            Icon(
                                imageVector = if (isDualPane) Icons.Filled.ViewStream else Icons.Filled.ViewColumn,
                                contentDescription = "Toggle Dual/Single Pane"
                            )
                        }
                        IconButton(onClick = { viewModel.toggleTransferSheet(true) }) {
                            BadgedBox(
                                badge = {
                                    if (activeTaskCount > 0) {
                                        Badge { Text("$activeTaskCount") }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.SyncAlt, contentDescription = "Transfers")
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (activePane.isSelectionMode) {
                    SelectionActionBar(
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
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (state.showStoragePermissionBanner) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "All-files access required to browse local storage",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRequestStoragePermission) {
                                Text("Grant")
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = activePane.searchQuery,
                            onValueChange = { viewModel.updateSearch(state.activePane, it) },
                            placeholder = { Text("Filter active pane...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            viewModel.updateSearch(state.activePane, "")
                            showSearch = false
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close search")
                        }
                    }
                }

                val leftVisible = remember(state.leftPane, state.preferences.showHiddenFiles) {
                    ExplorerLogic.filterAndSort(
                        state.leftPane.entries,
                        state.preferences.showHiddenFiles,
                        state.leftPane.searchQuery,
                        state.leftPane.sortField,
                        state.leftPane.sortAscending
                    )
                }
                val rightVisible = remember(state.rightPane, state.preferences.showHiddenFiles) {
                    ExplorerLogic.filterAndSort(
                        state.rightPane.entries,
                        state.preferences.showHiddenFiles,
                        state.rightPane.searchQuery,
                        state.rightPane.sortField,
                        state.rightPane.sortAscending
                    )
                }

                val handleContextAction: (PaneId, FileNode, String) -> Unit = { paneId, node, action ->
                    viewModel.setActivePane(paneId)
                    when (action) {
                        "toggle" -> viewModel.toggleSelection(paneId, node.uri)
                        "text" -> onOpenTextEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
                        "hex" -> onOpenHexEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
                        "open_with" -> viewModel.openExternal(node, dev.arcpane.files.data.ExternalMimeCategory.AUTO)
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
                            .padding(horizontal = 3.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        FilePane(
                            pane = state.leftPane,
                            visibleEntries = leftVisible,
                            isActive = state.activePane == PaneId.LEFT,
                            showCompactDensity = true,
                            onActivate = { viewModel.setActivePane(PaneId.LEFT) },
                            onBreadcrumbClick = { viewModel.navigateTo(PaneId.LEFT, it) },
                            onEntryClick = { viewModel.onEntryClick(PaneId.LEFT, it, onOpenTextEditor, onOpenHexEditor) },
                            onEntryLongClick = { viewModel.setActivePane(PaneId.LEFT) },
                            onRefresh = { viewModel.refreshPane(PaneId.LEFT) },
                            onSortChange = { f, asc -> viewModel.setSort(PaneId.LEFT, f, asc) },
                            onRangeSelectTo = { viewModel.rangeSelectTo(PaneId.LEFT, it.uri) },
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
                            onEntryClick = { viewModel.onEntryClick(PaneId.RIGHT, it, onOpenTextEditor, onOpenHexEditor) },
                            onEntryLongClick = { viewModel.setActivePane(PaneId.RIGHT) },
                            onRefresh = { viewModel.refreshPane(PaneId.RIGHT) },
                            onSortChange = { f, asc -> viewModel.setSort(PaneId.RIGHT, f, asc) },
                            onRangeSelectTo = { viewModel.rangeSelectTo(PaneId.RIGHT, it.uri) },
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
                        onEntryClick = { viewModel.onEntryClick(pane.id, it, onOpenTextEditor, onOpenHexEditor) },
                        onEntryLongClick = {},
                        onRefresh = { viewModel.refreshPane(pane.id) },
                        onSortChange = { f, asc -> viewModel.setSort(pane.id, f, asc) },
                        onRangeSelectTo = { viewModel.rangeSelectTo(pane.id, it.uri) },
                        onContextMenuAction = { node, action -> handleContextAction(pane.id, node, action) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }

    // Dialogs & Sheets
    if (showCreateDialog) {
        TextInputDialog(
            title = if (showCreateFileMode) "New File" else "New Folder",
            label = if (showCreateFileMode) "Filename" else "Folder name",
            confirmLabel = "Create",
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
            title = "Rename '${node.name}'",
            initialValue = node.name,
            confirmLabel = "Rename",
            onConfirm = { newName ->
                viewModel.renameNode(state.activePane, node, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = "Delete selected",
            message = "Permanently delete ${activePane.selectedUris.size} item(s)?",
            confirmLabel = "Delete",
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
            title = "Password for ${VfsUri.name(prompt.containerUri)}",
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
        OpenWithDialog(
            node = node,
            onOpenTextEditor = {
                viewModel.dismissOpenWith()
                onOpenTextEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
            },
            onOpenHexEditor = {
                viewModel.dismissOpenWith()
                onOpenHexEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
            },
            onOpenExternal = { cat -> viewModel.openExternal(node, cat) },
            onDismiss = { viewModel.dismissOpenWith() }
        )
    }

    if (showRemoteDialog) {
        RemoteConnectionDialog(
            existing = editingConnection,
            importedPrivateKey = importedKeyPem,
            onPickKeyFile = onPickKeyFile,
            onTest = { viewModel.testRemoteConnection(it) },
            isTesting = state.isTestingConnection,
            testResult = state.testResult,
            onSave = { conn ->
                viewModel.saveRemoteConnection(conn)
                showRemoteDialog = false
                onClearImportedKey()
            },
            onDismiss = {
                showRemoteDialog = false
                onClearImportedKey()
            }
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
    onCopyOther: () -> Unit,
    onMoveOther: () -> Unit,
    onSync: () -> Unit,
    onSwap: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onSelectAll: () -> Unit
) {
    var showNewMenu by remember { mutableStateOf(false) }
    Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickActionButton(Icons.Filled.ContentCopy, "Copy→", onCopyOther, enabled = isDualPane)
            QuickActionButton(Icons.AutoMirrored.Filled.DriveFileMove, "Move→", onMoveOther, enabled = isDualPane)
            QuickActionButton(Icons.Filled.Sync, "Sync", onSync, enabled = isDualPane)
            QuickActionButton(Icons.Filled.SwapHoriz, "Swap", onSwap, enabled = isDualPane)
            androidx.compose.foundation.layout.Box {
                QuickActionButton(Icons.Filled.Add, "New", { showNewMenu = true })
                androidx.compose.material3.DropdownMenu(
                    expanded = showNewMenu,
                    onDismissRequest = { showNewMenu = false }
                ) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("New Folder") },
                        onClick = { showNewMenu = false; onNewFolder() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("New File") },
                        onClick = { showNewMenu = false; onNewFile() }
                    )
                }
            }
            QuickActionButton(Icons.Filled.SelectAll, "Select", onSelectAll)
        }
    }
}

@Composable
private fun SelectionActionBar(
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onCompress: () -> Unit,
    onCopyOther: () -> Unit,
    onMoveOther: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickActionButton(Icons.Filled.SelectAll, "All", onSelectAll)
            QuickActionButton(Icons.Filled.FlipToFront, "Invert", onInvert)
            QuickActionButton(Icons.Filled.ContentCopy, "Copy→", onCopyOther)
            QuickActionButton(Icons.AutoMirrored.Filled.CompareArrows, "Move→", onMoveOther)
            QuickActionButton(Icons.Filled.FolderZip, "Zip", onCompress)
            QuickActionButton(Icons.Filled.Delete, "Del", onDelete)
            QuickActionButton(Icons.Filled.Deselect, "Done", onClear)
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(18.dp),
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        )
        Text(
            text = label,
            fontSize = 9.5.sp,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        )
    }
}
