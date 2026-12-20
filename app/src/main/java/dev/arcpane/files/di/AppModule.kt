package dev.arcpane.files.di

import dev.arcpane.files.data.AndroidKeystoreCipherEngine
import dev.arcpane.files.data.CipherEngine
import dev.arcpane.files.data.ExternalOpenBridge
import dev.arcpane.files.data.KnownHostsRepository
import dev.arcpane.files.data.PreferencesRepository
import dev.arcpane.files.data.RemoteConnectionRepository
import dev.arcpane.files.editor.text.VfsEditorBridge
import dev.arcpane.files.transfer.TransferEngine
import dev.arcpane.files.ui.editor.HexEditorViewModel
import dev.arcpane.files.ui.editor.TextEditorViewModel
import dev.arcpane.files.ui.explorer.ExplorerViewModel
import dev.arcpane.files.ui.terminal.TerminalViewModel
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.archive.ArchiveFileSystemProvider
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import dev.arcpane.files.vfs.remote.InteractiveHostKeyCoordinator
import dev.arcpane.files.vfs.remote.RemoteConnectionPool
import dev.arcpane.files.vfs.root.RootFileSystemProvider
import dev.arcpane.files.vfs.root.RootShellManager
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.io.File

val appModule = module {
    single { LocalFileSystemProvider() }
    single { RootShellManager(androidContext()) }
    single { RootFileSystemProvider(get()) }

    single {
        VfsRegistry().apply {
            register(get<LocalFileSystemProvider>())
            register(get<RootFileSystemProvider>())
        }
    }

    single {
        ArchiveFileSystemProvider(
            vfsRegistryProvider = { get() },
            cacheDir = File(androidContext().cacheDir, "archive_cache")
        ).also { provider ->
            get<VfsRegistry>().register(provider)
        }
    }

    single<CipherEngine> { AndroidKeystoreCipherEngine() }
    single { KnownHostsRepository(File(androidContext().filesDir, "known_hosts.json")) }
    single { InteractiveHostKeyCoordinator() }
    single { RemoteConnectionPool() }
    single {
        RemoteConnectionRepository(
            storageFile = File(androidContext().filesDir, "connections.enc"),
            cipher = get(),
            vfsRegistry = get(),
            connectionPool = get(),
            knownHostsRepo = get(),
            hostKeyPromptHandler = get<InteractiveHostKeyCoordinator>()
        )
    }

    single { PreferencesRepository(androidContext()) }
    single { ExternalOpenBridge(androidContext(), get()) }
    single { TransferEngine(get()) }
    single { VfsEditorBridge(get(), File(androidContext().cacheDir, "editor_staging")) }

    viewModel {
        ExplorerViewModel(
            context = androidContext(),
            vfsRegistry = get(),
            archiveProvider = get(),
            rootShell = get(),
            transferEngine = get(),
            prefsRepo = get(),
            connectionRepo = get(),
            knownHostsRepo = get(),
            hostKeyCoordinator = get(),
            externalOpenBridge = get()
        )
    }
    viewModel { TextEditorViewModel(get()) }
    viewModel { HexEditorViewModel(get()) }
    viewModel { TerminalViewModel(androidContext()) }
}
