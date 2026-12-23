package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val OpticalDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = ObsidianBlack,
    primaryContainer = AmberGoldContainer,
    onPrimaryContainer = AmberGoldLight,
    secondary = IceCyan,
    onSecondary = IceCyanDark,
    secondaryContainer = IceCyanContainer,
    onSecondaryContainer = CrispWhite,
    tertiary = EmeraldLock,
    onTertiary = EmeraldLockDark,
    tertiaryContainer = EmeraldLockContainer,
    onTertiaryContainer = CrispWhite,
    background = ObsidianBlack,
    onBackground = CrispWhite,
    surface = ObsidianSurface,
    onSurface = CrispWhite,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SoftSlate,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianSurfaceHighest,
    error = AlertCoral,
    onError = ObsidianBlack,
    errorContainer = AlertCoralContainer,
    onErrorContainer = CrispWhite,
)

private val ColorSurfaceElevatedHighContrast = androidx.compose.ui.graphics.Color(0xFF141414)

private val HighContrastDarkColorScheme = darkColorScheme(
    primary = HighContrastYellow,
    onPrimary = HighContrastBlack,
    primaryContainer = HighContrastYellow,
    onPrimaryContainer = HighContrastBlack,
    secondary = HighContrastCyan,
    onSecondary = HighContrastBlack,
    secondaryContainer = HighContrastBlack,
    onSecondaryContainer = HighContrastCyan,
    tertiary = HighContrastGreen,
    onTertiary = HighContrastBlack,
    tertiaryContainer = HighContrastGreen,
    onTertiaryContainer = HighContrastBlack,
    background = HighContrastBlack,
    onBackground = HighContrastWhite,
    surface = HighContrastBlack,
    onSurface = HighContrastWhite,
    surfaceVariant = HighContrastBlack,
    onSurfaceVariant = HighContrastWhite,
    surfaceContainer = HighContrastBlack,
    surfaceContainerHigh = ColorSurfaceElevatedHighContrast,
    surfaceContainerHighest = ColorSurfaceElevatedHighContrast,
    outline = HighContrastYellow,
    outlineVariant = HighContrastWhite,
    error = AlertCoral,
    onError = HighContrastBlack,
    errorContainer = AlertCoralContainer,
    onErrorContainer = HighContrastWhite,
)

private val GuidedFrameShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun GuidedFrameTheme(
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (highContrast) HighContrastDarkColorScheme else OpticalDarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = GuidedFrameTypography,
        shapes = GuidedFrameShapes,
        content = content,
    )
}
