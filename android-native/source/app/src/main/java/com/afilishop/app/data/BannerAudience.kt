package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal class BannerAudience(context: Context) {
    private val sessions = SessionStore(context)
    private val prefs = context.getSharedPreferences("banner_audience", Context.MODE_PRIVATE)
    private val guest = synchronized(BannerAudience::class.java) {
        prefs.getString("installation", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("installation", it).apply()
        }
    }

    suspend fun count(id: String, media: String, record: Boolean): Long? = withContext(Dispatchers.IO) {
        try {
            val token = sessions.read()?.accessToken ?: BuildConfig.SUPABASE_ANON_KEY
            val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/rpc/banner_audience_count"
            val connection = URL(endpoint).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                connection.setRequestProperty("Authorization", "Bearer $token")
                val payload = JSONObject().put("banner_id", id).put("media", media)
                    .put("guest", guest).put("record_view", record)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode in 200..299)
                    connection.inputStream.bufferedReader().use { it.readText().trim().toLongOrNull() }
                else null
            } finally { connection.disconnect() }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
}
