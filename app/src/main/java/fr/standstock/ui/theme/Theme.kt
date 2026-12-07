package fr.standstock.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ── Palette "forêt enchantée" ───────────────────────────────────────────────
val Forest = Color(0xFF3F6B4E)        // vert mousse profond
val ForestDark = Color(0xFF274533)
val Sage = Color(0xFFCFE5C9)          // sauge claire
val Lavender = Color(0xFF8E6A9E)      // mauve féérique
val LavenderLight = Color(0xFFEFE1F2)
val Honey = Color(0xFFC99A3B)         // or des lucioles
val HoneyLight = Color(0xFFF8E7C2)
val Blush = Color(0xFFE8B4B8)         // rose champignon
val Parchment = Color(0xFFFBF7EF)     // fond parchemin
val Cream = Color(0xFFFFFDF8)
val Bark = Color(0xFF4A3F35)          // texte brun écorce
val Mist = Color(0xFFECE6DA)

val StockOk = Color(0xFF4F8A5B)
val StockLow = Color(0xFFC98A1B)
val StockOut = Color(0xFFB0645F)

private val Colors = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Sage,
    onPrimaryContainer = ForestDark,
    secondary = Lavender,
    onSecondary = Color.White,
    secondaryContainer = LavenderLight,
    onSecondaryContainer = Color(0xFF3B2546),
    tertiary = Honey,
    onTertiary = Color.White,
    tertiaryContainer = HoneyLight,
    onTertiaryContainer = Color(0xFF4D3708),
    background = Parchment,
    onBackground = Bark,
    surface = Cream,
    onSurface = Bark,
    surfaceVariant = Mist,
    onSurfaceVariant = Color(0xFF6B6157),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Cream,
    surfaceContainer = Color(0xFFF6F1E6),
    surfaceContainerHigh = Color(0xFFF1EBDE),
    surfaceContainerHighest = Mist,
    outline = Color(0xFFBFB4A3),
    outlineVariant = Color(0xFFE2DACB),
    error = Color(0xFFB3261E),
)

private val Serif = FontFamily.Serif

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 36.sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 32.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun StandStockTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, shapes = AppShapes, content = content)
}
