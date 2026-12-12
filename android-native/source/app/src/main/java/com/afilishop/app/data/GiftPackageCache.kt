package com.afilishop.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import com.afilishop.app.model.GiftPackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class CachedGift(val config: GiftPackage, val icon: File, val animation: File?)

/** Versioned HTTPS manifests are immutable. No downloads or parsing on the UI thread. */
class GiftPackageCache(context: Context) {
    private val root = File(context.applicationContext.cacheDir, "live-gifts-v1")
    private val lowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).let {
        it.isLowRamDevice || it.memoryClass <= 128
    }
    companion object {
        private val lock = Mutex()
        private val client = OkHttpClient.Builder().followRedirects(false)
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS).build()
        const val MAX_ANIMATION = 40L * 1024 * 1024
        fun isManifest(url: String?) = url?.substringBefore('?')?.endsWith("/config.json") == true
    }
    suspend fun get(url: String, expectedId: String, expectedPrice: Int, metadataOnly: Boolean = false): CachedGift = withContext(Dispatchers.IO) {
        require(isManifest(url))
        val manifest = url.toHttpUrl()
        require(manifest.isHttps && manifest.username.isEmpty() && manifest.password.isEmpty() && manifest.query == null)
        val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
        lock.withLock {
            val dir = File(root, key).apply { mkdirs() }
            val configFile = File(dir, "config.json")
            fun sibling(name: String) = requireNotNull(manifest.resolve(name)).toString()
            suspend fun fetch(name: String, source: String, max: Long): File {
                val dest = File(dir, name)
                if (dest.isFile && dest.length() in 1L..max) return dest
                require(StatFs(dir.absolutePath).availableBytes > max + 20L * 1024 * 1024)
                val partial = File(dir, "$name.part")
                try {
                    client.newCall(Request.Builder().url(source).build()).execute().use { response ->
                        require(response.isSuccessful)
                        val body = requireNotNull(response.body)
                        require(body.contentLength() <= max)
                        body.byteStream().use { input ->
                            partial.outputStream().use { output ->
                                val buffer = ByteArray(32768)
                                var total = 0L
                                while (true) {
                                    kotlin.coroutines.coroutineContext.ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    require(total <= max)
                                    output.write(buffer, 0, count)
                                }
                                require(total > 0)
                            }
                        }
                    }
                    require(partial.renameTo(dest))
                    return dest
                } finally { partial.delete() }
            }
            fetch("config.json", url, 32768)
            val cfg = try { GiftPackage.parse(configFile.readText()) } catch (e: Exception) { configFile.delete(); throw e }
            require(cfg.id == expectedId && cfg.priceCoins == expectedPrice)
            val icon = fetch("icon.png", sibling("icon.png"), 2L * 1024 * 1024)
            val name = if (cfg.small || metadataOnly) null else if (lowRam && cfg.lite != null) cfg.lite else cfg.animation
            val anim = name?.let { fetch(it, sibling(it), MAX_ANIMATION) }
            dir.setLastModified(System.currentTimeMillis())
            // Bounded disk usage; do not evict files from this package.
            val dirs = root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.lastModified() }.orEmpty()
            var bytes = dirs.sumOf { d -> d.listFiles()?.sumOf { it.length() } ?: 0L }
            for (old in dirs) {
                if (bytes <= 256L * 1024 * 1024) break
                if (old == dir || System.currentTimeMillis() - old.lastModified() < 120000) continue
                val size = old.listFiles()?.sumOf { it.length() } ?: 0L
                if (old.deleteRecursively()) bytes -= size
            }
            CachedGift(cfg, icon, anim)
        }
    }
}
