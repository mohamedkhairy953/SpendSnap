package com.spendsnap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.ExpenseCategory

object SpendSnapColors {
    val TealPrimary = Color(0xFF0F766E)
    val TealLight = Color(0xFF14B8A6)
    val TealContainer = Color(0xFFCCFBF1)
    val CoralAccent = Color(0xFFF97316)
    val SuccessGreen = Color(0xFF16A34A)
    val WarningAmber = Color(0xFFD97706)
    val DangerRed = Color(0xFFDC2626)

    val LightBg = Color(0xFFF4F7F9)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFEAF0F4)
    val LightOnSurface = Color(0xFF0F172A)
    val LightMuted = Color(0xFF64748B)

    val DarkBg = Color(0xFF0B1220)
    val DarkSurface = Color(0xFF131D31)
    val DarkSurfaceVariant = Color(0xFF1E293B)
    val DarkOnSurface = Color(0xFFF1F5F9)
    val DarkMuted = Color(0xFF94A3B8)
}

private val LightColorScheme = lightColorScheme(
    primary = SpendSnapColors.TealPrimary,
    onPrimary = Color.White,
    primaryContainer = SpendSnapColors.TealContainer,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = SpendSnapColors.CoralAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEDD5),
    onSecondaryContainer = Color(0xFF7C2D12),
    background = SpendSnapColors.LightBg,
    onBackground = SpendSnapColors.LightOnSurface,
    surface = SpendSnapColors.LightSurface,
    onSurface = SpendSnapColors.LightOnSurface,
    surfaceVariant = SpendSnapColors.LightSurfaceVariant,
    onSurfaceVariant = SpendSnapColors.LightMuted,
    error = SpendSnapColors.DangerRed,
    onError = Color.White,
    outline = Color(0xFFCBD5E1)
)

private val DarkColorScheme = darkColorScheme(
    primary = SpendSnapColors.TealLight,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF431407),
    secondaryContainer = Color(0xFF7C2D12),
    onSecondaryContainer = Color(0xFFFFEDD5),
    background = SpendSnapColors.DarkBg,
    onBackground = SpendSnapColors.DarkOnSurface,
    surface = SpendSnapColors.DarkSurface,
    onSurface = SpendSnapColors.DarkOnSurface,
    surfaceVariant = SpendSnapColors.DarkSurfaceVariant,
    onSurfaceVariant = SpendSnapColors.DarkMuted,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    outline = Color(0xFF334155)
)

private val SpendSnapTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun SpendSnapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = SpendSnapTypography,
        content = content
    )
}

fun ExpenseCategory.color(): Color = Color(colorHex)

fun ExpenseCategory.icon(): ImageVector = when (id) {
    DefaultCategories.FOOD.id -> Icons.Rounded.Restaurant
    DefaultCategories.GROCERIES.id -> Icons.Rounded.ShoppingCart
    DefaultCategories.TRANSPORT.id -> Icons.Rounded.DirectionsCar
    DefaultCategories.SHOPPING.id -> Icons.Rounded.ShoppingBag
    DefaultCategories.BILLS.id -> Icons.AutoMirrored.Rounded.ReceiptLong
    DefaultCategories.HEALTH.id -> Icons.Rounded.Medication
    DefaultCategories.ENTERTAINMENT.id -> Icons.Rounded.Movie
    DefaultCategories.OTHER.id -> Icons.Rounded.Category
    else -> Icons.AutoMirrored.Rounded.Label
}
