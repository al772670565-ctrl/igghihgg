package com.example.data.local.quran

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SurahEntity::class,
        AyahEntity::class,
        MushafWordEntity::class,
        TafsirSourceEntity::class,
        TafsirEntryEntity::class,
        WordMeaningEntity::class,
        AyahSearchIndexEntity::class,
        MushafV2LayoutEntity::class,
        MushafV2WordEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class QuranReadOnlyDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao

    companion object {
        @Volatile
        private var INSTANCE: QuranReadOnlyDatabase? = null

        fun getInstance(context: Context): QuranReadOnlyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    QuranReadOnlyDatabase::class.java,
                    "mishkah_quran.db"
                )
                    .createFromAsset("mishkah_quran.db")
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
