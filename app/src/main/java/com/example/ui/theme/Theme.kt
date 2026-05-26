package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RecoveryColorScheme = darkColorScheme(
    primary = PrimaryBlue,
    onPrimary = TextPrimary,
    secondary = CardDark,
    onSecondary = TextPrimary,
    background = SlateDark,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    outline = BorderGray,
    error = AlertRed
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Forcing our "Tactical Midnight Slate" recovery brand theme for clean unified styling
    MaterialTheme(
        colorScheme = RecoveryColorScheme,
        typography = Typography,
        content = content
    )
}
