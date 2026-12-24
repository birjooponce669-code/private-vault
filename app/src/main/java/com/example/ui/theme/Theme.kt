package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.security.AccentPalette

private val VaultShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PrivateVaultTheme(
    darkTheme: Boolean = true,
    accentPalette: AccentPalette = AccentPalette.ELECTRIC_BLUE,
    content: @Composable () -> Unit
) {
    val (accent, accentSecondary, accentContainer) = when (accentPalette) {
        AccentPalette.ELECTRIC_BLUE -> Triple(ElectricBlue, CyanGlow, ElectricBlueContainer)
        AccentPalette.ARCTIC_CYAN -> Triple(ArcticCyan, Color(0xFF67E8F9), ArcticCyanContainer)
        AccentPalette.INDIGO_PULSE -> Triple(IndigoPulse, Color(0xFFA5B4FC), IndigoPulseContainer)
        AccentPalette.TACTICAL_EMERALD -> Triple(TacticalEmerald, Color(0xFF6EE7B7), TacticalEmeraldContainer)
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentContainer,
            onPrimaryContainer = accentSecondary,
            secondary = accentSecondary,
            onSecondary = ObsidianBlack,
            secondaryContainer = SlateElevated,
            onSecondaryContainer = TextPrimaryDark,
            tertiary = SafeEmerald,
            onTertiary = ObsidianBlack,
            background = ObsidianBlack,
            onBackground = TextPrimaryDark,
            surface = DeepGraphite,
            onSurface = TextPrimaryDark,
            surfaceVariant = CarbonSurface,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLowest = ObsidianBlack,
            surfaceContainerLow = DeepGraphite,
            surfaceContainer = CarbonSurface,
            surfaceContainerHigh = SlateCard,
            surfaceContainerHighest = SlateElevated,
            outline = GraphiteBorder,
            outlineVariant = HairlineDivider,
            error = DangerCrimson,
            onError = Color.White,
            errorContainer = DangerCrimsonBg,
            onErrorContainer = Color(0xFFFCA5A5)
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = accent,
            secondary = accentSecondary,
            onSecondary = Color.White,
            background = LightBg,
            onBackground = TextPrimaryLight,
            surface = LightSurface,
            onSurface = TextPrimaryLight,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = TextSecondaryLight,
            surfaceContainerLowest = LightSurface,
            surfaceContainerLow = LightBg,
            surfaceContainer = LightSurface,
            surfaceContainerHigh = LightSurfaceVariant,
            surfaceContainerHighest = Color(0xFFDBE3EF),
            outline = LightBorder,
            outlineVariant = LightBorder.copy(alpha = 0.6f),
            error = DangerCrimson,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaultTypography,
        shapes = VaultShapes,
        content = content
    )
}
