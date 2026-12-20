package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.mapDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wakepact_maps",
)

data class SavedMapPlace(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val createdAt: Long = System.currentTimeMillis(),
)

data class MapPlaceSearchResult(
    val displayName: String,
    val lat: Double,
    val lng: Double,
)

data class MapUiData(
    val lastLat: Double = DEFAULT_LAT,
    val lastLng: Double = DEFAULT_LNG,
    val lastZoom: Int = DEFAULT_ZOOM,
    val bookmarks: List<SavedMapPlace> = emptyList(),
) {
    companion object {
        const val DEFAULT_LAT = 13.0827
        const val DEFAULT_LNG = 80.2707
        const val DEFAULT_ZOOM = 12
    }
}

class MapStore(private val context: Context) {

    private object Keys {
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LNG = doublePreferencesKey("last_lng")
        val LAST_ZOOM = intPreferencesKey("last_zoom")
        val BOOKMARKS_JSON = stringPreferencesKey("bookmarks_json")
    }

    val mapDataFlow: Flow<MapUiData> = context.mapDataStore.data.map { prefs ->
        val lat = prefs[Keys.LAST_LAT]?.takeIf { it.isFinite() } ?: MapUiData.DEFAULT_LAT
        val lng = prefs[Keys.LAST_LNG]?.takeIf { it.isFinite() } ?: MapUiData.DEFAULT_LNG
        val zoom = (prefs[Keys.LAST_ZOOM] ?: MapUiData.DEFAULT_ZOOM).coerceIn(2, 19)
        val bookmarks = parseBookmarks(prefs[Keys.BOOKMARKS_JSON].orEmpty())
        MapUiData(
            lastLat = lat,
            lastLng = lng,
            lastZoom = zoom,
            bookmarks = bookmarks,
        )
    }

    suspend fun saveLastViewport(lat: Double, lng: Double, zoom: Int) {
        if (!lat.isFinite() || !lng.isFinite()) return
        context.mapDataStore.edit { prefs ->
            prefs[Keys.LAST_LAT] = lat.coerceIn(-85.0, 85.0)
            prefs[Keys.LAST_LNG] = lng.coerceIn(-180.0, 180.0)
            prefs[Keys.LAST_ZOOM] = zoom.coerceIn(2, 19)
        }
    }

    suspend fun addBookmark(name: String, lat: Double, lng: Double) {
        val cleanName = name.trim().take(60).ifBlank { "Saved Pin" }
        if (!lat.isFinite() || !lng.isFinite()) return
        context.mapDataStore.edit { prefs ->
            val current = parseBookmarks(prefs[Keys.BOOKMARKS_JSON].orEmpty()).toMutableList()
            current.add(
                0,
                SavedMapPlace(
                    id = UUID.randomUUID().toString(),
                    name = cleanName,
                    lat = lat.coerceIn(-85.0, 85.0),
                    lng = lng.coerceIn(-180.0, 180.0),
                )
            )
            prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(current.take(50))
        }
    }

    suspend fun deleteBookmark(id: String) {
        context.mapDataStore.edit { prefs ->
            val filtered = parseBookmarks(prefs[Keys.BOOKMARKS_JSON].orEmpty())
                .filterNot { it.id == id }
            prefs[Keys.BOOKMARKS_JSON] = encodeBookmarks(filtered)
        }
    }

    private fun parseBookmarks(raw: String): List<SavedMapPlace> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lng = obj.optDouble("lng", Double.NaN)
                    if (!lat.isFinite() || !lng.isFinite()) continue
                    add(
                        SavedMapPlace(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = obj.optString("name", "Saved Pin"),
                            lat = lat,
                            lng = lng,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeBookmarks(items: List<SavedMapPlace>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("lat", item.lat)
                    put("lng", item.lng)
                    put("createdAt", item.createdAt)
                }
            )
        }
        return arr.toString()
    }
}

object NominatimGeocoder {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String): Result<List<MapPlaceSearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        runCatching {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search?format=json&limit=5&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SRWakePact/1.0 (Android)")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Search returned HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val arr = JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                        val lng = obj.optString("lon").toDoubleOrNull() ?: continue
                        if (!lat.isFinite() || !lng.isFinite()) continue
                        add(
                            MapPlaceSearchResult(
                                displayName = obj.optString("display_name", "$lat, $lng"),
                                lat = lat,
                                lng = lng,
                            )
                        )
                    }
                }
            }
        }
    }
}
