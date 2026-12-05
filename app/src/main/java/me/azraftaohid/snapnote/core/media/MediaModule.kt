package me.azraftaohid.snapnote.core.media

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MediaModule {
    @Binds
    @Singleton
    abstract fun bindBoundedBitmapDecoder(impl: DefaultBoundedBitmapDecoder): BoundedBitmapDecoder

    @Binds
    @Singleton
    abstract fun bindMediaStoreClient(impl: ContentResolverMediaStoreClient): MediaStoreClient
}
