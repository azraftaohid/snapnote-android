package me.azraftaohid.snapnote.core.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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
}
