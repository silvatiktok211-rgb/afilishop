package com.afilishop.app.data

import com.afilishop.app.BuildConfig
import com.afilishop.app.model.Product
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class ProductSearchRepository {
    companion object {
        private val searchCache = SearchSnapshotCache<Product>()

        fun cachedSnapshot(query: String, categoryId: String?): List<Product>? =
            searchCache.get(query, categoryId)

        fun cached(query: String, categoryId: String?): List<Product> =
            cachedSnapshot(query, categoryId).orEmpty()
    }
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val siteBaseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private val client = HttpClient(OkHttp) {
        engine {
            config {
                dns(AfiliShopDns)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 30_000
        }
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    explicitNulls = false
                },
            )
        }
        expectSuccess = false
    }

    suspend fun search(
        query: String,
        categoryId: String? = null,
        limit: Int = 1_000,
        fallback: List<Product> = emptyList(),
    ): List<Product> {
        val requested = limit.coerceIn(1, 5_000)
        searchCache.fresh(query, categoryId, requested)?.let { return it }
        val cached = searchCache.get(query, categoryId, requested) ?: fallback

        val result = resolveSearchResults(
            primary = {
                if (!configured) null else run {
                    val products = mutableListOf<Product>()
                    var offset = 0
                    while (products.size < requested) {
                        val pageSize = minOf(1_000, requested - products.size)
                        val response = client.get("$supabaseUrl/rest/v1/products") {
                            header("apikey", anonKey)
                            bearerAuth(anonKey)
                            url.parameters.append(
                                "select",
                                "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                            )
                            query.trim().takeIf { it.isNotBlank() }?.let {
                                url.parameters.append("title", "ilike.*$it*")
                            }
                            categoryId?.takeIf { it.isNotBlank() }?.let {
                                url.parameters.append("category_id", "eq.$it")
                            }
                            url.parameters.append("order", "priority_tier.desc,created_at.desc")
                            url.parameters.append("limit", pageSize.toString())
                            url.parameters.append("offset", offset.toString())
                        }

                        if (response.status.value !in 200..299) {
                            return@run products.takeIf { it.isNotEmpty() }?.toList()
                        }
                        val page = response.body<List<Product>>()
                        products += page
                        if (page.size < pageSize) break
                        offset += page.size
                    }
                    products.toList()
                }
            },
            fallback = { loadSiteProducts(query, categoryId, requested) },
            cached = cached,
            onFresh = { searchCache.put(query, categoryId, requested, it) },
        )
        return result
    }

    private suspend fun loadSiteProducts(
        query: String,
        categoryId: String?,
        limit: Int,
    ): List<Product>? {
        if (siteBaseUrl.isBlank()) return null
        return run {
            val response = client.get("$siteBaseUrl/api/mobile/bootstrap") {
                header("Accept", "application/json")
            }
            if (response.status.value !in 200..299) return@run null

            val normalized = query.trim()
            response.body<BundledContentSnapshot>()
                .products
                .asSequence()
                .filter { normalized.isBlank() || it.title.contains(normalized, ignoreCase = true) }
                .filter { categoryId.isNullOrBlank() || it.categoryId == categoryId }
                .take(limit.coerceIn(1, 5_000))
                .toList()
        }
    }

    fun close() {
        client.close()
    }
}

