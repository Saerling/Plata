package com.saerling.plata.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.max

// Piezas propias en vez de Material: menos código en el APK y todo con el mismo trazo.

@Composable
fun Text(text: String, modifier: Modifier = Modifier, style: TextStyle = T.body, color: Color = P.ink, maxLines: Int = Int.MAX_VALUE, textAlign: TextAlign? = null) =
    BasicText(text, modifier, if (textAlign == null) style else style.copy(textAlign = textAlign), maxLines = maxLines, overflow = TextOverflow.Ellipsis, color = ColorProducer { color })

@Composable
fun Text(text: AnnotatedString, modifier: Modifier = Modifier, style: TextStyle = T.body, color: Color = P.ink, maxLines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, color = ColorProducer { color })

@Composable
fun Icon(icon: ImageVector, desc: String?, modifier: Modifier = Modifier, tint: Color = P.ink) {
    val sem = if (desc == null) Modifier else Modifier.semantics { contentDescription = desc; role = Role.Image }
    Box(Modifier.size(24.dp).then(modifier).then(sem).paint(rememberVectorPainter(icon), colorFilter = ColorFilter.tint(tint)))
}

/** Tinta que nace donde tocaste: el único efecto al presionar, dibujado sin recomponer. */
class Tinta(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Nodo(interactionSource, color)
    override fun hashCode() = color.hashCode()
    override fun equals(other: Any?) = other is Tinta && other.color == color

    private class Nodo(private val src: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
        private var at = Offset.Zero
        private val grow = Animatable(0f)
        private val alpha = Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                src.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> { at = i.pressPosition; launch { grow.snapTo(0.2f); grow.animateTo(1f, tween(280, easing = Smooth)) }; launch { alpha.animateTo(0.08f, tween(80)) } }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch { alpha.animateTo(0f, tween(260)) }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            val a = alpha.value
            if (a > 0f) {
                val r = max(at.getDistance(), max((at - Offset(size.width, 0f)).getDistance(), max((at - Offset(0f, size.height)).getDistance(), (at - Offset(size.width, size.height)).getDistance())))
                clipRect { drawCircle(color, r * grow.value, at, alpha = a) }
            }
        }
    }
}

/** Interruptor que se estira al tocarlo. */
@Composable
fun Switch(on: Boolean, modifier: Modifier = Modifier, pressed: Boolean = false) {
    val p = P
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 420f), label = "switch")
    val w by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "stretch")
    Canvas(modifier.size(46.dp, 28.dp)) {
        val pad = 3.dp.toPx(); val d = size.height - 2 * pad; val tw = d + 6.dp.toPx() * w
        drawRoundRect(lerp(if (p.dark) p.surface2 else Color(0xFFCFCABD), if (p.dark) Color(0xFF3F6BF0) else p.brand, x.coerceIn(0f, 1f)), cornerRadius = CornerRadius(size.height / 2))
        drawRoundRect(Color.White, Offset(pad + (size.width - 2 * pad - tw) * x, pad), Size(tw, d), CornerRadius(d / 2))
    }
}

/** Una fila entera que prende o apaga su interruptor. */
@Composable
fun Modifier.toggles(on: Boolean, src: MutableInteractionSource, onChange: (Boolean) -> Unit): Modifier {
    val v = LocalView.current
    return toggleable(on, src, androidx.compose.foundation.LocalIndication.current, role = Role.Switch) { Vibra.enciende(v, it); onChange(it) }
}

@Composable
fun rememberPressed(): Pair<MutableInteractionSource, Boolean> {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    return src to pressed
}

/** Cada vibración significa algo: elegir, encender, llegar al límite, guardar o error. */
object Vibra {
    fun elige(v: View) = v.hz(HapticFeedbackConstants.CLOCK_TICK)
    fun enciende(v: View, on: Boolean) = v.hz(if (Build.VERSION.SDK_INT >= 34) (if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF) else HapticFeedbackConstants.CLOCK_TICK)
    fun limite(v: View) = v.hz(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.KEYBOARD_TAP)
    fun guarda(v: View) = v.hz(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    fun error(v: View) = v.hz(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
    private fun View.hz(c: Int) { performHapticFeedback(c) }
}
