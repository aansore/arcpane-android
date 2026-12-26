package dev.arcpane.files.ui.explorer

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arcpane.files.data.AppLanguage
import dev.arcpane.files.data.AppPreferences
import dev.arcpane.files.data.BookmarkEntry
import dev.arcpane.files.data.ExternalMimeCategory
import dev.arcpane.files.data.ExternalOpenBridge
import dev.arcpane.files.data.KnownHostsRepository
import dev.arcpane.files.data.PreferencesRepository
import dev.arcpane.files.data.RemoteConnectionRepository
import dev.arcpane.files.data.SortField
import dev.arcpane.files.data.ThemeMode
import dev.arcpane.files.ui.i18n.ArcStrings
import dev.arcpane.files.transfer.ConflictDecision
import dev.arcpane.files.transfer.ConflictRequest
import dev.arcpane.files.transfer.TransferEngine
import dev.arcpane.files.transfer.TransferOperation
import dev.arcpane.files.transfer.TransferService
import dev.arcpane.files.transfer.TransferTask
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.FileScheme
import dev.arcpane.files.vfs.MediaKind
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.VfsUri
import dev.arcpane.files.vfs.archive.ArchiveFileSystemProvider
import dev.arcpane.files.vfs.archive.ArchiveOperations
import dev.arcpane.files.vfs.archive.ArchivePasswordRequiredException
import dev.arcpane.files.vfs.archive.ZipCompressionPreset
import dev.arcpane.files.vfs.remote.ConnectionTestResult
import dev.arcpane.files.vfs.remote.InteractiveHostKeyCoordinator
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.remote.RemoteConnectionTester
import dev.arcpane.files.vfs.remote.SmbShareEnumerator
import dev.arcpane.files.vfs.remote.SmbShareInfo
import dev.arcpane.files.vfs.remote.SshHostKey
import dev.arcpane.files.vfs.root.RootPathResolver
import dev.arcpane.files.vfs.root.RootShellManager
import dev.arcpane.files.vfs.root.RootStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ActiveConflictPrompt(
    val request: ConflictRequest,
    val deferred: CompletableDeferred<ConflictDecision>
)

data class PasswordPromptState(
    val containerUri: String,
    val targetDirUri: String?,
    val selectedInnerPaths: List<String>?,
    val purpose: String,
    val paneId: PaneId
)

data class ExplorerUiState(
    val preferences: AppPreferences = AppPreferences(),
    val leftPane: PaneState = PaneState(PaneId.LEFT, VfsUri.local(defaultStoragePath())),
    val rightPane: PaneState = PaneState(PaneId.RIGHT, VfsUri.local(defaultStoragePath())),
    val activePane: PaneId = PaneId.LEFT,
    val rootStatus: RootStatus = RootStatus.UNKNOWN,
    val connections: List<RemoteConnection> = emptyList(),
    val knownHosts: List<SshHostKey> = emptyList(),
    val transferTasks: List<TransferTask> = emptyList(),
    val showTransferSheet: Boolean = false,
    val conflictPrompt: ActiveConflictPrompt? = null,
    val passwordPrompt: PasswordPromptState? = null,
    val propertyNode: FileNode? = null,
    val propertyCalculatedSize: Long? = null,
    val chmodNode: FileNode? = null,
    val openWithNode: FileNode? = null,
    val showStoragePermissionBanner: Boolean = false,
    val testResult: ConnectionTestResult? = null,
    val isTestingConnection: Boolean = false,
    val discoveredShares: List<SmbShareInfo> = emptyList(),
    val isDiscoveringShares: Boolean = false,
    val shareDiscoveryError: String? = null,
    val message: String? = null
) {
    val activePaneState: PaneState
        get() = if (activePane == PaneId.LEFT) leftPane else rightPane

    val otherPaneState: PaneState
        get() = if (activePane == PaneId.LEFT) rightPane else leftPane

    companion object {
        fun defaultStoragePath(): String {
            return runCatching {
                Environment.getExternalStorageDirectory()?.absolutePath
            }.getOrNull() ?: "/storage/emulated/0"
        }
    }
}

class ExplorerViewModel(
    private val context: Context,
    private val vfsRegistry: VfsRegistry,
    private val archiveProvider: ArchiveFileSystemProvider,
    private val rootShell: RootShellManager,
    private val transferEngine: TransferEngine,
    private val prefsRepo: PreferencesRepository,
    private val connectionRepo: RemoteConnectionRepository,
    private val knownHostsRepo: KnownHostsRepository,
    private val hostKeyCoordinator: InteractiveHostKeyCoordinator,
    private val externalOpenBridge: ExternalOpenBridge
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExplorerUiState())
    val uiState: StateFlow<ExplorerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            knownHostsRepo.load()
            connectionRepo.load()
            val initialPrefs = prefsRepo.preferences.first()
            val defaultUri = VfsUri.local(ExplorerUiState.defaultStoragePath())
            val leftStart = initialPrefs.leftPaneUri.ifBlank { defaultUri }
            val rightStart = initialPrefs.rightPaneUri.ifBlank { defaultUri }

            _uiState.update {
                it.copy(
                    preferences = initialPrefs,
                    leftPane = it.leftPane.copy(
                        currentUri = leftStart,
                        sortField = initialPrefs.leftSortField,
                        sortAscending = initialPrefs.leftSortAsc
                    ),
                    rightPane = it.rightPane.copy(
                        currentUri = rightStart,
                        sortField = initialPrefs.rightSortField,
                        sortAscending = initialPrefs.rightSortAsc
                    ),
                    showStoragePermissionBanner = !hasFullStoragePermission()
                )
            }

            refreshPane(PaneId.LEFT)
            refreshPane(PaneId.RIGHT)
        }

        viewModelScope.launch { rootShell.probeRoot() }
        viewModelScope.launch {
            rootShell.status.collect { status -> _uiState.update { it.copy(rootStatus = status) } }
        }
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs -> _uiState.update { it.copy(preferences = prefs) } }
        }
        viewModelScope.launch {
            connectionRepo.connections.collect { list -> _uiState.update { it.copy(connections = list) } }
        }
        viewModelScope.launch {
            knownHostsRepo.keys.collect { list -> _uiState.update { it.copy(knownHosts = list) } }
        }
        viewModelScope.launch {
            transferEngine.tasks.collect { tasks -> _uiState.update { it.copy(transferTasks = tasks) } }
        }
    }

    fun refreshStoragePermissionState() {
        val granted = hasFullStoragePermission()
        _uiState.update { it.copy(showStoragePermissionBanner = !granted) }
        if (granted) {
            refreshPane(PaneId.LEFT)
            refreshPane(PaneId.RIGHT)
        }
    }

    fun hasFullStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun setActivePane(paneId: PaneId) {
        _uiState.update { it.copy(activePane = paneId) }
    }

    fun toggleDualPane() {
        viewModelScope.launch { prefsRepo.setDualPane(!_uiState.value.preferences.isDualPane) }
    }

    private fun str(): ArcStrings = ArcStrings.resolve(_uiState.value.preferences.language)

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(preferences = it.preferences.copy(language = language)) }
        viewModelScope.launch { prefsRepo.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    }

    fun toggleShowHidden() {
        viewModelScope.launch { prefsRepo.setShowHiddenFiles(!_uiState.value.preferences.showHiddenFiles) }
    }

    fun toggleRootMode() {
        viewModelScope.launch {
            val wantRoot = !_uiState.value.preferences.rootEnabled
            if (wantRoot) {
                val ok = rootShell.probeRoot()
                if (ok) {
                    prefsRepo.setRootEnabled(true)
                    toast(str().toastRootEnabled)
                    // Immediately escalate active pane if currently on a restricted path or permission error
                    val active = _uiState.value.activePaneState
                    val parsed = VfsUri.parse(active.currentUri)
                    if (parsed.scheme == FileScheme.LOCAL &&
                        (RootPathResolver.isAndroidRestrictedPath(parsed.path) || active.error != null)
                    ) {
                        navigateTo(active.id, VfsUri.root(parsed.path), pushHistory = false)
                    }
                } else {
                    prefsRepo.setRootEnabled(false)
                    toast(str().toastRootUnavailable)
                }
            } else {
                prefsRepo.setRootEnabled(false)
                toast(str().toastRootDisabled)
            }
        }
    }

    private fun resolveTargetUriWithRootEscalation(rawUri: String): String {
        val parsed = VfsUri.parse(rawUri)
        val rootReady = _uiState.value.preferences.rootEnabled && _uiState.value.rootStatus == RootStatus.AVAILABLE
        if (rootReady && parsed.scheme == FileScheme.LOCAL && RootPathResolver.isAndroidRestrictedPath(parsed.path)) {
            return VfsUri.root(parsed.path)
        }
        return rawUri
    }

    fun navigateTo(paneId: PaneId, targetUri: String, pushHistory: Boolean = true) {
        val effectiveUri = resolveTargetUriWithRootEscalation(targetUri)
        val pane = getPane(paneId)
        val nextStack = if (pushHistory && pane.currentUri != effectiveUri) {
            (pane.backStack + pane.currentUri).takeLast(64)
        } else {
            pane.backStack
        }
        updatePane(paneId) {
            it.copy(
                currentUri = effectiveUri,
                selectedUris = emptySet(),
                lastSelectedUri = null,
                searchQuery = "",
                backStack = nextStack
            )
        }
        persistPane(paneId)
        refreshPane(paneId)
    }

    fun navigateBack(paneId: PaneId): Boolean {
        val pane = getPane(paneId)
        if (pane.isSelectionMode) {
            clearSelection(paneId)
            return true
        }
        if (pane.searchQuery.isNotEmpty()) {
            updateSearch(paneId, "")
            return true
        }
        if (pane.backStack.isNotEmpty()) {
            val prev = pane.backStack.last()
            val remaining = pane.backStack.dropLast(1)
            updatePane(paneId) {
                it.copy(
                    currentUri = prev,
                    backStack = remaining,
                    selectedUris = emptySet(),
                    lastSelectedUri = null
                )
            }
            persistPane(paneId)
            refreshPane(paneId)
            return true
        }
        val parent = VfsUri.parent(pane.currentUri) ?: return false
        navigateTo(paneId, parent, pushHistory = false)
        return true
    }

    fun navigateUp(paneId: PaneId) {
        val parent = VfsUri.parent(getPane(paneId).currentUri) ?: return
        navigateTo(paneId, parent, pushHistory = true)
    }

    fun refreshPane(paneId: PaneId) {
        val initialUri = resolveTargetUriWithRootEscalation(getPane(paneId).currentUri)
        if (initialUri != getPane(paneId).currentUri) {
            updatePane(paneId) { it.copy(currentUri = initialUri) }
        }
        updatePane(paneId) { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val provider = vfsRegistry.providerForUri(initialUri)
                val entries = provider.list(initialUri)
                updatePane(paneId) {
                    it.copy(entries = entries, isLoading = false, error = null)
                }
            } catch (_: ArchivePasswordRequiredException) {
                val parsed = VfsUri.parse(initialUri)
                updatePane(paneId) { it.copy(isLoading = false, error = str().errArchivePasswordRequired) }
                _uiState.update {
                    it.copy(
                        passwordPrompt = PasswordPromptState(
                            containerUri = parsed.archiveContainerUri ?: initialUri,
                            targetDirUri = null,
                            selectedInnerPaths = null,
                            purpose = "browse",
                            paneId = paneId
                        )
                    )
                }
            } catch (e: Throwable) {
                val parsed = VfsUri.parse(initialUri)
                val rootReady = _uiState.value.preferences.rootEnabled && _uiState.value.rootStatus == RootStatus.AVAILABLE
                // Auto-escalate unreadable local directories to Root mode when enabled
                if (rootReady && parsed.scheme == FileScheme.LOCAL) {
                    val rootUri = VfsUri.root(parsed.path)
                    try {
                        val rootEntries = vfsRegistry.providerForUri(rootUri).list(rootUri)
                        updatePane(paneId) {
                            it.copy(
                                currentUri = rootUri,
                                entries = rootEntries,
                                isLoading = false,
                                error = null
                            )
                        }
                        persistPane(paneId)
                        return@launch
                    } catch (rootErr: Throwable) {
                        updatePane(paneId) {
                            it.copy(isLoading = false, error = rootErr.message ?: e.message ?: str().errReadDirectory)
                        }
                        return@launch
                    }
                }
                updatePane(paneId) {
                    it.copy(isLoading = false, error = e.message ?: str().errReadDirectory)
                }
            }
        }
    }

    fun onEntryClick(
        paneId: PaneId,
        node: FileNode,
        onOpenTextEditor: (String, Boolean) -> Unit,
        onOpenHexEditor: (String, Boolean) -> Unit,
        onOpenMedia: (MediaKind, List<FileNode>, Int) -> Unit
    ) {
        setActivePane(paneId)
        val pane = getPane(paneId)
        if (pane.isSelectionMode) {
            toggleSelection(paneId, node.uri)
            return
        }
        if (node.isDirectory) {
            navigateTo(paneId, node.uri)
            return
        }
        if (node.scheme != FileScheme.ARCHIVE && MimeTypeResolver.isBrowseableArchive(node.name)) {
            navigateTo(paneId, VfsUri.archive(node.uri, "/"))
            return
        }
        if (MimeTypeResolver.mediaKind(node) != null) {
            openNodeInBuiltInMedia(paneId, node, onOpenMedia)
        } else if (MimeTypeResolver.isLikelyText(node)) {
            onOpenTextEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
        } else if (node.extension in setOf("so", "bin", "dex", "img", "elf", "dat")) {
            onOpenHexEditor(node.uri, node.scheme == FileScheme.ARCHIVE)
        } else {
            _uiState.update { it.copy(openWithNode = node) }
        }
    }

    fun openNodeInBuiltInMedia(
        paneId: PaneId,
        node: FileNode,
        onOpenMedia: (MediaKind, List<FileNode>, Int) -> Unit
    ) {
        val kind = MimeTypeResolver.mediaKind(node) ?: return
        val visibleSiblings = visibleEntries(paneId).filter { MimeTypeResolver.mediaKind(it) == kind }
        val playlist = if (visibleSiblings.any { it.uri == node.uri }) visibleSiblings else listOf(node)
        val startIndex = playlist.indexOfFirst { it.uri == node.uri }.coerceAtLeast(0)
        onOpenMedia(kind, playlist, startIndex)
    }

    fun openExternal(node: FileNode, category: ExternalMimeCategory) {
        _uiState.update { it.copy(openWithNode = null) }
        viewModelScope.launch {
            try {
                val intent = externalOpenBridge.buildViewIntent(node, category)
                context.startActivity(Intent.createChooser(intent, "Open ${node.name}").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (e: Throwable) {
                toast(str().toastOpenFailed(e.message.orEmpty()))
            }
        }
    }

    fun showOpenWith(node: FileNode) {
        _uiState.update { it.copy(openWithNode = node) }
    }

    fun dismissOpenWith() {
        _uiState.update { it.copy(openWithNode = null) }
    }

    fun toggleSelection(paneId: PaneId, uri: String) {
        updatePane(paneId) { pane ->
            val next = if (uri in pane.selectedUris) pane.selectedUris - uri else pane.selectedUris + uri
            pane.copy(selectedUris = next, lastSelectedUri = uri)
        }
    }

    fun selectAll(paneId: PaneId) {
        val visible = visibleEntries(paneId)
        updatePane(paneId) { it.copy(selectedUris = ExplorerLogic.selectAll(visible)) }
    }

    fun invertSelection(paneId: PaneId) {
        val visible = visibleEntries(paneId)
        updatePane(paneId) { it.copy(selectedUris = ExplorerLogic.invertSelection(visible, it.selectedUris)) }
    }

    fun rangeSelectTo(paneId: PaneId, targetUri: String) {
        val pane = getPane(paneId)
        val visible = visibleEntries(paneId)
        updatePane(paneId) {
            it.copy(
                selectedUris = ExplorerLogic.rangeSelect(visible, pane.lastSelectedUri, targetUri, pane.selectedUris),
                lastSelectedUri = targetUri
            )
        }
    }

    fun clearSelection(paneId: PaneId) {
        updatePane(paneId) { it.copy(selectedUris = emptySet(), lastSelectedUri = null) }
    }

    fun updateSearch(paneId: PaneId, query: String) {
        updatePane(paneId) { it.copy(searchQuery = query) }
    }

    fun setSort(paneId: PaneId, field: SortField, ascending: Boolean) {
        updatePane(paneId) { it.copy(sortField = field, sortAscending = ascending) }
        persistPane(paneId)
    }

    fun syncOtherPaneToActive() {
        val active = _uiState.value.activePaneState
        val otherId = if (_uiState.value.activePane == PaneId.LEFT) PaneId.RIGHT else PaneId.LEFT
        navigateTo(otherId, active.currentUri)
        toast(str().toastSyncedOtherPane)
    }

    fun swapPanes() {
        val left = _uiState.value.leftPane
        val right = _uiState.value.rightPane
        _uiState.update {
            it.copy(
                leftPane = left.copy(currentUri = right.currentUri, selectedUris = emptySet()),
                rightPane = right.copy(currentUri = left.currentUri, selectedUris = emptySet())
            )
        }
        persistPane(PaneId.LEFT)
        persistPane(PaneId.RIGHT)
        refreshPane(PaneId.LEFT)
        refreshPane(PaneId.RIGHT)
    }

    fun copySelectedToOtherPane() {
        val srcPane = _uiState.value.activePaneState
        val dstPane = _uiState.value.otherPaneState
        val selected = srcPane.entries.filter { it.uri in srcPane.selectedUris }
        if (selected.isEmpty()) {
            toast(str().toastSelectItemsFirst)
            return
        }
        TransferService.ensureStarted(context)
        transferEngine.enqueueCopy(
            sources = selected,
            destinationDirUri = dstPane.currentUri,
            conflictResolver = { req -> awaitConflictDecision(req) },
            onFinished = { refreshPane(dstPane.id) }
        )
        clearSelection(srcPane.id)
        _uiState.update { it.copy(showTransferSheet = true) }
    }

    fun moveSelectedToOtherPane() {
        val srcPane = _uiState.value.activePaneState
        val dstPane = _uiState.value.otherPaneState
        val selected = srcPane.entries.filter { it.uri in srcPane.selectedUris }
        if (selected.isEmpty()) {
            toast(str().toastSelectItemsFirst)
            return
        }
        TransferService.ensureStarted(context)
        transferEngine.enqueueMove(
            sources = selected,
            destinationDirUri = dstPane.currentUri,
            conflictResolver = { req -> awaitConflictDecision(req) },
            onFinished = {
                refreshPane(srcPane.id)
                refreshPane(dstPane.id)
            }
        )
        clearSelection(srcPane.id)
        _uiState.update { it.copy(showTransferSheet = true) }
    }

    fun deleteSelected(paneId: PaneId = _uiState.value.activePane) {
        val pane = getPane(paneId)
        val targets = pane.entries.filter { it.uri in pane.selectedUris }
        if (targets.isEmpty()) return
        TransferService.ensureStarted(context)
        transferEngine.enqueueDelete(
            targets = targets,
            onFinished = { refreshPane(paneId) }
        )
        clearSelection(paneId)
        _uiState.update { it.copy(showTransferSheet = true) }
    }

    fun createFolder(paneId: PaneId, name: String) {
        if (name.isBlank()) return
        val parent = getPane(paneId).currentUri
        viewModelScope.launch {
            runCatching {
                vfsRegistry.providerForUri(parent).createDirectory(VfsUri.child(parent, name.trim()))
            }.onSuccess { refreshPane(paneId) }
                .onFailure { toast(str().toastCreateFolderFailed(it.message.orEmpty())) }
        }
    }

    fun createFile(paneId: PaneId, name: String) {
        if (name.isBlank()) return
        val parent = getPane(paneId).currentUri
        viewModelScope.launch {
            runCatching {
                vfsRegistry.providerForUri(parent).createFile(VfsUri.child(parent, name.trim()))
            }.onSuccess { refreshPane(paneId) }
                .onFailure { toast(str().toastCreateFileFailed(it.message.orEmpty())) }
        }
    }

    fun renameNode(paneId: PaneId, node: FileNode, newName: String) {
        if (newName.isBlank() || newName == node.name) return
        viewModelScope.launch {
            runCatching {
                vfsRegistry.providerForUri(node.uri).rename(node.uri, newName.trim())
            }.onSuccess {
                clearSelection(paneId)
                refreshPane(paneId)
            }.onFailure { toast(str().toastRenameFailed(it.message.orEmpty())) }
        }
    }

    fun showProperties(node: FileNode) {
        _uiState.update { it.copy(propertyNode = node, propertyCalculatedSize = if (node.isDirectory) null else node.size) }
        if (node.isDirectory) {
            viewModelScope.launch {
                val calc = runCatching {
                    vfsRegistry.providerForUri(node.uri).calculateDirectorySize(node.uri)
                }.getOrNull()
                _uiState.update { state ->
                    if (state.propertyNode?.uri == node.uri) state.copy(propertyCalculatedSize = calc)
                    else state
                }
            }
        }
    }

    fun dismissProperties() {
        _uiState.update { it.copy(propertyNode = null, propertyCalculatedSize = null) }
    }

    fun showChmod(node: FileNode) {
        _uiState.update { it.copy(chmodNode = node) }
    }

    fun dismissChmod() {
        _uiState.update { it.copy(chmodNode = null) }
    }

    fun applyChmod(node: FileNode, octalMode: Int) {
        _uiState.update { it.copy(chmodNode = null) }
        viewModelScope.launch {
            val ok = runCatching {
                vfsRegistry.providerForUri(node.uri).chmod(node.uri, octalMode)
            }.getOrDefault(false)
            toast(if (ok) str().toastChmodUpdated("%04o".format(octalMode)) else str().toastChmodFailed)
            refreshPane(_uiState.value.activePane)
        }
    }

    fun compressSelectedToZip(
        zipName: String,
        preset: ZipCompressionPreset,
        password: String?
    ) {
        val activePane = _uiState.value.activePaneState
        val selected = activePane.entries.filter { it.uri in activePane.selectedUris }
        if (selected.isEmpty()) return
        val normalizedName = if (zipName.endsWith(".zip", ignoreCase = true)) zipName else "$zipName.zip"
        val destZipUri = VfsUri.child(activePane.currentUri, normalizedName)
        TransferService.ensureStarted(context)
        transferEngine.runManagedTask(
            operation = TransferOperation.COMPRESS,
            title = str().taskZipTitle(normalizedName),
            totalItems = selected.size,
            block = { progress ->
                ArchiveOperations.compressToZip(
                    sourceNodes = selected,
                    destZipUri = destZipUri,
                    vfsRegistry = vfsRegistry,
                    tempDir = File(context.cacheDir, "zip_work"),
                    preset = preset,
                    password = password?.takeIf { it.isNotEmpty() },
                    onProgress = progress
                )
            },
            onFinished = { refreshPane(activePane.id) }
        )
        clearSelection(activePane.id)
        _uiState.update { it.copy(showTransferSheet = true) }
    }

    fun extractArchive(
        archiveContainerUri: String,
        destDirUri: String,
        selectedInnerPaths: List<String>? = null,
        password: String? = null
    ) {
        TransferService.ensureStarted(context)
        val archiveName = VfsUri.name(archiveContainerUri)
        val taskTitle = if (selectedInnerPaths == null) {
            str().taskExtractTitle(archiveName)
        } else {
            str().taskExtractItemsTitle(selectedInnerPaths.size)
        }
        transferEngine.runManagedTask(
            operation = TransferOperation.EXTRACT,
            title = taskTitle,
            block = { progress ->
                try {
                    if (selectedInnerPaths == null) {
                        ArchiveOperations.extractAll(
                            archiveContainerUri = archiveContainerUri,
                            destDirUri = destDirUri,
                            archiveProvider = archiveProvider,
                            vfsRegistry = vfsRegistry,
                            password = password,
                            onProgress = progress
                        )
                    } else {
                        ArchiveOperations.extractSelected(
                            archiveContainerUri = archiveContainerUri,
                            selectedInnerPaths = selectedInnerPaths,
                            destDirUri = destDirUri,
                            archiveProvider = archiveProvider,
                            vfsRegistry = vfsRegistry,
                            password = password,
                            onProgress = progress
                        )
                    }
                } catch (_: ArchivePasswordRequiredException) {
                    _uiState.update {
                        it.copy(
                            passwordPrompt = PasswordPromptState(
                                containerUri = archiveContainerUri,
                                targetDirUri = destDirUri,
                                selectedInnerPaths = selectedInnerPaths,
                                purpose = if (selectedInnerPaths == null) "extract_all" else "extract_selected",
                                paneId = _uiState.value.activePane
                            )
                        )
                    }
                    throw IllegalStateException(str().errArchivePasswordRequired)
                }
            },
            onFinished = {
                refreshPane(PaneId.LEFT)
                refreshPane(PaneId.RIGHT)
            }
        )
        _uiState.update { it.copy(showTransferSheet = true) }
    }

    fun submitArchivePassword(password: String) {
        val prompt = _uiState.value.passwordPrompt ?: return
        _uiState.update { it.copy(passwordPrompt = null) }
        archiveProvider.setPassword(prompt.containerUri, password)
        when (prompt.purpose) {
            "browse" -> refreshPane(prompt.paneId)
            "extract_all" -> prompt.targetDirUri?.let {
                extractArchive(prompt.containerUri, it, null, password)
            }
            "extract_selected" -> prompt.targetDirUri?.let {
                extractArchive(prompt.containerUri, it, prompt.selectedInnerPaths, password)
            }
        }
    }

    fun dismissArchivePassword() {
        _uiState.update { it.copy(passwordPrompt = null) }
    }

    fun resolveConflict(decision: ConflictDecision) {
        val prompt = _uiState.value.conflictPrompt ?: return
        _uiState.update { it.copy(conflictPrompt = null) }
        prompt.deferred.complete(decision)
    }

    private suspend fun awaitConflictDecision(request: ConflictRequest): ConflictDecision {
        val deferred = CompletableDeferred<ConflictDecision>()
        _uiState.update { it.copy(conflictPrompt = ActiveConflictPrompt(request, deferred)) }
        return deferred.await()
    }

    fun toggleTransferSheet(show: Boolean? = null) {
        _uiState.update { it.copy(showTransferSheet = show ?: !it.showTransferSheet) }
    }

    fun cancelTransfer(taskId: String) = transferEngine.cancel(taskId)
    fun clearFinishedTransfers() = transferEngine.clearFinished()

    fun addBookmarkForActivePane() {
        val active = _uiState.value.activePaneState
        val title = VfsUri.name(active.currentUri).ifEmpty { active.currentUri }
        val existing = _uiState.value.preferences.bookmarks
        if (existing.any { it.uri == active.currentUri }) {
            toast(str().toastAlreadyBookmarked)
            return
        }
        viewModelScope.launch {
            prefsRepo.setBookmarks(existing + BookmarkEntry(title = title, uri = active.currentUri))
            toast(str().toastBookmarked(title))
        }
    }

    fun removeBookmark(uri: String) {
        viewModelScope.launch {
            prefsRepo.setBookmarks(_uiState.value.preferences.bookmarks.filterNot { it.uri == uri })
        }
    }

    fun saveRemoteConnection(connection: RemoteConnection) {
        viewModelScope.launch {
            connectionRepo.upsert(connection)
            toast(str().toastConnectionSaved(connection.name))
        }
    }

    fun deleteRemoteConnection(connectionId: String) {
        viewModelScope.launch {
            connectionRepo.delete(connectionId)
            toast(str().toastConnectionRemoved)
        }
    }

    fun testRemoteConnection(connection: RemoteConnection) {
        _uiState.update { it.copy(isTestingConnection = true, testResult = null) }
        viewModelScope.launch {
            val res = RemoteConnectionTester.test(
                connection = connection,
                knownHostsRepo = knownHostsRepo,
                hostKeyPromptHandler = hostKeyCoordinator
            )
            _uiState.update { it.copy(isTestingConnection = false, testResult = res) }
        }
    }

    fun discoverSmbShares(connection: RemoteConnection) {
        _uiState.update {
            it.copy(isDiscoveringShares = true, discoveredShares = emptyList(), shareDiscoveryError = null)
        }
        viewModelScope.launch {
            runCatching {
                SmbShareEnumerator.discoverShares(connection, includeSpecial = false)
            }.onSuccess { shares ->
                _uiState.update {
                    it.copy(
                        isDiscoveringShares = false,
                        discoveredShares = shares,
                        shareDiscoveryError = if (shares.isEmpty()) str().toastNoSharesFound else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDiscoveringShares = false,
                        shareDiscoveryError = err.message ?: str().toastShareDiscoveryFailed(err.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun clearDiscoveredShares() {
        _uiState.update {
            it.copy(discoveredShares = emptyList(), isDiscoveringShares = false, shareDiscoveryError = null)
        }
    }

    fun removeKnownHost(host: String, port: Int) {
        knownHostsRepo.remove(host, port)
        toast(str().toastRemovedKnownHost(host))
    }

    fun clearAllKnownHosts() {
        knownHostsRepo.clearAll()
        toast(str().toastClearedKnownHosts)
    }

    fun clearTestResult() {
        _uiState.update { it.copy(testResult = null) }
    }

    fun mountRemoteInActivePane(connection: RemoteConnection) {
        navigateTo(_uiState.value.activePane, connection.rootUri())
    }

    fun clearExternalCache() {
        val freed = externalOpenBridge.clearAllCache()
        toast(str().toastClearedCache(ExplorerLogic.formatSize(freed)))
    }

    fun saveEditorFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepo.setEditorFontSize(sizeSp) }
    }

    fun saveEditorWordWrap(wrap: Boolean) {
        viewModelScope.launch { prefsRepo.setEditorWordWrap(wrap) }
    }

    fun setUiFontScale(scale: Float) {
        val clamped = scale.coerceIn(AppPreferences.MIN_UI_FONT_SCALE, AppPreferences.MAX_UI_FONT_SCALE)
        val snapped = (kotlin.math.round(clamped * 20f) / 20f)
            .coerceIn(AppPreferences.MIN_UI_FONT_SCALE, AppPreferences.MAX_UI_FONT_SCALE)
        _uiState.update { it.copy(preferences = it.preferences.copy(uiFontScale = snapped)) }
        viewModelScope.launch { prefsRepo.setUiFontScale(snapped) }
    }

    fun setUiIconSizeDp(sizeDp: Float) {
        val snapped = kotlin.math.round(sizeDp)
            .coerceIn(AppPreferences.MIN_UI_ICON_SIZE_DP, AppPreferences.MAX_UI_ICON_SIZE_DP)
        _uiState.update { it.copy(preferences = it.preferences.copy(uiIconSizeDp = snapped)) }
        viewModelScope.launch { prefsRepo.setUiIconSizeDp(snapped) }
    }

    fun activeLocalDirForTerminal(): String {
        val parsed = VfsUri.parse(_uiState.value.activePaneState.currentUri)
        return when (parsed.scheme) {
            FileScheme.LOCAL, FileScheme.ROOT -> parsed.path
            else -> ExplorerUiState.defaultStoragePath()
        }
    }

    fun toast(msg: String) {
        _uiState.update { it.copy(message = msg) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun visibleEntries(paneId: PaneId): List<FileNode> {
        val pane = getPane(paneId)
        return ExplorerLogic.filterAndSort(
            entries = pane.entries,
            showHidden = _uiState.value.preferences.showHiddenFiles,
            query = pane.searchQuery,
            sortField = pane.sortField,
            ascending = pane.sortAscending
        )
    }

    private fun getPane(paneId: PaneId): PaneState =
        if (paneId == PaneId.LEFT) _uiState.value.leftPane else _uiState.value.rightPane

    private fun updatePane(paneId: PaneId, transform: (PaneState) -> PaneState) {
        _uiState.update { state ->
            if (paneId == PaneId.LEFT) {
                state.copy(leftPane = transform(state.leftPane))
            } else {
                state.copy(rightPane = transform(state.rightPane))
            }
        }
    }

    private fun persistPane(paneId: PaneId) {
        val pane = getPane(paneId)
        viewModelScope.launch {
            prefsRepo.savePaneState(
                isLeft = paneId == PaneId.LEFT,
                uri = pane.currentUri,
                sortField = pane.sortField,
                ascending = pane.sortAscending
            )
        }
    }
}
