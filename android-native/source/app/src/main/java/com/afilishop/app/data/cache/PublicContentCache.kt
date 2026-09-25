package com.afilishop.app.data.cache

import android.content.Context
import androidx.room.withTransaction
import com.afilishop.app.model.Banner
import com.afilishop.app.model.Category
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class PublicCachedValue<T>(
    val value: T,
    val hasStoredValue: Boolean,
    val isFresh: Boolean,
)

data class PublicRefreshResult<T>(
    val value: T,
    val networkRequested: Boolean,
    val refreshed: Boolean,
    val offlineFallback: Boolean,
)

class PublicContentCache(context: Context) {
    private val database = PublicCacheDatabase.get(context)
    private val dao = database.publicCacheDao()
    private val metadata = PublicCacheMetadataStore(context.applicationContext)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    // Every repository uses the same Room database; share refresh locks as well.
    private companion object {
        val productsMutex = Mutex()
        val categoriesMutex = Mutex()
        val bannersMutex = Mutex()
        val videosMutex = Mutex()
    }

    suspend fun readProducts(): PublicCachedValue<List<Product>> = withContext(Dispatchers.Default) {
        val rows = dao.products()
        val value = rows.mapNotNull { row ->
            runCatching { json.decodeFromString<Product>(row.payloadJson) }.getOrNull()
        }
        val updatedAt = metadata.updatedAt(PublicCacheKind.PRODUCTS)
        PublicCachedValue(
            value = value,
            hasStoredValue = updatedAt > 0L && value.isNotEmpty(),
            isFresh = updatedAt > 0L && value.isNotEmpty() &&
                metadata.isFresh(PublicCacheKind.PRODUCTS),
        )
    }

    suspend fun readCategories(): PublicCachedValue<List<Category>> = withContext(Dispatchers.Default) {
        val rows = dao.categories()
        val value = rows.mapNotNull { row ->
            runCatching { json.decodeFromString<Category>(row.payloadJson) }.getOrNull()
        }
        val updatedAt = metadata.updatedAt(PublicCacheKind.CATEGORIES)
        PublicCachedValue(
            value = value,
            hasStoredValue = updatedAt > 0L && value.isNotEmpty(),
            isFresh = updatedAt > 0L && value.isNotEmpty() &&
                metadata.isFresh(PublicCacheKind.CATEGORIES),
        )
    }

    suspend fun readBanners(): PublicCachedValue<List<Banner>> = withContext(Dispatchers.Default) {
        val rows = dao.banners()
        val value = rows.mapNotNull { row ->
            runCatching { json.decodeFromString<Banner>(row.payloadJson) }.getOrNull()
        }
        val updatedAt = metadata.updatedAt(PublicCacheKind.BANNERS)
        PublicCachedValue(
            value = value,
            hasStoredValue = updatedAt > 0L && value.isNotEmpty(),
            isFresh = updatedAt > 0L && value.isNotEmpty() &&
                metadata.isFresh(PublicCacheKind.BANNERS),
        )
    }


    suspend fun readVideos(): PublicCachedValue<List<SocialVideo>> = withContext(Dispatchers.Default) {
        val rows = dao.videos()
        val value = rows.mapNotNull { row ->
            runCatching { json.decodeFromString<SocialVideo>(row.payloadJson) }.getOrNull()
        }
        val updatedAt = metadata.updatedAt(PublicCacheKind.VIDEOS)
        PublicCachedValue(
            value = value,
            hasStoredValue = updatedAt > 0L && value.isNotEmpty(),
            isFresh = updatedAt > 0L && value.isNotEmpty() &&
                metadata.isFresh(PublicCacheKind.VIDEOS),
        )
    }

    suspend fun products(
        forceRefresh: Boolean,
        fallback: List<Product>,
        fetch: suspend () -> List<Product>,
    ): PublicRefreshResult<List<Product>> = refresh(
        kind = PublicCacheKind.PRODUCTS,
        forceRefresh = forceRefresh,
        fallback = fallback,
        mutex = productsMutex,
        read = ::readProducts,
        fetch = fetch,
        save = ::saveProducts,
    )

    suspend fun categories(
        forceRefresh: Boolean,
        fallback: List<Category>,
        fetch: suspend () -> List<Category>,
    ): PublicRefreshResult<List<Category>> = refresh(
        kind = PublicCacheKind.CATEGORIES,
        forceRefresh = forceRefresh,
        fallback = fallback,
        mutex = categoriesMutex,
        read = ::readCategories,
        fetch = fetch,
        save = ::saveCategories,
    )

    suspend fun banners(
        forceRefresh: Boolean,
        fallback: List<Banner>,
        fetch: suspend () -> List<Banner>,
    ): PublicRefreshResult<List<Banner>> = refresh(
        kind = PublicCacheKind.BANNERS,
        forceRefresh = forceRefresh,
        fallback = fallback,
        mutex = bannersMutex,
        read = ::readBanners,
        fetch = fetch,
        save = ::saveBanners,
    )


    suspend fun videos(
        forceRefresh: Boolean,
        fallback: List<SocialVideo>,
        fetch: suspend () -> List<SocialVideo>,
    ): PublicRefreshResult<List<SocialVideo>> = refresh(
        kind = PublicCacheKind.VIDEOS,
        forceRefresh = forceRefresh,
        fallback = fallback,
        mutex = videosMutex,
        read = ::readVideos,
        fetch = fetch,
        save = ::saveVideos,
    )

    suspend fun needsHomeRefresh(): Boolean {
        val products = readProducts()
        val categories = readCategories()
        val banners = readBanners()
        return !products.hasStoredValue ||
            !categories.hasStoredValue ||
            !banners.hasStoredValue ||
            metadata.needsRefresh(
                PublicCacheKind.PRODUCTS,
                PublicCacheKind.CATEGORIES,
                PublicCacheKind.BANNERS,
            )
    }

    suspend fun needsVideosRefresh(): Boolean {
        val videos = readVideos()
        return !videos.hasStoredValue || metadata.needsRefresh(PublicCacheKind.VIDEOS)
    }

    suspend fun invalidateVideos() {
        metadata.invalidate(PublicCacheKind.VIDEOS)
    }

    suspend fun seedSnapshot(
        products: List<Product> = emptyList(),
        categories: List<Category> = emptyList(),
        banners: List<Banner> = emptyList(),
        videos: List<SocialVideo> = emptyList(),
    ) {
        val now = System.currentTimeMillis()
        if (products.isNotEmpty()) {
            productsMutex.withLock {
                saveProducts(products)
                metadata.markUpdated(PublicCacheKind.PRODUCTS, now)
            }
        }
        if (categories.isNotEmpty()) {
            categoriesMutex.withLock {
                saveCategories(categories)
                metadata.markUpdated(PublicCacheKind.CATEGORIES, now)
            }
        }
        if (banners.isNotEmpty()) {
            bannersMutex.withLock {
                saveBanners(banners)
                metadata.markUpdated(PublicCacheKind.BANNERS, now)
            }
        }
        if (videos.isNotEmpty()) {
            videosMutex.withLock {
                saveVideos(videos)
                metadata.markUpdated(PublicCacheKind.VIDEOS, now)
            }
        }
    }

    private suspend fun <T> refresh(
        kind: PublicCacheKind,
        forceRefresh: Boolean,
        fallback: T,
        mutex: Mutex,
        read: suspend () -> PublicCachedValue<T>,
        fetch: suspend () -> T,
        save: suspend (T) -> Unit,
    ): PublicRefreshResult<T> {
        val first = read()
        if (!forceRefresh && first.hasStoredValue && first.isFresh) {
            return PublicRefreshResult(
                value = first.value,
                networkRequested = false,
                refreshed = false,
                offlineFallback = false,
            )
        }

        return mutex.withLock {
            val latest = read()
            if (!forceRefresh && latest.hasStoredValue && latest.isFresh) {
                return@withLock PublicRefreshResult(
                    value = latest.value,
                    networkRequested = false,
                    refreshed = false,
                    offlineFallback = false,
                )
            }

            runCatching { fetch() }
                .fold(
                    onSuccess = { fresh ->
                        save(fresh)
                        metadata.markUpdated(kind, System.currentTimeMillis())
                        PublicRefreshResult(
                            value = fresh,
                            networkRequested = true,
                            refreshed = true,
                            offlineFallback = false,
                        )
                    },
                    onFailure = {
                        if (it is CancellationException) throw it
                        PublicRefreshResult(
                            value = if (latest.hasStoredValue) latest.value else fallback,
                            networkRequested = true,
                            refreshed = false,
                            offlineFallback = true,
                        )
                    },
                )
        }
    }

    private suspend fun saveProducts(items: List<Product>) {
        database.withTransaction {
            dao.clearProducts()
            if (items.isNotEmpty()) {
                dao.insertProducts(
                    items.mapIndexed { index, product ->
                        CachedProductEntity(
                            id = product.id,
                            position = index,
                            payloadJson = json.encodeToString(product),
                        )
                    },
                )
            }
        }
    }

    private suspend fun saveCategories(items: List<Category>) {
        database.withTransaction {
            dao.clearCategories()
            if (items.isNotEmpty()) {
                dao.insertCategories(
                    items.mapIndexed { index, category ->
                        CachedCategoryEntity(
                            id = category.id,
                            position = index,
                            payloadJson = json.encodeToString(category),
                        )
                    },
                )
            }
        }
    }

    private suspend fun saveBanners(items: List<Banner>) {
        database.withTransaction {
            dao.clearBanners()
            if (items.isNotEmpty()) {
                dao.insertBanners(
                    items.mapIndexed { index, banner ->
                        CachedBannerEntity(
                            id = banner.id,
                            position = index,
                            payloadJson = json.encodeToString(banner),
                        )
                    },
                )
            }
        }
    }

    private suspend fun saveVideos(items: List<SocialVideo>) {
        database.withTransaction {
            dao.clearVideos()
            if (items.isNotEmpty()) {
                dao.insertVideos(
                    items.mapIndexed { index, video ->
                        CachedVideoEntity(
                            id = video.id,
                            position = index,
                            payloadJson = json.encodeToString(video),
                        )
                    },
                )
            }
        }
    }
}
