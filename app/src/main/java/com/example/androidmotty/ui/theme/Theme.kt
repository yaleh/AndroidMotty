package com.example.androidmotty.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.androidmotty.app.navigation.TaskShellSpec

private val DarkColorScheme = darkColorScheme(
    primary = BlueAccent,
    onPrimary = SlateNight,
    secondary = SuccessMint,
    tertiary = BlueAccentStrong,
    background = SlateNight,
    onBackground = InkPrimary,
    surface = SlateSurface,
    onSurface = InkPrimary,
    surfaceVariant = SlateSurfaceRaised,
    onSurfaceVariant = InkSecondary,
    outline = SlateOutline,
    error = DangerCoral,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceRaised,
    surfaceContainerHighest = Color(0xFF203149)
)

@Composable
fun AndroidMottyTheme(
    darkTheme: Boolean = TaskShellSpec.useDarkTheme,
    dynamicColor: Boolean = TaskShellSpec.allowDynamicColor,
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
