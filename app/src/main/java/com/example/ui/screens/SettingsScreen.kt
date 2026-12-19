package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.AppInfo
import com.example.alarm.ServerHealthResult
import com.example.data.ChallengeType
import com.example.ui.MainUiState
import com.example.ui.components.SmsPreviewBubble
import com.example.ui.components.challengeLabel
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.ThemeMode
import com.example.util.TimeUtils

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    serverHealth: ServerHealthResult?,
    onRequestNotifications: () -> Unit,
    onRequestSmsPermission: () -> Unit,
    onUpdateSmsApiBaseUrl: (String) -> Unit,
    onCheckServerHealth: (String) -> Unit,
    onUpdateDefaultMessage: (String) -> Unit,
    onUpdateAllClearMessage: (String) -> Unit,
    onUpdateDefaultGrace: (Int) -> Unit,
    onUpdateDefaultChallenge: (String) -> Unit,
    onUpdateUse24Hour: (Boolean) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current

    var smsApiUrl by remember(uiState.preferences.smsApiBaseUrl) {
        mutableStateOf(uiState.preferences.smsApiBaseUrl)
    }
    var alertTemplate by remember(uiState.preferences.defaultMessageTemplate) {
        mutableStateOf(uiState.preferences.defaultMessageTemplate)
    }
    var allClearTemplate by remember(uiState.preferences.allClearTemplate) {
        mutableStateOf(uiState.preferences.allClearTemplate)
    }

    val sampleFriend = uiState.friends.firstOrNull { it.isPrimary }?.name ?: "Maya"
    val previewMsg = TimeUtils.formatMessageTemplate(
        template = alertTemplate,
        friendName = sampleFriend,
        alarmLabel = "Morning Run",
        alarmTime = TimeUtils.formatFullTime(7, 0, uiState.preferences.use24HourFormat),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Safety & Defaults",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Make sure SR WakePact can wake & alert reliably",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // SMS Backend API Endpoint (Twilio / MSG91 Relay)
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("SMS Backend API", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Missed alarms POST { to, message, alarmLabel, time } to /api/send-sms. Keep Twilio or MSG91 keys strictly on your Node/Express server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = smsApiUrl,
                        onValueChange = { smsApiUrl = it.trim() },
                        label = { Text("Server Base URL") },
                        placeholder = { Text("https://your-wakepact-sms.run.app") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_api_url_input"),
                    )
                    if (serverHealth != null) {
                        val healthColor = if (serverHealth.ok && serverHealth.configured) {
                            semantic.awake
                        } else if (serverHealth.ok) {
                            semantic.warning
                        } else {
                            semantic.alert
                        }
                        Text(
                            text = serverHealth.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = healthColor,
                            modifier = Modifier.testTag("sms_health_status"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onUpdateSmsApiBaseUrl(smsApiUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_sms_api_url_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Save URL")
                        }
                        OutlinedButton(
                            onClick = { onCheckServerHealth(smsApiUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("check_server_health_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Check Health")
                        }
                    }
                }
            }
        }

        // Permission Readiness Checklist
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    PermissionRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Alarm Notifications",
                        subtitle = if (uiState.readiness.notificationsGranted) "Allowed" else "Tap to allow ringing notifications",
                        granted = uiState.readiness.notificationsGranted,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                onRequestNotifications()
                            } else {
                                openAppNotificationSettings(context)
                            }
                        },
                        testTag = "perm_notifications_row",
                    )
                    HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    PermissionRow(
                        icon = Icons.Rounded.Alarm,
                        title = "Exact Alarms",
                        subtitle = if (uiState.readiness.exactAlarmAllowed) "Allowed for precise timing" else "Tap to enable in Settings",
                        granted = uiState.readiness.exactAlarmAllowed,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            }
                        },
                        testTag = "perm_exact_alarm_row",
                    )
                    HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    PermissionRow(
                        icon = Icons.Rounded.Sms,
                        title = "Automatic SMS Alerting",
                        subtitle = when {
                            !uiState.readiness.hasTelephony -> "Device has no SMS radio (manual fallback ready)"
                            uiState.readiness.smsGranted -> "Allowed for background friend alerts"
                            else -> "Tap to grant SEND_SMS permission"
                        },
                        granted = uiState.readiness.smsGranted,
                        onClick = onRequestSmsPermission,
                        testTag = "perm_sms_row",
                    )
                    HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    PermissionRow(
                        icon = Icons.Rounded.Fullscreen,
                        title = "Full-Screen Lock Alarm",
                        subtitle = if (uiState.readiness.fullScreenIntentAllowed) "Can wake screen while locked" else "Tap to allow full-screen alarm",
                        granted = uiState.readiness.fullScreenIntentAllowed,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            }
                        },
                        testTag = "perm_fullscreen_row",
                    )
                }
            }
        }

        // Default Message Templates
        item {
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
                    Text("Default Alert Message", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = alertTemplate,
                        onValueChange = { alertTemplate = it.take(240) },
                        minLines = 2,
                        maxLines = 4,
                        supportingText = { Text("Tokens: {name}, {time}, {label}") },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("default_message_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("{name}", "{time}", "{label}").forEach { token ->
                            FilterChip(
                                selected = false,
                                onClick = { alertTemplate = "$alertTemplate $token".trim() },
                                label = { Text(token) },
                            )
                        }
                    }
                    SmsPreviewBubble(recipientName = sampleFriend, messageText = previewMsg)
                    OutlinedTextField(
                        value = allClearTemplate,
                        onValueChange = { allClearTemplate = it.take(200) },
                        label = { Text("\"I'm Awake\" follow-up message") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            onUpdateDefaultMessage(alertTemplate.trim())
                            onUpdateAllClearMessage(allClearTemplate.trim())
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_templates_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Save Message Templates")
                    }
                }
            }
        }

        // Default Alarm Behavior
        item {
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
                    Text("Alarm Defaults", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Default grace period",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1, 2, 3, 5, 10, 15).forEach { min ->
                            FilterChip(
                                selected = uiState.preferences.defaultGraceMinutes == min,
                                onClick = { onUpdateDefaultGrace(min) },
                                label = { Text("$min min") },
                            )
                        }
                    }

                    Text(
                        text = "Default wake-up challenge",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ChallengeType.HOLD, ChallengeType.MATH, ChallengeType.SIMPLE).forEach { type ->
                            FilterChip(
                                selected = uiState.preferences.defaultChallengeType == type,
                                onClick = { onUpdateDefaultChallenge(type) },
                                label = { Text(challengeLabel(type)) },
                            )
                        }
                    }

                    HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("24-hour clock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Display times as 19:30 instead of 7:30 PM",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.preferences.use24HourFormat,
                            onCheckedChange = onUpdateUse24Hour,
                        )
                    }

                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.DARK to "Nightstand",
                            ThemeMode.LIGHT to "Dawn Light",
                            ThemeMode.SYSTEM to "System",
                        ).forEach { (mode, title) ->
                            FilterChip(
                                selected = uiState.preferences.themeMode == mode,
                                onClick = { onUpdateThemeMode(mode) },
                                label = { Text(title) },
                            )
                        }
                    }
                }
            }
        }

        // About Section
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(22.dp))
                    .testTag("settings_about_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "About",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = AppInfo.APP_NAME,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Created by ${AppInfo.APP_CREATOR}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("about_creator_credit"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val semantic = LocalSemanticColors.current
    val accent = if (granted) semantic.awake else semantic.warning
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = if (granted) "Enabled" else "Needs attention",
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
        if (!granted) {
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

private fun openAppNotificationSettings(context: android.content.Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        context.startActivity(intent)
    }
}
