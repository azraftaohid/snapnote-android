package me.azraftaohid.snapnote.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SnapEntity::class,
        TextOverlayEntity::class,
        StrokeEntity::class,
        DraftEntity::class,
        DraftTextOverlayEntity::class,
        DraftStrokeEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SnapNoteDatabase : RoomDatabase() {
    abstract fun snapDao(): SnapDao

    abstract fun draftDao(): DraftDao

    companion object {
        const val DATABASE_NAME = "snapnote.db"
    }
}
