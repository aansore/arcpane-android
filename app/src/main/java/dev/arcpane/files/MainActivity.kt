package dev.arcpane.files

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.data.ExternalMimeCategory
import dev.arcpane.files.data.ExternalOpenBridge
import dev.arcpane.files.ui.editor.HexEditorScreen
import dev.arcpane.files.ui.editor.TextEditorScreen
import dev.arcpane.files.ui.editor.TextEditorViewModel
import dev.arcpane.files.ui.explorer.ExplorerScreen
import dev.arcpane.files.ui.explorer.ExplorerViewModel
import dev.arcpane.files.ui.explorer.HostKeyVerificationDialog
import dev.arcpane.files.ui.media.AudioPlayerScreen
import dev.arcpane.files.ui.media.ImageViewerScreen
import dev.arcpane.files.ui.media.VideoPlayerScreen
import dev.arcpane.files.ui.terminal.TerminalScreen
import dev.arcpane.files.ui.terminal.TerminalViewModel
import dev.arcpane.files.ui.theme.ArcPaneTheme
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.MediaKind
import dev.arcpane.files.vfs.remote.InteractiveHostKeyCoordinator
import dev.arcpane.files.vfs.root.RootStatus
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

sealed interface AppRoute {
    data object Explorer : AppRoute
    data class TextEditor(val uri: String?, val readOnly: Boolean) : AppRoute
    data class HexEditor(val uri: String, val readOnly: Boolean) : AppRoute
    data class Terminal(
        val initialDir: String,
        val startAsRoot: Boolean,
        val openNewTab: Boolean = false,
        val requestId: Long = 0L
    ) : AppRoute
    data class ImageViewer(val playlist: List<FileNode>, val startIndex: Int) : AppRoute
    data class VideoPlayer(val playlist: List<FileNode>, val startIndex: Int) : AppRoute
    data class AudioPlayer(val playlist: List<FileNode>, val startIndex: Int) : AppRoute
}

class MainActivity : ComponentActivity() {
    private val explorerViewModel: ExplorerViewModel by viewModel()
    private val textEditorViewModel: TextEditorViewModel by viewModel()
    private val terminalViewModel: TerminalViewModel by viewModel()
    private val hostKeyCoordinator: InteractiveHostKeyCoordinator by inject()
    private val externalOpenBridge: ExternalOpenBridge by inject()

    private var currentRoute by mutableStateOf<AppRoute>(AppRoute.Explorer)
    private var nextTerminalRequestId by mutableLongStateOf(1L)
    private var importedKeyPem by mutableStateOf<String?>(null)

    private val legacyStorageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        explorerViewModel.refreshStoragePermissionState()
    }

    private val allFilesLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        explorerViewModel.refreshStoragePermissionState()
    }

    private val keyFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) importedKeyPem = content
            }.onFailure {
                val strings = dev.arcpane.files.ui.i18n.ArcStrings.resolve(explorerViewModel.uiState.value.preferences.language)
                explorerViewModel.toast(strings.errFailedImportKey(it.message.orEmpty()))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            val explorerState by explorerViewModel.uiState.collectAsStateWithLifecycle()
            val textEditorState by textEditorViewModel.uiState.collectAsStateWithLifecycle()
            val hostKeyPrompt by hostKeyCoordinator.activePrompt.collectAsStateWithLifecycle()

            ArcPaneTheme(
                themeMode = explorerState.preferences.themeMode,
                dynamicColor = explorerState.preferences.dynamicColor,
                uiFontScale = explorerState.preferences.uiFontScale,
                uiIconSizeDp = explorerState.preferences.uiIconSizeDp,
                language = explorerState.preferences.language
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    when (val route = currentRoute) {
                        AppRoute.Explorer -> ExplorerScreen(
                            importedKeyPem = importedKeyPem,
                            openEditorTabsCount = textEditorState.tabs.size,
                            onClearImportedKey = { importedKeyPem = null },
                            onRequestStoragePermission = { requestStoragePermission() },
                            onPickKeyFile = { keyFileLauncher.launch(arrayOf("*/*")) },
                            onOpenTextEditor = { uri, ro ->
                                currentRoute = AppRoute.TextEditor(uri, ro)
                            },
                            onOpenEditorTabs = {
                                currentRoute = AppRoute.TextEditor(null, false)
                            },
                            onOpenHexEditor = { uri, ro ->
                                currentRoute = AppRoute.HexEditor(uri, ro)
                            },
                            onOpenMedia = { kind, playlist, startIndex ->
                                currentRoute = when (kind) {
                                    MediaKind.IMAGE -> AppRoute.ImageViewer(playlist, startIndex)
                                    MediaKind.VIDEO -> AppRoute.VideoPlayer(playlist, startIndex)
                                    MediaKind.AUDIO -> AppRoute.AudioPlayer(playlist, startIndex)
                                }
                            },
                            onOpenTerminal = { dir, root, openNewTab ->
                                val reqId = nextTerminalRequestId++
                                currentRoute = AppRoute.Terminal(dir, root, openNewTab, reqId)
                            },
                            viewModel = explorerViewModel
                        )

                        is AppRoute.TextEditor -> TextEditorScreen(
                            fileUri = route.uri,
                            forceReadOnly = route.readOnly,
                            initialFontSize = explorerState.preferences.editorFontSizeSp,
                            initialWordWrap = explorerState.preferences.editorWordWrap,
                            onFontSizeChanged = { explorerViewModel.saveEditorFontSize(it) },
                            onWordWrapChanged = { explorerViewModel.saveEditorWordWrap(it) },
                            onClose = {
                                currentRoute = AppRoute.Explorer
                                explorerViewModel.refreshPane(explorerState.activePane)
                            },
                            viewModel = textEditorViewModel
                        )

                        is AppRoute.HexEditor -> HexEditorScreen(
                            fileUri = route.uri,
                            forceReadOnly = route.readOnly,
                            onClose = {
                                currentRoute = AppRoute.Explorer
                                explorerViewModel.refreshPane(explorerState.activePane)
                            }
                        )

                        is AppRoute.Terminal -> TerminalScreen(
                            initialDir = route.initialDir,
                            startAsRoot = route.startAsRoot,
                            openNewTab = route.openNewTab,
                            requestId = route.requestId,
                            rootAvailable = explorerState.rootStatus == RootStatus.AVAILABLE,
                            onClose = {
                                currentRoute = AppRoute.Explorer
                                explorerViewModel.refreshPane(explorerState.activePane)
                            },
                            viewModel = terminalViewModel
                        )

                        is AppRoute.ImageViewer -> ImageViewerScreen(
                            playlist = route.playlist,
                            initialIndex = route.startIndex,
                            externalOpenBridge = externalOpenBridge,
                            onOpenExternal = { node ->
                                explorerViewModel.openExternal(node, ExternalMimeCategory.IMAGE)
                            },
                            onClose = { currentRoute = AppRoute.Explorer }
                        )

                        is AppRoute.VideoPlayer -> VideoPlayerScreen(
                            playlist = route.playlist,
                            initialIndex = route.startIndex,
                            externalOpenBridge = externalOpenBridge,
                            onOpenExternal = { node ->
                                explorerViewModel.openExternal(node, ExternalMimeCategory.VIDEO)
                            },
                            onClose = { currentRoute = AppRoute.Explorer }
                        )

                        is AppRoute.AudioPlayer -> AudioPlayerScreen(
                            playlist = route.playlist,
                            initialIndex = route.startIndex,
                            externalOpenBridge = externalOpenBridge,
                            onOpenExternal = { node ->
                                explorerViewModel.openExternal(node, ExternalMimeCategory.AUDIO)
                            },
                            onClose = { currentRoute = AppRoute.Explorer }
                        )
                    }

                    hostKeyPrompt?.let { prompt ->
                        HostKeyVerificationDialog(
                            request = prompt.request,
                            onDecision = { accept -> hostKeyCoordinator.respond(accept) }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        explorerViewModel.refreshStoragePermissionState()
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { allFilesLauncher.launch(intent) }
                .onFailure {
                    allFilesLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
        } else {
            legacyStorageLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                legacyStorageLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
    }
}
