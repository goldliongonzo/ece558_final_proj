package com.example.rccarcontroller

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun JoystickView(
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    thumbSize: Dp = 72.dp,
    onMove: (x: Float, y: Float) -> Unit = { _, _ -> }
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val thumbSizePx = with(density) { thumbSize.toPx() }
    val maxRadiusPx = (sizePx - thumbSizePx) / 2f

    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val darkBaseColor = Color(0xFF1E1E24)
    val outerRimColor = Color(0xFF2D2D38)

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val centerX = sizePx / 2f
                        val centerY = sizePx / 2f
                        val dx = offset.x - centerX
                        val dy = offset.y - centerY
                        val distance = sqrt(dx * dx + dy * dy)
                        val angle = atan2(dy, dx)
                        val clampedDistance = distance.coerceAtMost(maxRadiusPx)

                        val newX = cos(angle) * clampedDistance
                        val newY = sin(angle) * clampedDistance

                        scope.launch {
                            offsetX.snapTo(newX)
                            offsetY.snapTo(newY)
                        }

                        val normX = (newX / maxRadiusPx).coerceIn(-1f, 1f)
                        val normY = (-newY / maxRadiusPx).coerceIn(-1f, 1f)
                        onMove(normX, normY)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val currentX = offsetX.value + dragAmount.x
                        val currentY = offsetY.value + dragAmount.y
                        val distance = sqrt(currentX * currentX + currentY * currentY)
                        val angle = atan2(currentY, currentX)
                        val clampedDistance = distance.coerceAtMost(maxRadiusPx)

                        val newX = cos(angle) * clampedDistance
                        val newY = sin(angle) * clampedDistance

                        scope.launch {
                            offsetX.snapTo(newX)
                            offsetY.snapTo(newY)
                        }

                        val normX = (newX / maxRadiusPx).coerceIn(-1f, 1f)
                        val normY = (-newY / maxRadiusPx).coerceIn(-1f, 1f)
                        onMove(normX, normY)
                    },
                    onDragEnd = {
                        scope.launch {
                            launch { offsetX.animateTo(0f, spring()) }
                            launch { offsetY.animateTo(0f, spring()) }
                        }
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        scope.launch {
                            launch { offsetX.animateTo(0f, spring()) }
                            launch { offsetY.animateTo(0f, spring()) }
                        }
                        onMove(0f, 0f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
            val baseRadius = size.toPx() / 2f - 4.dp.toPx()

            // 1. Solid dark recessed socket base
            drawCircle(
                color = darkBaseColor,
                radius = baseRadius,
                center = center
            )

            // 2. Outer metallic rim stroke
            drawCircle(
                color = outerRimColor,
                radius = baseRadius,
                center = center,
                style = Stroke(width = 4.dp.toPx())
            )

            // 3. Outer accent ring outline
            drawCircle(
                color = primaryColor.copy(alpha = 0.5f),
                radius = baseRadius - 3.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // 4. Cardinal notch marks (N, S, E, W)
            val notchOffset = baseRadius - 8.dp.toPx()
            val notchLen = 8.dp.toPx()
            val notchColor = primaryColor.copy(alpha = 0.7f)

            drawLine(
                color = notchColor,
                start = Offset(center.x, center.y - notchOffset),
                end = Offset(center.x, center.y - notchOffset + notchLen),
                strokeWidth = 3.dp.toPx()
            )
            drawLine(
                color = notchColor,
                start = Offset(center.x, center.y + notchOffset - notchLen),
                end = Offset(center.x, center.y + notchOffset),
                strokeWidth = 3.dp.toPx()
            )
            drawLine(
                color = notchColor,
                start = Offset(center.x - notchOffset, center.y),
                end = Offset(center.x - notchOffset + notchLen, center.y),
                strokeWidth = 3.dp.toPx()
            )
            drawLine(
                color = notchColor,
                start = Offset(center.x + notchOffset - notchLen, center.y),
                end = Offset(center.x + notchOffset, center.y),
                strokeWidth = 3.dp.toPx()
            )

            // 5. Solid-Colored Movable Joystick Thumbstick Cap
            val thumbCenter = Offset(center.x + offsetX.value, center.y + offsetY.value)
            val thumbRadius = thumbSize.toPx() / 2f

            // Solid outer primary border ring
            drawCircle(
                color = primaryColor,
                radius = thumbRadius,
                center = thumbCenter
            )

            // Solid primaryContainer cap fill
            drawCircle(
                color = primaryContainer,
                radius = thumbRadius - 3.dp.toPx(),
                center = thumbCenter
            )

            // Solid inner center circle
            drawCircle(
                color = primaryColor,
                radius = thumbRadius * 0.45f,
                center = thumbCenter
            )
        }
    }
}
