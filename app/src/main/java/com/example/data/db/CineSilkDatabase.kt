package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaybackProgressEntity::class,
        CustomEqPresetEntity::class,
        VaultItemEntity::class,
        VideoProfileEntity::class,
        SceneBookmarkEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CineSilkDatabase : RoomDatabase() {
    abstract fun dao(): CineSilkDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `video_profiles` (
                        `mediaUri` TEXT NOT NULL,
                        `presetId` TEXT NOT NULL,
                        `volumeBoostPercent` INTEGER NOT NULL,
                        `preferredAudioLang` TEXT NOT NULL,
                        `subtitleDelayMs` INTEGER NOT NULL,
                        `playbackSpeed` REAL NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaUri`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scene_bookmarks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mediaUri` TEXT NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `thumbnailPath` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: CineSilkDatabase? = null

        fun getInstance(context: Context): CineSilkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CineSilkDatabase::class.java,
                    "cinesilk.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
