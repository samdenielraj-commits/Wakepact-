package com.example.alarm

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.WakePactApp
import com.example.data.ChallengeType
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WakePactTheme
import com.example.util.TimeUtils
import kotlinx.coroutines.delay
import kotlin.random.Random

class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenDisplay()

        val app = application as WakePactApp
        // Now that the Activity is foregrounded, promote the keep-alive service safely.
        app.ringingController.tryPromoteToForegroundService(this)

        setContent {
            val ringingState by AlarmRingingStateHolder.state.collectAsStateWithLifecycle()

            LaunchedEffect(ringingState) {
                if (ringingState == null) {
                    finish()
                }
            }

            WakePactTheme(themeMode = ThemeMode.DARK) {
                val state = ringingState
                if (state != null) {
                    AlarmRingingScreen(
                        state = state,
                        onDismiss = { app.ringingController.dismiss() },
                        onSnooze = { app.ringingController.snooze() },
                        onSendAllClear = { app.ringingController.sendAllClear() },
                        onCloseAfterAlert = { app.ringingController.closeAfterAlert() },
                        onTestTone = { app.ringingController.playTestTone() },
                        onEnableAudio = { app.ringingController.enableAudioFromUserTap() },
                    )
                }
            }
        }
    }

    private fun configureLockScreenDisplay() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(KeyguardManager::class.java)
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }
}

@Composable
private fun AlarmRingingScreen(
    state: ActiveRingingState,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
    onSendAllClear: () -> Unit,
    onCloseAfterAlert: () -> Unit,
    onTestTone: () -> Unit,
    onEnableAudio: () -> Unit,
) {
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current
    val isEscalated = state.escalationStage != EscalationStage.COUNTDOWN
    val urgentProgress = if (state.graceTotalSeconds > 0) {
        1f - (state.remainingSeconds.toFloat() / state.graceTotalSeconds.toFloat())
    } else 1f
    val isUrgent = !isEscalated && state.remainingSeconds <= 15L

    val accentColor by animateColorAsState(
        targetValue = when {
            isEscalated && state.escalationStage == EscalationStage.SENT -> semantic.warning
            isEscalated -> semantic.alert
            isUrgent -> semantic.alert
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(400),
        label = "ring_accent",
    )

    val pulseTransition = rememberInfiniteTransition(label = "radar")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isEscalated) 0.28f else 0.22f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background,
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Status Header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.16f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isEscalated) Icons.Rounded.WarningAmber else Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = when {
                                isEscalated -> "FRIEND ALERT TRIGGERED"
                                state.isTestAlarm -> "TEST ALARM RINGING"
                                else -> "WAKE UP CHECK"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = state.alarmLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = state.alarmTimeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                AudioStatusBar(
                    status = state.audioStatus,
                    isEscalated = isEscalated,
                    onTestTone = onTestTone,
                    onEnableAudio = onEnableAudio,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Central Countdown Ring
            Box(
                modifier = Modifier.size(230.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 10.dp.toPx()
                    if (!isEscalated) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.10f),
                            radius = (size.minDimension / 2f) * pulse,
                        )
                    }
                    drawCircle(
                        color = accentColor.copy(alpha = 0.18f),
                        radius = size.minDimension / 2f - strokeWidth,
                        style = Stroke(width = strokeWidth),
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = (if (isEscalated) 360f else (1f - urgentProgress) * 360f),
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isEscalated) {
                        Icon(
                            imageVector = if (state.allClearSent) Icons.Rounded.CheckCircle else Icons.Rounded.MarkChatRead,
                            contentDescription = "Alert triggered",
                            tint = if (state.allClearSent) semantic.awake else accentColor,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (state.allClearSent) "All-Clear Sent" else "Timer Expired",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    } else {
                        Text(
                            text = TimeUtils.formatSecondsCountdown(state.remainingSeconds),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (state.friend != null) "until ${state.friend.name} is alerted" else "grace remaining",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Friend Preview Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (isEscalated) accentColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(22.dp),
                    ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Message,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    state.friend == null -> "No trusted friend selected"
                                    isEscalated -> "Alert status for ${state.friend.name}"
                                    else -> "Queued message to ${state.friend.name}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = when {
                                    isEscalated -> state.escalationDetail
                                    state.friend != null -> state.friend.phone
                                    else -> "Assign a friend in Buddies for auto-alerts."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isEscalated && state.escalationStage != EscalationStage.SENT) {
                                    semantic.warning
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    if (state.alertMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "\"${state.alertMessage}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Controls Area
            if (isEscalated) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.friend != null && !state.allClearSent) {
                        Button(
                            onClick = onSendAllClear,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("send_all_clear_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semantic.awake,
                                contentColor = Color(0xFF002116),
                            ),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "I'm Awake — Send All-Clear",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    if (state.friend != null && state.escalationStage == EscalationStage.FAILED) {
                        FilledTonalButton(
                            onClick = {
                                FriendAlertDispatcher.openSmsComposer(
                                    context,
                                    state.friend.phone,
                                    state.alertMessage,
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("open_sms_fallback_button"),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Icon(Icons.Rounded.Message, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Retry Manually via Messages (sms:)")
                        }
                    }
                    OutlinedButton(
                        onClick = onCloseAfterAlert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("close_alert_screen_button"),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text("Close Alarm Screen")
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (state.challengeType) {
                        ChallengeType.MATH -> MathDismissChallenge(onSolved = onDismiss)
                        ChallengeType.SIMPLE -> {
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .testTag("simple_dismiss_button"),
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                Icon(Icons.Rounded.AlarmOff, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("I'm Awake — Dismiss", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        else -> HoldToDismissButton(onCompleted = onDismiss)
                    }

                    val snoozesLeft = (state.maxSnoozes - state.snoozeCount).coerceAtLeast(0)
                    if (snoozesLeft > 0) {
                        FilledTonalButton(
                            onClick = onSnooze,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("snooze_alarm_button"),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Icon(Icons.Rounded.Snooze, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            val label = if (state.isTestAlarm) {
                                "Snooze 10s ($snoozesLeft left)"
                            } else {
                                "Snooze ${state.snoozeMinutes}m ($snoozesLeft left)"
                            }
                            Text(label)
                        }
                    } else {
                        Text(
                            text = "No snoozes left — dismissing stops the friend alert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldToDismissButton(onCompleted: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var isPressing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPressing) {
        if (isPressing) {
            val totalMs = 1500L
            val stepMs = 30L
            var elapsed = 0L
            while (elapsed < totalMs && isPressing) {
                delay(stepMs)
                elapsed += stepMs
                progress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            }
            if (progress >= 1f && isPressing) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCompleted()
            }
        } else {
            progress = 0f
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.5.dp, primary.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressing = true
                        tryAwaitRelease()
                        isPressing = false
                    }
                )
            }
            .testTag("hold_to_dismiss_button"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(64.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(primary, MaterialTheme.colorScheme.secondary)
                    )
                )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AlarmOff,
                contentDescription = null,
                tint = if (progress > 0.55f) MaterialTheme.colorScheme.onPrimary else primary,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isPressing) "Keep holding..." else "Press & Hold to Dismiss",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (progress > 0.55f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun MathDismissChallenge(onSolved: () -> Unit) {
    val (a, b, answer, options) = remember {
        val x = Random.nextInt(12, 42)
        val y = Random.nextInt(8, 29)
        val ans = x + y
        val wrong = mutableSetOf<Int>()
        while (wrong.size < 3) {
            val delta = listOf(-10, -4, -2, -1, 1, 2, 4, 10).random()
            val candidate = ans + delta
            if (candidate > 0 && candidate != ans) wrong.add(candidate)
        }
        val choices = (wrong + ans).shuffled()
        Quadruple(x, y, ans, choices)
    }
    var wrongTap by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Solve to dismiss: $a + $b = ?",
            style = MaterialTheme.typography.titleMedium,
            color = if (wrongTap) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { choice ->
                FilledTonalButton(
                    onClick = {
                        if (choice == answer) {
                            onSolved()
                        } else {
                            wrongTap = true
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("math_option_$choice"),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = choice.toString(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioStatusBar(
    status: AlarmAudioStatus,
    isEscalated: Boolean,
    onTestTone: () -> Unit,
    onEnableAudio: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val (statusColor, statusBg, icon) = when (status) {
        AlarmAudioStatus.PLAYING -> Triple(semantic.awake, semantic.awakeContainer, Icons.Rounded.VolumeUp)
        AlarmAudioStatus.MUTED -> Triple(semantic.alert, semantic.alertContainer, Icons.Rounded.VolumeOff)
        AlarmAudioStatus.LOCKED -> Triple(semantic.warning, semantic.warningContainer, Icons.Rounded.VolumeOff)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = statusBg,
            modifier = Modifier
                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                .testTag("audio_status_indicator"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Audio Status: ${status.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onTestTone,
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("ringing_test_tone_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test Tone", style = MaterialTheme.typography.labelMedium)
            }
            if (!isEscalated && status != AlarmAudioStatus.PLAYING) {
                OutlinedButton(
                    onClick = onEnableAudio,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("ringing_enable_audio_button"),
                ) {
                    Text("Enable Audio", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

