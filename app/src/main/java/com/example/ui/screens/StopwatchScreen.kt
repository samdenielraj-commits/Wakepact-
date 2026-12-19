package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.alarm.StopwatchUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import java.util.Locale

private data class LapRowData(
    val number: Int,
    val splitMs: Long,
    val cumulativeMs: Long,
)

@Composable
fun StopwatchScreen(
    state: StopwatchUiState,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current

    val lapRows = remember(state.laps) {
        val list = mutableListOf<LapRowData>()
        var prev = 0L
        state.laps.forEachIndexed { index, cumulative ->
            val split = (cumulative - prev).coerceAtLeast(0L)
            list.add(LapRowData(number = index + 1, splitMs = split, cumulativeMs = cumulative))
            prev = cumulative
        }
        list.asReversed() // newest lap at top
    }

    val fastestSplit = remember(lapRows) {
        if (lapRows.size >= 2) lapRows.minOfOrNull { it.splitMs } else null
    }
    val slowestSplit = remember(lapRows) {
        if (lapRows.size >= 2) lapRows.maxOfOrNull { it.splitMs } else null
    }

    val statusText = when {
        state.isRunning -> "RUNNING"
        state.elapsedMs > 0L -> "PAUSED"
        else -> "READY"
    }
    val statusColor = when {
        state.isRunning -> semantic.awake
        state.elapsedMs > 0L -> semantic.warning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stopwatch_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Dial & Readout Card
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
                                    (if (state.isRunning) semantic.awake else MaterialTheme.colorScheme.primary)
                                        .copy(alpha = 0.14f),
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
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        StatusPill(
                            text = statusText,
                            color = statusColor,
                            containerColor = statusColor.copy(alpha = 0.14f),
                        )

                        val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        val arcColor = if (state.isRunning) semantic.awake else MaterialTheme.colorScheme.primary
                        Box(
                            modifier = Modifier.size(236.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokePx = 8.dp.toPx()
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
                                val cycleProgress = (state.elapsedMs % 60_000L) / 60_000f
                                if (cycleProgress > 0f) {
                                    drawArc(
                                        color = arcColor,
                                        startAngle = -90f,
                                        sweepAngle = cycleProgress * 360f,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                    )
                                }
                            }

                            val (mainText, centisText) = splitStopwatchFormatted(state.elapsedMs)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = mainText,
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("stopwatch_readout"),
                                )
                                Text(
                                    text = ".$centisText",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = arcColor,
                                )
                            }
                        }

                        // Action Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            when {
                                state.isRunning -> {
                                    FilledTonalButton(
                                        onClick = onLap,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .testTag("stopwatch_lap_button"),
                                    ) {
                                        Icon(Icons.Rounded.Flag, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Lap")
                                    }
                                    Button(
                                        onClick = onPause,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .testTag("stopwatch_pause_button"),
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pause")
                                    }
                                }
                                state.elapsedMs > 0L -> {
                                    OutlinedButton(
                                        onClick = onReset,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .testTag("stopwatch_reset_button"),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Reset")
                                    }
                                    Button(
                                        onClick = onStartOrResume,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .testTag("stopwatch_resume_button"),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Resume")
                                    }
                                }
                                else -> {
                                    Button(
                                        onClick = onStartOrResume,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .testTag("stopwatch_start_button"),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Start", style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Laps List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Laps",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (lapRows.isNotEmpty()) {
                    Text(
                        text = "${lapRows.size} recorded",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (lapRows.isEmpty()) {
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
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "No laps yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Tap Lap while running to capture split times. Switching tabs keeps timing accurately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(lapRows, key = { _, row -> row.number }) { _, row ->
                val isFastest = fastestSplit != null && row.splitMs == fastestSplit && fastestSplit != slowestSplit
                val isSlowest = slowestSplit != null && row.splitMs == slowestSplit && fastestSplit != slowestSplit

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(18.dp))
                        .testTag("lap_row_${row.number}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = String.format(Locale.getDefault(), "Lap %02d", row.number),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (isFastest) {
                                StatusPill(
                                    text = "FASTEST",
                                    color = semantic.awake,
                                    containerColor = semantic.awake.copy(alpha = 0.14f),
                                )
                            } else if (isSlowest) {
                                StatusPill(
                                    text = "SLOWEST",
                                    color = MaterialTheme.colorScheme.error,
                                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "+${formatStopwatchFull(row.splitMs)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isFastest -> semantic.awake
                                    isSlowest -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                },
                            )
                            Text(
                                text = formatStopwatchFull(row.cumulativeMs),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun splitStopwatchFormatted(ms: Long): Pair<String, String> {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1000L
    val centis = (safe % 1000L) / 10L
    val main = if (hours > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
    return main to String.format(Locale.getDefault(), "%02d", centis)
}

private fun formatStopwatchFull(ms: Long): String {
    val (main, centis) = splitStopwatchFormatted(ms)
    return "$main.$centis"
}
