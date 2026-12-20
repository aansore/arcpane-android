package dev.arcpane.files

import android.app.Application
import dev.arcpane.files.di.appModule
import dev.arcpane.files.transfer.TransferNotificationHelper
import dev.arcpane.files.vfs.root.RootShellManager
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class ArcPaneApp : Application() {
    init {
        RootShellManager.configureShellDefaults()
    }

    override fun onCreate() {
        super.onCreate()
        TransferNotificationHelper.ensureChannel(this)
        startKoin {
            androidContext(this@ArcPaneApp)
            modules(appModule)
        }
    }
}
