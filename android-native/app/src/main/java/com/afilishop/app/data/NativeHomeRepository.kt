package com.afilishop.app.data

import com.afilishop.app.BuildConfig
import com.afilishop.app.model.Banner
import com.afilishop.app.model.Category
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

@Serializable
data class NativeSettingRow(
    val key: String,
    val value: JsonElement,
)

@Serializable
data class PremiumHomeProduct(
    val id: String,
    @SerialName("ml_item_id") val mlItemId: String? = null,
    @SerialName("affiliate_link") val affiliateLink: String? = null,
    @SerialName("original_affiliate_url") val originalAffiliateUrl: String? = null,
    val title: String,
    @SerialName("current_price") val currentPrice: Double? = null,
    @SerialName("original_price") val originalPrice: Double? = null,
    @SerialName("discount_percentage") val discountPercentage: Double? = null,
    val thumbnail: String? = null,
    @SerialName("user_id") val userId: String? = null,
)

data class NativeHomeSnapshot(
    val products: List<Product> = emptyList(),
    val categories: List<Category> = emptyList(),
    val banners: List<Banner> = emptyList(),
    val contentSettings: Map<String, JsonElement> = emptyMap(),
    val siteSettings: Map<String, JsonElement> = emptyMap(),
    val premiumProducts: List<PremiumHomeProduct> = emptyList(),
    val premiumVideos: List<SocialVideo> = emptyList(),
)

/**
 * Fonte de dados da Home nativa.
 *
 * A regra é simples: o site/ADM e o app compartilham o mesmo Supabase. Nada de
 * manter uma segunda vitrine fixa dentro do APK. O catálogo é paginado até o
 * fim para que o Android enxergue os mesmos produtos publicados no site.
 */
class NativeHomeRepository {
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private val client = HttpClient(Android) {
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

    suspend fun load(): NativeHomeSnapshot {
        if (!configured) return NativeHomeSnapshot()

        return coroutineScope {
            val products = async { loadAllProducts() }
            val categories = async {
                getRows<Category>(
                    table = "categories",
                    select = "id,name,slug,icon",
                    params = mapOf("order" to "name.asc"),
                )
            }
            val banners = async {
                getRows<Banner>(
                    table = "banners",
                    select = "id,type,media_url,title,subtitle,link_url",
                    params = mapOf(
                        "is_active" to "eq.true",
                        "order" to "sort_order.asc",
                    ),
                )
            }
            val contentSettings = async {
                getRows<NativeSettingRow>(
                    table = "content_settings",
                    select = "key,value",
                ).associate { it.key to it.value }
            }
            val siteSettings = async {
                getRows<NativeSettingRow>(
                    table = "site_settings",
                    select = "key,value",
                ).associate { it.key to it.value }
            }
            val premiumProducts = async {
                getRows<PremiumHomeProduct>(
                    table = "ml_products",
                    select = "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,user_id",
                    params = mapOf(
                        "availability" to "eq.true",
                        "order" to "last_updated.desc",
                        "limit" to "16",
                    ),
                )
            }
            val premiumVideos = async {
                getRows<SocialVideo>(
                    table = "social_videos",
                    select = "id,user_id,video_url,thumbnail_url,description,product_image,product_id,likes_count,comments_count,views_count,shares_count,created_at",
                    params = mapOf(
                        "is_active" to "eq.true",
                        "order" to "created_at.desc",
                        "limit" to "10",
                    ),
                )
            }

            NativeHomeSnapshot(
                products = products.await(),
                categories = categories.await(),
                banners = banners.await(),
                contentSettings = contentSettings.await(),
                siteSettings = siteSettings.await(),
                premiumProducts = premiumProducts.await(),
                premiumVideos = premiumVideos.await(),
            )
        }
    }

    private suspend fun loadAllProducts(): List<Product> {
        val pageSize = 500
        val result = ArrayList<Product>()
        var offset = 0

        while (true) {
            val page = getRows<Product>(
                table = "products",
                select = "id,title,price,currency,image_url,images,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,description,priority_tier,category_id,created_at",
                params = mapOf(
                    "order" to "priority_tier.desc,created_at.desc",
                    "limit" to pageSize.toString(),
                    "offset" to offset.toString(),
                ),
            )
            result += page
            if (page.size < pageSize) break
            offset += pageSize
        }

        return result.distinctBy { it.id }
    }

    private suspend inline fun <reified T> getRows(
        table: String,
        select: String,
        params: Map<String, String> = emptyMap(),
    ): List<T> {
        return runCatching {
            val response = client.get("$supabaseUrl/rest/v1/$table") {
                header("apikey", anonKey)
                parameter("select", select)
                params.forEach { (key, value) -> parameter(key, value) }
            }
            if (response.status.value !in 200..299) return@runCatching emptyList<T>()
            response.body<List<T>>()
        }.getOrElse { emptyList() }
    }
}
