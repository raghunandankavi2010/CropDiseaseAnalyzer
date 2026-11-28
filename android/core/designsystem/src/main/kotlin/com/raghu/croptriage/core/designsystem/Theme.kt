package com.raghu.croptriage.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Leaf green primary, soil brown secondary. High contrast on purpose: the app is used outdoors in sunlight.
private val Light = lightColorScheme(
    primary = Color(0xFF2E6B30),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4F1AA),
    onPrimaryContainer = Color(0xFF002204),
    secondary = Color(0xFF6D5B3E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF7DFB8),
    onSecondaryContainer = Color(0xFF261904),
    tertiary = Color(0xFF39656B),
    tertiaryContainer = Color(0xFFBCEBF1),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    background = Color(0xFFFBFDF6),
    surface = Color(0xFFFBFDF6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF98D590),
    onPrimary = Color(0xFF003909),
    primaryContainer = Color(0xFF14521B),
    onPrimaryContainer = Color(0xFFB4F1AA),
    secondary = Color(0xFFDAC49F),
    onSecondary = Color(0xFF3C2E14),
    secondaryContainer = Color(0xFF544428),
    onSecondaryContainer = Color(0xFFF7DFB8),
    tertiary = Color(0xFFA1CED5),
    tertiaryContainer = Color(0xFF1F4D53),
    background = Color(0xFF1A1C18),
    surface = Color(0xFF1A1C18),
)

/** Status colours that keep their meaning in light and dark. */
object StatusColors {
    val good @Composable get() = if (isSystemInDarkTheme()) Color(0xFF98D590) else Color(0xFF2E6B30)
    val warning @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFB95C) else Color(0xFF8A5100)
    val critical @Composable get() = MaterialTheme.colorScheme.error
}

@Composable
fun CropTriageTheme(dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
