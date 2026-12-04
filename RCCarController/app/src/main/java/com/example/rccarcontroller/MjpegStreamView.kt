package com.example.rccarcontroller

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException

sealed class CameraStreamState {
    data object Disconnected : CameraStreamState()
    data class Connecting(val attempt: Int, val maxAttempts: Int) : CameraStreamState()
    data object Connected : CameraStreamState()
    data class Failed(val attempts: Int, val error: String?) : CameraStreamState()
}

@Composable
fun MjpegStreamView(
    streamUrl: String,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    maxRetryCount: Int = 3,
    retryTrigger: Int = 0,
    onStateChange: (CameraStreamState) -> Unit = {},
    contentScale: ContentScale = ContentScale.Crop
) {
    var frameBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var currentState by remember { mutableStateOf<CameraStreamState>(CameraStreamState.Disconnected) }

    LaunchedEffect(streamUrl, isEnabled, maxRetryCount, retryTrigger) {
        if (!isEnabled || streamUrl.isBlank()) {
            frameBitmap = null
            currentState = CameraStreamState.Disconnected
            onStateChange(CameraStreamState.Disconnected)
            return@LaunchedEffect
        }

        var attemptCount = 0
        var isStreamActive = false

        while (isActive && attemptCount < maxRetryCount && !isStreamActive) {
            attemptCount++
            val connectingState = CameraStreamState.Connecting(attemptCount, maxRetryCount)
            currentState = connectingState
            onStateChange(connectingState)

            var lastErrorMsg: String? = null
            try {
                withContext(Dispatchers.IO) {
                    var connection: HttpURLConnection? = null
                    var inputStream: InputStream? = null
                    try {
                        val url = URL(streamUrl)
                        connection = (url.openConnection() as HttpURLConnection).apply {
                            connectTimeout = 4000
                            readTimeout = 4000
                            requestMethod = "GET"
                            doInput = true
                        }
                        connection.connect()

                        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                            lastErrorMsg = "HTTP Error ${connection.responseCode}"
                            return@withContext
                        }

                        isStreamActive = true
                        withContext(Dispatchers.Main) {
                            currentState = CameraStreamState.Connected
                            onStateChange(CameraStreamState.Connected)
                        }

                        inputStream = BufferedInputStream(connection.inputStream)
                        val buffer = ByteArray(4096)
                        val frameBuffer = ByteArrayOutputStream()
                        var inJpeg = false
                        var prevByte = -1

                        while (isActive && isEnabled) {
                            val bytesRead = inputStream.read(buffer)
                            if (bytesRead == -1) break

                            for (i in 0 until bytesRead) {
                                val b = buffer[i].toInt() and 0xFF

                                if (!inJpeg) {
                                    if (prevByte == 0xFF && b == 0xD8) {
                                        inJpeg = true
                                        frameBuffer.reset()
                                        frameBuffer.write(0xFF)
                                        frameBuffer.write(0xD8)
                                    }
                                } else {
                                    frameBuffer.write(b)
                                    if (prevByte == 0xFF && b == 0xD9) {
                                        inJpeg = false
                                        val imageBytes = frameBuffer.toByteArray()
                                        val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                        if (bitmap != null) {
                                            withContext(Dispatchers.Main) {
                                                frameBitmap = bitmap
                                            }
                                        }
                                        frameBuffer.reset()
                                    }
                                }
                                prevByte = b
                            }
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        lastErrorMsg = e.localizedMessage ?: "Connection failed"
                        isStreamActive = false
                    } finally {
                        try {
                            inputStream?.close()
                        } catch (_: Exception) {}
                        connection?.disconnect()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErrorMsg = e.localizedMessage
                isStreamActive = false
            }

            if (!isStreamActive && attemptCount < maxRetryCount && isActive) {
                // Wait 1.5 seconds between retry attempts
                delay(1500)
            } else if (!isStreamActive && attemptCount >= maxRetryCount) {
                val failedState = CameraStreamState.Failed(maxRetryCount, lastErrorMsg)
                currentState = failedState
                onStateChange(failedState)
                frameBitmap = null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val currentBitmap = frameBitmap
        when (val state = currentState) {
            is CameraStreamState.Connected -> {
                if (currentBitmap != null) {
                    Image(
                        bitmap = currentBitmap.asImageBitmap(),
                        contentDescription = "OV2640 Live Camera Feed",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = contentScale
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Receiving video frames...",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            is CameraStreamState.Connecting -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.75f), shape = RoundedCornerShape(16.dp))
                        .padding(24.dp)
                ) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(36.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Connecting to Camera...",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Attempt ${state.attempt} of ${state.maxAttempts}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                }
            }
            is CameraStreamState.Failed -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.8f), shape = RoundedCornerShape(16.dp))
                        .padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VideocamOff,
                        contentDescription = "Camera Connection Failed",
                        tint = Color(0xFFE57373),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Camera Connection Failed",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Could not connect after ${state.attempts} attempts.\nPress 'Retry Connection' in the top bar to try again.",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            is CameraStreamState.Disconnected -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.8f), shape = RoundedCornerShape(16.dp))
                        .padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VideocamOff,
                        contentDescription = "Camera Disconnected",
                        tint = Color.Gray,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Camera Disconnected",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
