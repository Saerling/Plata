package com.saerling.plata.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Curva suave tipo iOS para entradas y cifras. */
val Smooth = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** «Quitar animaciones» de Android: todo llega a su sitio sin moverse. */
fun quieto() = !ValueAnimator.areAnimatorsEnabled()

/** Entrada escalonada con un rebote leve. Solo mueve la capa gráfica, sin recomponer, y una sola vez. */
fun Modifier.appear(index: Int): Modifier = composed {
    val a = remember { Animatable(if (quieto()) 1f else 0f) }
    LaunchedEffect(Unit) { if (a.value < 1f) { delay(index * 40L); a.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 260f)) } }
    graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 16f * density }
}

/**
 * Cifra que rueda cuando cambia: solo se mueven los dígitos distintos.
 * Quieta es un texto normal; los trozos se miden y dibujan únicamente mientras rueda.
 */
@Composable
fun Rolling(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var from by remember { mutableStateOf(text) }
    var to by remember { mutableStateOf(text) }
    val a = remember { Animatable(1f) }
    LaunchedEffect(text) {
        if (text != to) { from = to; to = text; if (quieto()) return@LaunchedEffect; a.snapTo(0f); a.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 170f)) }
    }
    if (!a.isRunning && a.value >= 1f) { Text(to, modifier, style, color, maxLines = 1); return }
    val tm = rememberTextMeasurer(32)
    val old = remember(from, style) { tm.measure(from, style, maxLines = 1) }
    val new = remember(to, style) { tm.measure(to, style, maxLines = 1) }
    val desc = to
    Box(modifier.clearAndSetSemantics { contentDescription = desc }.layout { m, c ->
        val t = a.value.coerceIn(0f, 1f)
        val w = (old.size.width + (new.size.width - old.size.width) * t).roundToInt().coerceAtMost(c.maxWidth)
        val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, new.size.height))
        layout(w, new.size.height) { pl.place(0, 0) }
    }) {
        Canvas(Modifier.matchParentSize()) {
            val t = a.value; val h = size.height
            clipRect(left = -size.width, right = size.width * 2) {
                for (i in to.indices) {
                    // Se comparan desde la derecha: unidades con unidades.
                    val j = from.length - to.length + i
                    val same = j in from.indices && from[j] == to[i]
                    val x1 = new.getHorizontalPosition(i, true)
                    val x0 = if (j in from.indices) old.getHorizontalPosition(j, true) else x1
                    val x = x0 + (x1 - x0) * t
                    if (same) drawText(tm.measure(to[i].toString(), style), color, Offset(x, 0f))
                    else {
                        if (j in from.indices) drawText(tm.measure(from[j].toString(), style), color, Offset(x, -h * t), alpha = (1f - t).coerceIn(0f, 1f))
                        drawText(tm.measure(to[i].toString(), style), color, Offset(x, h * (1f - t)), alpha = t.coerceIn(0f, 1f))
                    }
                }
            }
        }
    }
}

@Composable
fun CountingMoney(value: Long, style: TextStyle, color: Color, modifier: Modifier = Modifier) = Rolling(money(value, LocalHide.current), style, color, modifier)

/** Puntos en órbita: el indicador de carga de todas las apps de la casa. */
@Composable
fun Orbit(color: Color, size: Dp = 20.dp) {
    val t by rememberInfiniteTransition(label = "orbit").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "orbit")
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2; val dot = r * 0.24f
        for (i in 0 until 3) {
            val g = (t * 2 * Math.PI + i * 2 * Math.PI / 3).toFloat()
            drawCircle(color, dot * (1f - i * 0.18f), center + Offset(cos(g), sin(g)) * (r - dot), alpha = 1f - i * 0.25f)
        }
    }
}
