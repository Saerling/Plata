package com.saerling.plata.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.saerling.plata.R
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saerling.plata.data.ThemeMode

/**
 * Paleta sobria y cálida: claro sobre crema (como Monarch), oscuro casi negro (como Origin).
 * Verde sereno para lo bueno, coral apagado para gastos, un terracota para las etiquetas y ámbar/azul solo para comida y pasajes. Nada de neón.
 */
@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val ink: Color, val muted: Color, val faint: Color,
    val accent: Color, val accentSoft: Color, val expense: Color, val warn: Color, val dock: Color,
    val label: Color, val food: Color, val bus: Color,
)

val Light = Palette(
    false, bg = Color(0xFFF5F1E8), surface = Color(0xFFFFFDF8), surface2 = Color(0xFFEDE7DA), line = Color(0xFFE3DCCD),
    ink = Color(0xFF17150F), muted = Color(0xFF6C675C), faint = Color(0xFF9F998C),
    accent = Color(0xFF237A4B), accentSoft = Color(0xFFDCEEDF), expense = Color(0xFFB04538), warn = Color(0xFF946512), dock = Color(0xF2FFFDF8),
    label = Color(0xFFA54E22), food = Color(0xFFB5772A), bus = Color(0xFF3563C9),
)

val Dark = Palette(
    true, bg = Color(0xFF0B0B0C), surface = Color(0xFF131316), surface2 = Color(0xFF1D1D21), line = Color(0xFF24242A),
    ink = Color(0xFFF3F1EC), muted = Color(0xFF8F8D87), faint = Color(0xFF5E5D59),
    accent = Color(0xFF4CC38A), accentSoft = Color(0xFF15321F), expense = Color(0xFFEE7B6F), warn = Color(0xFFE2A94A), dock = Color(0xF2151518),
    label = Color(0xFFD98B5F), food = Color(0xFFDDA04F), bus = Color(0xFF6E93E6),
)

val LocalP = staticCompositionLocalOf { Light }
val P: Palette @Composable get() = LocalP.current

/** Geist (OFL, Vercel): una sola fuente variable de 165 KB para todo el texto; las cifras usan dígitos tabulares. */
@OptIn(ExperimentalTextApi::class)
val Geist = FontFamily(
    listOf(400, 500, 600, 700).map { w -> Font(R.font.geist, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))) },
)

/** Instrument Serif (OFL): títulos con carácter, en recta y cursiva. Recortada a latín: 90 KB las dos. */
val Serif = FontFamily(
    Font(R.font.instrument_serif, FontWeight.Normal, androidx.compose.ui.text.font.FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, androidx.compose.ui.text.font.FontStyle.Italic),
)

/** Geist Mono (OFL) a peso 500, recortada a latín (16 KB): etiquetas en mayúsculas. */
val Mono = FontFamily(Font(R.font.geist_mono, FontWeight.Medium))

object T {
    /** Cifras con dígitos de ancho fijo: los montos no "bailan" al cambiar. */
    val hero = TextStyle(fontFamily = Geist, fontSize = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.045).em, fontFeatureSettings = "tnum")
    val big = TextStyle(fontFamily = Geist, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum")
    /** Títulos de pantalla en Instrument Serif. */
    val title = TextStyle(fontFamily = Serif, fontSize = 34.sp, lineHeight = 38.sp)
    /** Títulos de hojas y diálogos. */
    val sheet = TextStyle(fontFamily = Serif, fontSize = 26.sp, lineHeight = 30.sp)
    val h2 = TextStyle(fontFamily = Geist, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)
    val body = TextStyle(fontFamily = Geist, fontSize = 15.sp, letterSpacing = 0.sp)
    val bodyM = TextStyle(fontFamily = Geist, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    val num = TextStyle(fontFamily = Geist, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val small = TextStyle(fontFamily = Geist, fontSize = 13.sp, letterSpacing = 0.sp)
    val label = TextStyle(fontFamily = Geist, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.02.em)
    /** El número de hoy: grande y con aire. */
    val giant = TextStyle(fontFamily = Geist, fontSize = 56.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.04).em, fontFeatureSettings = "tnum", lineHeight = 60.sp)
    val serif = TextStyle(fontFamily = Serif, fontSize = 28.sp, lineHeight = 32.sp)
    val mono = TextStyle(fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.08.em)
}

@Composable
fun PlataTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    val p = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(primary = p.accent, background = p.bg, surface = p.surface, onSurface = p.ink, onBackground = p.ink,
        surfaceVariant = p.surface2, outline = p.line, onPrimary = Color.Black, surfaceContainerHigh = p.surface, surfaceContainerLow = p.surface)
    else lightColorScheme(primary = p.accent, background = p.bg, surface = p.surface, onSurface = p.ink, onBackground = p.ink,
        surfaceVariant = p.surface2, outline = p.line, onPrimary = Color.White, surfaceContainerHigh = p.surface, surfaceContainerLow = p.surface)
    val type = androidx.compose.material3.Typography().let { t ->
        t.copy(bodyLarge = t.bodyLarge.copy(fontFamily = Geist), bodyMedium = t.bodyMedium.copy(fontFamily = Geist), labelLarge = t.labelLarge.copy(fontFamily = Geist),
            titleLarge = t.titleLarge.copy(fontFamily = Geist), headlineSmall = t.headlineSmall.copy(fontFamily = Geist))
    }
    CompositionLocalProvider(LocalP provides p) { MaterialTheme(colorScheme = scheme, typography = type, content = content) }
}
