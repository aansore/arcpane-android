package dev.arcpane.files.di

import dev.arcpane.files.transfer.TransferEngine
import dev.arcpane.files.vfs.VfsRegistry
import dev.arcpane.files.vfs.local.LocalFileSystemProvider
import org.koin.dsl.module

val appModule = module {
    single { LocalFileSystemProvider() }
    single {
        VfsRegistry().apply {
            register(get<LocalFileSystemProvider>())
        }
    }
    single { TransferEngine(get()) }
}
