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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.ui.editor.HexEditorScreen
import dev.arcpane.files.ui.editor.TextEditorScreen
import dev.arcpane.files.ui.explorer.ExplorerScreen
import dev.arcpane.files.ui.explorer.ExplorerViewModel
import dev.arcpane.files.ui.theme.ArcPaneTheme
import org.koin.androidx.viewmodel.ext.android.viewModel

sealed interface AppRoute {
    data object Explorer : AppRoute
    data class TextEditor(val uri: String, val readOnly: Boolean) : AppRoute
    data class HexEditor(val uri: String, val readOnly: Boolean) : AppRoute
}

class MainActivity : ComponentActivity() {
    private val explorerViewModel: ExplorerViewModel by viewModel()
    private var currentRoute by mutableStateOf<AppRoute>(AppRoute.Explorer)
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
                explorerViewModel.toast("Failed to import key: ${it.message}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            val explorerState by explorerViewModel.uiState.collectAsStateWithLifecycle()
            ArcPaneTheme(
                themeMode = explorerState.preferences.themeMode,
                dynamicColor = explorerState.preferences.dynamicColor
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    when (val route = currentRoute) {
                        AppRoute.Explorer -> ExplorerScreen(
                            importedKeyPem = importedKeyPem,
                            onClearImportedKey = { importedKeyPem = null },
                            onRequestStoragePermission = { requestStoragePermission() },
                            onPickKeyFile = { keyFileLauncher.launch(arrayOf("*/*")) },
                            onOpenTextEditor = { uri, ro ->
                                currentRoute = AppRoute.TextEditor(uri, ro)
                            },
                            onOpenHexEditor = { uri, ro ->
                                currentRoute = AppRoute.HexEditor(uri, ro)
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
                            }
                        )

                        is AppRoute.HexEditor -> HexEditorScreen(
                            fileUri = route.uri,
                            forceReadOnly = route.readOnly,
                            onClose = {
                                currentRoute = AppRoute.Explorer
                                explorerViewModel.refreshPane(explorerState.activePane)
                            }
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
