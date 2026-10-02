package com.afilishop.app.data

import com.afilishop.app.model.Product
import java.util.concurrent.ConcurrentHashMap

// Share the application's authenticated loader, including its refresh-token lock.
class FavoriteProductsRepository(private val loadProducts: suspend () -> List<Product>) {
    companion object {
        private val cache = ConcurrentHashMap<String, List<Product>>()

        fun cached(userId: String?): List<Product> =
            userId?.takeIf(String::isNotBlank)?.let(cache::get).orEmpty()
    }

    suspend fun load(userId: String): List<Product> {
        if (userId.isBlank()) return emptyList()
        return loadProducts().also { cache[userId] = it }
    }
}
