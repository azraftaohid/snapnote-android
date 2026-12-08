package me.azraftaohid.snapnote

import android.app.Application
import android.os.StrictMode
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.media.ShareIntentFactory
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import javax.inject.Inject

@HiltAndroidApp
class SnapNoteApp : Application() {
    @Inject
    lateinit var snapRepository: SnapRepository

    @Inject
    lateinit var draftRepository: DraftRepository

    @Inject
    lateinit var shareIntentFactory: ShareIntentFactory

    @Inject
    lateinit var snapFileStore: SnapFileStore

    @Inject
    lateinit var fontProvider: FontProvider

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy
                    .Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .penaltyLog()
                    .build(),
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy
                    .Builder()
                    .detectLeakedClosableObjects()
                    .penaltyLog()
                    .build(),
            )
        }
        appScope.launch(ioDispatcher) {
            fontProvider.preloadAll()
        }
        appScope.launch(ioDispatcher) {
            snapRepository.runStartupMaintenance()
            draftRepository.sweepAbandonedDrafts()
            shareIntentFactory.purgeExpiredSharedFiles()
            snapFileStore.purgeImportStaging()
        }
    }
}
