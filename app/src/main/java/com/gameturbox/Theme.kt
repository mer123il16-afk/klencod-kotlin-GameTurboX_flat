package com.gameturbox

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Red = Color(0xFFE5112B)
val Bg = Color(0xFF0A0A0C)
val CardBg = Color(0xFF16161B)
val Dim = Color(0xFF9A9AA5)

@Composable
fun GtxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Red, onPrimary = Color.White, background = Bg, onBackground = Color.White,
            surface = CardBg, onSurface = Color.White, surfaceVariant = CardBg, onSurfaceVariant = Dim,
            secondaryContainer = Color(0xFF3A0A12), onSecondaryContainer = Color.White
        ),
        content = content
    )
}
