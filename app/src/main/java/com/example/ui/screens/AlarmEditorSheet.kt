package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmToneCatalog
import com.example.data.AlarmEntity
import com.example.data.AppPreferences
import com.example.data.ChallengeType
import com.example.data.FriendEntity
import com.example.ui.components.AlarmToneSelector
import com.example.ui.components.BuddyAvatar
import com.example.ui.components.SmsPreviewBubble
import com.example.ui.components.challengeLabel
import com.example.util.TimeUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorSheet(
    existingAlarm: AlarmEntity?,
    friends: List<FriendEntity>,
    preferences: AppPreferences,
    previewingToneId: String?,
    onPreviewTone: (toneId: String, customUri: String) -> Unit,
    onStopTonePreview: () -> Unit,
    onImportCustomTone: (Uri, (fileUri: String, displayName: String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (AlarmEntity) -> Unit,
    onQuickAddFriend: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = existingAlarm != null

    var hour by remember { mutableIntStateOf(existingAlarm?.hour ?: 7) }
    var minute by remember { mutableIntStateOf(existingAlarm?.minute ?: 0) }
    var label by remember { mutableStateOf(existingAlarm?.label ?: "Morning Alarm") }
    var repeatMask by remember { mutableIntStateOf(existingAlarm?.repeatDaysMask ?: TimeUtils.WEEKDAYS_MASK) }
    var graceMinutes by remember { mutableIntStateOf(existingAlarm?.graceMinutes ?: preferences.defaultGraceMinutes) }
    var snoozeMinutes by remember { mutableIntStateOf(existingAlarm?.snoozeMinutes ?: 5) }
    var maxSnoozes by remember { mutableIntStateOf(existingAlarm?.maxSnoozes ?: 1) }
    var challengeType by remember { mutableStateOf(existingAlarm?.challengeType ?: preferences.defaultChallengeType) }
    var selectedFriendId by remember {
        mutableStateOf(
            existingAlarm?.friendId
                ?: friends.firstOrNull { it.isPrimary }?.id
                ?: friends.firstOrNull()?.id
        )
    }
    var customMessage by remember { mutableStateOf(existingAlarm?.customMessage.orEmpty()) }
    var toneId by remember { mutableStateOf(existingAlarm?.toneId ?: AlarmToneCatalog.DEFAULT_TONE_ID) }
    var customToneUri by remember { mutableStateOf(existingAlarm?.customToneUri.orEmpty()) }
    var customToneName by remember { mutableStateOf(existingAlarm?.customToneName.orEmpty()) }
    var vibrate by remember { mutableStateOf(existingAlarm?.vibrate ?: true) }

    DisposableEffect(Unit) {
        onDispose { onStopTonePreview() }
    }

    val selectedFriend = friends.firstOrNull { it.id == selectedFriendId }
        ?: friends.firstOrNull { it.isPrimary }
    val previewTime = TimeUtils.formatFullTime(hour, minute, preferences.use24HourFormat)
    val previewTemplate = customMessage.ifBlank { preferences.defaultMessageTemplate }
    val previewText = TimeUtils.formatMessageTemplate(
        template = previewTemplate,
        friendName = selectedFriend?.name.orEmpty().ifBlank { "Maya" },
        alarmLabel = label.ifBlank { "Morning Alarm" },
        alarmTime = previewTime,
    )

    ModalBottomSheet(
        onDismissRequest = {
            onStopTonePreview()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isEditing) "Edit Alarm" else "New Alarm",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(
                    onClick = {
                        onStopTonePreview()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("cancel_alarm_editor_button"),
                ) {
                    Text("Cancel")
                }
            }

            // Sleek Digital Time Selector
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        val displayHour = if (preferences.use24HourFormat) {
                            String.format(Locale.getDefault(), "%02d", hour)
                        } else {
                            when {
                                hour == 0 -> "12"
                                hour > 12 -> (hour - 12).toString()
                                else -> hour.toString()
                            }
                        }
                        TimeStepperColumn(
                            value = displayHour,
                            onIncrement = { hour = (hour + 1) % 24 },
                            onDecrement = { hour = (hour + 23) % 24 },
                            incTag = "hour_inc_button",
                            decTag = "hour_dec_button",
                            label = "Hour",
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        TimeStepperColumn(
                            value = String.format(Locale.getDefault(), "%02d", minute),
                            onIncrement = { minute = (minute + 5) % 60 },
                            onDecrement = { minute = (minute + 55) % 60 },
                            incTag = "min_inc_button",
                            decTag = "min_dec_button",
                            label = "Minute",
                        )
                        if (!preferences.use24HourFormat) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val isAm = hour < 12
                                PeriodChip(
                                    label = "AM",
                                    selected = isAm,
                                    onClick = { if (hour >= 12) hour -= 12 },
                                )
                                PeriodChip(
                                    label = "PM",
                                    selected = !isAm,
                                    onClick = { if (hour < 12) hour += 12 },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(6 to 0, 6 to 30, 7 to 0, 7 to 30, 8 to 0).forEach { (ph, pm) ->
                            FilterChip(
                                selected = hour == ph && minute == pm,
                                onClick = { hour = ph; minute = pm },
                                label = {
                                    Text(TimeUtils.formatFullTime(ph, pm, preferences.use24HourFormat))
                                },
                            )
                        }
                    }
                }
            }

            // Label Input
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(40) },
                label = { Text("Alarm label") },
                placeholder = { Text("Morning workout, early flight...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_label_input"),
            )

            // Repeat Days
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Repeat", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = TimeUtils.formatRepeatDays(repeatMask),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TimeUtils.dayLabels().forEachIndexed { idx, dayChar ->
                        val selected = TimeUtils.isDaySelected(repeatMask, idx)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .clickable { repeatMask = TimeUtils.toggleDay(repeatMask, idx) }
                                .testTag("day_chip_$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = dayChar,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = repeatMask == TimeUtils.WEEKDAYS_MASK,
                        onClick = { repeatMask = TimeUtils.WEEKDAYS_MASK },
                        label = { Text("Weekdays") },
                    )
                    FilterChip(
                        selected = repeatMask == TimeUtils.EVERY_DAY_MASK,
                        onClick = { repeatMask = TimeUtils.EVERY_DAY_MASK },
                        label = { Text("Every day") },
                    )
                    FilterChip(
                        selected = repeatMask == 0,
                        onClick = { repeatMask = 0 },
                        label = { Text("One-time") },
                    )
                }
            }

            // Trusted Friend Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Friend to message if missed", style = MaterialTheme.typography.titleSmall)
                if (friends.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onQuickAddFriend),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Add your first buddy in the Buddies tab",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        friends.forEach { friend ->
                            val isSelected = selectedFriend?.id == friend.id
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                    .clickable { selectedFriendId = friend.id }
                                    .testTag("pick_friend_${friend.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BuddyAvatar(friend = friend, size = 32.dp)
                                    Column {
                                        Text(
                                            text = friend.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = friend.relationship,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                                .clickable(onClick = onQuickAddFriend),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Add", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Grace Period Before Alerting Friend
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Alert friend if not awake within",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(1, 2, 3, 5, 10, 15).forEach { min ->
                        FilterChip(
                            selected = graceMinutes == min,
                            onClick = { graceMinutes = min },
                            label = { Text("$min min") },
                            modifier = Modifier.testTag("grace_chip_$min"),
                        )
                    }
                }
            }

            // Wake-Up Challenge & Snooze
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Wake-up challenge", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ChallengeType.HOLD, ChallengeType.MATH, ChallengeType.SIMPLE).forEach { type ->
                        FilterChip(
                            selected = challengeType == type,
                            onClick = { challengeType = type },
                            label = { Text(challengeLabel(type)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Max snoozes before alert", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 3).forEach { count ->
                        FilterChip(
                            selected = maxSnoozes == count,
                            onClick = { maxSnoozes = count },
                            label = { Text(if (count == 0) "No snooze" else "$count×") },
                        )
                    }
                }
                if (maxSnoozes > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 5, 10).forEach { sMin ->
                            FilterChip(
                                selected = snoozeMinutes == sMin,
                                onClick = { snoozeMinutes = sMin },
                                label = { Text("${sMin}m snooze") },
                            )
                        }
                    }
                }
            }

            // Custom Alert Message + Live SMS Preview
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customMessage,
                    onValueChange = { customMessage = it.take(240) },
                    label = { Text("Custom SMS message (optional)") },
                    placeholder = { Text("Uses your default message if left blank") },
                    supportingText = { Text("Supports {name}, {time}, {label}") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SmsPreviewBubble(
                    recipientName = selectedFriend?.name.orEmpty(),
                    messageText = previewText,
                )
            }

            // Alarm Tone Selector with Preview & Custom Upload
            AlarmToneSelector(
                selectedToneId = toneId,
                customToneUri = customToneUri,
                customToneName = customToneName,
                previewingToneId = previewingToneId,
                onSelectTone = { chosenId -> toneId = chosenId },
                onPreviewTone = onPreviewTone,
                onStopPreview = onStopTonePreview,
                onImportCustomTone = { pickedUri ->
                    onImportCustomTone(pickedUri) { fileUri, displayName ->
                        customToneUri = fileUri
                        customToneName = displayName
                        toneId = AlarmToneCatalog.TONE_CUSTOM
                    }
                },
            )

            // Vibrate Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Vibrate while ringing", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Pulsing pattern alongside alarm sound",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = vibrate, onCheckedChange = { vibrate = it })
            }

            // Save Button
            Button(
                onClick = {
                    onStopTonePreview()
                    val saved = AlarmEntity(
                        id = existingAlarm?.id ?: 0L,
                        label = label.trim().ifBlank { "Morning Alarm" },
                        hour = hour,
                        minute = minute,
                        repeatDaysMask = repeatMask,
                        enabled = true,
                        graceMinutes = graceMinutes,
                        snoozeMinutes = snoozeMinutes,
                        maxSnoozes = maxSnoozes,
                        challengeType = challengeType,
                        friendId = selectedFriend?.id,
                        customMessage = customMessage.trim(),
                        vibrate = vibrate,
                        toneId = toneId,
                        customToneUri = customToneUri,
                        customToneName = customToneName,
                        createdAt = existingAlarm?.createdAt ?: System.currentTimeMillis(),
                    )
                    onSave(saved)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("save_alarm_button"),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isEditing) "Save Alarm Changes" else "Set Alarm",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun TimeStepperColumn(
    value: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    incTag: String,
    decTag: String,
    label: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.testTag(incTag),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Increase $label",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.testTag(decTag),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Decrease $label",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun PeriodChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
