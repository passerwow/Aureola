package com.luckring.self.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.ui.R

/**
 * Embedded open-source variable font (方正可变兰亭黑 GBK, verified `wght` axis 150..700).
 * Applied globally to all 15 Material 3 Typography roles so OEM system fonts cannot distort layout.
 */
@OptIn(ExperimentalTextApi::class)
val LantingFontFamily: FontFamily = FontFamily(
    Font(
        resId = R.font.fz_lanting_var,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(FontVariation.weight(300)),
    ),
    Font(
        resId = R.font.fz_lanting_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.fz_lanting_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.fz_lanting_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.fz_lanting_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

/**
 * Semantic health metric accents tuned for legibility on both light and dark MD3E tonal surfaces.
 */
object HealthPalette {
    val Calories = Color(0xFFFF5A36)
    val Steps = Color(0xFF1FBF68)
    val Distance = Color(0xFF228BE6)
    val RingCalories = Color(0xFFF25A2E)
    val RingCaloriesDark = Color(0xFF5A1908)
    val RingSteps = Color(0xFF96E03A)
    val RingStepsDark = Color(0xFF284A06)
    val RingDistance = Color(0xFF55C2F6)
    val RingDistanceDark = Color(0xFF104361)
    val Heart = Color(0xFFE63950)
    val Spo2 = Color(0xFFE5486A)
    val SleepDeep = Color(0xFF5E5CE6)
    val SleepLight = Color(0xFF8E8CEB)
    val SleepRem = Color(0xFFB39DDB)
    val SleepAwake = Color(0xFFF59E0B)
    val Vitality = Color(0xFFFF7A26)
    val Weight = Color(0xFF26B872)
    val SkinTemp = Color(0xFFF58A1F)
    val Hrv = Color(0xFF14B8A6)
    val CardioPai = Color(0xFFFF7A26)
    val Crosshair = Color(0xFFE5A03E)
    val Connected = Color(0xFF16A34A)
    val Disconnected = Color(0xFF64748B)

    // Heart rate training zone colors (resting -> peak)
    val ZoneRest = Color(0xFF4DABF7)
    val ZoneWarmup = Color(0xFF37C871)
    val ZoneFatBurn = Color(0xFFF5B724)
    val ZoneAerobic = Color(0xFFFF8A2B)
    val ZoneAnaerobic = Color(0xFFE63950)
    val ZonePeak = Color(0xFFB42348)
}

private val ExpressiveLightColors = lightColorScheme(
    primary = Color(0xFF0E6B63),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC2F0E8),
    onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF3E6373),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E9F3),
    onSecondaryContainer = Color(0xFF071F2A),
    tertiary = Color(0xFF8C5020),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC4),
    onTertiaryContainer = Color(0xFF311400),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF171D1C),
    surface = Color(0xFFF6F8F7),
    onSurface = Color(0xFF171D1C),
    surfaceVariant = Color(0xFFDAE5E2),
    onSurfaceVariant = Color(0xFF424D4B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF2F0),
    surfaceContainerHigh = Color(0xFFE5ECE9),
    surfaceContainerHighest = Color(0xFFDCE5E2),
    outlineVariant = Color(0xFFCAD5D2),
)

private val ExpressiveDarkColors = darkColorScheme(
    primary = Color(0xFF6ED8CA),
    onPrimary = Color(0xFF003732),
    primaryContainer = Color(0xFF005049),
    onPrimaryContainer = Color(0xFFC2F0E8),
    secondary = Color(0xFFA6CCE0),
    onSecondary = Color(0xFF0B3444),
    secondaryContainer = Color(0xFF264B5B),
    onSecondaryContainer = Color(0xFFD5E9F3),
    tertiary = Color(0xFFFFB783),
    onTertiary = Color(0xFF4E2600),
    tertiaryContainer = Color(0xFF6E390B),
    onTertiaryContainer = Color(0xFFFFDCC4),
    background = Color(0xFF0E1413),
    onBackground = Color(0xFFE0E6E4),
    surface = Color(0xFF0E1413),
    onSurface = Color(0xFFE0E6E4),
    surfaceVariant = Color(0xFF3F4947),
    onSurfaceVariant = Color(0xFFBEC9C6),
    surfaceContainerLowest = Color(0xFF090F0E),
    surfaceContainerLow = Color(0xFF161D1C),
    surfaceContainer = Color(0xFF1B2322),
    surfaceContainerHigh = Color(0xFF252E2C),
    surfaceContainerHighest = Color(0xFF2F3937),
    outlineVariant = Color(0xFF3F4947),
)

/**
 * Harmonized MD3E type scale using [LantingFontFamily] across all 15 Material 3 roles.
 */
private val ExpressiveTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        fontWeight = FontWeight.Bold,
    ),
    displayMedium = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        fontWeight = FontWeight.Bold,
    ),
    displaySmall = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleLarge = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontFamily = LantingFontFamily,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal,
    ),
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private const val MIN_FONT_SCALE = 0.85f
private const val MAX_FONT_SCALE = 1.15f

@Composable
fun LuckRingTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val baseDensity = LocalDensity.current
    val clampedDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
    )
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ExpressiveDarkColors
        else -> ExpressiveLightColors
    }
    CompositionLocalProvider(LocalDensity provides clampedDensity) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = ExpressiveShapes,
            typography = ExpressiveTypography,
            content = content,
        )
    }
}
