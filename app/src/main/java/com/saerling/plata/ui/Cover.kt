package com.saerling.plata.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import com.saerling.plata.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Grano de 128 px que se repite: se calcula una vez por proceso y pesa 64 KB. */
private val grain: ImageBitmap by lazy(LazyThreadSafetyMode.NONE) {
    val n = 128; val r = java.util.Random(7)
    val px = IntArray(n * n) { val v = r.nextFloat() - 0.5f; val a = (abs(v) * 0.13f * 255).toInt(); if (v > 0) (a shl 24) or 0xFFFFFF else a shl 24 }
    android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Las tres caras de la misma luz. */
enum class Luz(val base: Color, private val gain: FloatArray, private val lift: FloatArray, val grano: Float) {
    DIA(Color(0xFF070D33), floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f), 1f),
    /** Lo oscuro llega a negro y del brillo queda un resplandor. */
    NOCHE(Color.Black, floatArrayOf(0.42f, 0.45f, 0.52f), floatArrayOf(-5f, -9f, -37f), 0.6f),
    /** La misma forma en los grises de Nord. */
    NORD(Color(0xFF2E3440), floatArrayOf(0.24f, 0.28f, 0.26f), floatArrayOf(43.5f, 46.5f, 46f), 0.6f);

    /** Tiñe y sosiega de una sola pasada: nada de velos encima. */
    fun filtro(calma: Float): ColorFilter? {
        val v = 0.48f * calma
        if (this == DIA && v == 0f) return null
        fun f(i: Int, b: Float) = gain[i] * (1f - v) to lift[i] * (1f - v) + b * 255f * v
        val (r, r0) = f(0, base.red); val (g, g0) = f(1, base.green); val (b, b0) = f(2, base.blue)
        return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(r, 0f, 0f, 0f, r0, 0f, g, 0f, 0f, g0, 0f, 0f, b, 0f, b0, 0f, 0f, 0f, 1f, 0f)))
    }
}

/** Cuánto se sosiega la luz: 0 en la portada, 1 donde se lee. Se lee al dibujar: cambiarla no recompone nada. */
var luzCalma by mutableFloatStateOf(0f)

/** Cuánto se ha deslizado: pasa una sola vez por apertura y se queda quieta; después no gasta nada. */
private var luzPaso by mutableFloatStateOf(0f)
suspend fun luzCorre() {
    if (quieto()) luzPaso = 1f
    if (luzPaso < 1f) Animatable(luzPaso).animateTo(1f, tween((7000 * (1f - luzPaso)).toInt(), easing = Smooth)) { luzPaso = value }
}

/** Alto de la pantalla según el fondo: así un trozo de la luz cae justo donde va. */
private var luzAlto = 0f

/**
 * La luz con grano de Plata: una imagen de 4 KB calculada de antemano, no un efecto que corre.
 * El fondo, el encabezado y lo que se abre encima dibujan la misma, en el mismo sitio.
 */
class LuzPaint(private val img: ImageBitmap, private val luz: Luz) {
    private val g = ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated))
    private var hecho = -1f; private var filtro: ColorFilter? = null

    fun draw(d: DrawScope, w: Float, h: Float, calma: Float = luzCalma, paso: Float = luzPaso) = with(d) {
        if (calma != hecho) { filtro = luz.filtro(calma); hecho = calma }
        val k = max(w / img.width, h / img.height) * (1f + 0.22f * (1f - paso)); val iw = img.width * k; val ih = img.height * k
        clipRect {
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(((w - iw) * (0.5f + 0.5f * paso)).toInt(), ((h - ih) * 0.5f).toInt()),
                IntSize(iw.toInt() + 1, ih.toInt() + 1), colorFilter = filtro, filterQuality = FilterQuality.Low)
            drawRect(g, alpha = luz.grano)
        }
    }
}

@Composable
fun rememberLuz(luz: Luz = P.luz): LuzPaint {
    val img = ImageBitmap.imageResource(R.drawable.luz)
    return remember(luz, img) { LuzPaint(img, luz) }
}

/**
 * El fondo de toda la app. Va en su propia capa y sin nada adentro: una vez quieta la luz, el teléfono la guarda ya pintada
 * y al deslizar solo la copia, en vez de escalar, teñir y poner el grano en cada cuadro.
 */
@Composable
fun Fondo() {
    val l = rememberLuz()
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind { luzAlto = size.height; l.draw(this, size.width, size.height) })
}

/** La luz del ícono: siempre azul y quieta. */
@Composable
private fun Modifier.luzIcono(): Modifier {
    val l = rememberLuz(Luz.DIA)
    return drawBehind { l.draw(this, size.width, size.height, 0f, 1f) }
}

/** Tapa lo que se desliza bajo el encabezado con la misma luz y se desvanece abajo, sin que se note un corte. [alpha] se lee al dibujar. */
@Composable
fun Velo(alto: Dp, alpha: () -> Float) {
    val l = rememberLuz()
    Box(Modifier.fillMaxWidth().height(alto + 20.dp).graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
        if (alpha() <= 0f) return@drawBehind
        l.draw(this, size.width, max(luzAlto, size.height))
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - 28.dp.toPx(), size.height), blendMode = BlendMode.DstIn)
    })
}

/** El ícono de Plata en pequeño: el signo sobre su luz. */
@Composable
fun Mark(size: Dp, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(size * 0.3f)
    Box(Modifier.size(size).clip(shape).luzIcono().border(1.dp, Color(0x59FFFFFF), shape).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Volver a la portada", onClick = onClick).semantics { contentDescription = "Volver a la portada" } else Modifier), contentAlignment = Alignment.Center) {
        Sign(size * 0.66f, Color.White)
    }
}

/**
 * El signo de Plata: una moneda en cuatro tajadas. [j] 0 = cortada (en reposo), 1 = entera; [e] cuánto abre los ojos.
 * Los ojos son huecos: se ve la luz de atrás.
 */
fun DrawScope.sign(c: Offset, r: Float, color: Color, j: Float = 0f, e: Float = 0f) {
    val k = 1f - j.coerceIn(0f, 1f)
    val gap = 0.09f * k; val h = (2 - 3 * gap) / 4
    fun body() {
        val disc = Path()
        for (i in 0 until 4) {
            val dx = (if (i == 1) 0.34f else -0.08f) * (1f - j) * r
            val y = c.y + (-1 + i * (h + gap)) * r
            disc.rewind(); disc.addOval(Rect(Offset(c.x + dx, c.y), r))
            clipRect(c.x - 2 * r, y, c.x + 2 * r, y + h * r + (if (k < 0.02f && i < 3) 1f else 0f)) { drawPath(disc, color) }
        }
    }
    if (e <= 0.03f) { body(); return }
    val eh = max(0.4f * r * e, 0.05f * r); val ew = 0.15f * r
    val eyes = Path().apply {
        for (s in intArrayOf(-1, 1)) addRoundRect(RoundRect(Rect(Offset(c.x + s * 0.27f * r - ew / 2, c.y - 0.06f * r - eh / 2), Size(ew, eh)), CornerRadius(ew / 2)))
    }
    clipPath(eyes, ClipOp.Difference) { body() }
}

/** El signo quieto o despierto, del tamaño que haga falta. */
@Composable
fun Sign(size: Dp, color: Color, modifier: Modifier = Modifier, awake: Boolean = false) {
    val j = remember { Animatable(0f) }; val e = remember { Animatable(0f) }
    LaunchedEffect(awake) { wake(awake, j, e) }
    Canvas(modifier.size(size)) { sign(center, this.size.minDimension / 2 * 0.86f, color, j.value, e.value) }
}

/** Se cierra, abre los ojos y parpadea una vez; al dormirse, vuelve a cortarse. */
private suspend fun wake(on: Boolean, j: Animatable<Float, AnimationVector1D>, e: Animatable<Float, AnimationVector1D>) {
    val q = quieto()
    if (on) {
        if (q) { j.snapTo(1f); e.snapTo(1f); return }
        j.toF(1f, 0.62f, 190f, 0.02f); e.toF(1f, 0.59f, 260f)
        delay(900); e.toF(0.08f, 1f, 2200f); e.toF(1f, 0.7f, 700f)
    } else {
        if (q) { e.snapTo(0f); j.snapTo(0f); return }
        e.toF(0f, 1f, 900f); j.toF(0f, 0.62f, 190f)
    }
}

private suspend fun Animatable<Float, AnimationVector1D>.toF(v: Float, damp: Float, stiff: Float, thr: Float = 0.01f) = animateTo(v, spring(damp, stiff, thr))

/** Lo que el signo dice cuando pasa algo: una cifra y su frase. */
data class Said(val number: String, val line: String)

/**
 * La portada: el signo al 32 % del alto, la cifra al 57 % y la frase al 65 %.
 * [news] es lo último que pasó; al cambiar (o al tocar el signo) se cierra, abre los ojos, lo dice y vuelve a lo suyo.
 */
@Composable
fun Cover(base: Said?, news: Said?, newsKey: Long, sayNow: Boolean, modifier: Modifier = Modifier) {
    val white = Color.White
    val view = LocalView.current
    val j = remember { Animatable(0f) }; val e = remember { Animatable(0f) }
    var saying by remember { mutableStateOf<Said?>(null) }
    var taps by remember { mutableIntStateOf(0) }
    var done by remember { mutableIntStateOf(0) }
    var seen by remember { mutableStateOf(if (sayNow) -1L else newsKey) }
    val said by androidx.compose.runtime.rememberUpdatedState(news)
    LaunchedEffect(newsKey, taps) {
        // Solo lo nuevo sube el número; al borrar el último, no se anuncia uno viejo.
        val fresh = newsKey > seen
        if (newsKey < seen) seen = newsKey
        // Si lo que anunciaba se borró a mitad, vuelve a dormirse.
        if (!fresh && taps == done) { if (j.value != 0f || e.value != 0f) wake(false, j, e); return@LaunchedEffect }
        if (taps == done) delay(700)
        seen = newsKey; done = taps
        val now = said
        try {
            launch { wake(true, j, e) }
            delay(260); saying = now
            delay(if (now == null) 1600 else 2800)
        } finally { saying = null }
        wake(false, j, e)
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        val d = minOf(w * 0.48f, h * 0.3f)
        val show = saying ?: base
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = h * 0.32f - d * 0.6f).size(d * 1.3f, d * 1.2f)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Qué fue lo último") { Vibra.elige(view); taps++ }
                .semantics { contentDescription = "Plata" },
        ) { Canvas(Modifier.fillMaxSize()) { sign(center, d.toPx() / 2, white, j.value, e.value) } }
        if (show != null) {
            Box(Modifier.fillMaxWidth().offset(y = h * 0.57f - 64.dp).size(w, 128.dp), contentAlignment = Alignment.Center) {
                Rolling(show.number, fitted(show.number, T.cover, w - 40.dp), white)
            }
            Box(Modifier.fillMaxWidth().offset(y = h * 0.65f - 18.dp).padding(horizontal = 32.dp), contentAlignment = Alignment.TopCenter) {
                Text(show.line, style = T.coverSub, color = white, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** La letra más grande que cabe en [w], sin pasar de la de [style]. */
@Composable
fun fitted(text: String, style: TextStyle, w: Dp): TextStyle {
    val tm = rememberTextMeasurer(4)
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { w.toPx() }
    return remember(text, style, px) {
        val k = min(1f, px / max(1, tm.measure(text, style, maxLines = 1, softWrap = false).size.width))
        if (k >= 1f) style else style.copy(fontSize = style.fontSize * (k * 0.98f))
    }
}
