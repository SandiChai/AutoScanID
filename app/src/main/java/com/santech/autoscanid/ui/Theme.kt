package com.santech.autoscanid.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ScanRed = Color(0xFFD32F2F)
val ScanRedDark = Color(0xFFB71C1C)
val ScanGrey = Color(0xFFE0E0E0)
val OkGreen = Color(0xFF2E7D32)
val WarnAmber = Color(0xFFF9A825)

private val Colors = lightColorScheme(
    primary = ScanRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFCDD2),
    onPrimaryContainer = ScanRedDark,
    secondary = Color(0xFF616161),
    onSecondary = Color.White,
    background = Color.White,
    surface = Color.White,
)

@Composable
fun AutoScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
