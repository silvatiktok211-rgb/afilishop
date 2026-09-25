package com.afilishop.app.data.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedProductEntity::class,
        CachedCategoryEntity::class,
        CachedBannerEntity::class,
        CachedVideoEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class PublicCacheDatabase : RoomDatabase() {
    abstract fun publicCacheDao(): PublicCacheDao

    companion object {
        @Volatile
        private var instance: PublicCacheDatabase? = null

        fun get(context: Context): PublicCacheDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PublicCacheDatabase::class.java,
                    "afilishop_public_cache.db",
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
