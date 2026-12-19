package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.alarm.FriendAlertDispatcher
import com.example.data.AlertEventType
import com.example.data.AlertLogEntity
import com.example.ui.MainUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import com.example.util.TimeUtils

@Composable
fun ActivityScreen(
    uiState: MainUiState,
    onClearLogs: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }

    val wokeUpCount = remember(uiState.alertLogs) {
        uiState.alertLogs.count { it.eventType == AlertEventType.WOKE_UP }
    }
    val alertsSentCount = remember(uiState.alertLogs) {
        uiState.alertLogs.count {
            it.eventType == AlertEventType.ALERT_SENT ||
                it.eventType == AlertEventType.ALERT_DELIVERED ||
                it.eventType == AlertEventType.TEST_SMS_SENT
        }
    }
    val snoozedCount = remember(uiState.alertLogs) {
        uiState.alertLogs.count { it.eventType == AlertEventType.SNOOZED }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("activity_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Alert History",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Every wake-up check & SMS dispatch",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (uiState.alertLogs.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("clear_logs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear alert history",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Summary Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(
                    label = "AWAKE",
                    value = wokeUpCount.toString(),
                    accent = semantic.awake,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "ALERTS",
                    value = alertsSentCount.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "SNOOZED",
                    value = snoozedCount.toString(),
                    accent = semantic.warning,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (uiState.alertLogs.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Text(
                            text = "No activity yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Try \"Test Alarm (5s)\" on the Alarms tab to watch a real wake-up countdown and SMS dispatch log right here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(uiState.alertLogs, key = { it.id }) { log ->
                AlertLogCard(
                    log = log,
                    onResendViaMessages = {
                        val phone = log.friendPhone.orEmpty()
                        if (phone.isNotBlank()) {
                            FriendAlertDispatcher.openSmsComposer(context, phone, log.messageText)
                        } else {
                            FriendAlertDispatcher.shareMessage(context, log.messageText)
                        }
                    },
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear alert history?") },
            text = { Text("All recorded wake-ups and SMS logs will be removed from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearLogs()
                    },
                    modifier = Modifier.testTag("confirm_clear_logs_button"),
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticColors.current
    Surface(
        modifier = modifier.border(1.dp, semantic.cardBorder, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlertLogCard(
    log: AlertLogEntity,
    onResendViaMessages: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val meta = logEventVisuals(log.eventType)
    val showFallbackButton = log.messageText.isNotBlank() &&
        log.eventType == AlertEventType.ALERT_FAILED

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, semantic.cardBorder, RoundedCornerShape(22.dp))
            .testTag("log_card_${log.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(meta.containerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = meta.icon,
                        contentDescription = null,
                        tint = meta.color,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = log.alarmLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        StatusPill(
                            text = meta.badge,
                            color = meta.color,
                            containerColor = meta.containerColor,
                        )
                    }
                    Text(
                        text = buildString {
                            append(TimeUtils.formatLogTimestamp(log.timestamp))
                            if (!log.friendName.isNullOrBlank()) append(" · ${log.friendName}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (log.detail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = log.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (log.provider.isNotBlank() || log.messageId.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                if (log.provider.isNotBlank()) append("Provider: ${log.provider.uppercase()}")
                                if (log.messageId.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append("ID: ${log.messageId}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (log.messageText.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "\"${log.messageText}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (showFallbackButton) {
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onResendViaMessages,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("retry_sms_button_${log.id}"),
                ) {
                    Icon(Icons.Rounded.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry Manually via Messages (sms:)")
                }
            }
        }
    }
}

private data class EventVisuals(
    val badge: String,
    val icon: ImageVector,
    val color: Color,
    val containerColor: Color,
)

@Composable
private fun logEventVisuals(eventType: String): EventVisuals {
    val semantic = LocalSemanticColors.current
    return when (eventType) {
        AlertEventType.WOKE_UP -> EventVisuals("WOKE UP", Icons.Rounded.AlarmOn, semantic.awake, semantic.awakeContainer)
        AlertEventType.SNOOZED -> EventVisuals("SNOOZED", Icons.Rounded.Snooze, semantic.warning, semantic.warningContainer)
        AlertEventType.ALERT_DELIVERED, AlertEventType.ALERT_SENT, AlertEventType.TEST_SMS_SENT -> EventVisuals(
            "SENT",
            Icons.Rounded.MarkChatRead,
            semantic.awake,
            semantic.awakeContainer,
        )
        AlertEventType.ALL_CLEAR_SENT -> EventVisuals("ALL-CLEAR", Icons.Rounded.CheckCircle, semantic.awake, semantic.awakeContainer)
        AlertEventType.ALERT_NEEDS_PERMISSION -> EventVisuals("NEEDS SMS", Icons.Rounded.WarningAmber, semantic.warning, semantic.warningContainer)
        AlertEventType.ALERT_NO_TELEPHONY -> EventVisuals("NO RADIO", Icons.Rounded.WarningAmber, semantic.warning, semantic.warningContainer)
        else -> EventVisuals("FAILED", Icons.Rounded.ErrorOutline, semantic.alert, semantic.alertContainer)
    }
}
