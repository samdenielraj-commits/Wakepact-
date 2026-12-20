package com.example.ui.screens.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Streetview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.MapPlaceSearchResult
import com.example.data.MapUiData
import com.example.data.NominatimGeocoder
import com.example.data.SavedMapPlace
import com.example.tools.MapCacheStats
import com.example.tools.MapTileCache
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private enum class MapLayerMode(val jsId: String, val label: String) {
    MAP("map", "Map"),
    SATELLITE("satellite", "Satellite"),
    STREET_VIEW("streetview", "Street View"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsToolView(
    mapData: MapUiData,
    tileCache: MapTileCache,
    onSaveViewport: (lat: Double, lng: Double, zoom: Int) -> Unit,
    onAddBookmark: (name: String, lat: Double, lng: Double) -> Unit,
    onDeleteBookmark: (id: String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current
    val scope = rememberCoroutineScope()

    var activeLayer by remember { mutableStateOf(MapLayerMode.MAP) }
    var isOnline by remember { mutableStateOf(MapTileCache.isNetworkOnline(context)) }
    var pinLat by remember { mutableDoubleStateOf(mapData.lastLat) }
    var pinLng by remember { mutableDoubleStateOf(mapData.lastLng) }
    var zoomLevel by remember { mutableIntStateOf(mapData.lastZoom) }
    var cacheStats by remember { mutableStateOf(MapCacheStats()) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<MapPlaceSearchResult>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var showSaveBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkNameDraft by remember { mutableStateOf("") }
    var showBookmarksSheet by remember { mutableStateOf(false) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webReady by remember { mutableStateOf(false) }

    val refreshCacheStats: () -> Unit = {
        scope.launch(Dispatchers.IO) {
            val stats = tileCache.getCacheStats()
            withContext(Dispatchers.Main) { cacheStats = stats }
        }
    }

    LaunchedEffect(Unit) {
        refreshCacheStats()
    }

    // Push layer and bookmark updates to Leaflet whenever ready
    LaunchedEffect(webReady, activeLayer) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (webReady && activeLayer != MapLayerMode.STREET_VIEW) {
            wv.evaluateJavascript("window.srMapApi && window.srMapApi.setLayer('${activeLayer.jsId}'); window.srMapApi.invalidateSize();", null)
        }
    }

    LaunchedEffect(webReady, mapData.bookmarks) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (webReady) {
            val payload = encodeBookmarksJson(mapData.bookmarks)
            wv.evaluateJavascript("window.srMapApi && window.srMapApi.setBookmarks($payload);", null)
        }
    }

    val fetchCurrentGpsLocation: () -> Unit = {
        statusMessage = "Getting GPS location..."
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            statusMessage = "Location permission denied — tap anywhere on the map to drop a pin."
        } else {
            requestDeviceLocation(
                context = context,
                onSuccess = { loc ->
                    pinLat = loc.latitude
                    pinLng = loc.longitude
                    zoomLevel = 16
                    onSaveViewport(loc.latitude, loc.longitude, 16)
                    webViewRef?.evaluateJavascript(
                        "window.srMapApi && window.srMapApi.setGpsLocation(${fmtCoord(loc.latitude)}, ${fmtCoord(loc.longitude)});",
                        null,
                    )
                    statusMessage = "Centered on your GPS location."
                },
                onFailure = { reason ->
                    statusMessage = reason
                },
            )
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchCurrentGpsLocation()
        } else {
            statusMessage = "Location permission denied — you can still search or tap the map to drop a pin."
        }
    }

    val runSearch: () -> Unit = {
        val q = searchQuery.trim()
        if (q.length >= 2) {
            isOnline = MapTileCache.isNetworkOnline(context)
            if (!isOnline) {
                searchResults = emptyList()
                statusMessage = "Offline — search requires internet. Use saved bookmarks or tap the cached map."
            } else {
                isSearching = true
                statusMessage = null
                scope.launch {
                    val result = NominatimGeocoder.search(q)
                    isSearching = false
                    result.onSuccess { list ->
                        searchResults = list
                        if (list.isEmpty()) statusMessage = "No places found for \"$q\"."
                    }.onFailure { err ->
                        searchResults = emptyList()
                        statusMessage = err.message ?: "Search unavailable right now."
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.removeJavascriptInterface("WakePactMap")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = 4.dp,
                bottom = contentPadding.calculateBottomPadding() + 8.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Offline Banner (shown whenever offline)
        if (!isOnline) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = semantic.warningContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.warning.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .testTag("maps_offline_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = semantic.warning,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Offline - Cached view only",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Last saved: ${fmtCoord(mapData.lastLat)}, ${fmtCoord(mapData.lastLng)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            isOnline = MapTileCache.isNetworkOnline(context)
                            if (isOnline) statusMessage = "Back online."
                        },
                        modifier = Modifier.testTag("maps_retry_network_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Recheck connection",
                            tint = semantic.warning,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Layer Switcher: Map / Satellite / Street View
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapLayerMode.entries.forEach { mode ->
                val icon = when (mode) {
                    MapLayerMode.MAP -> Icons.Rounded.Map
                    MapLayerMode.SATELLITE -> Icons.Rounded.SatelliteAlt
                    MapLayerMode.STREET_VIEW -> Icons.Rounded.Streetview
                }
                FilterChip(
                    selected = activeLayer == mode,
                    onClick = {
                        isOnline = MapTileCache.isNetworkOnline(context)
                        activeLayer = mode
                    },
                    label = {
                        Text(
                            text = mode.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("maps_layer_${mode.jsId}"),
                )
            }
        }

        // Search input + Pin Jump
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search place or address") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (isSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(
                        onClick = runSearch,
                        modifier = Modifier.testTag("maps_search_button"),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search location")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("maps_search_input"),
        )

        // Search results dropdown list
        if (searchResults.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(14.dp)),
            ) {
                Column {
                    searchResults.forEachIndexed { idx, result ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pinLat = result.lat
                                    pinLng = result.lng
                                    zoomLevel = 15
                                    searchResults = emptyList()
                                    bookmarkNameDraft = result.displayName.substringBefore(',').take(48)
                                    onSaveViewport(result.lat, result.lng, 15)
                                    if (activeLayer == MapLayerMode.STREET_VIEW) {
                                        activeLayer = MapLayerMode.MAP
                                    }
                                    webViewRef?.evaluateJavascript(
                                        "window.srMapApi && window.srMapApi.setViewAndPin(${fmtCoord(result.lat)}, ${fmtCoord(result.lng)}, 15);",
                                        null,
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = result.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (idx < searchResults.lastIndex) {
                            HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        // Main Map / Street View Container
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, semantic.cardBorder, RoundedCornerShape(20.dp)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Keep Leaflet WebView mounted so switching layers preserves center, zoom & cached tiles
                LeafletMapWebView(
                    initialLat = pinLat,
                    initialLng = pinLng,
                    initialZoom = zoomLevel,
                    bookmarks = mapData.bookmarks,
                    tileCache = tileCache,
                    onReady = { wv ->
                        webViewRef = wv
                        webReady = true
                    },
                    onPinDropped = { lat, lng ->
                        pinLat = lat
                        pinLng = lng
                        onSaveViewport(lat, lng, zoomLevel)
                        statusMessage = "Pin dropped at ${fmtCoord(lat)}, ${fmtCoord(lng)}"
                    },
                    onViewportChanged = { lat, lng, zoom ->
                        zoomLevel = zoom
                        onSaveViewport(lat, lng, zoom)
                    },
                    onTileCached = refreshCacheStats,
                    modifier = Modifier.fillMaxSize(),
                )

                // Street View overlay card
                if (activeLayer == MapLayerMode.STREET_VIEW) {
                    Surface(
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("maps_streetview_panel"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Rounded.Streetview else Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = if (isOnline) MaterialTheme.colorScheme.primary else semantic.warning,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (isOnline) "Street View Ready" else "Offline - Cached view only",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Coordinates: ${fmtCoord(pinLat)}, ${fmtCoord(pinLng)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isOnline) {
                                    "Launch interactive 360° street imagery for this pin directly in Google Street View."
                                } else {
                                    "Street View requires an active internet connection. Switch back to Map or Satellite to inspect cached tiles."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            if (isOnline) {
                                Button(
                                    onClick = { openStreetView(context, pinLat, pinLng) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("maps_launch_streetview_button"),
                                ) {
                                    Icon(Icons.Rounded.Streetview, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Open Street View")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { activeLayer = MapLayerMode.MAP },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Back to Cached Map")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Inline status message (GPS / Search / Pin drop feedback)
        if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Quick Actions Row: GPS, Save Bookmark, Bookmarks, Open in Google Maps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = {
                    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (hasFine || hasCoarse) {
                        fetchCurrentGpsLocation()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("maps_gps_button"),
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = "Current GPS location", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("GPS", maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    bookmarkNameDraft = ""
                    showSaveBookmarkDialog = true
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("maps_save_pin_button"),
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save bookmark", modifier = Modifier.size(18.dp))
            }

            OutlinedButton(
                onClick = { showBookmarksSheet = true },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("maps_bookmarks_button"),
            ) {
                Icon(Icons.Rounded.Bookmarks, contentDescription = "Saved locations", modifier = Modifier.size(18.dp))
                if (mapData.bookmarks.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${mapData.bookmarks.size}")
                }
            }

            Button(
                onClick = { openInGoogleMaps(context, pinLat, pinLng, bookmarkNameDraft.ifBlank { "SR WakePact Pin" }) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("maps_open_google_button"),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Google Maps", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Tile Cache Size & Clear Cache Bar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, semantic.cardBorder, RoundedCornerShape(14.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cache: ${MapTileCache.formatBytes(cacheStats.bytes)} (${cacheStats.tileCount} tiles)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("maps_cache_size_text"),
                    )
                    Text(
                        text = "Pin: ${fmtCoord(pinLat)}, ${fmtCoord(pinLng)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            tileCache.clearCache()
                            withContext(Dispatchers.Main) {
                                webViewRef?.clearCache(true)
                                cacheStats = MapCacheStats()
                                statusMessage = "Map tile cache cleared."
                            }
                        }
                    },
                    modifier = Modifier.testTag("maps_clear_cache_button"),
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear Cache")
                }
            }
        }
    }

    if (showSaveBookmarkDialog) {
        AlertDialog(
            onDismissRequest = { showSaveBookmarkDialog = false },
            title = { Text("Save Location Bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Coordinates: ${fmtCoord(pinLat)}, ${fmtCoord(pinLng)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = bookmarkNameDraft,
                        onValueChange = { bookmarkNameDraft = it.take(60) },
                        label = { Text("Place name") },
                        placeholder = { Text("Home, Gym, Office...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("maps_bookmark_name_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddBookmark(bookmarkNameDraft.ifBlank { "Saved Pin" }, pinLat, pinLng)
                        showSaveBookmarkDialog = false
                        statusMessage = "Location saved for offline access."
                    },
                    modifier = Modifier.testTag("maps_bookmark_confirm_button"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveBookmarkDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showBookmarksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBookmarksSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Saved Locations",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (mapData.bookmarks.isEmpty()) {
                    Text(
                        text = "No saved locations yet. Tap the map to drop a pin, then tap the bookmark button.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(mapData.bookmarks, key = { it.id }) { place ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        pinLat = place.lat
                                        pinLng = place.lng
                                        zoomLevel = 15
                                        bookmarkNameDraft = place.name
                                        onSaveViewport(place.lat, place.lng, 15)
                                        showBookmarksSheet = false
                                        if (activeLayer == MapLayerMode.STREET_VIEW) {
                                            activeLayer = MapLayerMode.MAP
                                        }
                                        webViewRef?.evaluateJavascript(
                                            "window.srMapApi && window.srMapApi.setViewAndPin(${fmtCoord(place.lat)}, ${fmtCoord(place.lng)}, 15);",
                                            null,
                                        )
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = semantic.awake,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${fmtCoord(place.lat)}, ${fmtCoord(place.lng)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteBookmark(place.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete ${place.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LeafletMapWebView(
    initialLat: Double,
    initialLng: Double,
    initialZoom: Int,
    bookmarks: List<SavedMapPlace>,
    tileCache: MapTileCache,
    onReady: (WebView) -> Unit,
    onPinDropped: (lat: Double, lng: Double) -> Unit,
    onViewportChanged: (lat: Double, lng: Double, zoom: Int) -> Unit,
    onTileCached: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AndroidView(
        modifier = modifier.testTag("maps_leaflet_webview"),
        factory = { ctx ->
            val bridge = object {
                @JavascriptInterface
                fun onPinDropped(lat: Double, lng: Double) {
                    if (lat.isFinite() && lng.isFinite()) {
                        scope.launch(Dispatchers.Main) { onPinDropped(lat, lng) }
                    }
                }

                @JavascriptInterface
                fun onViewportChanged(lat: Double, lng: Double, zoom: Int) {
                    if (lat.isFinite() && lng.isFinite()) {
                        scope.launch(Dispatchers.Main) { onViewportChanged(lat, lng, zoom) }
                    }
                }

                @JavascriptInterface
                fun onTileEvent() {
                    scope.launch(Dispatchers.Main) { onTileCached() }
                }
            }

            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false

                addJavascriptInterface(bridge, "WakePactMap")

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        val host = uri.host.orEmpty()
                        val path = uri.path.orEmpty()
                        if (host == "wakepact.local") {
                            return when (path) {
                                "/leaflet.js" -> WebResourceResponse(
                                    "application/javascript",
                                    "UTF-8",
                                    ctx.assets.open("maps/leaflet.js"),
                                )
                                "/leaflet.css" -> WebResourceResponse(
                                    "text/css",
                                    "UTF-8",
                                    ctx.assets.open("maps/leaflet.css"),
                                )
                                else -> null
                            }
                        }
                        if (tileCache.isTileUrl(host)) {
                            return tileCache.fetchOrServeCachedTile(uri.toString(), host, path)
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (view != null) {
                            onReady(view)
                            val bmPayload = encodeBookmarksJson(bookmarks)
                            view.evaluateJavascript(
                                "window.srMapApi && window.srMapApi.setViewAndPin(${fmtCoord(initialLat)}, ${fmtCoord(initialLng)}, $initialZoom); window.srMapApi && window.srMapApi.setBookmarks($bmPayload);",
                                null,
                            )
                        }
                    }
                }

                val html = context.assets.open("maps/index.html").bufferedReader().use { it.readText() }
                loadDataWithBaseURL("https://wakepact.local/", html, "text/html", "UTF-8", null)
            }
        },
    )
}

@SuppressLint("MissingPermission")
private fun requestDeviceLocation(
    context: Context,
    onSuccess: (Location) -> Unit,
    onFailure: (String) -> Unit,
) {
    val lm = context.getSystemService(LocationManager::class.java)
    if (lm == null) {
        onFailure("Location service unavailable on this device.")
        return
    }

    val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
    val networkEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
    if (!gpsEnabled && !networkEnabled) {
        onFailure("GPS is turned off — enable location services or tap the map to drop a pin.")
        return
    }

    val provider = if (gpsEnabled) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
    val lastKnown = runCatching {
        lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
    }.getOrNull()

    if (lastKnown != null) {
        onSuccess(lastKnown)
    }

    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lm.getCurrentLocation(
                provider,
                CancellationSignal(),
                ContextCompat.getMainExecutor(context),
            ) { location ->
                if (location != null) {
                    onSuccess(location)
                } else if (lastKnown == null) {
                    onFailure("Could not acquire GPS fix yet — try again or drop a pin.")
                }
            }
        } else {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(
                provider,
                object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        onSuccess(location)
                    }
                },
                Looper.getMainLooper(),
            )
        }
    }.onFailure {
        if (lastKnown == null) {
            onFailure("Could not read GPS location — try dropping a pin manually.")
        }
    }
}

private fun openInGoogleMaps(context: Context, lat: Double, lng: Double, label: String) {
    val encodedLabel = Uri.encode(label.take(40))
    val geoUri = Uri.parse("geo:${fmtCoord(lat)},${fmtCoord(lng)}?q=${fmtCoord(lat)},${fmtCoord(lng)}($encodedLabel)")
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching {
        context.startActivity(geoIntent)
        true
    }.getOrDefault(false)
    if (!opened) {
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${fmtCoord(lat)},${fmtCoord(lng)}")
        val webOpened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!webOpened) {
            Toast.makeText(context, "No maps app or browser available.", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun openStreetView(context: Context, lat: Double, lng: Double) {
    val svUri = Uri.parse("google.streetview:cbll=${fmtCoord(lat)},${fmtCoord(lng)}")
    val svIntent = Intent(Intent.ACTION_VIEW, svUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching {
        context.startActivity(svIntent)
        true
    }.getOrDefault(false)
    if (!opened) {
        val webUri = Uri.parse("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=${fmtCoord(lat)},${fmtCoord(lng)}")
        val webOpened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!webOpened) {
            Toast.makeText(context, "Street View is unavailable on this device.", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun encodeBookmarksJson(items: List<SavedMapPlace>): String {
    val arr = JSONArray()
    for (item in items) {
        arr.put(
            JSONObject().apply {
                put("name", item.name)
                put("lat", item.lat)
                put("lng", item.lng)
            }
        )
    }
    return arr.toString()
}

private fun fmtCoord(value: Double): String =
    String.format(Locale.US, "%.5f", value)
