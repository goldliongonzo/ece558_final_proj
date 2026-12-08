package com.example.rccarcontroller

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ThrottleSliderView(
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
    width: Dp = 56.dp,
    thumbHeight: Dp = 44.dp,
    onThrottleChange: (value: Float) -> Unit = {}
) {
    val density = LocalDensity.current
    val heightPx = with(density) { height.toPx() }
    val thumbHeightPx = with(density) { thumbHeight.toPx() }
    val maxTravelPx = heightPx - thumbHeightPx
    val centerTravelPx = maxTravelPx / 2f

    val scope = rememberCoroutineScope()
    // Position 0 = Top (+100%), Center = Neutral (0%), Bottom = Reverse (-100%)
    val thumbOffsetY = remember { Animatable(centerTravelPx) }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val forwardFillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    val reverseFillColor = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
    val thumbColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)

    // Calculate normalized throttle between -1.0 (bottom) and +1.0 (top)
    val currentThrottle = ((centerTravelPx - thumbOffsetY.value) / centerTravelPx).coerceIn(-1f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        // "Throttle" Section Label
        Text(
            text = "THROTTLE",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Main Vertical Slider Box
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val clampedY = (offset.y - thumbHeightPx / 2f).coerceIn(0f, maxTravelPx)
                            scope.launch {
                                thumbOffsetY.snapTo(clampedY)
                            }
                            val normThrottle = ((centerTravelPx - clampedY) / centerTravelPx).coerceIn(-1f, 1f)
                            onThrottleChange(normThrottle)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val newY = (thumbOffsetY.value + dragAmount.y).coerceIn(0f, maxTravelPx)
                            scope.launch {
                                thumbOffsetY.snapTo(newY)
                            }
                            val normThrottle = ((centerTravelPx - newY) / centerTravelPx).coerceIn(-1f, 1f)
                            onThrottleChange(normThrottle)
                        },
                        onDragEnd = {
                            // Automatically spring back to center (0 throttle) when released
                            scope.launch {
                                thumbOffsetY.animateTo(centerTravelPx, spring())
                            }
                            onThrottleChange(0f)
                        },
                        onDragCancel = {
                            scope.launch {
                                thumbOffsetY.animateTo(centerTravelPx, spring())
                            }
                            onThrottleChange(0f)
                        }
                    )
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // Track Canvas Background, Center Notch & Active Fill Bar
            Canvas(modifier = Modifier.height(height).width(width)) {
                val corner = 16.dp.toPx()
                val strokeWidth = 2.dp.toPx()
                val trackCenterY = heightPx / 2f

                // Draw background track
                drawRoundRect(
                    color = trackColor,
                    size = size,
                    cornerRadius = CornerRadius(corner, corner)
                )

                // Active throttle fill bar from center line
                val thumbCenterY = thumbOffsetY.value + thumbHeightPx / 2f

                if (thumbCenterY < trackCenterY) {
                    // Forward Throttle (filling UP from center)
                    val fillHeight = trackCenterY - thumbCenterY
                    drawRoundRect(
                        color = forwardFillColor,
                        topLeft = Offset(0f, thumbCenterY),
                        size = Size(width.toPx(), fillHeight),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                } else if (thumbCenterY > trackCenterY) {
                    // Reverse Throttle (filling DOWN from center)
                    val fillHeight = thumbCenterY - trackCenterY
                    drawRoundRect(
                        color = reverseFillColor,
                        topLeft = Offset(0f, trackCenterY),
                        size = Size(width.toPx(), fillHeight),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                }

                // Center Notch Line (0% Neutral Indicator)
                drawLine(
                    color = strokeColor,
                    start = Offset(4.dp.toPx(), trackCenterY),
                    end = Offset(width.toPx() - 4.dp.toPx(), trackCenterY),
                    strokeWidth = 3.dp.toPx()
                )

                // Draw outer track border
                drawRoundRect(
                    color = strokeColor,
                    size = size,
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = strokeWidth)
                )
            }

            // Movable Slider Thumb Handle
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, thumbOffsetY.value.toInt()) }
                    .width(width)
                    .height(thumbHeight)
                    .shadow(elevation = 6.dp, shape = RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(thumbColor),
                contentAlignment = Alignment.Center
            ) {
                // Grip lines on thumb handle
                Canvas(modifier = Modifier.width(20.dp).height(12.dp)) {
                    val lineY1 = size.height * 0.3f
                    val lineY2 = size.height * 0.7f
                    drawLine(
                        color = strokeColor,
                        start = Offset(0f, lineY1),
                        end = Offset(size.width, lineY1),
                        strokeWidth = 3.dp.toPx()
                    )
                    drawLine(
                        color = strokeColor,
                        start = Offset(0f, lineY2),
                        end = Offset(size.width, lineY2),
                        strokeWidth = 3.dp.toPx()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Live Percentage Readout (-100% to +100%)
        Box(
            modifier = Modifier
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            val throttlePercent = currentThrottle * 100f
            val formattedText = if (throttlePercent > 0.5f) {
                String.format(Locale.US, "+%.0f%%", throttlePercent)
            } else if (throttlePercent < -0.5f) {
                String.format(Locale.US, "%.0f%%", throttlePercent)
            } else {
                "0%"
            }
            Text(
                text = formattedText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = when {
                    throttlePercent > 0.5f -> MaterialTheme.colorScheme.primary
                    throttlePercent < -0.5f -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
