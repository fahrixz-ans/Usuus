package com.fantrative.transactionflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fantrative.transactionflow.domain.model.ThemeMode

/** Skema warna light — indigo di atas putih/abu terang. */
private val LightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E4FF),
    onPrimaryContainer = IndigoDark,
    secondary = IncomeGreenLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = ExpenseRedLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEE2E2),
    onTertiaryContainer = Color(0xFF7F1D1D),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF4A5068),
    outline = LightOutline,
    error = Color(0xFFDC2626),
    onError = Color.White,
)

/** Skema warna dark — indigo di atas hitam kebiruan/abu gelap. */
private val DarkColorScheme = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF0B1220),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE4E4FF),
    secondary = IncomeGreenDark,
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = Color(0xFF065F46),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = ExpenseRedDark,
    onTertiary = Color(0xFF0B1220),
    tertiaryContainer = Color(0xFF7F1D1D),
    onTertiaryContainer = Color(0xFFFEE2E2),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB9C0DA),
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF0B1220),
)

val TransactionFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TransactionFlowTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        shapes = TransactionFlowShapes,
        content = content,
    )
}

/** Warna semantik keuangan sesuai tema aktif. */
object FinanceColors {
    val income: Color
        @Composable get() = MaterialTheme.colorScheme.secondary

    val expense: Color
        @Composable get() = MaterialTheme.colorScheme.tertiary

    val neutral: Color
        @Composable get() = if (isSystemInDarkTheme() ||
            MaterialTheme.colorScheme.background == DarkBackground
        ) NeutralBlueGray else NeutralBlueGray
}
