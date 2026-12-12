package com.hilm.adhan

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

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

/** Noto Kufi Arabic, bundled under the SIL Open Font License 1.1 (see NOTO_KUFI_OFL.txt). */
val HilmFont = FontFamily(
    Font(R.font.noto_kufi_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.Bold)
)

private fun hilmTypography(): Typography {
    val d = Typography()
    fun TextStyle.f() = copy(fontFamily = HilmFont)
    return Typography(
        displayLarge = d.displayLarge.f(),
        displayMedium = d.displayMedium.f(),
        displaySmall = d.displaySmall.f(),
        headlineLarge = d.headlineLarge.f(),
        headlineMedium = d.headlineMedium.f(),
        headlineSmall = d.headlineSmall.f(),
        titleLarge = d.titleLarge.f(),
        titleMedium = d.titleMedium.f(),
        titleSmall = d.titleSmall.f(),
        bodyLarge = d.bodyLarge.f(),
        bodyMedium = d.bodyMedium.f(),
        bodySmall = d.bodySmall.f(),
        labelLarge = d.labelLarge.f(),
        labelMedium = d.labelMedium.f(),
        labelSmall = d.labelSmall.f()
    )
}

@Composable
fun HilmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = HilmColors, typography = hilmTypography(), content = content)
}

/**
 * The mosque photograph every screen sits on, with a dark scrim whose strength each
 * screen passes in: light behind the prayer times, heavy behind long text.
 */
@Composable
fun HilmBackground(
    top: Float = 0.50f,
    upper: Float = 0.34f,
    lower: Float = 0.46f,
    bottom: Float = 0.88f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.home_bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        HilmBg.copy(alpha = top),
                        HilmBg.copy(alpha = upper),
                        HilmBg.copy(alpha = lower),
                        HilmBg.copy(alpha = bottom)
                    )
                )
            )
        )
        content()
    }
}
