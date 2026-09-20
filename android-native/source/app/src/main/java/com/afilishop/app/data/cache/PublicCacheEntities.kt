package com.afilishop.app.data.cache

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_products")
data class CachedProductEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val payloadJson: String,
)

@Entity(tableName = "cached_categories")
data class CachedCategoryEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val payloadJson: String,
)

@Entity(tableName = "cached_banners")
data class CachedBannerEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val payloadJson: String,
)


@Entity(tableName = "cached_videos")
data class CachedVideoEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val payloadJson: String,
)
