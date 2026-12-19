package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.alarm.AlarmToneCatalog
import com.example.alarm.TimerUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TIMER_PRESETS = listOf(
    1 * 60_000L to "1m",
    5 * 60_000L to "5m",
    10 * 60_000L to "10m",
    25 * 60_000L to "25m",
)

@Composable
fun TimerScreen(
    state: TimerUiState,
    use24HourFormat: Boolean,
    onSelectDuration: (Long) -> Unit,
    onSelectTone: (String) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddOneMinute: () -> Unit,
    onDismissAlert: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    val pulseTransition = rememberInfiniteTransition(label = "timer_ring_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "timer_pulse_alpha",
    )

    val isFreshIdle = !state.isRunning && !state.isFinishedRinging && state.remainingMs == state.durationMs
    val statusText = when {
        state.isFinishedRinging -> "TIME'S UP"
        state.isRunning -> "COUNTING DOWN"
        !isFreshIdle -> "PAUSED"
        else -> "READY"
    }
    val accentColor = when {
        state.isFinishedRinging -> MaterialTheme.colorScheme.error
        state.isRunning -> MaterialTheme.colorScheme.primary
        !isFreshIdle -> semantic.warning
        else -> MaterialTheme.colorScheme.primary
    }

    val displayEta = remember(state.isRunning, state.endAtEpochMs, use24HourFormat) {
        if (!state.isRunning || state.endAtEpochMs <= 0L) null
        else {
            val pattern = if (use24HourFormat) "HH:mm:ss" else "h:mm:ss a"
            "Ends at " + SimpleDateFormat(pattern, Locale.getDefault()).format(Date(state.endAtEpochMs))
        }
    }

    val totalSeconds = ((state.durationMs + 999L) / 1000L).toInt()
    val customHours = totalSeconds / 3600
    val customMinutes = (totalSeconds % 3600) / 60
    val customSeconds = totalSeconds % 60

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("timer_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Quick Presets Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TIMER_PRESETS.forEach { (presetMs, label) ->
                        FilterChip(
                            selected = state.durationMs == presetMs && !state.isFinishedRinging,
                            onClick = { onSelectDuration(presetMs) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            modifier = Modifier.testTag("timer_preset_$label"),
                        )
                    }
                }
            }
        }

        // Countdown Dial Card
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (state.isFinishedRinging) 2.dp else 1.dp,
                        color = if (state.isFinishedRinging) accentColor.copy(alpha = pulseAlpha) else semantic.cardBorder,
                        shape = RoundedCornerShape(28.dp),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = if (state.isFinishedRinging) 0.24f else 0.14f),
                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0f),
                                ),
                                radius = 580f,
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
                            color = accentColor,
                            containerColor = accentColor.copy(alpha = 0.15f),
                            icon = if (state.isFinishedRinging) Icons.Rounded.NotificationsActive else null,
                        )

                        val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        Box(
                            modifier = Modifier.size(236.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokePx = 9.dp.toPx()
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
                                val sweep = if (state.isFinishedRinging) 360f else state.progress * 360f
                                if (sweep > 0f) {
                                    drawArc(
                                        color = if (state.isFinishedRinging) accentColor.copy(alpha = pulseAlpha) else accentColor,
                                        startAngle = -90f,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatTimerReadout(state.remainingMs),
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.isFinishedRinging) accentColor else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("timer_readout"),
                                )
                                if (displayEta != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = displayEta,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else if (state.isFinishedRinging) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Alert sound playing",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accentColor,
                                    )
                                }
                            }
                        }

                        // Action Controls
                        if (state.isFinishedRinging) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = onDismissAlert,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .testTag("timer_stop_dismiss_button"),
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Stop & Dismiss", style = MaterialTheme.typography.titleMedium)
                                }
                                FilledTonalButton(
                                    onClick = onAddOneMinute,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("timer_add_min_ringing_button"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("+1 min")
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                when {
                                    state.isRunning -> {
                                        FilledTonalButton(
                                            onClick = onAddOneMinute,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .testTag("timer_add_min_button"),
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("1m")
                                        }
                                        Button(
                                            onClick = onPause,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .height(54.dp)
                                                .testTag("timer_pause_button"),
                                        ) {
                                            Icon(Icons.Rounded.Pause, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Pause")
                                        }
                                        OutlinedButton(
                                            onClick = onReset,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .testTag("timer_reset_button"),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer")
                                        }
                                    }
                                    !isFreshIdle -> {
                                        OutlinedButton(
                                            onClick = onReset,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .testTag("timer_reset_button"),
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
                                                .testTag("timer_resume_button"),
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
                                                .testTag("timer_start_button"),
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Start Timer", style = MaterialTheme.typography.titleMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Custom Time Picker (visible when timer is idle/fresh so users can set exact H/M/S)
        item {
            AnimatedVisibility(visible = isFreshIdle) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Custom Duration",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DurationStepper(
                                label = "HR",
                                value = customHours,
                                onInc = {
                                    val h = (customHours + 1).coerceAtMost(23)
                                    onSelectDuration(((h * 3600L) + (customMinutes * 60L) + customSeconds) * 1000L)
                                },
                                onDec = {
                                    val h = (customHours - 1).coerceAtLeast(0)
                                    val total = ((h * 3600L) + (customMinutes * 60L) + customSeconds).coerceAtLeast(1L)
                                    onSelectDuration(total * 1000L)
                                },
                                testTagPrefix = "timer_hr",
                            )
                            Text(
                                text = ":",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            DurationStepper(
                                label = "MIN",
                                value = customMinutes,
                                onInc = {
                                    val m = (customMinutes + 1) % 60
                                    val total = ((customHours * 3600L) + (m * 60L) + customSeconds).coerceAtLeast(1L)
                                    onSelectDuration(total * 1000L)
                                },
                                onDec = {
                                    val m = (customMinutes + 59) % 60
                                    val total = ((customHours * 3600L) + (m * 60L) + customSeconds).coerceAtLeast(1L)
                                    onSelectDuration(total * 1000L)
                                },
                                testTagPrefix = "timer_min",
                            )
                            Text(
                                text = ":",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            DurationStepper(
                                label = "SEC",
                                value = customSeconds,
                                onInc = {
                                    val s = (customSeconds + 5) % 60
                                    val total = ((customHours * 3600L) + (customMinutes * 60L) + s).coerceAtLeast(1L)
                                    onSelectDuration(total * 1000L)
                                },
                                onDec = {
                                    val s = (customSeconds + 55) % 60
                                    val total = ((customHours * 3600L) + (customMinutes * 60L) + s).coerceAtLeast(1L)
                                    onSelectDuration(total * 1000L)
                                },
                                testTagPrefix = "timer_sec",
                            )
                        }
                    }
                }
            }
        }

        // Alert Tone Selector for Timer
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Timer Alert Sound",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlarmToneCatalog.builtInTones.forEach { option ->
                            FilterChip(
                                selected = state.toneId == option.id,
                                onClick = { onSelectTone(option.id) },
                                label = { Text(option.title) },
                                modifier = Modifier.testTag("timer_tone_${option.id}"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepper(
    label: String,
    value: Int,
    onInc: () -> Unit,
    onDec: () -> Unit,
    testTagPrefix: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onInc,
            modifier = Modifier.testTag("${testTagPrefix}_inc"),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Increase $label",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = String.format(Locale.getDefault(), "%02d", value),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(
            onClick = onDec,
            modifier = Modifier.testTag("${testTagPrefix}_dec"),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Decrease $label",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun formatTimerReadout(remainingMs: Long): String {
    val totalSec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", m, s)
    }
}
