package com.local.cnapt9.ui.theme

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

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F4C5C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBCEBF7),
    onPrimaryContainer = Color(0xFF001F27),
    secondary = Color(0xFF3E6370),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC1E8F7),
    onSecondaryContainer = Color(0xFF001F28),
    tertiary = Color(0xFF146C53),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA6F2D4),
    onTertiaryContainer = Color(0xFF002117),
    background = Color(0xFFF6FAFC),
    onBackground = Color(0xFF171C1E),
    surface = Color(0xFFF6FAFC),
    onSurface = Color(0xFF171C1E),
    surfaceVariant = Color(0xFFDCE4E8),
    onSurfaceVariant = Color(0xFF40484C),
    outline = Color(0xFF70787C),
    error = Color(0xFFBA1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CD0E3),
    onPrimary = Color(0xFF003642),
    primaryContainer = Color(0xFF004E5F),
    onPrimaryContainer = Color(0xFFBCEBF7),
    secondary = Color(0xFFA6CCDB),
    onSecondary = Color(0xFF0A3541),
    secondaryContainer = Color(0xFF254B58),
    onSecondaryContainer = Color(0xFFC1E8F7),
    tertiary = Color(0xFF8AD6B9),
    onTertiary = Color(0xFF003829),
    tertiaryContainer = Color(0xFF00513D),
    onTertiaryContainer = Color(0xFFA6F2D4),
    background = Color(0xFF0F1416),
    onBackground = Color(0xFFDFE3E6),
    surface = Color(0xFF0F1416),
    onSurface = Color(0xFFDFE3E6),
    surfaceVariant = Color(0xFF40484C),
    onSurfaceVariant = Color(0xFFC0C8CC),
    outline = Color(0xFF8A9296),
    error = Color(0xFFFFB4AB)
)

@Composable
fun CnapT9Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
