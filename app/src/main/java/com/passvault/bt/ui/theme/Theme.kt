package com.passvault.bt.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.passvault.bt.R

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val PvAmber = Color(0xFFFFD600)
val PvAmberDim = Color(0xFF3D3800)
val PvCyan = Color(0xFFA8D0E6)
val PvCyanDim = Color(0xFF004E5D)
val PvObsidian = Color(0xFF141317)
val PvSurface = Color(0xFF1C1B1F)
val PvSurfaceCard = Color(0xFF25232A)
val PvSurfaceElevated = Color(0xFF2F2D36)
val PvOutline = Color(0xFF49454F)
val PvSuccess = Color(0xFF66BB6A)
val PvWarning = Color(0xFFFFB74D)
val PvError = Color(0xFFF2B8B5)

private val PassVaultDarkColorScheme = darkColorScheme(
    primary = PvAmber,
    onPrimary = Color(0xFF191600),
    primaryContainer = PvAmberDim,
    onPrimaryContainer = PvAmber,
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = PvCyan,
    onTertiary = Color(0xFF003643),
    tertiaryContainer = PvCyanDim,
    onTertiaryContainer = PvCyan,
    background = PvObsidian,
    onBackground = Color(0xFFE6E1E5),
    surface = PvSurface,
    onSurface = Color(0xFFE6E1E5),
    surfaceVariant = PvSurfaceCard,
    onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceContainerLow = Color(0xFF1A191E),
    surfaceContainer = PvSurfaceCard,
    surfaceContainerHigh = PvSurfaceElevated,
    outline = PvOutline,
    outlineVariant = Color(0xFF35323B),
    error = PvError,
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = PvError
)

private val PassVaultTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

private val PassVaultShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun PassVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PassVaultDarkColorScheme,
        typography = PassVaultTypography,
        shapes = PassVaultShapes,
        content = content
    )
}
