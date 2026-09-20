package com.afilishop.app.data.cache

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PublicCacheDao {
    @Query("SELECT * FROM cached_products ORDER BY position ASC")
    suspend fun products(): List<CachedProductEntity>

    @Query("DELETE FROM cached_products")
    suspend fun clearProducts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(items: List<CachedProductEntity>)

    @Query("SELECT * FROM cached_categories ORDER BY position ASC")
    suspend fun categories(): List<CachedCategoryEntity>

    @Query("DELETE FROM cached_categories")
    suspend fun clearCategories()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(items: List<CachedCategoryEntity>)

    @Query("SELECT * FROM cached_banners ORDER BY position ASC")
    suspend fun banners(): List<CachedBannerEntity>

    @Query("DELETE FROM cached_banners")
    suspend fun clearBanners()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBanners(items: List<CachedBannerEntity>)

    @Query("SELECT * FROM cached_videos ORDER BY position ASC")
    suspend fun videos(): List<CachedVideoEntity>

    @Query("DELETE FROM cached_videos")
    suspend fun clearVideos()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(items: List<CachedVideoEntity>)
}
