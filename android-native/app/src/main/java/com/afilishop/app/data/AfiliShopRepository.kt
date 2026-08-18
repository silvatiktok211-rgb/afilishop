package com.afilishop.app.data

import com.afilishop.app.BuildConfig
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.ChatMessage
import com.afilishop.app.model.ChatMessageInsert
import com.afilishop.app.model.Conversation
import com.afilishop.app.model.LiveGift
import com.afilishop.app.model.LiveRoom
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.NotificationPreferences
import com.afilishop.app.model.NotificationPreferencesPayload
import com.afilishop.app.model.NotificationReadUpdate
import com.afilishop.app.model.PlayBillingActivationRequest
import com.afilishop.app.model.PushTokenPayload
import com.afilishop.app.model.UserRole
import com.afilishop.app.model.UserSubscription
import com.afilishop.app.model.AuthUser
import com.afilishop.app.model.Banner
import com.afilishop.app.model.Category
import com.afilishop.app.model.HomePayload
import com.afilishop.app.model.Product
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SignInRequest
import com.afilishop.app.model.SignUpRequest
import com.afilishop.app.model.SocialVideo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AfiliShopRepository {
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val client = HttpClient(Android) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false })
        }
        expectSuccess = false
    }

    var session: AuthSession? = null
        private set

    suspend fun loadHome(): HomePayload {
        if (!configured) return DemoData.home
        return runCatching {
            val products = getTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id",
                "order" to "priority_tier.desc,created_at.desc",
                "limit" to "120"
            ))
            val categories = getTable<Category>("categories", mapOf("select" to "id,name,slug,icon", "order" to "name.asc"))
            val banners = getTable<Banner>("banners", mapOf("select" to "id,type,media_url,title,subtitle,link_url", "is_active" to "eq.true", "order" to "sort_order.asc"))
            HomePayload(products, categories, banners)
        }.getOrElse { DemoData.home }
    }

    suspend fun searchProducts(query: String): List<Product> {
        if (query.isBlank()) return loadHome().products
        if (!configured) return DemoData.home.products.filter { it.title.contains(query, ignoreCase = true) }
        return runCatching {
            getTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url",
                "title" to "ilike.*${query.trim()}*",
                "order" to "created_at.desc",
                "limit" to "60"
            ))
        }.getOrElse { emptyList() }
    }

    suspend fun getProduct(id: String): Product? {
        if (!configured) return DemoData.home.products.firstOrNull { it.id == id }
        return runCatching {
            getTable<Product>("products", mapOf(
                "select" to "id,title,description,price,currency,image_url,images,affiliate_url,original_affiliate_url,old_price,discount_percentage,free_shipping,category_id",
                "id" to "eq.$id",
                "limit" to "1"
            )).firstOrNull()
        }.getOrNull()
    }

    suspend fun loadVideos(): List<SocialVideo> {
        if (!configured) return DemoData.videos
        return runCatching {
            getTable<SocialVideo>("social_videos", mapOf(
                "select" to "id,video_url,thumbnail_url,caption,product_id,user_id,likes_count,comments_count,created_at",
                "is_published" to "eq.true",
                "order" to "created_at.desc",
                "limit" to "40"
            ))
        }.getOrElse { DemoData.videos }
    }

    suspend fun signIn(email: String, password: String): Result<AuthSession> = runCatching {
        require(configured) { "Configure SUPABASE_URL e SUPABASE_ANON_KEY para autenticar." }
        val response = client.post("$supabaseUrl/auth/v1/token?grant_type=password") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(SignInRequest(email, password))
        }
        if (response.status != HttpStatusCode.OK) error("Não foi possível entrar (${response.status.value}).")
        response.body<AuthSession>().also { session = it }
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<AuthSession?> = runCatching {
        require(configured) { "Configure SUPABASE_URL e SUPABASE_ANON_KEY para cadastrar." }
        val response = client.post("$supabaseUrl/auth/v1/signup") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(SignUpRequest(email, password, mapOf("display_name" to displayName)))
        }
        if (response.status.value !in 200..299) error("Não foi possível criar a conta (${response.status.value}).")
        if (response.bodyAsText().isBlank()) null else response.body<AuthSession>().also { session = it }
    }

    suspend fun isAdmin(userId: String): Boolean {
        if (!configured || userId.isBlank()) return false
        return runCatching { getTable<UserRole>("user_roles", mapOf("select" to "user_id,role", "user_id" to "eq.$userId", "role" to "eq.admin", "limit" to "1")).isNotEmpty() }.getOrDefault(false)
    }

    suspend fun loadNotifications(userId: String): List<NotificationItem> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            getTable<NotificationItem>("notifications", mapOf("select" to "id,title,body,type,link,is_read,created_at", "user_id" to "eq.$userId", "order" to "created_at.desc", "limit" to "60"))
        }.getOrElse { emptyList() }
    }

    suspend fun registerPushToken(userId: String, token: String): Boolean {
        if (!configured || userId.isBlank() || token.isBlank()) return false
        return postTable("user_push_tokens", PushTokenPayload(userId, token, "android"), onConflict = "token")
    }

    suspend fun updateNotificationPreferences(userId: String, pushEnabled: Boolean, emailEnabled: Boolean): Boolean {
        if (!configured || userId.isBlank()) return false
        return upsertTable("notification_preferences", NotificationPreferencesPayload(userId, pushEnabled, emailEnabled), onConflict = "user_id")
    }

    suspend fun markNotificationRead(id: String): Boolean {
        if (!configured || id.isBlank()) return false
        val response = client.post("$supabaseUrl/rest/v1/notifications") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", "return=minimal")
            url.parameters.append("id", "eq.$id")
            setBody(Json.encodeToString(NotificationReadUpdate()))
        }
        return response.status.value in 200..299
    }

    suspend fun uploadObject(bucket: String, path: String, bytes: ByteArray, contentType: String): String? {
        if (!configured || bucket.isBlank() || path.isBlank() || bytes.isEmpty()) return null
        val response = client.post("$supabaseUrl/storage/v1/object/$bucket/$path") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", contentType)
            header("x-upsert", "false")
            setBody(bytes)
        }
        return if (response.status.value in 200..299) "$supabaseUrl/storage/v1/object/public/$bucket/$path" else null
    }

    suspend fun listConversations(userId: String): List<Conversation> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            val a = getTable<Conversation>("conversations", mapOf("select" to "id,user_a,user_b,status,last_message_preview,last_message_at", "user_a" to "eq.$userId", "order" to "last_message_at.desc", "limit" to "50"))
            val b = getTable<Conversation>("conversations", mapOf("select" to "id,user_a,user_b,status,last_message_preview,last_message_at", "user_b" to "eq.$userId", "order" to "last_message_at.desc", "limit" to "50"))
            (a + b).distinctBy { it.id }.sortedByDescending { it.lastMessageAt.orEmpty() }
        }.getOrElse { emptyList() }
    }

    suspend fun listMessages(conversationId: String): List<ChatMessage> {
        if (!configured || conversationId.isBlank()) return emptyList()
        return runCatching {
            getTable<ChatMessage>("messages", mapOf("select" to "id,conversation_id,sender_id,content,media_url,created_at,is_flagged", "conversation_id" to "eq.$conversationId", "order" to "created_at.asc", "limit" to "200"))
        }.getOrElse { emptyList() }
    }

    suspend fun sendMessage(conversationId: String, senderId: String, content: String): Boolean {
        if (!configured || conversationId.isBlank() || senderId.isBlank() || content.isBlank()) return false
        return postTable("messages", ChatMessageInsert(conversationId, senderId, content))
    }

    suspend fun listLiveRooms(): List<LiveRoom> {
        if (!configured) return emptyList()
        return runCatching { getTable<LiveRoom>("lives", mapOf("select" to "id,title,host_id,is_live,started_at,viewer_count", "is_live" to "eq.true", "order" to "started_at.desc", "limit" to "40")) }.getOrElse { emptyList() }
    }

    suspend fun listLiveGifts(): List<LiveGift> {
        if (!configured) return emptyList()
        return runCatching { getTable<LiveGift>("live_gifts", mapOf("select" to "id,name,emoji,image_url,cost_points,is_active", "is_active" to "eq.true", "order" to "sort_order.asc", "limit" to "60")) }.getOrElse { emptyList() }
    }

    suspend fun activatePlayBilling(sku: String, purchaseToken: String): Result<String> = runCatching {
        val token = session?.accessToken ?: error("Faça login para ativar o plano VIP.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/billing/activate") {
            header("Authorization", "Bearer $token")
            header("Content-Type", "application/json")
            setBody(Json.encodeToString(PlayBillingActivationRequest(sku, purchaseToken)))
        }
        if (response.status.value !in 200..299) error(response.bodyAsText().ifBlank { "Falha ao ativar o plano VIP." })
        response.bodyAsText()
    }

    suspend fun loadSubscription(userId: String): UserSubscription? {
        if (!configured || userId.isBlank()) return null
        return runCatching { getTable<UserSubscription>("user_subscriptions", mapOf("select" to "tier,status,expires_at,slots_total,slots_used", "user_id" to "eq.$userId", "limit" to "1")).firstOrNull() }.getOrNull()
    }

    private suspend inline fun <reified T> postTable(table: String, payload: T, onConflict: String? = null): Boolean {
        val response = client.post("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", if (onConflict == null) "return=minimal" else "resolution=merge-duplicates,return=minimal")
            onConflict?.let { url.parameters.append("on_conflict", it) }
            setBody(Json.encodeToString(payload))
        }
        return response.status.value in 200..299
    }

    private suspend inline fun <reified T> upsertTable(table: String, payload: T, onConflict: String): Boolean = postTable(table, payload, onConflict)

    fun signOut() { session = null }

    private suspend inline fun <reified T> getTable(table: String, params: Map<String, String>): List<T> {
        val response = client.get("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            params.forEach { (key, value) -> url.parameters.append(key, value) }
        }
        if (response.status.value !in 200..299) error("Supabase ${response.status.value}")
        return response.body()
    }
}

private object DemoData {
    private val imageA = "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=900&q=80"
    private val imageB = "https://images.unsplash.com/photo-1542291026-7eec264c27ff?w=900&q=80"
    private val imageC = "https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=900&q=80"
    private val imageD = "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=900&q=80"

    val home = HomePayload(
        products = listOf(
            Product("demo-watch", "Relógio inteligente com monitoramento", 189.90, imageUrl = imageA, oldPrice = 249.90, discountPercentage = 24.0, freeShipping = true, affiliateUrl = "https://mercadolivre.com.br/"),
            Product("demo-shoe", "Tênis casual urbano edição especial", 219.90, imageUrl = imageB, oldPrice = 299.90, discountPercentage = 27.0, freeShipping = true, affiliateUrl = "https://mercadolivre.com.br/"),
            Product("demo-coffee", "Cafeteira compacta para espresso", 329.00, imageUrl = imageC, freeShipping = true, affiliateUrl = "https://mercadolivre.com.br/"),
            Product("demo-headphone", "Fone Bluetooth com cancelamento de ruído", 159.90, imageUrl = imageD, oldPrice = 199.90, discountPercentage = 20.0, affiliateUrl = "https://mercadolivre.com.br/")
        ),
        categories = listOf(
            Category("1", "Eletrônicos", "eletronicos", "devices"),
            Category("2", "Casa", "casa", "home"),
            Category("3", "Moda", "moda", "checkroom"),
            Category("4", "Beleza", "beleza", "face"),
            Category("5", "Ofertas", "ofertas", "local_offer")
        )
    )

    val videos = listOf(
        SocialVideo("demo-video-1", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4", caption = "Achados que valem a pena hoje", likesCount = 128, commentsCount = 14),
        SocialVideo("demo-video-2", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4", caption = "Oferta selecionada pelos nossos criadores", likesCount = 92, commentsCount = 8)
    )
}
