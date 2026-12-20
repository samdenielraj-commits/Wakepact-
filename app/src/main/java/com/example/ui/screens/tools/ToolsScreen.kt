package com.example.ui.screens.tools

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CalcHistoryEntry
import com.example.data.CalendarUiData
import com.example.data.MapUiData
import com.example.tools.ExchangeRateState
import com.example.tools.MapTileCache
import com.example.tools.RateSource
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors

enum class ActiveTool(val id: String, val title: String) {
    CALENDAR("calendar", "Calendar"),
    MAPS("maps", "Maps"),
    CALCULATOR("calculator", "Calculator"),
    COMPASS("compass", "Compass"),
    EXCHANGE("exchange", "Exchange Rate"),
    UNIT_CONVERTER("unit_converter", "Unit Converter"),
}

@Composable
fun ToolsScreen(
    activeTool: ActiveTool?,
    onSelectTool: (ActiveTool?) -> Unit,
    calendarData: CalendarUiData,
    onAddCalendarNote: (dateKey: String, note: String) -> Unit,
    onDeleteCalendarNote: (dateKey: String, index: Int) -> Unit,
    onImportCalendarJson: (Uri) -> Unit,
    onExportCalendarJson: (Uri) -> Unit,
    calcHistory: List<CalcHistoryEntry>,
    onSaveCalculation: (expression: String, result: String) -> Unit,
    onClearCalcHistory: () -> Unit,
    exchangeState: ExchangeRateState,
    onRefreshExchangeRates: () -> Unit,
    mapData: MapUiData,
    mapTileCache: MapTileCache,
    onSaveMapViewport: (lat: Double, lng: Double, zoom: Int) -> Unit,
    onAddMapBookmark: (name: String, lat: Double, lng: Double) -> Unit,
    onDeleteMapBookmark: (id: String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current

    if (activeTool != null) {
        BackHandler { onSelectTool(null) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = contentPadding.calculateTopPadding()),
        ) {
            // Compact sub-tool header with Back button returning to Tools hub
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onSelectTool(null) },
                    modifier = Modifier.testTag("tool_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Tools",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = activeTool.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
            }

            val innerBottom = PaddingValues(bottom = contentPadding.calculateBottomPadding())
            when (activeTool) {
                ActiveTool.CALENDAR -> CalendarToolView(
                    data = calendarData,
                    onAddNote = onAddCalendarNote,
                    onDeleteNote = onDeleteCalendarNote,
                    onImportJsonUri = onImportCalendarJson,
                    onExportJsonUri = onExportCalendarJson,
                    contentPadding = innerBottom,
                )
                ActiveTool.MAPS -> MapsToolView(
                    mapData = mapData,
                    tileCache = mapTileCache,
                    onSaveViewport = onSaveMapViewport,
                    onAddBookmark = onAddMapBookmark,
                    onDeleteBookmark = onDeleteMapBookmark,
                    contentPadding = innerBottom,
                )
                ActiveTool.CALCULATOR -> CalculatorToolView(
                    history = calcHistory,
                    onSaveCalculation = onSaveCalculation,
                    onClearHistory = onClearCalcHistory,
                    contentPadding = innerBottom,
                )
                ActiveTool.COMPASS -> CompassToolView(
                    contentPadding = innerBottom,
                )
                ActiveTool.EXCHANGE -> ExchangeRateToolView(
                    state = exchangeState,
                    onRefresh = onRefreshExchangeRates,
                    contentPadding = innerBottom,
                )
                ActiveTool.UNIT_CONVERTER -> UnitConverterToolView(
                    contentPadding = innerBottom,
                )
            }
        }
        return
    }

    // Tools Hub — clean high-contrast cards for all 4 utilities
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tools_hub_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Everyday Tools",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Fast offline-ready utilities built right into SR WakePact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Featured Calendar Card
        item {
            val totalNotes = calendarData.notesByDate.values.sumOf { it.size }
            val yearCount = calendarData.rules.byYear.size
            val badge = if (totalNotes > 0) "$totalNotes notes" else "$yearCount yrs rules"
            ToolHubCard(
                title = "Calendar",
                subtitle = "Monthly grid, special days rules, notes & JSON import/export for any year",
                badgeText = badge,
                icon = Icons.Rounded.CalendarMonth,
                accent = MaterialTheme.colorScheme.primary,
                onClick = { onSelectTool(ActiveTool.CALENDAR) },
                testTag = "tool_card_calendar",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
            )
        }

        // Featured Maps Card
        item {
            val savedCount = mapData.bookmarks.size
            val mapBadge = if (savedCount > 0) "$savedCount saved" else "Offline Cache"
            ToolHubCard(
                title = "Maps",
                subtitle = "Leaflet Map, Satellite, Street View, GPS, search, bookmarks & offline tiles",
                badgeText = mapBadge,
                icon = Icons.Rounded.Map,
                accent = semantic.awake,
                onClick = { onSelectTool(ActiveTool.MAPS) },
                testTag = "tool_card_maps",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
            )
        }

        // Row 1: Calculator + Compass
        item {
            val calcBadge = if (calcHistory.isNotEmpty()) "${calcHistory.size} saved" else "History"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ToolHubCard(
                    title = "Calculator",
                    subtitle = "Arithmetic, %, parentheses & history",
                    badgeText = calcBadge,
                    icon = Icons.Rounded.Calculate,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { onSelectTool(ActiveTool.CALCULATOR) },
                    testTag = "tool_card_calculator",
                    modifier = Modifier.weight(1f),
                )
                ToolHubCard(
                    title = "Compass",
                    subtitle = "Live degree heading & N/E/S/W dial",
                    badgeText = "Sensor",
                    icon = Icons.Rounded.Explore,
                    accent = semantic.awake,
                    onClick = { onSelectTool(ActiveTool.COMPASS) },
                    testTag = "tool_card_compass",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Row 2: Exchange Rate + Unit Converter
        item {
            val fxBadge = when (exchangeState.source) {
                RateSource.LIVE -> "Live"
                RateSource.CACHED_OFFLINE -> "Cached"
                RateSource.NONE -> "7 currencies"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ToolHubCard(
                    title = "Exchange Rate",
                    subtitle = "INR, USD, EUR, GBP, AED, SGD, JPY",
                    badgeText = fxBadge,
                    icon = Icons.Rounded.CurrencyExchange,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = { onSelectTool(ActiveTool.EXCHANGE) },
                    testTag = "tool_card_exchange",
                    modifier = Modifier.weight(1f),
                )
                ToolHubCard(
                    title = "Unit Converter",
                    subtitle = "Length, weight, temp, area, volume & more",
                    badgeText = "7 types",
                    icon = Icons.Rounded.SwapHoriz,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = { onSelectTool(ActiveTool.UNIT_CONVERTER) },
                    testTag = "tool_card_unit_converter",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Subtle Quick Tip / Recent Calculation Preview
        if (calcHistory.isNotEmpty()) {
            item {
                val latest = calcHistory.first()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(20.dp))
                        .clickable { onSelectTool(ActiveTool.CALCULATOR) },
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Last calculation",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = latest.expression,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "= ${latest.result}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolHubCard(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .height(182.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0f),
                        )
                    )
                )
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    StatusPill(
                        text = badgeText.uppercase(),
                        color = accent,
                        containerColor = accent.copy(alpha = 0.14f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
