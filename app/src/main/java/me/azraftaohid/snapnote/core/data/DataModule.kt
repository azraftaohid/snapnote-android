package me.azraftaohid.snapnote.core.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import me.azraftaohid.snapnote.core.data.backup.BackupRepository
import me.azraftaohid.snapnote.core.data.backup.ContentResolverDocumentStreamProvider
import me.azraftaohid.snapnote.core.data.backup.DefaultBackupRepository
import me.azraftaohid.snapnote.core.data.backup.DocumentStreamProvider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DefaultSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindSnapRepository(impl: DefaultSnapRepository): SnapRepository

    @Binds
    @Singleton
    abstract fun bindDraftRepository(impl: DefaultDraftRepository): DraftRepository

    @Binds
    @Singleton
    abstract fun bindDocumentStreamProvider(impl: ContentResolverDocumentStreamProvider): DocumentStreamProvider

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: DefaultBackupRepository): BackupRepository
}
