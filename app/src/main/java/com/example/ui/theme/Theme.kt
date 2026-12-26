package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FaysalEngineColorScheme = darkColorScheme(
    primary = EngineCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = EngineCyanContainer,
    onPrimaryContainer = EngineCyan,
    secondary = EngineAmber,
    onSecondary = ObsidianVoid,
    secondaryContainer = EngineAmberContainer,
    onSecondaryContainer = EngineAmber,
    tertiary = EngineViolet,
    onTertiary = Color.White,
    tertiaryContainer = EngineVioletContainer,
    onTertiaryContainer = EngineViolet,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = SlatePanel,
    onSurface = InkPrimary,
    surfaceVariant = SlatePanelRaised,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianBg,
    surfaceContainer = SlatePanel,
    surfaceContainerHigh = SlatePanelRaised,
    surfaceContainerHighest = Color(0xFF1F2B42),
    outline = SlateHairline,
    outlineVariant = SlateHairlineBright,
    error = EngineCoral,
    onError = Color.White,
    errorContainer = EngineCoralContainer,
    onErrorContainer = EngineCoral
)

private val EngineShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FaysalOwgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FaysalEngineColorScheme,
        typography = Typography,
        shapes = EngineShapes,
        content = content
    )
}
