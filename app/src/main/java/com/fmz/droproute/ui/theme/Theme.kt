package com.fmz.droproute.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = ElectricTeal600,
    onPrimary = Color.White,
    primaryContainer = ElectricTeal100,
    onPrimaryContainer = ElectricTeal900,
    secondary = SlateNavy950,
    onSecondary = Color.White,
    secondaryContainer = SlateNavy200,
    onSecondaryContainer = SlateNavy950,
    tertiary = RouteAmber600,
    onTertiary = Color.White,
    tertiaryContainer = RouteAmber100,
    onTertiaryContainer = RouteAmber900,
    background = SlateNavy50,
    onBackground = SlateNavy950,
    surface = Color.White,
    onSurface = SlateNavy950,
    surfaceVariant = SlateNavy100,
    onSurfaceVariant = SlateNavy700,
    outline = SlateNavy300,
    outlineVariant = SlateNavy200,
    error = FailedRed,
    onError = Color.White,
    errorContainer = FailedRedContainerLight,
    onErrorContainer = FailedRedContainerDark
)

private val DarkColorScheme = darkColorScheme(
    primary = ElectricTeal400,
    onPrimary = SlateNavy950,
    primaryContainer = ElectricTeal900,
    onPrimaryContainer = ElectricTeal200,
    secondary = SlateNavy200,
    onSecondary = SlateNavy950,
    secondaryContainer = SlateNavy800,
    onSecondaryContainer = SlateNavy100,
    tertiary = RouteAmber500,
    onTertiary = SlateNavy950,
    tertiaryContainer = RouteAmber900,
    onTertiaryContainer = RouteAmber100,
    background = SlateNavy950,
    onBackground = SlateNavy50,
    surface = SlateNavy900,
    onSurface = SlateNavy50,
    surfaceVariant = SlateNavy800,
    onSurfaceVariant = SlateNavy300,
    outline = SlateNavy700,
    outlineVariant = SlateNavy800,
    error = FailedRedDark,
    onError = SlateNavy950,
    errorContainer = FailedRedContainerDark,
    onErrorContainer = FailedRedContainerLight
)

@Composable
fun DropRouteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DropRouteTypography,
        content = content
    )
}
