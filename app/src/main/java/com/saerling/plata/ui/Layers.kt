package com.saerling.plata.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/** Dónde tocaste por última vez: de ahí nace lo que se abre, y ahí vuelve. */
object Touch { var at: Offset = Offset.Unspecified }

fun Modifier.trackTouch() = pointerInput(Unit) {
    awaitEachGesture { Touch.at = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position }
}

/** Lo que está abierto encima de la pantalla, en orden. Se dibuja en la raíz para quedar por encima de la barra. */
@Stable
class Layers { val list = mutableStateListOf<Layer>() }

class Layer(val from: Offset) {
    var full = false
    var onClosed: () -> Unit = {}
    var content by mutableStateOf<@Composable (close: () -> Unit) -> Unit>({})
}

val LocalLayers = staticCompositionLocalOf<Layers> { error("Falta la raíz de capas") }

/**
 * Abre algo encima. Lo corto crece donde tocaste (tarjeta de radio 28); con [full] nace del botón y llena la pantalla.
 * Se cierra con atrás, tocando afuera, arrastrando hacia abajo o llamando a `close`, siempre volviendo a su origen.
 */
@Composable
fun Grow(onClosed: () -> Unit, full: Boolean = false, content: @Composable (close: () -> Unit) -> Unit) {
    val layers = LocalLayers.current
    val layer = remember { Layer(Touch.at) }
    SideEffect { layer.full = full; layer.onClosed = onClosed; layer.content = content }
    DisposableEffect(Unit) { layers.list += layer; onDispose { layers.list -= layer } }
}

@Composable
fun LayerHost(layers: Layers) = layers.list.forEach { l -> androidx.compose.runtime.key(l) { LayerView(l) } }

@Composable
private fun LayerView(l: Layer) {
    val out = P
    // Lo que flota va en su tarjeta, sin transparencia; lo que llena la pantalla, sobre la misma luz.
    val p = if (l.full) out else (out.card ?: out)
    val luz = rememberLuz().takeIf { l.full }
    CompositionLocalProvider(LocalP provides p, androidx.compose.foundation.LocalIndication provides remember(p) { Tinta(p.ink) }) { LayerBody(l, p, luz) }
}

@Composable
private fun LayerBody(l: Layer, p: Palette, luz: LuzPaint?) {
    fun androidx.compose.ui.graphics.drawscope.DrawScope.suelo() { if (luz == null) drawRect(p.bg) else luz.draw(this, size.width, size.height, 1f) }
    val scope = rememberCoroutineScope()
    val q = remember { quieto() }
    val open = remember { Animatable(if (q) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    var back by remember { mutableFloatStateOf(0f) }
    val drag = remember { Animatable(0f) }
    LaunchedEffect(Unit) { if (!q) open.animateTo(1f, spring(dampingRatio = if (l.full) 0.92f else 0.76f, stiffness = if (l.full) 300f else 340f)) }
    val close: () -> Unit = remember { {
        if (!closing) { closing = true; scope.launch { if (!q) open.animateTo(0f, tween(210, easing = Smooth)); l.onClosed() } }
    } }
    // Mientras se cierra sigue atendiendo «atrás»: un segundo gesto rápido no saca de la app.
    PredictiveBackHandler { events ->
        try { events.collect { back = it.progress }; close() } catch (e: CancellationException) { scope.launch { Animatable(back).animateTo(0f) { back = value } }; throw e }
    }
    val sys = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        if (!l.full) Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = open.value.coerceIn(0f, 1f) * if (p.dark) 0.6f else 0.28f) }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Cerrar") { close() }.semantics { contentDescription = "Cerrar" })
        val shape = remember { Path() }
        val rad = if (l.full) 0f else 28f
        Box(
            Modifier.layout { m, c ->
                val w = c.maxWidth; val h = c.maxHeight
                if (l.full) { val pl = m.measure(c); return@layout layout(w, h) { pl.place(0, 0) } }
                val gap = 12.dp.roundToPx(); val top = sys.roundToPx() + gap
                val bottom = max(ime.roundToPx(), nav.roundToPx()) + gap
                val room = h - top - bottom
                val pw = min(w - 2 * gap, 440.dp.roundToPx())
                val pl = m.measure(Constraints(pw, pw, 0, if (ime > nav) room else min(room, h * 82 / 100)))
                val f = if (l.from == Offset.Unspecified) Offset(w / 2f, h * 0.7f) else l.from
                val x = (f.x - pw / 2).toInt().coerceIn(gap, max(gap, w - gap - pw))
                // Si tocaste abajo, crece hacia arriba; si tocaste arriba, hacia abajo.
                val y = (if (f.y > h * 0.5f) f.y - pl.height + 24.dp.toPx() else f.y - 24.dp.toPx()).toInt().coerceIn(top, max(top, h - bottom - pl.height))
                layout(w, h) { pl.placeWithLayer(x, y) { translationY = drag.value.coerceAtLeast(0f) } }
            }
                .graphicsLayer { val s = 1f - 0.08f * back; scaleX = s; scaleY = s }
                .drawWithContent {
                    val t = open.value; val full = size
                    // El origen en coordenadas de esta capa.
                    val o = if (l.from == Offset.Unspecified) Offset(full.width / 2, full.height * 0.8f) else if (l.full) l.from else Offset(l.from.x.coerceIn(0f, full.width), if (l.from.y > full.height) full.height - 24.dp.toPx() else l.from.y.coerceAtMost(full.height))
                    val r = rad.dp.toPx() + (24.dp.toPx() * back)
                    if (t >= 0.999f && !open.isRunning && r == 0f) { suelo(); drawContent(); return@drawWithContent }
                    val k = t.coerceIn(0f, 1f); val hw = 40.dp.toPx(); val hh = 23.dp.toPx()
                    val a = Rect(o.x - hw, o.y - hh, o.x + hw, o.y + hh)
                    val box = Rect(a.left * (1 - k), a.top * (1 - k), a.right + (full.width - a.right) * k, a.bottom + (full.height - a.bottom) * k)
                    shape.rewind(); shape.addRoundRect(RoundRect(box, CornerRadius(22.dp.toPx() + (r - 22.dp.toPx()) * k)))
                    clipPath(shape) { suelo(); this@drawWithContent.drawContent() }
                    if (!l.full) drawPath(shape, p.line, style = Stroke(1.dp.toPx()))
                }
                // El contenido se asienta con un rebote leve mientras la tarjeta crece.
                .semantics { paneTitle = "Tarjeta" }
                // Mientras se cierra no recibe toques: un doble toque en «Guardar» no guarda dos veces.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (closing) e.changes.forEach { it.consume() } } } }
                .pointerInput(Unit) { detectTapGestures {} },
        ) {
            Box(Modifier.graphicsLayer { alpha = ((open.value - 0.25f) / 0.6f).coerceIn(0f, 1f); translationY = (1f - open.value) * 14.dp.toPx() }) {
                if (l.full) l.content(close)
                else Column(Modifier.fillMaxWidth()) {
                    val view = LocalView.current
                    var past by remember { mutableStateOf(false) }
                    // El asa: arrastra hacia abajo para cerrar.
                    Box(Modifier.fillMaxWidth().height(22.dp).draggable(rememberDraggableState { d ->
                        scope.launch { drag.snapTo(max(0f, drag.value + d)) }
                        val now = drag.value > 90.dp.value * view.resources.displayMetrics.density
                        if (now != past) { past = now; Vibra.limite(view) }
                    }, Orientation.Vertical, onDragStopped = { v -> if (past || v > 1400f) close() else drag.animateTo(0f, spring(0.7f, 400f)) }), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(34.dp, 4.dp).clip(CircleShape).background(p.line))
                    }
                    val foot = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
                    CompositionLocalProvider(LocalFoot provides foot) {
                        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { l.content(close) }
                    }
                    Foot(foot)
                }
            }
        }
    }
}

private val LocalFoot = staticCompositionLocalOf<MutableState<(@Composable () -> Unit)?>?> { null }

/** Lo que va fijo al pie de la tarjeta, siempre a la vista aunque el contenido sea largo. */
@Composable
fun CardFoot(content: @Composable () -> Unit) {
    val f = LocalFoot.current ?: return content()
    SideEffect { f.value = content }
    DisposableEffect(Unit) { onDispose { f.value = null } }
}

@Composable
private fun Foot(f: MutableState<(@Composable () -> Unit)?>) {
    val c = f.value ?: return
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { c() }
}

/** Cabeza de una tarjeta que creció: su título y la esfera de cerrar. */
@Composable
fun CardHead(title: String, close: () -> Unit, sub: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).padding(top = 6.dp, end = 8.dp)) {
            Text(title, style = T.sheet, maxLines = 2)
            if (sub != null) { Spacer(Modifier.height(4.dp)); Text(sub, style = T.small, color = P.muted) }
        }
        IconBtn(Ico.Close, "Cerrar", bg = P.surface2, size = 40.dp, onClick = close)
    }
}

/** Botones al pie de una tarjeta: la acción principal rellena, a la derecha. */
@Composable
fun CardActions(primary: String, onPrimary: () -> Unit, secondary: String? = null, danger: Boolean = false, onSecondary: () -> Unit = {}) {
    CardFoot { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (secondary != null) PillButton(secondary, Modifier.weight(1f), primary = false, tint = if (danger) P.expense else P.ink, onClick = onSecondary)
        PillButton(primary, Modifier.weight(1.3f), onClick = onPrimary)
    } }
}

/** Avisos: una píldora pequeña sobre la barra que se va sola. Mientras algo trabaja, lleva los puntos en órbita y se queda. */
object Notice {
    data class Msg(val text: String, val action: String? = null, val busy: Boolean = false, val onAction: () -> Unit = {})
    var now by mutableStateOf<Msg?>(null)
    fun show(text: String, action: String? = null, busy: Boolean = false, onAction: () -> Unit = {}) { now = Msg(text, action, busy, onAction) }
}

@Composable
fun NoticePill(modifier: Modifier, bottom: Dp) {
    // Entre tarjetas blancas va en azul oscuro con borde: en blanco se perdería.
    val p = P.let { if (it.card != null && it.luz == 1) it.copy(ink = it.bg, bg = it.ink) else it }
    val borde = if (P.card != null && P.luz == 1) Modifier.border(1.dp, Color(0x59FFFFFF), CircleShape) else Modifier
    val m = Notice.now
    var last by remember { mutableStateOf<Notice.Msg?>(null) }
    if (m != null) last = m
    val a = remember { Animatable(0f) }
    LaunchedEffect(m) {
        if (m == null) { a.animateTo(0f, tween(180)); last = null; return@LaunchedEffect }
        a.animateTo(1f, spring(0.72f, 420f))
        delay(if (m.busy) 60_000L else if (m.action != null) 5_000L else 2_800L)
        if (Notice.now === m) Notice.now = null
    }
    val s = last ?: return
    Row(
        modifier.padding(bottom = bottom).padding(horizontal = 16.dp).graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 24.dp.toPx() }
            .semantics { liveRegion = LiveRegionMode.Polite }.clip(CircleShape).background(p.ink).then(borde).padding(start = 16.dp, end = if (s.action != null) 6.dp else 16.dp).height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.busy) { Orbit(p.bg); Spacer(Modifier.width(10.dp)) }
        Text(s.text, style = T.smallM, color = p.bg, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
        if (s.action != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(CircleShape).background(p.bg.copy(alpha = 0.16f)).clickable { Notice.now = null; s.onAction() }.height(32.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(s.action, style = T.smallM, color = p.bg)
            }
        }
    }
}
