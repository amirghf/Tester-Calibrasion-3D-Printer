package com.example.ui.theme

import android.app.Activity
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.BuildConfig

data class SemanticStatusColors(
    val ok: Color,
    val tx: Color,
    val rx: Color,
    val warning: Color,
    val emergency: Color,
    val emergencyContainer: Color,
    val onEmergency: Color,
    val isDark: Boolean
)

val LocalStatusColors = staticCompositionLocalOf {
    SemanticStatusColors(
        ok = StatusOkGreenDark,
        tx = StatusTxCyanDark,
        rx = StatusRxSlateDark,
        warning = StatusWarnAmberDark,
        emergency = EmergencyRed,
        emergencyContainer = EmergencyRedContainerDark,
        onEmergency = Color.White,
        isDark = true
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = OnCyanPrimaryDark,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = OnCyanContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = OnAmberSecondaryDark,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = OnAmberContainerDark,
    tertiary = SteelTertiaryDark,
    onTertiary = OnSteelTertiaryDark,
    tertiaryContainer = SteelContainerDark,
    onTertiaryContainer = OnSteelContainerDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF0A0E13),
    surfaceContainerLow = Color(0xFF121820),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = EmergencyRedDark,
    onError = Color(0xFF3E0000),
    errorContainer = EmergencyRedContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

private val LightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = OnCyanPrimaryLight,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = OnCyanContainerLight,
    secondary = AmberSecondaryLight,
    onSecondary = OnAmberSecondaryLight,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = OnAmberContainerLight,
    tertiary = SteelTertiaryLight,
    onTertiary = OnSteelTertiaryLight,
    tertiaryContainer = SteelContainerLight,
    onTertiaryContainer = OnSteelContainerLight,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F9FC),
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = LightSurfaceHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = EmergencyRed,
    onError = Color.White,
    errorContainer = EmergencyRedContainerLight,
    onErrorContainer = Color(0xFF690005)
)

val MakerTuneShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

enum class ThemeMode(val labelFa: String) {
    DARK("تیره"),
    LIGHT("روشن"),
    SYSTEM("مطابق سیستم")
}

@Composable
fun MakerTuneTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        SemanticStatusColors(
            ok = StatusOkGreenDark,
            tx = StatusTxCyanDark,
            rx = StatusRxSlateDark,
            warning = StatusWarnAmberDark,
            emergency = EmergencyRed,
            emergencyContainer = EmergencyRedContainerDark,
            onEmergency = Color.White,
            isDark = true
        )
    } else {
        SemanticStatusColors(
            ok = StatusOkGreenLight,
            tx = StatusTxCyanLight,
            rx = StatusRxSlateLight,
            warning = StatusWarnAmberLight,
            emergency = EmergencyRed,
            emergencyContainer = EmergencyRedContainerLight,
            onEmergency = Color.White,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            var context = view.context
            while (context !is Activity && context is ContextWrapper) {
                context = context.baseContext
            }
            val window = (context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_24 lightBars=${!darkTheme}")
        }
    }

    // Force RTL layout direction for Persian UI globally; G-code & numbers wrap themselves in LTR.
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalStatusColors provides statusColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MakerTuneTypography,
            shapes = MakerTuneShapes,
            content = content
        )
    }
}
