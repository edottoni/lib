package br.com.estudos.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tokens do Guia de estilo do Lib ("mobile aurora tátil"). */
object LibColors {
    val Primary = Color(0xFF4338CA)
    val PrimaryVariant = Color(0xFF5B52DF)
    val Secondary = Color(0xFF0EA5E9)
    val Accent = Color(0xFFFACC15)
    val Success = Color(0xFF2E7D32)
    val Error = Color(0xFFC62828)
    val LightSurface = Color(0xFFFAFAFF)
    val LightSurface2 = Color(0xFFF1F2FB)
    val DarkSurface = Color(0xFF0F1020)
    val DarkSurface2 = Color(0xFF1B1C33)
    val Ink = Color(0xFF17172B)
    val Muted = Color(0xFF73748B)
}

private val LightScheme = lightColorScheme(
    primary = LibColors.Primary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5E3FB),
    onPrimaryContainer = Color(0xFF1E1A66),
    secondary = LibColors.Secondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F0FC),
    onSecondaryContainer = Color(0xFF053B57),
    tertiary = LibColors.Accent,
    onTertiary = LibColors.Ink,
    error = LibColors.Error,
    onError = Color.White,
    errorContainer = Color(0xFFFBE0E0),
    onErrorContainer = Color(0xFF5A0B0B),
    background = LibColors.LightSurface,
    onBackground = LibColors.Ink,
    surface = LibColors.LightSurface,
    onSurface = LibColors.Ink,
    surfaceVariant = LibColors.LightSurface2,
    onSurfaceVariant = LibColors.Muted,
    outline = Color(0xFFC7C8DA),
    outlineVariant = Color(0xFFE1E2EF)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9A93FF),
    onPrimary = Color(0xFF1B1560),
    primaryContainer = Color(0xFF2E2A8F),
    onPrimaryContainer = Color(0xFFE5E3FB),
    secondary = Color(0xFF4CC2F5),
    onSecondary = Color(0xFF03293D),
    secondaryContainer = Color(0xFF0B4A6B),
    onSecondaryContainer = Color(0xFFD8F0FC),
    tertiary = LibColors.Accent,
    onTertiary = LibColors.Ink,
    error = Color(0xFFFF8A80),
    onError = Color(0xFF4A0000),
    errorContainer = Color(0xFF7A1212),
    onErrorContainer = Color(0xFFFBE0E0),
    background = LibColors.DarkSurface,
    onBackground = Color(0xFFECECF8),
    surface = LibColors.DarkSurface,
    onSurface = Color(0xFFECECF8),
    surfaceVariant = LibColors.DarkSurface2,
    onSurfaceVariant = Color(0xFFA7A8C0),
    outline = Color(0xFF55567A),
    outlineVariant = Color(0xFF2B2C4A)
)

private val LibShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val Font = FontFamily.SansSerif

private val LibTypography = Typography(
    headlineMedium = TextStyle(fontFamily = Font, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Font, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Font, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Font, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Font, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Font, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Font, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Font, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Font, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Font, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Font, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
)

/** Tema do Lib. Sem cores dinâmicas: o visual é o mesmo em qualquer aparelho, claro ou escuro. */
@Composable
fun LibTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        shapes = LibShapes,
        typography = LibTypography,
        content = content
    )
}
