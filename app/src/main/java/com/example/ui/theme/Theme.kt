package com.example.ui.theme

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = PastelPrimaryDark,
    onPrimary = PastelOnPrimaryDark,
    primaryContainer = PastelPrimaryContainerDark,
    onPrimaryContainer = PastelOnPrimaryContainerDark,
    secondary = PastelSecondaryDark,
    onSecondary = PastelOnSecondaryDark,
    secondaryContainer = PastelSecondaryContainerDark,
    onSecondaryContainer = PastelOnSecondaryContainerDark,
    tertiary = PastelTertiaryDark,
    onTertiary = PastelOnTertiaryDark,
    tertiaryContainer = PastelTertiaryContainerDark,
    onTertiaryContainer = PastelOnTertiaryContainerDark,
    background = PastelBackgroundDark,
    onBackground = PastelOnBackgroundDark,
    surface = PastelSurfaceDark,
    onSurface = PastelOnSurfaceDark,
    surfaceVariant = PastelSurfaceVariantDark,
    onSurfaceVariant = PastelOnSurfaceVariantDark,
    outline = PastelOutlineDark,
    outlineVariant = PastelOutlineVariantDark,
    surfaceContainerLowest = PastelSurfaceContainerLowestDark,
    surfaceContainerLow = PastelSurfaceContainerLowDark,
    surfaceContainer = PastelSurfaceContainerDark,
    surfaceContainerHigh = PastelSurfaceContainerHighDark,
    surfaceContainerHighest = PastelSurfaceContainerHighestDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PastelPrimaryLight,
    onPrimary = PastelOnPrimaryLight,
    primaryContainer = PastelPrimaryContainerLight,
    onPrimaryContainer = PastelOnPrimaryContainerLight,
    secondary = PastelSecondaryLight,
    onSecondary = PastelOnSecondaryLight,
    secondaryContainer = PastelSecondaryContainerLight,
    onSecondaryContainer = PastelOnSecondaryContainerLight,
    tertiary = PastelTertiaryLight,
    onTertiary = PastelOnTertiaryLight,
    tertiaryContainer = PastelTertiaryContainerLight,
    onTertiaryContainer = PastelOnTertiaryContainerLight,
    background = PastelBackgroundLight,
    onBackground = PastelOnBackgroundLight,
    surface = PastelSurfaceLight,
    onSurface = PastelOnSurfaceLight,
    surfaceVariant = PastelSurfaceVariantLight,
    onSurfaceVariant = PastelOnSurfaceVariantLight,
    outline = PastelOutlineLight,
    outlineVariant = PastelOutlineVariantLight,
    surfaceContainerLowest = PastelSurfaceContainerLowestLight,
    surfaceContainerLow = PastelSurfaceContainerLowLight,
    surfaceContainer = PastelSurfaceContainerLight,
    surfaceContainerHigh = PastelSurfaceContainerHighLight,
    surfaceContainerHighest = PastelSurfaceContainerHighestLight,
)

// Strict Material Design 3 standard shapes — no random expressive shapes
val PastelitoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PastelitoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PastelitoTypography,
        shapes = PastelitoShapes,
        content = content,
    )
}
