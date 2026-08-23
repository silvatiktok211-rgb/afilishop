package com.afilishop.app.data

import com.afilishop.app.BuildConfig
import com.afilishop.app.model.SettingRow
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Public, read-only configuration controlled by the AfiliShop web admin.
 *
 * The native app must not duplicate business/content settings that the admin
 * already controls. This repository reads only public keys through the Supabase
 * anon key; privileged credentials never enter the APK.
 */
object AdminControlRepository {
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private val client = HttpClient(Android) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false })
        }
        expectSuccess = false
    }

    suspend fun load(): AdminControlSnapshot {
        if (!configured) return AdminControlSnapshot()

        val content = runCatching {
            getSettings(
                table = "content_settings",
                keyFilter = null,
            )
        }.getOrDefault(emptyMap())

        val site = runCatching {
            getSettings(
                table = "site_settings",
                keyFilter = "in.(site_logo,whatsapp_config,app_icon_url)",
            )
        }.getOrDefault(emptyMap())

        return AdminControlSnapshot(
            contentSettings = content,
            siteSettings = site,
        )
    }

    private suspend fun getSettings(
        table: String,
        keyFilter: String?,
    ): Map<String, JsonElement> {
        val response = client.get("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            url.parameters.append("select", "key,value")
            keyFilter?.let { url.parameters.append("key", it) }
        }
        if (response.status.value !in 200..299) return emptyMap()
        return response.body<List<SettingRow>>().associate { it.key to it.value }
    }
}

data class AdminControlSnapshot(
    val contentSettings: Map<String, JsonElement> = emptyMap(),
    val siteSettings: Map<String, JsonElement> = emptyMap(),
)
