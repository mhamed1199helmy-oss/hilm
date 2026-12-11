package com.hilm.adhan

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val HilmBg = Color(0xFF06120C)
val HilmGreen = Color(0xFF0A3524)
val HilmMint = Color(0xFF7EE2B0)
val HilmGold = Color(0xFFE3C07A)
val HilmText = Color(0xFFEAF7F0)

private val HilmColors = darkColorScheme(
    primary = HilmMint,
    onPrimary = Color(0xFF06231A),
    secondary = HilmGold,
    onSecondary = Color(0xFF241A00),
    background = HilmBg,
    onBackground = HilmText,
    surface = HilmGreen,
    onSurface = HilmText
)

@Composable
fun HilmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = HilmColors, content = content)
}
