package com.example.rccarcontroller

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rccarcontroller.ui.theme.RCCarControllerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteControlScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val settingsPrefs = remember { context.getSharedPreferences("rccar_settings_prefs", Context.MODE_PRIVATE) }
    val isCameraEnabledSetting = remember { settingsPrefs.getBoolean("enable_camera", true) }
    val isMqttTelemetryEnabledSetting = remember { settingsPrefs.getBoolean("enable_mqtt_telemetry", true) }

    val cameraConfig = remember { CameraConfig.load(context) }
    val mqttConfig = remember { MqttConfig.load(context) }

    var cameraStreamEnabled by remember { mutableStateOf(isCameraEnabledSetting) }
    var cameraState by remember { mutableStateOf<CameraStreamState>(CameraStreamState.Disconnected) }
    var retryTrigger by remember { mutableIntStateOf(0) }

    var joystickX by remember { mutableFloatStateOf(0f) }
    var joystickY by remember { mutableFloatStateOf(0f) }

    var packetsSentCount by remember { mutableIntStateOf(0) }
    var isPublishingActive by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // Continuous MQTT Telemetry Loop (Sends payload every publishIntervalMs)
    LaunchedEffect(mqttConfig) {
        var originSentCount = 0

        while (isActive) {
            val x = joystickX
            val y = joystickY
            val isAtOrigin = (abs(x) < 0.01f && abs(y) < 0.01f)

            if (isAtOrigin) {
                if (originSentCount < mqttConfig.originRepeatCount) {
                    MqttManager.publishJoystickState(0f, 0f)
                    originSentCount++
                    packetsSentCount++
                    isPublishingActive = true
                } else {
                    isPublishingActive = false
                }
            } else {
                originSentCount = 0
                MqttManager.publishJoystickState(x, y)
                packetsSentCount++
                isPublishingActive = true
            }

            delay(mqttConfig.publishIntervalMs)
        }
    }

    val handleBack: () -> Unit = {
        val activity = context as? Activity
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onBack()
    }

    BackHandler(onBack = handleBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Fullscreen Live Camera Background Layer (Only rendered if enable_camera setting is ON)
        if (isCameraEnabledSetting) {
            MjpegStreamView(
                streamUrl = cameraConfig.streamUrl,
                isEnabled = cameraStreamEnabled,
                maxRetryCount = cameraConfig.maxRetryCount,
                retryTrigger = retryTrigger,
                onStateChange = { newState ->
                    cameraState = newState
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Overlay Remote Controls Layer
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "REMOTE CONTROL",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = handleBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    actions = {
                        if (isCameraEnabledSetting) {
                            val isConnecting = cameraState is CameraStreamState.Connecting
                            val isConnected = cameraState is CameraStreamState.Connected

                            Button(
                                onClick = {
                                    if (isConnected) {
                                        cameraStreamEnabled = false
                                    } else {
                                        cameraStreamEnabled = true
                                        retryTrigger++
                                    }
                                },
                                enabled = !isConnecting,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.padding(end = 12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isConnected)
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f)
                                    else
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                    contentColor = if (isConnected)
                                        MaterialTheme.colorScheme.onErrorContainer
                                    else
                                        MaterialTheme.colorScheme.onPrimaryContainer,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = when {
                                        isConnected -> "Disconnect Camera"
                                        isConnecting -> "Connecting..."
                                        else -> "Retry Connection"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(start = 12.dp, end = 24.dp, top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left side: Videogame Controller Analog Stick
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    JoystickView(
                        size = 200.dp,
                        thumbSize = 76.dp,
                        onMove = { x, y ->
                            joystickX = x
                            joystickY = y
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Real-time Joystick Position Telemetry Readout
                    Box(
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "X: %+.2f | Y: %+.2f", joystickX, joystickY),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Right side: Telemetry & MQTT Stream Dashboard Card (Visible if enable_mqtt_telemetry setting is ON)
                if (isMqttTelemetryEnabledSetting) {
                    Card(
                        modifier = Modifier
                            .width(260.dp)
                            .padding(vertical = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "MQTT TELEMETRY",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.2.sp
                            )

                            Text(
                                text = "Topic: ${mqttConfig.controlTopic}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Text(
                                text = "Interval: ${mqttConfig.publishIntervalMs}ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            // Payload JSON Box
                            val currentThrottle = (joystickY * 100f).roundToInt()
                            val currentSteering = (joystickX * 100f).roundToInt()
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = Color.Black.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "{\"throttle\": $currentThrottle, \"steering\": $currentSteering}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            // Stream Status Line
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isPublishingActive) "🟢" else "⏸️",
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = if (isPublishingActive) "Streaming Telemetry" else "Idle (Origin Limit)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPublishingActive) Color(0xFF81C784) else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(device = "spec:parent=pixel_5,orientation=landscape", showBackground = true)
@Composable
fun RemoteControlScreenPreview() {
    RCCarControllerTheme {
        RemoteControlScreen()
    }
}
