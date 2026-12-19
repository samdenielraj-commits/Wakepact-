package com.example.ui.screens.tools

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SensorsOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class CompassSensorStatus {
    LISTENING,
    UNAVAILABLE,
}

@Composable
fun CompassToolView(
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current

    var retryKey by remember { mutableIntStateOf(0) }
    var headingDegrees by remember { mutableFloatStateOf(0f) }
    var hasReading by remember { mutableStateOf(false) }
    var sensorStatus by remember { mutableStateOf(CompassSensorStatus.LISTENING) }
    var sensorSourceLabel by remember { mutableStateOf("Waiting for sensor") }
    var accuracyLevel by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) }

    DisposableEffect(context, retryKey) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationVector = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (sensorManager == null || (rotationVector == null && (accelerometer == null || magnetometer == null))) {
            sensorStatus = CompassSensorStatus.UNAVAILABLE
            sensorSourceLabel = "No magnetometer or rotation sensor detected"
            onDispose {}
        } else {
            sensorStatus = CompassSensorStatus.LISTENING
            hasReading = false
            val accelValues = FloatArray(3)
            val magValues = FloatArray(3)
            var hasAccel = false
            var hasMag = false
            val rotationMatrix = FloatArray(9)
            val orientation = FloatArray(3)
            var smoothSin = 0.0
            var smoothCos = 1.0
            var initializedFilter = false

            fun pushAzimuthRad(azimuthRad: Float) {
                val targetSin = sin(azimuthRad.toDouble())
                val targetCos = cos(azimuthRad.toDouble())
                if (!initializedFilter) {
                    smoothSin = targetSin
                    smoothCos = targetCos
                    initializedFilter = true
                } else {
                    val alpha = 0.16
                    smoothSin += alpha * (targetSin - smoothSin)
                    smoothCos += alpha * (targetCos - smoothCos)
                }
                val smoothed = atan2(smoothSin, smoothCos) * (180.0 / PI)
                val normalized = ((smoothed + 360.0) % 360.0).toFloat()
                headingDegrees = normalized
                hasReading = true
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                            SensorManager.getOrientation(rotationMatrix, orientation)
                            pushAzimuthRad(orientation[0])
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            System.arraycopy(event.values, 0, accelValues, 0, 3)
                            hasAccel = true
                            if (hasMag && SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magValues)) {
                                SensorManager.getOrientation(rotationMatrix, orientation)
                                pushAzimuthRad(orientation[0])
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            System.arraycopy(event.values, 0, magValues, 0, 3)
                            hasMag = true
                            if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magValues)) {
                                SensorManager.getOrientation(rotationMatrix, orientation)
                                pushAzimuthRad(orientation[0])
                            }
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    accuracyLevel = accuracy
                }
            }

            if (rotationVector != null) {
                sensorSourceLabel = "Rotation Vector Sensor"
                sensorManager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_UI)
            } else {
                sensorSourceLabel = "Accelerometer + Magnetometer"
                sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
                sensorManager.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_UI)
            }

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    val roundedDeg = ((headingDegrees.roundToInt()) % 360 + 360) % 360
    val cardinal = cardinalDirection(roundedDeg.toFloat())
    val accuracyLabel = when (accuracyLevel) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "HIGH ACCURACY"
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "MEDIUM ACCURACY"
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "CALIBRATE (∞)"
        else -> "UNRELIABLE"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("compass_tool_view"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (sensorStatus == CompassSensorStatus.UNAVAILABLE) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(28.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .background(
                                    semantic.warning.copy(alpha = 0.16f),
                                    RoundedCornerShape(20.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SensorsOff,
                                contentDescription = "Compass sensors unavailable",
                                tint = semantic.warning,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        StatusPill(
                            text = "SENSOR UNAVAILABLE",
                            color = semantic.warning,
                            containerColor = semantic.warning.copy(alpha = 0.16f),
                        )
                        Text(
                            text = "Compass hardware not detected",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "This device or emulator doesn't expose a magnetometer or rotation vector sensor. Open SR WakePact on a physical phone with motion sensors for a live N/E/S/W heading.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        FilledTonalButton(
                            onClick = { retryKey++ },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("compass_retry_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry Sensor")
                        }
                    }
                }
            }
        } else {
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
                                        semantic.awake.copy(alpha = 0.12f),
                                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0f),
                                    ),
                                    radius = 580f,
                                )
                            )
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            StatusPill(
                                text = if (hasReading) accuracyLabel else "CALIBRATING",
                                color = if (hasReading && accuracyLevel >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) {
                                    semantic.awake
                                } else {
                                    semantic.warning
                                },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                icon = Icons.Rounded.Explore,
                            )

                            // Degree Readout
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (hasReading) "$roundedDeg° $cardinal" else "--° --",
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("compass_degree_readout"),
                                )
                                Text(
                                    text = if (hasReading) sensorSourceLabel else "Move phone in a figure-8 to acquire heading",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            // Rotating Compass Dial Canvas
                            val ringColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            val northColor = MaterialTheme.colorScheme.primary
                            val southColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            val activeTick = MaterialTheme.colorScheme.onSurface

                            Box(
                                modifier = Modifier.size(252.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val outerR = size.minDimension / 2f - 12.dp.toPx()

                                    // Fixed outer bezel
                                    drawCircle(
                                        color = ringColor,
                                        radius = outerR,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = 3.dp.toPx()),
                                    )

                                    // Fixed top lubber marker (phone heading direction)
                                    val lubber = Path().apply {
                                        moveTo(cx, cy - outerR - 8.dp.toPx())
                                        lineTo(cx - 7.dp.toPx(), cy - outerR + 6.dp.toPx())
                                        lineTo(cx + 7.dp.toPx(), cy - outerR + 6.dp.toPx())
                                        close()
                                    }
                                    drawPath(path = lubber, color = northColor)

                                    // Rotate compass rose opposite azimuth so North always points toward magnetic north
                                    rotate(degrees = -headingDegrees, pivot = Offset(cx, cy)) {
                                        for (deg in 0 until 360 step 5) {
                                            val isCardinal = deg % 90 == 0
                                            val isMajor = deg % 30 == 0
                                            val tickLen = when {
                                                isCardinal -> 18.dp.toPx()
                                                isMajor -> 12.dp.toPx()
                                                else -> 6.dp.toPx()
                                            }
                                            val angle = Math.toRadians((deg - 90).toDouble())
                                            val startR = outerR - 6.dp.toPx()
                                            val endR = startR - tickLen
                                            drawLine(
                                                color = when {
                                                    deg == 0 -> northColor
                                                    isCardinal -> activeTick
                                                    isMajor -> activeTick.copy(alpha = 0.6f)
                                                    else -> ringColor
                                                },
                                                start = Offset(
                                                    cx + (startR * cos(angle)).toFloat(),
                                                    cy + (startR * sin(angle)).toFloat(),
                                                ),
                                                end = Offset(
                                                    cx + (endR * cos(angle)).toFloat(),
                                                    cy + (endR * sin(angle)).toFloat(),
                                                ),
                                                strokeWidth = when {
                                                    isCardinal -> 3.dp.toPx()
                                                    isMajor -> 2.dp.toPx()
                                                    else -> 1.dp.toPx()
                                                },
                                            )
                                        }

                                        // North/South center needle
                                        val needleLen = outerR * 0.56f
                                        val northPath = Path().apply {
                                            moveTo(cx, cy - needleLen)
                                            lineTo(cx - 11.dp.toPx(), cy)
                                            lineTo(cx + 11.dp.toPx(), cy)
                                            close()
                                        }
                                        val southPath = Path().apply {
                                            moveTo(cx, cy + needleLen)
                                            lineTo(cx - 11.dp.toPx(), cy)
                                            lineTo(cx + 11.dp.toPx(), cy)
                                            close()
                                        }
                                        drawPath(path = northPath, color = northColor)
                                        drawPath(path = southPath, color = southColor)
                                        drawCircle(color = activeTick, radius = 6.dp.toPx(), center = Offset(cx, cy))
                                    }
                                }

                                // Static cardinal reference guide pills
                                Text(
                                    text = "N",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 34.dp),
                                )
                                Text(
                                    text = "S",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 34.dp),
                                )
                                Text(
                                    text = "W",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 34.dp),
                                )
                                Text(
                                    text = "E",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 34.dp),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Keep device flat for best accuracy.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FilledTonalButton(
                                    onClick = { retryKey++ },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("compass_recalibrate_button"),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun cardinalDirection(deg: Float): String {
    val norm = ((deg % 360f) + 360f) % 360f
    return when {
        norm >= 337.5f || norm < 22.5f -> "N"
        norm < 67.5f -> "NE"
        norm < 112.5f -> "E"
        norm < 157.5f -> "SE"
        norm < 202.5f -> "S"
        norm < 247.5f -> "SW"
        norm < 292.5f -> "W"
        else -> "NW"
    }
}
