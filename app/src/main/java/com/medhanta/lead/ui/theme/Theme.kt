package com.medhanta.lead.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Medhanta LEAD brand palette (from the portal)
val Brand       = Color(0xFFF4511E)
val BrandDark   = Color(0xFFC8410A)
val BrandDeep   = Color(0xFFD4140C)
val Amber       = Color(0xFFF7941D)
val Ink         = Color(0xFF2B2B2B)
val Muted       = Color(0xFF666B73)
val Surface     = Color(0xFFFAF8F6)
val SurfaceTint = Color(0xFFFFF1E8)
val Border      = Color(0xFFEBE7E4)

val Ok          = Color(0xFF17803D)
val OkTint      = Color(0xFFE4F5EA)
val Danger      = Color(0xFFC0352B)
val DangerTint  = Color(0xFFFDEBE9)
val Warn        = Color(0xFF8A6100)
val WarnTint    = Color(0xFFFFF6D6)
val Info        = Color(0xFF1F63B8)
val InfoTint    = Color(0xFFE9F1FC)

private val LightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = SurfaceTint,
    onPrimaryContainer = BrandDark,
    secondary = Amber,
    onSecondary = Color.White,
    background = Surface,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = SurfaceTint,
    onSurfaceVariant = Muted,
    outline = Border,
    error = Danger,
    onError = Color.White,
)

private val AppType = Typography(
    headlineMedium = Typography().headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Typography().labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun MedhantaTheme(content: @Composable () -> Unit) {
    // Brand is consistent in light; we keep a single refined light scheme.
    MaterialTheme(colorScheme = LightColors, typography = AppType, content = content)
}
