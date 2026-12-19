package com.ayushpant.habitquest.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import com.ayushpant.habitquest.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/*
 * Habit Quest's own look: the same colours on every phone (not the wallpaper colours), so the app is
 * recognisable and every colour keeps its meaning. White cards on a soft background, round corners.
 */

/** Brand colours, also used directly where a fixed meaning is needed. */
object Brand {
    val Teal = Color(0xFF305944)       // primary: progress, "done"
    val TealDark = Color(0xFFB8D6AE)
    val Amber = Color(0xFFF2A922)      // streaks, celebrations
    val Coral = Color(0xFFE5624F)      // late / missed (used sparingly, never shaming)
    val Ink = Color(0xFF193C36)
}

private val Light = lightColorScheme(
    primary = Brand.Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3EADA),
    onPrimaryContainer = Color(0xFF00382B),
    secondary = Color(0xFF8A5A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE9C2),
    onSecondaryContainer = Color(0xFF2B1A00),
    tertiary = Color(0xFF5B5BD6),
    tertiaryContainer = Color(0xFFE3E2FF),
    error = Color(0xFFC6402E),
    errorContainer = Color(0xFFFFDAD4),
    background = Color(0xFFF5F4ED),
    onBackground = Brand.Ink,
    surface = Color(0xFFF5F4ED),
    onSurface = Brand.Ink,
    surfaceVariant = Color(0xFFE6EADE),
    onSurfaceVariant = Color(0xFF52635B),
    outline = Color(0xFF9BA99A),
    outlineVariant = Color(0xFFCED3C5),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFDFBF5),
    surfaceContainer = Color(0xFFEEEFE5),
    surfaceContainerHigh = Color(0xFFFDFBF5),
    surfaceContainerHighest = Color(0xFFFDFBF5), // cards: white
)

private val Dark = darkColorScheme(
    primary = Brand.TealDark,
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF0B4F40),
    onPrimaryContainer = Color(0xFFE3EADA),
    secondary = Color(0xFFFFC968),
    onSecondary = Color(0xFF452B00),
    secondaryContainer = Color(0xFF5E4100),
    onSecondaryContainer = Color(0xFFFFE9C2),
    tertiary = Color(0xFFC2C1FF),
    tertiaryContainer = Color(0xFF3A3A9E),
    error = Color(0xFFFFB4A8),
    errorContainer = Color(0xFF8C1D10),
    background = Color(0xFF18211D),
    onBackground = Color(0xFFEFEEE1),
    surface = Color(0xFF18211D),
    onSurface = Color(0xFFEFEEE1),
    surfaceVariant = Color(0xFF2A302E),
    onSurfaceVariant = Color(0xFFBEC6C2),
    outline = Color(0xFF5C6662),
    outlineVariant = Color(0xFF3A413F),
    surfaceContainerLowest = Color(0xFF0A0E0D),
    surfaceContainerLow = Color(0xFF1F2C25),
    surfaceContainer = Color(0xFF1A201E),
    surfaceContainerHigh = Color(0xFF1E2422),
    surfaceContainerHighest = Color(0xFF25352B), // cards
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp), // cards
    large = RoundedCornerShape(28.dp),
)

internal val PaperSerif = FontFamily(Font(R.font.baskervville))
internal val PaperHand = FontFamily(Font(R.font.caveat))
internal val PaperSans = FontFamily(Font(R.font.figtree))

enum class Appearance(val label: String) { PAPER("Paper"), DARK("Dark"), SYSTEM("Follow phone") }
private const val THEME_KEY = "appearance"
private val Context.paperPrefs get() = getSharedPreferences("display", Context.MODE_PRIVATE)
internal fun Context.chooseAppearance(choice: Appearance) = paperPrefs.edit().putString(THEME_KEY, choice.name).apply()
internal val LocalAppearance = staticCompositionLocalOf { Appearance.PAPER }

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontFamily = PaperSerif, fontWeight = FontWeight.Normal),
        titleLarge = t.titleLarge.copy(fontFamily = PaperSerif, fontWeight = FontWeight.Normal),
        titleMedium = t.titleMedium.copy(fontFamily = PaperSans, fontWeight = FontWeight.SemiBold),
        bodySmall = t.bodySmall.copy(fontFamily = PaperSans),
        bodyMedium = t.bodyMedium.copy(fontFamily = PaperSans),
        bodyLarge = t.bodyLarge.copy(fontFamily = PaperSans),
        labelSmall = t.labelSmall.copy(fontFamily = PaperSans),
        labelMedium = t.labelMedium.copy(fontFamily = PaperSans),
        labelLarge = t.labelLarge.copy(fontFamily = PaperSans),
    )
}

@Composable
fun HabitQuestTheme(content: @Composable () -> Unit) {
    val prefs = LocalContext.current.paperPrefs
    fun read() = Appearance.entries.firstOrNull { it.name == prefs.getString(THEME_KEY, null) } ?: Appearance.PAPER
    var appearance by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == THEME_KEY) appearance = read()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dark = appearance == Appearance.DARK || (appearance == Appearance.SYSTEM && isSystemInDarkTheme())
    CompositionLocalProvider(LocalAppearance provides appearance) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, typography = AppTypography, content = content)
    }
}
