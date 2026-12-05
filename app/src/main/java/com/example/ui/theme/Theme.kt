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

private val HadeethColorScheme = darkColorScheme(
    primary = Amber,
    onPrimary = OnAmber,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberBright,
    secondary = AiSparkleViolet,
    onSecondary = OnAmber,
    secondaryContainer = AiSparkleContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = AiEmerald,
    onTertiary = InkBackground,
    tertiaryContainer = AiEmeraldContainer,
    onTertiaryContainer = AiEmerald,
    background = InkBackground,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = InkBackground,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = SlatePill,
    surfaceContainerHighest = SlatePill,
    outline = Hairline,
    outlineVariant = Hairline,
    error = ErrorRed,
    onError = InkBackground,
    errorContainer = ErrorRedContainer,
    onErrorContainer = ErrorRed
)

/** Editorial shapes: tighter corners than the old rounded "One UI" cards. */
val HadeethShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

@Composable
fun HadeethTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = HadeethColorScheme,
            typography = HadeethTypography,
            shapes = HadeethShapes,
            content = content
        )
    }
}
