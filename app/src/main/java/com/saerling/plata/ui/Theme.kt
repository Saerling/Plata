package com.saerling.plata.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saerling.plata.R
import com.saerling.plata.data.ThemeMode

/**
 * Blanco y negro (crema de día, negro puro de noche) y un solo acento: el azul de la luz del ícono, para lo que se toca o está encendido.
 * Verde, rojo y ámbar dicen algo (vas bien, te pasaste, ojo); terracota para las etiquetas. Nada de neón.
 */
@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val ink: Color, val muted: Color, val faint: Color,
    val brand: Color, val brandSoft: Color,
    val good: Color, val expense: Color, val warn: Color,
    val label: Color, val food: Color, val bus: Color, val dock: Color,
)

val Light = Palette(
    false, bg = Color(0xFFF4F2EC), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFE9E5DA), line = Color(0xFFE3DFD4),
    ink = Color(0xFF17150F), muted = Color(0xFF66625A), faint = Color(0xFF7A766C),
    brand = Color(0xFF1F4FD8), brandSoft = Color(0xFFE1E8FB),
    good = Color(0xFF237A4B), expense = Color(0xFFB04538), warn = Color(0xFF8A5D0C),
    label = Color(0xFFA54E22), food = Color(0xFFB5772A), bus = Color(0xFF3563C9), dock = Color(0xF2FAF8F3),
)

val Dark = Palette(
    true, bg = Color(0xFF000000), surface = Color(0xFF141416), surface2 = Color(0xFF242428), line = Color(0xFF242428),
    ink = Color(0xFFF3F1EC), muted = Color(0xFF9C9A94), faint = Color(0xFF85837D),
    brand = Color(0xFF8AA9FF), brandSoft = Color(0xFF16224A),
    good = Color(0xFF4CC38A), expense = Color(0xFFEE7B6F), warn = Color(0xFFE2A94A),
    label = Color(0xFFD98B5F), food = Color(0xFFDDA04F), bus = Color(0xFF6E93E6), dock = Color(0xF21C1C20),
)

/** Nord, opcional. */
val Nord = Palette(
    true, bg = Color(0xFF2E3440), surface = Color(0xFF3B4252), surface2 = Color(0xFF4C566A), line = Color(0xFF4C566A),
    ink = Color(0xFFECEFF4), muted = Color(0xFFC3CBD9), faint = Color(0xFFAAB4C5),
    brand = Color(0xFF88C0D0), brandSoft = Color(0xFF3F5566),
    good = Color(0xFFA3BE8C), expense = Color(0xFFE39AA1), warn = Color(0xFFEBCB8B),
    label = Color(0xFFE0A48F), food = Color(0xFFEBCB8B), bus = Color(0xFF81A1C1), dock = Color(0xF2434C5E),
)

val LocalP = staticCompositionLocalOf { Light }
val P: Palette @Composable get() = LocalP.current

/** Geist (OFL, Vercel): una sola fuente variable de 165 KB para filas, botones y datos. */
@OptIn(ExperimentalTextApi::class)
val Geist = FontFamily(
    listOf(400, 500, 600).map { w -> Font(R.font.geist, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))) },
)

/** Instrument Serif (OFL): portada, títulos y frases. Recortada a latín: 90 KB las dos. */
val Serif = FontFamily(
    Font(R.font.instrument_serif, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

/** Geist Mono (OFL) a peso 500, recortada a latín (16 KB): solo etiquetas pequeñas en mayúsculas. */
val Mono = FontFamily(Font(R.font.geist_mono, FontWeight.Medium))

/** Letras de la filosofía: título 36, sección y frases 24, fila 16, detalle 14, etiqueta de máquina 12. Cifras de ancho fijo. */
object T {
    val cover = TextStyle(fontFamily = Serif, fontSize = 96.sp, letterSpacing = (-0.03).em)
    val coverSub = TextStyle(fontFamily = Serif, fontSize = 24.sp)
    val giant = TextStyle(fontFamily = Geist, fontSize = 56.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.04).em, fontFeatureSettings = "tnum", lineHeight = 60.sp)
    val hero = TextStyle(fontFamily = Geist, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.04).em, fontFeatureSettings = "tnum")
    val title = TextStyle(fontFamily = Serif, fontSize = 36.sp, lineHeight = 40.sp)
    val serif = TextStyle(fontFamily = Serif, fontSize = 28.sp, lineHeight = 32.sp)
    val sheet = TextStyle(fontFamily = Serif, fontSize = 24.sp, lineHeight = 28.sp)
    val tab = TextStyle(fontFamily = Serif, fontSize = 18.sp)
    val big = TextStyle(fontFamily = Geist, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum")
    val body = TextStyle(fontFamily = Geist, fontSize = 16.sp)
    val bodyM = TextStyle(fontFamily = Geist, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    val num = TextStyle(fontFamily = Geist, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val small = TextStyle(fontFamily = Geist, fontSize = 14.sp, fontFeatureSettings = "tnum")
    val smallM = TextStyle(fontFamily = Geist, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val mono = TextStyle(fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.06.em)
    /** Ejes de las gráficas y días de la tira: sin espaciar, para que quepan. */
    val axis = TextStyle(fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun PlataTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val p = when (mode) { ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) Dark else Light; ThemeMode.LIGHT -> Light; ThemeMode.DARK -> Dark; ThemeMode.NORD -> Nord }
    val tinta = remember(p) { Tinta(p.ink) }
    val sel = remember(p) { TextSelectionColors(p.brand, p.brand.copy(alpha = 0.25f)) }
    CompositionLocalProvider(LocalP provides p, LocalIndication provides tinta, LocalTextSelectionColors provides sel, content = content)
}
