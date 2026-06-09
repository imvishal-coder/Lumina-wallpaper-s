package com.example.ui.theme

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

private val DarkColorScheme =
  darkColorScheme(
    primary = BrandPrimary,
    secondary = BrandPrimaryLight,
    tertiary = BrandSecondary,
    background = DarkBackground,
    surface = DarkSurface,
    onBackground = Color(0xFFE2E2E2), // Zinc 200
    onSurface = Color(0xFFE2E2E2),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFA1A1AA) // Zinc 400
  )

private val LightColorScheme =
  lightColorScheme(
    primary = BrandPrimary,
    secondary = BrandPrimaryLight,
    tertiary = BrandSecondary,
    background = LightBackground,
    surface = LightSurface,
    onBackground = Color(0xFFE2E2E2), // Consistent dark theme support
    onSurface = Color(0xFFE2E2E2),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFFA1A1AA)
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force dark mode for Sophisticated Dark design default stability
  dynamicColor: Boolean = false, // Disable default dynamic scheme to preserve the design theme
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
