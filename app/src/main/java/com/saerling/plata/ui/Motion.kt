package com.saerling.plata.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay

/** Curva suave tipo iOS para entradas y cifras. */
val Smooth = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Entrada escalonada: aparece subiendo 16 px. Solo anima la capa gráfica, sin recomponer. */
fun Modifier.appear(index: Int): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(index * 45L); a.animateTo(1f, tween(420, easing = Smooth)) }
    graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 16.dp2px(density) }
}

private fun Int.dp2px(d: Float) = this * d

/** Monto que cuenta hacia su nuevo valor cuando cambia. */
@Composable
fun CountingMoney(value: Long, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val hide = LocalHide.current
    var shown by remember { mutableLongStateOf(value) }
    LaunchedEffect(value) {
        val start = shown
        if (start != value) Animatable(0f).animateTo(1f, tween(700, easing = Smooth)) { shown = start + ((value - start) * this.value).toLong() }
    }
    Text(money(shown, hide), style = style, color = color, modifier = modifier, maxLines = 1)
}
