package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.AlarmToneCatalog
import com.example.data.AlarmEntity
import com.example.data.FriendEntity
import com.example.ui.MainUiState
import com.example.ui.components.BuddyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.challengeLabel
import com.example.ui.theme.LocalSemanticColors
import com.example.util.TimeUtils
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AlarmsScreen(
    uiState: MainUiState,
    onCreateAlarm: () -> Unit,
    onEditAlarm: (AlarmEntity) -> Unit,
    onToggleAlarm: (AlarmEntity, Boolean) -> Unit,
    onDeleteAlarm: (AlarmEntity) -> Unit,
    onStartTestAlarm: (AlarmEntity?) -> Unit,
    onCancelTestAlarm: () -> Unit,
    onOpenBuddies: () -> Unit,
    onOpenSettings: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val nextAlarmPair = remember(uiState.alarms, nowMillis / 15_000L) {
        TimeUtils.findNextEnabledAlarm(uiState.alarms, nowMillis)
    }

    val cal = remember(nowMillis / 1000L) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val clockTime = TimeUtils.formatTime(
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
        uiState.preferences.use24HourFormat,
    )
    val clockAmPm = TimeUtils.formatAmPm(
        cal.get(Calendar.HOUR_OF_DAY),
        uiState.preferences.use24HourFormat,
    )
    val dateLabel = remember(nowMillis / 60_000L) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMillis))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("alarms_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Atmospheric Dawn Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(212.dp)
                    .border(
                        width = 1.dp,
                        color = semantic.cardBorder,
                        shape = RoundedCornerShape(28.dp),
                    ),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_dawn_hero_1797681783022),
                        contentDescription = "SR WakePact dawn sky background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xB80B0E17),
                                        Color(0x660B0E17),
                                        Color(0xD80B0E17),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "SR WAKEPACT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFB454),
                                )
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFE6E8F0),
                                )
                            }
                            StatusPill(
                                text = "${uiState.readiness.coreReadyCount}/${uiState.readiness.totalChecks} READY",
                                color = if (uiState.readiness.allReady) Color(0xFF38D39F) else Color(0xFFFFC145),
                                containerColor = Color(0x99111522),
                                icon = if (uiState.readiness.allReady) Icons.Rounded.VerifiedUser else Icons.Rounded.Security,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onOpenSettings)
                                    .testTag("readiness_pill"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = clockTime,
                                    style = MaterialTheme.typography.displayLarge,
                                    color = Color.White,
                                )
                                if (clockAmPm.isNotEmpty()) {
                                    Text(
                                        text = " $clockAmPm",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color(0xFFFFB454),
                                        modifier = Modifier.padding(bottom = 10.dp),
                                    )
                                }
                            }
                        }

                        val nextText = if (nextAlarmPair != null) {
                            val (nextAlarm, triggerMs) = nextAlarmPair
                            "Next: ${TimeUtils.formatFullTime(nextAlarm.hour, nextAlarm.minute, uiState.preferences.use24HourFormat)} · ${TimeUtils.formatCountdown(triggerMs, nowMillis)}"
                        } else {
                            "No alarms active — add one to stay protected"
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xAA101522),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = if (nextAlarmPair != null) Color(0xFFFF7A2F) else Color(0xFFA0A8C0),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = nextText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Test Alarm Countdown Banner OR Quick Test Strip
        item {
            AnimatedVisibility(
                visible = uiState.testAlarmSecondsLeft != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(22.dp),
                        ),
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
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                            Column {
                                Text(
                                    text = "Test alarm in ${uiState.testAlarmSecondsLeft ?: 0}s",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "20s grace countdown before friend alert triggers",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                            }
                        }
                        IconButton(
                            onClick = onCancelTestAlarm,
                            modifier = Modifier.testTag("cancel_test_alarm_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel test alarm",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            if (uiState.testAlarmSecondsLeft == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onStartTestAlarm(null) },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quick_test_alarm_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test Alarm (5s)", maxLines = 1)
                    }
                    Button(
                        onClick = onCreateAlarm,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quick_new_alarm_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AlarmAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Alarm", maxLines = 1)
                    }
                }
            }
        }

        // Onboarding Nudge if no friend added yet
        if (uiState.friends.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = semantic.warningContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.warning.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenBuddies)
                        .testTag("add_buddy_nudge_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(semantic.warning.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = semantic.warning,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add a trusted wake-up buddy",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Pick a friend who gets texted if you sleep through an alarm.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Section Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Your Alarms",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${uiState.alarms.count { it.enabled }} active",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (uiState.alarms.isEmpty()) {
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
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_buddy_empty_1797681785140),
                            contentDescription = "No alarms yet",
                            modifier = Modifier
                                .size(120.dp)
                                .clip(RoundedCornerShape(24.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Text(
                            text = "Never sleep through mornings",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Create an alarm and pick a friend. If you don't dismiss it before the grace timer runs out, SR WakePact alerts them for you.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onCreateAlarm,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("empty_create_alarm_button"),
                        ) {
                            Icon(Icons.Rounded.AlarmAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create First Alarm")
                        }
                    }
                }
            }
        } else {
            items(uiState.alarms, key = { it.id }) { alarm ->
                val assignedFriend = alarm.friendId?.let { id ->
                    uiState.friends.firstOrNull { it.id == id }
                } ?: uiState.friends.firstOrNull { it.isPrimary }

                AlarmCard(
                    alarm = alarm,
                    friend = assignedFriend,
                    use24Hour = uiState.preferences.use24HourFormat,
                    onToggle = { onToggleAlarm(alarm, it) },
                    onEdit = { onEditAlarm(alarm) },
                    onTest = { onStartTestAlarm(alarm) },
                    onDelete = { onDeleteAlarm(alarm) },
                )
            }
        }
    }
}

@Composable
private fun AlarmCard(
    alarm: AlarmEntity,
    friend: FriendEntity?,
    use24Hour: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val contentAlpha = if (alarm.enabled) 1f else 0.56f

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (alarm.enabled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (alarm.enabled) semantic.cardBorder else semantic.cardBorder.copy(alpha = 0.5f),
                shape = RoundedCornerShape(24.dp),
            )
            .clickable(onClick = onEdit)
            .testTag("alarm_card_${alarm.id}"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = TimeUtils.formatTime(alarm.hour, alarm.minute, use24Hour),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                        )
                        val ampm = TimeUtils.formatAmPm(alarm.hour, use24Hour)
                        if (ampm.isNotEmpty()) {
                            Text(
                                text = " $ampm",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
                                modifier = Modifier.padding(bottom = 7.dp),
                            )
                        }
                    }
                    Text(
                        text = alarm.label.ifBlank { "Morning Alarm" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    )
                    val toneTitle = AlarmToneCatalog.resolveOption(alarm.toneId, alarm.customToneName).title
                    Text(
                        text = "${TimeUtils.formatRepeatDays(alarm.repeatDaysMask)} · ${challengeLabel(alarm.challengeType)} · $toneTitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("alarm_switch_${alarm.id}"),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Friend Escalation Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (alarm.enabled) 1f else 0.6f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (friend != null) {
                        BuddyAvatar(friend = friend, size = 26.dp)
                        Text(
                            text = "Alerts ${friend.name} after ${alarm.graceMinutes}m",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sms,
                            contentDescription = null,
                            tint = semantic.warning,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "No buddy assigned — alerts disabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.warning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onTest,
                    modifier = Modifier.testTag("test_alarm_${alarm.id}"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test")
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_alarm_${alarm.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit alarm",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_alarm_${alarm.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete alarm",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
