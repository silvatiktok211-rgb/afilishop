package com.afilishop.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import com.afilishop.app.model.GiftPackage
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class CachedGift(val config: GiftPackage, val icon: File, val animation: File?)

class GiftPackageCache(context: Context) {
    private val root = File(context.applicationContext.cacheDir, "live-gifts-v1")
    private val lowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.let {
        it.isLowRamDevice || it.memoryClass <= 128
    } ?: false
    companion object {
        // Same package downloads coalesce, unrelated gifts no longer share a global lock.
        private val locks = Array(32) { Mutex() }
        private val network = Semaphore(2)
        private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS).build()
        const val MAX_ANIMATION = 40L * 1024 * 1024
        fun isManifest(url: String?) = url?.substringBefore('?')?.endsWith("/config.json") == true
        private fun lockFor(key: String) = locks[(key.hashCode() and Int.MAX_VALUE) % locks.size]
        private fun digest(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
        private fun sha(file: File): String {
            val hash = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(32768)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    hash.update(buffer, 0, count)
                }
            }
            return digest(hash.digest())
        }
    }

    suspend fun get(url: String, expectedId: String, expectedPrice: Int, metadataOnly: Boolean = false): CachedGift = withContext(Dispatchers.IO) {
        require(isManifest(url))
        val manifest = url.toHttpUrl()
        require(manifest.isHttps && manifest.username.isEmpty() && manifest.password.isEmpty() && manifest.query == null && manifest.fragment == null)
        val key = digest(MessageDigest.getInstance("SHA-256").digest(manifest.toString().toByteArray()))
        lockFor(key).withLock {
            val dir = File(root, key).apply { mkdirs() }
            fun sibling(name: String) = requireNotNull(manifest.resolve(name)).toString()
            suspend fun fetch(name: String, source: String, max: Long, expectedHash: String? = null, validate: (File) -> Unit = {}): File {
                val dest = File(dir, name)
                val marker = File(dir, "$name.ok")
                fun valid(file: File): Boolean = try {
                    require(file.isFile && file.length() in 1L..max)
                    if (expectedHash != null) require(sha(file).equals(expectedHash, ignoreCase = true))
                    // Only skip expensive media parsing after a validated atomic download.
                    val fingerprint = "${file.length()}:${file.lastModified()}:${expectedHash.orEmpty()}:3"
                    if (file != dest || !marker.isFile || marker.readText() != fingerprint) {
                        validate(file)
                        if (file == dest) marker.writeText(fingerprint)
                    }
                    true
                } catch (_: Exception) { false }
                if (valid(dest)) return dest
                marker.delete()
                dest.delete()
                require(StatFs(dir.absolutePath).availableBytes > max + 20L * 1024 * 1024)
                val partial = File(dir, "$name.part")
                try {
                    network.withPermit {
                        coroutineScope {
                            val call = client.newCall(Request.Builder().url(source).build())
                            // Cancelling the room or watchdog also cancels the actual HTTP call.
                            val cancelCall = launch(start = CoroutineStart.UNDISPATCHED) {
                                try { awaitCancellation() } finally { call.cancel() }
                            }
                            try {
                                call.execute().use { response ->
                                    require(response.isSuccessful)
                                    val body = requireNotNull(response.body)
                                    val declared = body.contentLength()
                                    require(declared <= max)
                                    body.byteStream().use { input ->
                                        partial.outputStream().use { output ->
                                            val buffer = ByteArray(32768)
                                            var total = 0L
                                            while (true) {
                                                ensureActive()
                                                val count = input.read(buffer)
                                                if (count < 0) break
                                                total += count
                                                require(total <= max)
                                                output.write(buffer, 0, count)
                                            }
                                            require(total > 0 && (declared < 0 || total == declared))
                                        }
                                    }
                                }
                            } finally { cancelCall.cancel() }
                        }
                    }
                    ensureActive()
                    require(valid(partial)) { "Invalid gift file: $name" }
                    require(partial.renameTo(dest))
                    marker.writeText("${dest.length()}:${dest.lastModified()}:${expectedHash.orEmpty()}:3")
                    return dest
                } finally { partial.delete() }
            }
            val configFile = fetch("config.json", url, 32768) { GiftPackage.parse(it.readText()) }
            val cfg = GiftPackage.parse(configFile.readText())
            require(cfg.id == expectedId && cfg.priceCoins == expectedPrice)
            require(manifest.pathSegments.dropLast(1).lastOrNull() == "v${cfg.version}") { "Manifest must use immutable version path" }
            val icon = fetch("icon.png", sibling("icon.png"), 2L * 1024 * 1024, cfg.sha256["icon.png"], GiftMediaValidation::icon)
            var animation: File? = null
            if (!cfg.small && !metadataOnly) {
                val variants = if (lowRam) listOfNotNull(cfg.lite, cfg.animation) else listOfNotNull(cfg.animation, cfg.lite)
                var failure: Exception? = null
                for (name in variants) {
                    try {
                        animation = fetch(name, sibling(name), MAX_ANIMATION, cfg.sha256[name]) { GiftMediaValidation.animation(it, name, cfg) }
                        break
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { failure = e }
                }
                if (animation == null) throw (failure ?: IllegalArgumentException("Missing animation"))
            }
            dir.setLastModified(System.currentTimeMillis())
            trim(dir)
            CachedGift(cfg, icon, animation)
        }
    }

    private fun trim(current: File) {
        val dirs = root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.lastModified() }.orEmpty()
        var bytes = dirs.sumOf { d -> d.listFiles()?.sumOf { it.length() } ?: 0L }
        for (old in dirs) {
            if (bytes <= 256L * 1024 * 1024) break
            if (old == current || System.currentTimeMillis() - old.lastModified() < 120000) continue
            val lock = lockFor(old.name)
            if (!lock.tryLock()) continue
            try {
                if (System.currentTimeMillis() - old.lastModified() < 120000) continue
                val size = old.listFiles()?.sumOf { it.length() } ?: 0L
                if (old.deleteRecursively()) bytes -= size
            } finally { lock.unlock() }
        }
    }
}
