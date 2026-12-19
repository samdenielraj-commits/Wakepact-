package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private data class WorldCityPreset(
    val zoneId: String,
    val city: String,
    val country: String,
)

private val CURATED_WORLD_CITIES = listOf(
    WorldCityPreset("America/New_York", "New York", "United States"),
    WorldCityPreset("America/Los_Angeles", "Los Angeles", "United States"),
    WorldCityPreset("America/Chicago", "Chicago", "United States"),
    WorldCityPreset("America/Toronto", "Toronto", "Canada"),
    WorldCityPreset("America/Sao_Paulo", "São Paulo", "Brazil"),
    WorldCityPreset("Europe/London", "London", "United Kingdom"),
    WorldCityPreset("Europe/Paris", "Paris", "France"),
    WorldCityPreset("Europe/Berlin", "Berlin", "Germany"),
    WorldCityPreset("Europe/Zurich", "Zurich", "Switzerland"),
    WorldCityPreset("Europe/Istanbul", "Istanbul", "Turkey"),
    WorldCityPreset("Africa/Cairo", "Cairo", "Egypt"),
    WorldCityPreset("Africa/Johannesburg", "Johannesburg", "South Africa"),
    WorldCityPreset("Asia/Dubai", "Dubai", "UAE"),
    WorldCityPreset("Asia/Kolkata", "Mumbai / Delhi", "India"),
    WorldCityPreset("Asia/Bangkok", "Bangkok", "Thailand"),
    WorldCityPreset("Asia/Singapore", "Singapore", "Singapore"),
    WorldCityPreset("Asia/Shanghai", "Shanghai", "China"),
    WorldCityPreset("Asia/Tokyo", "Tokyo", "Japan"),
    WorldCityPreset("Asia/Seoul", "Seoul", "South Korea"),
    WorldCityPreset("Australia/Sydney", "Sydney", "Australia"),
    WorldCityPreset("Pacific/Auckland", "Auckland", "New Zealand"),
)

@Composable
fun ClockScreen(
    worldClockZones: List<String>,
    use24HourFormat: Boolean,
    onAddZone: (String) -> Unit,
    onRemoveZone: (String) -> Unit,
    onResetZones: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAddSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val remainder = 1000L - (nowMillis % 1000L)
            delay(remainder.coerceIn(50L, 1000L))
        }
    }

    val localZone = remember { TimeZone.getDefault() }
    val cal = remember(nowMillis) {
        Calendar.getInstance(localZone).apply { timeInMillis = nowMillis }
    }
    val seconds = cal.get(Calendar.SECOND)
    val dateText = remember(nowMillis / 60_000L) {
        SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date(nowMillis))
    }
    val timeText = remember(nowMillis / 1000L, use24HourFormat) {
        val pattern = if (use24HourFormat) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(nowMillis))
    }
    val secondsText = remember(seconds) { String.format(Locale.getDefault(), "%02d", seconds) }
    val amPmText = remember(nowMillis / 60_000L, use24HourFormat) {
        if (use24HourFormat) "" else SimpleDateFormat("a", Locale.getDefault()).format(Date(nowMillis))
    }
    val localOffsetLabel = remember(localZone, nowMillis / 3_600_000L) {
        formatUtcOffset(localZone.getOffset(nowMillis))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("clock_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Live Local Seconds Clock Hero
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(28.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0f),
                                ),
                                radius = 560f,
                            )
                        )
                        .padding(vertical = 26.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatusPill(
                            text = "${localZone.getDisplayName(false, TimeZone.SHORT)} · $localOffsetLabel",
                            color = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            icon = Icons.Rounded.Public,
                        )

                        // Circular sweeping seconds ring with live digital time inside
                        val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        val sweepColor = MaterialTheme.colorScheme.primary
                        val dotColor = MaterialTheme.colorScheme.secondary
                        Box(
                            modifier = Modifier.size(228.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokePx = 7.dp.toPx()
                                val inset = strokePx / 2f + 6.dp.toPx()
                                val diameter = size.minDimension - inset * 2f
                                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                                val arcSize = Size(diameter, diameter)

                                drawArc(
                                    color = trackColor,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                                val sweep = (seconds / 60f) * 360f
                                if (sweep > 0f) {
                                    drawArc(
                                        color = sweepColor,
                                        startAngle = -90f,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                    )
                                }
                                // Subtle 12 tick markers
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val outerR = diameter / 2f - 10.dp.toPx()
                                for (i in 0 until 12) {
                                    val angleRad = Math.toRadians((i * 30 - 90).toDouble())
                                    val px = cx + (outerR * kotlin.math.cos(angleRad)).toFloat()
                                    val py = cy + (outerR * kotlin.math.sin(angleRad)).toFloat()
                                    drawCircle(
                                        color = if (i % 3 == 0) dotColor.copy(alpha = 0.7f) else trackColor,
                                        radius = if (i % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx(),
                                        center = Offset(px, py),
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.displayLarge.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = ":$secondsText",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                }
                                if (amPmText.isNotEmpty()) {
                                    Text(
                                        text = amPmText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // World Clock Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "World Clock",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${worldClockZones.size} saved ${if (worldClockZones.size == 1) "city" else "cities"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = { showAddSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("add_world_clock_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add City")
                }
            }
        }

        if (worldClockZones.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(22.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = "No world clocks added yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Add cities to track friends and teammates across time zones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onResetZones) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Default Cities")
                        }
                    }
                }
            }
        } else {
            items(worldClockZones, key = { it }) { zoneId ->
                WorldClockCard(
                    zoneId = zoneId,
                    nowMillis = nowMillis,
                    localZone = localZone,
                    use24HourFormat = use24HourFormat,
                    onRemove = { onRemoveZone(zoneId) },
                )
            }
        }
    }

    if (showAddSheet) {
        AddWorldCitySheet(
            existingZones = worldClockZones,
            onAdd = { zoneId ->
                onAddZone(zoneId)
                showAddSheet = false
            },
            onDismiss = { showAddSheet = false },
        )
    }
}

@Composable
private fun WorldClockCard(
    zoneId: String,
    nowMillis: Long,
    localZone: TimeZone,
    use24HourFormat: Boolean,
    onRemove: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val tz = remember(zoneId) { TimeZone.getTimeZone(zoneId) }
    val preset = remember(zoneId) { CURATED_WORLD_CITIES.firstOrNull { it.zoneId == zoneId } }
    val cityName = preset?.city ?: zoneId.substringAfterLast('/').replace('_', ' ')
    val shortCode = remember(tz, nowMillis / 3_600_000L) {
        tz.getDisplayName(tz.inDaylightTime(Date(nowMillis)), TimeZone.SHORT)
    }
    val cityCal = remember(nowMillis / 1000L, tz) {
        Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
    }
    val localCal = remember(nowMillis / 1000L, localZone) {
        Calendar.getInstance(localZone).apply { timeInMillis = nowMillis }
    }
    val isDaytime = cityCal.get(Calendar.HOUR_OF_DAY) in 6..17
    val dayLabel = remember(
        cityCal.get(Calendar.YEAR),
        cityCal.get(Calendar.DAY_OF_YEAR),
        localCal.get(Calendar.YEAR),
        localCal.get(Calendar.DAY_OF_YEAR),
    ) {
        val cityDay = cityCal.get(Calendar.YEAR) * 400 + cityCal.get(Calendar.DAY_OF_YEAR)
        val localDay = localCal.get(Calendar.YEAR) * 400 + localCal.get(Calendar.DAY_OF_YEAR)
        when {
            cityDay > localDay -> "Tomorrow"
            cityDay < localDay -> "Yesterday"
            else -> "Today"
        }
    }
    val offsetDiffLabel = remember(tz, localZone, nowMillis / 3_600_000L) {
        val diffMs = tz.getOffset(nowMillis) - localZone.getOffset(nowMillis)
        formatRelativeOffset(diffMs)
    }
    val formattedTime = remember(nowMillis / 1000L, use24HourFormat, tz) {
        val pattern = if (use24HourFormat) "HH:mm:ss" else "h:mm:ss"
        SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = tz }.format(Date(nowMillis))
    }
    val amPm = remember(nowMillis / 60_000L, use24HourFormat, tz) {
        if (use24HourFormat) "" else {
            SimpleDateFormat("a", Locale.getDefault()).apply { timeZone = tz }.format(Date(nowMillis))
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, semantic.cardBorder, RoundedCornerShape(22.dp))
            .testTag("world_clock_card_$zoneId"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isDaytime) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDaytime) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                    contentDescription = if (isDaytime) "Daytime in $cityName" else "Nighttime in $cityName",
                    tint = if (isDaytime) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cityName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$dayLabel · $offsetDiffLabel · $shortCode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (amPm.isNotEmpty()) {
                        Text(
                            text = " $amPm",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_world_clock_$zoneId"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove $cityName",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWorldCitySheet(
    existingZones: List<String>,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, existingZones) {
        val available = CURATED_WORLD_CITIES.filterNot { existingZones.contains(it.zoneId) }
        val q = query.trim().lowercase()
        if (q.isEmpty()) available
        else available.filter {
            it.city.lowercase().contains(q) ||
                it.country.lowercase().contains(q) ||
                it.zoneId.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Add World City",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search city or country...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_world_city_input"),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "No matching cities available.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    items(filtered, key = { it.zoneId }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAdd(item.zoneId) }
                                .testTag("pick_city_${item.zoneId}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.city,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = item.country,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatUtcOffset(TimeZone.getTimeZone(item.zoneId).getOffset(System.currentTimeMillis())),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatUtcOffset(offsetMs: Int): String {
    val sign = if (offsetMs >= 0) "+" else "-"
    val totalMinutes = abs(offsetMs) / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0) "UTC$sign$hours" else String.format(Locale.getDefault(), "UTC%s%d:%02d", sign, hours, minutes)
}

private fun formatRelativeOffset(diffMs: Int): String {
    if (diffMs == 0) return "Same time"
    val sign = if (diffMs > 0) "+" else "-"
    val totalMinutes = abs(diffMs) / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0) "${sign}${hours}h" else "${sign}${hours}h ${minutes}m"
}
