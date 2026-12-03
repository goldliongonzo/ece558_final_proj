package com.example.rccarcontroller.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = AppPrimary,
    background = AppDarkBackground,
    surface = AppDarkSurface,
    onPrimary = AppOnPrimary,
    onBackground = AppTextPrimary,
    onSurface = AppTextPrimary,
    surfaceVariant = AppCardSurface,
    onSurfaceVariant = AppTextSecondary
)

private val LightColorScheme = lightColorScheme(
    primary = AppPrimary,
    background = AppDarkBackground,
    surface = AppDarkSurface,
    onPrimary = AppOnPrimary,
    onBackground = AppTextPrimary,
    onSurface = AppTextPrimary,
    surfaceVariant = AppCardSurface,
    onSurfaceVariant = AppTextSecondary
)

@Composable
fun RCCarControllerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> DarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
