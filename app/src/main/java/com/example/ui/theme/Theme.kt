package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SpaidyDarkColorScheme = darkColorScheme(
    primary = SpaidyRed,
    onPrimary = SpaidyWhite,
    primaryContainer = SpaidyRedDeep,
    onPrimaryContainer = SpaidyWhite,
    secondary = SpaidyCyan,
    onSecondary = SpaidyObsidian,
    secondaryContainer = SpaidyCyanDeep,
    onSecondaryContainer = SpaidyCyanSoft,
    tertiary = SpaidyRedBright,
    onTertiary = SpaidyWhite,
    background = SpaidyObsidian,
    onBackground = SpaidyWhite,
    surface = SpaidyCarbon,
    onSurface = SpaidyWhite,
    surfaceVariant = SpaidyCharcoal,
    onSurfaceVariant = SpaidySilver,
    surfaceContainerLowest = SpaidyVoid,
    surfaceContainerLow = SpaidyObsidian,
    surfaceContainer = SpaidyCarbon,
    surfaceContainerHigh = SpaidyCharcoal,
    surfaceContainerHighest = SpaidyGraphite,
    outline = SpaidyBorder,
    outlineVariant = SpaidyHairline,
)

val SpaidyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SpaidyTheme(
    content: @Composable () -> Unit,
) {
    // Intentionally locks to SPAIDY's signature dark cinematic identity across all Android versions
    MaterialTheme(
        colorScheme = SpaidyDarkColorScheme,
        typography = SpaidyTypography,
        shapes = SpaidyShapes,
        content = content,
    )
}
