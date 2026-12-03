package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val NabdhAmoledColorScheme = darkColorScheme(
    primary = OneUiBlue,
    onPrimary = TextPrimary,
    primaryContainer = OneUiBlueContainer,
    onPrimaryContainer = OneUiBlueBright,
    secondary = AiSparkleViolet,
    onSecondary = TextPrimary,
    secondaryContainer = AiSparkleContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = AiEmerald,
    onTertiary = AmoledBlack,
    tertiaryContainer = AiEmeraldContainer,
    onTertiaryContainer = AiEmerald,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = OneUiCardDark,
    onSurface = TextPrimary,
    surfaceVariant = OneUiCardElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = OneUiCardDark,
    surfaceContainer = OneUiCardElevated,
    surfaceContainerHigh = OneUiPillSurface,
    outline = OneUiBorderSubtle,
    outlineVariant = OneUiBorderSubtle,
    error = ErrorRed,
    onError = AmoledBlack,
    errorContainer = ErrorRedContainer,
    onErrorContainer = ErrorRed
)

val NabdhShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun NabdhTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = NabdhAmoledColorScheme,
            typography = NabdhTypography,
            shapes = NabdhShapes,
            content = content
        )
    }
}
