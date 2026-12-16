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

/** Paleta minimal y cálida: neutros de papel, un verde sereno para lo bueno y un coral apagado para gastos. Nada de neón. */
@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val ink: Color, val muted: Color, val faint: Color,
    val accent: Color, val accentSoft: Color, val expense: Color, val warn: Color, val dock: Color,
)

val Light = Palette(
    false, bg = Color(0xFFF4F3EF), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFECEBE6), line = Color(0xFFE4E2DC),
    ink = Color(0xFF141518), muted = Color(0xFF6C7077), faint = Color(0xFFA3A6AB),
    accent = Color(0xFF2B9A67), accentSoft = Color(0xFFDDF1E6), expense = Color(0xFFCF5A4E), warn = Color(0xFFD49A2A), dock = Color(0xF2FFFFFF),
)

val Dark = Palette(
    true, bg = Color(0xFF0C0D0F), surface = Color(0xFF16181B), surface2 = Color(0xFF1F2226), line = Color(0xFF26292E),
    ink = Color(0xFFF2F2EF), muted = Color(0xFF8E9299), faint = Color(0xFF5C6067),
    accent = Color(0xFF41C487), accentSoft = Color(0xFF15321F), expense = Color(0xFFEE7B6F), warn = Color(0xFFE9B44C), dock = Color(0xF21B1D21),
)

val LocalP = staticCompositionLocalOf { Light }
val P: Palette @Composable get() = LocalP.current

/** Geist (OFL, Vercel): una sola fuente variable de 165 KB para todo el texto; las cifras usan dígitos tabulares. */
@OptIn(ExperimentalTextApi::class)
val Geist = FontFamily(
    listOf(400, 500, 600, 700).map { w -> Font(R.font.geist, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))) },
)

object T {
    /** Cifras con dígitos de ancho fijo: los montos no "bailan" al cambiar. */
    val hero = TextStyle(fontFamily = Geist, fontSize = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.045).em, fontFeatureSettings = "tnum")
    val big = TextStyle(fontFamily = Geist, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum")
    val title = TextStyle(fontFamily = Geist, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em)
    val h2 = TextStyle(fontFamily = Geist, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)
    val body = TextStyle(fontFamily = Geist, fontSize = 15.sp, letterSpacing = 0.sp)
    val bodyM = TextStyle(fontFamily = Geist, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    val num = TextStyle(fontFamily = Geist, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val small = TextStyle(fontFamily = Geist, fontSize = 13.sp, letterSpacing = 0.sp)
    val label = TextStyle(fontFamily = Geist, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.02.em)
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
