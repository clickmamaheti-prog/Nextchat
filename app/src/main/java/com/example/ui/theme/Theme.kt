package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.ThemeMode

private val NexaDarkColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldAccentSoft,
    secondary = EmeraldAccentSoft,
    onSecondary = EmeraldOnPrimary,
    secondaryContainer = NeuDarkElevatedCard,
    onSecondaryContainer = NeuDarkTextPrimary,
    tertiary = EmeraldAccent,
    background = NeuDarkBackground,
    onBackground = NeuDarkTextPrimary,
    surface = NeuDarkSurface,
    onSurface = NeuDarkTextPrimary,
    surfaceVariant = NeuDarkElevatedCard,
    onSurfaceVariant = NeuDarkTextSecondary,
    surfaceContainerLow = NeuDarkRecessed,
    surfaceContainer = NeuDarkSurface,
    surfaceContainerHigh = NeuDarkElevatedCard,
    outline = NeuDarkBorder,
    outlineVariant = NeuDarkBorder.copy(alpha = 0.8f),
    error = NeuDarkError,
    onError = EmeraldOnPrimary,
    errorContainer = NeuDarkErrorContainer,
    onErrorContainer = NeuDarkError
)

private val NexaLightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = LightOnPrimary,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = NeuLightTextPrimary,
    secondary = EmeraldDeep,
    onSecondary = LightOnPrimary,
    secondaryContainer = NeuLightElevatedCard,
    onSecondaryContainer = NeuLightTextPrimary,
    tertiary = EmeraldDeep,
    background = NeuLightBackground,
    onBackground = NeuLightTextPrimary,
    surface = NeuLightSurface,
    onSurface = NeuLightTextPrimary,
    surfaceVariant = NeuLightElevatedCard,
    onSurfaceVariant = NeuLightTextSecondary,
    surfaceContainerLow = NeuLightRecessed,
    surfaceContainer = NeuLightSurface,
    surfaceContainerHigh = NeuLightElevatedCard,
    outline = NeuLightBorder,
    outlineVariant = NeuLightBorder.copy(alpha = 0.85f),
    error = NeuLightError,
    onError = LightOnPrimary,
    errorContainer = NeuLightErrorContainer,
    onErrorContainer = NeuLightError
)

val NexaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NexaChatTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> NexaDarkColorScheme
        else -> NexaLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NexaTypography,
        shapes = NexaShapes,
        content = content
    )
}
