package com.example.rccarcontroller

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
    thumbSize: Dp = 70.dp,
    onMove: (x: Float, y: Float) -> Unit = { _, _ -> }
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val thumbSizePx = with(density) { thumbSize.toPx() }
    val maxRadiusPx = (sizePx - thumbSizePx) / 2f

    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }

    val accentColor = Color.Transparent
    val thumbCapColor = MaterialTheme.colorScheme.primaryContainer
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
            },
        contentAlignment = Alignment.Center
    ) {
        // Outer Gamepad Joystick Housing Base
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
            val radius = size.toPx() / 2f - 4.dp.toPx()

            // Solid dark recessed socket base
            drawCircle(
                color = darkBaseColor,
                radius = radius,
                center = center
            )

            // Outer metallic rim stroke
            drawCircle(
                color = outerRimColor,
                radius = radius,
                center = center,
                style = Stroke(width = 4.dp.toPx())
            )

            // Outer accent ring outline
            drawCircle(
                color = accentColor.copy(alpha = 0.5f),
                radius = radius - 3.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // Cardinal notch marks (N, S, E, W)
            val notchOffset = radius - 8.dp.toPx()
            val notchLen = 8.dp.toPx()
            val notchColor = accentColor.copy(alpha = 0.7f)

            // North & South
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
            // East & West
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
        }

        // Inner Solid-Colored Movable Joystick Cap
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.toInt(), offsetY.value.toInt()) }
                .size(thumbSize)
                .shadow(elevation = 8.dp, shape = CircleShape)
                .clip(CircleShape)
        ) {
            Canvas(modifier = Modifier.size(thumbSize)) {
                val thumbCenter = Offset(size.toPx() / 2f, size.toPx() / 2f)
                val radius = size.toPx() / 2f

                // Solid primary cap background
                drawCircle(
                    color = thumbCapColor,
                    radius = radius,
                    center = thumbCenter
                )

                // Solid inner center circle
                drawCircle(
                    color = accentColor,
                    radius = radius * 0.45f,
                    center = thumbCenter
                )
            }
        }
    }
}
