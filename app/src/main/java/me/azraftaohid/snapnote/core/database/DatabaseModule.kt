package me.azraftaohid.snapnote.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideSnapNoteDatabase(
        @ApplicationContext context: Context,
    ): SnapNoteDatabase =
        Room
            .databaseBuilder(
                context,
                SnapNoteDatabase::class.java,
                SnapNoteDatabase.DATABASE_NAME,
            ).build()

    @Provides
    fun provideSnapDao(database: SnapNoteDatabase): SnapDao = database.snapDao()

    @Provides
    fun provideDraftDao(database: SnapNoteDatabase): DraftDao = database.draftDao()
}
