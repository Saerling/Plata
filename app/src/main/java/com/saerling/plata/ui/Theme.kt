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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
 * La misma luz detrás de toda la app: azul de día, casi negra de noche, gris en Nord. Encima, texto claro y tarjetas de vidrio mate.
 * Verde, rojo y ámbar dicen algo (vas bien, te pasaste, ojo); durazno para las etiquetas. Nada de neón.
 * Cada color de texto da 4,5 o más sobre el punto más claro de la luz: si cambias uno, vuelve a medirlo.
 */
@Immutable
data class Palette(
    /** Qué luz pinta el fondo. */
    val luz: Luz,
    /** Color liso para lo que flota y para la letra sobre botones claros. */
    val bg: Color,
    /** Vidrio de las tarjetas, y el mismo tono sin transparencia para lo que tapa algo. */
    val surface: Color, val solid: Color,
    val surface2: Color, val line: Color,
    val ink: Color, val muted: Color, val faint: Color,
    val brand: Color, val brandSoft: Color, val on: Color,
    val good: Color, val expense: Color, val warn: Color,
    val label: Color, val food: Color, val bus: Color, val dock: Color,
)

val Day = Palette(
    Luz.DIA, bg = Color(0xFF101C4A), surface = Color(0xCC1C2D69), solid = Color(0xFF1B2B65), surface2 = Color(0x29FFFFFF), line = Color(0x26FFFFFF),
    ink = Color(0xFFFFFFFF), muted = Color(0xFFCAD5F7), faint = Color(0xFFC6D1F6),
    brand = Color(0xFFAFC5FF), brandSoft = Color(0x33AFC5FF), on = Color(0xFF5F84FA),
    good = Color(0xFF86E3B3), expense = Color(0xFFFFB4AB), warn = Color(0xFFF7CD82),
    label = Color(0xFFFFC4A3), food = Color(0xFFF3BD72), bus = Color(0xFF8FB0FF), dock = Color(0xFA182860),
)

val Night = Palette(
    Luz.NOCHE, bg = Color(0xFF000000), surface = Color(0xD917181D), solid = Color(0xFF17181D), surface2 = Color(0x24FFFFFF), line = Color(0x1FFFFFFF),
    ink = Color(0xFFF3F1EC), muted = Color(0xFFB4B3B0), faint = Color(0xFFA9A8A5),
    brand = Color(0xFF8AA9FF), brandSoft = Color(0xFF16224A), on = Color(0xFF3F6BF0),
    good = Color(0xFF4CC38A), expense = Color(0xFFEE7B6F), warn = Color(0xFFE2A94A),
    label = Color(0xFFD98B5F), food = Color(0xFFDDA04F), bus = Color(0xFF6E93E6), dock = Color(0xFA1C1C20),
)

/** Nord, opcional. */
val Nord = Palette(
    Luz.NORD, bg = Color(0xFF2E3440), surface = Color(0xD93B4252), solid = Color(0xFF3B4252), surface2 = Color(0x26FFFFFF), line = Color(0x24FFFFFF),
    ink = Color(0xFFECEFF4), muted = Color(0xFFD8DEE9), faint = Color(0xFFD2D9E5),
    brand = Color(0xFF9AD0DF), brandSoft = Color(0xFF3F5566), on = Color(0xFF3F6BF0),
    good = Color(0xFFB4CF9D), expense = Color(0xFFF4BFC4), warn = Color(0xFFEBCB8B),
    label = Color(0xFFEBB5A2), food = Color(0xFFEBCB8B), bus = Color(0xFF9DBBDA), dock = Color(0xFA434C5E),
)

/** Letra oscura sobre algo claro: emojis en su disco, días muy gastados del calendario. */
val Tinto = Color(0xFF0B1230)

val LocalP = staticCompositionLocalOf { Day }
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
    val p = when (mode) { ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) Night else Day; ThemeMode.LIGHT -> Day; ThemeMode.DARK -> Night; ThemeMode.NORD -> Nord }
    val tinta = remember(p) { Tinta(p.ink) }
    val sel = remember(p) { TextSelectionColors(p.brand, p.brand.copy(alpha = 0.25f)) }
    CompositionLocalProvider(LocalP provides p, LocalIndication provides tinta, LocalTextSelectionColors provides sel, content = content)
}

/** El color de una categoría, aclarado sobre el azul y sobre Nord para que se distinga. */
@Composable
fun tono(c: Long) = if (P.luz != Luz.NOCHE) remember(c) { claro(Color(c)) } else Color(c)

private fun claro(c: Color): Color {
    var k = 0f
    while (k < 0.6f) { val x = lerp(c, Color.White, k); if (x.luminance() >= 0.28f) return x; k += 0.06f }
    return lerp(c, Color.White, 0.6f)
}
