package com.example.tools

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.webkit.WebResourceResponse
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Native disk cache for OpenStreetMap & Esri World Imagery map tiles.
 * Serves cached tiles immediately when offline and enforces strict host/path validation.
 */
class MapTileCache(private val context: Context) {

    private val cacheRoot: File = File(context.cacheDir, "map_tiles").apply { mkdirs() }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isTileUrl(host: String): Boolean {
        val h = host.lowercase()
        return h in ALLOWED_TILE_HOSTS
    }

    fun fetchOrServeCachedTile(url: String, host: String, path: String): WebResourceResponse {
        val key = buildSafeTileKey(host, path)
            ?: return emptyResponse(400, "Invalid tile path", "text/plain")
        val tileFile = File(cacheRoot, key.relativePath).also { file ->
            val resolved = file.canonicalPath
            val rootPath = cacheRoot.canonicalPath + File.separator
            if (!resolved.startsWith(rootPath)) {
                return emptyResponse(403, "Forbidden", "text/plain")
            }
        }

        val now = System.currentTimeMillis()
        val hasFreshCache = tileFile.exists() && tileFile.length() > 0 &&
            (now - tileFile.lastModified()) < TILE_TTL_MS

        if (hasFreshCache) {
            return WebResourceResponse(
                key.mimeType,
                null,
                tileFile.inputStream(),
            )
        }

        if (isNetworkOnline(context)) {
            val fetched = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body?.bytes() ?: return@use null
                    if (bytes.isEmpty() || bytes.size > MAX_SINGLE_TILE_BYTES) return@use null
                    val contentType = response.header("Content-Type")
                        ?.substringBefore(';')
                        ?.trim()
                        ?.ifBlank { key.mimeType }
                        ?: key.mimeType

                    tileFile.parentFile?.mkdirs()
                    val tempFile = File(tileFile.parentFile, "${tileFile.name}.tmp")
                    tempFile.writeBytes(bytes)
                    if (!tempFile.renameTo(tileFile)) {
                        tileFile.writeBytes(bytes)
                        tempFile.delete()
                    }
                    trimCacheIfNeeded()
                    contentType to bytes
                }
            }.getOrNull()

            if (fetched != null) {
                return WebResourceResponse(
                    fetched.first,
                    null,
                    ByteArrayInputStream(fetched.second),
                )
            }
        }

        // Offline or network error fallback: serve stale cached tile if present
        if (tileFile.exists() && tileFile.length() > 0) {
            return WebResourceResponse(
                key.mimeType,
                null,
                tileFile.inputStream(),
            )
        }

        return emptyResponse(503, "Tile unavailable offline", "text/plain")
    }

    fun getCacheStats(): MapCacheStats {
        var totalBytes = 0L
        var tileCount = 0
        if (cacheRoot.exists()) {
            cacheRoot.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".tile") }
                .forEach { file ->
                    totalBytes += file.length()
                    tileCount += 1
                }
        }
        return MapCacheStats(bytes = totalBytes, tileCount = tileCount)
    }

    fun clearCache() {
        runCatching {
            if (cacheRoot.exists()) {
                cacheRoot.deleteRecursively()
            }
            cacheRoot.mkdirs()
        }
    }

    private fun trimCacheIfNeeded() {
        val stats = getCacheStats()
        if (stats.bytes <= MAX_CACHE_BYTES) return
        val files = cacheRoot.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".tile") }
            .sortedBy { it.lastModified() }
            .toList()
        var current = stats.bytes
        for (file in files) {
            if (current <= MAX_CACHE_BYTES * 0.8) break
            val len = file.length()
            if (file.delete()) current -= len
        }
    }

    private fun buildSafeTileKey(host: String, path: String): TileKey? {
        val h = host.lowercase()
        val segments = path.split('/').filter { it.isNotBlank() }
        return when {
            h.endsWith("tile.openstreetmap.org") && segments.size == 3 -> {
                val z = segments[0].takeIf { it.all(Char::isDigit) } ?: return null
                val x = segments[1].takeIf { it.all(Char::isDigit) } ?: return null
                val y = segments[2].removeSuffix(".png").takeIf { it.all(Char::isDigit) } ?: return null
                TileKey("osm/$z/$x/$y.tile", "image/png")
            }
            h == "server.arcgisonline.com" && segments.size >= 4 -> {
                val z = segments[segments.size - 3].takeIf { it.all(Char::isDigit) } ?: return null
                val y = segments[segments.size - 2].takeIf { it.all(Char::isDigit) } ?: return null
                val x = segments[segments.size - 1].takeIf { it.all(Char::isDigit) } ?: return null
                TileKey("sat/$z/$x/$y.tile", "image/jpeg")
            }
            else -> null
        }
    }

    private fun emptyResponse(code: Int, reason: String, mime: String): WebResourceResponse {
        return WebResourceResponse(
            mime,
            "UTF-8",
            code,
            reason,
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0)),
        )
    }

    private data class TileKey(val relativePath: String, val mimeType: String)

    companion object {
        private const val USER_AGENT = "SRWakePact/1.0 (Android)"
        private const val TILE_TTL_MS = 14L * 24L * 60L * 60L * 1000L
        private const val MAX_CACHE_BYTES = 50L * 1024L * 1024L
        private const val MAX_SINGLE_TILE_BYTES = 2 * 1024 * 1024

        private val ALLOWED_TILE_HOSTS = setOf(
            "tile.openstreetmap.org",
            "a.tile.openstreetmap.org",
            "b.tile.openstreetmap.org",
            "c.tile.openstreetmap.org",
            "server.arcgisonline.com",
        )

        fun isNetworkOnline(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
                val network = cm.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }.getOrDefault(false)
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}

data class MapCacheStats(
    val bytes: Long = 0L,
    val tileCount: Int = 0,
)
