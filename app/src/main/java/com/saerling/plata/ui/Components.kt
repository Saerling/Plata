package com.saerling.plata.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.plata.data.Category
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx
import kotlinx.coroutines.launch
import kotlin.math.abs

val LocalHide = androidx.compose.runtime.staticCompositionLocalOf { false }

fun money(v: Long, hide: Boolean, sign: Boolean = false) = if (hide) "$ ••••" else Money.fmt(v, sign)

@Composable
fun MoneyText(v: Long, style: TextStyle, color: Color = P.ink, sign: Boolean = false, modifier: Modifier = Modifier) {
    Text(money(v, LocalHide.current, sign), style = style, color = color, modifier = modifier, maxLines = 1)
}

/** Se hunde un poco al tocarlo y vuelve con rebote. */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }.clickable(src, indication = null, role = Role.Button, onClick = onClick)
}

/** Tarjeta: lo que se lee. Radio 20, margen 16. */
@Composable
fun Panel(modifier: Modifier = Modifier, pad: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val p = P
    val base = if (onClick != null) modifier.press(onClick) else modifier
    val shape = RoundedCornerShape(20.dp)
    // Recortar cuesta en cada cuadro: solo donde las filas llegan al borde.
    val k = p.card ?: p
    val box: @Composable () -> Unit = { Box((if (pad == 0.dp) base.clip(shape).background(k.surface) else base.background(k.surface, shape)).then(if (k.dark && !k.glass || p.card != null) Modifier else Modifier.border(1.dp, k.line, shape)).padding(pad)) { content() } }
    if (p.card == null) box() else androidx.compose.runtime.CompositionLocalProvider(LocalP provides k, androidx.compose.foundation.LocalIndication provides remember(k) { Tinta(k.ink) }, content = box)
}

@Composable
fun Hairline(start: Dp = 0.dp, end: Dp = 0.dp) = Box(Modifier.fillMaxWidth().padding(start = start, end = end).height(1.dp).background(P.line))

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 18.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = T.mono, color = P.label, modifier = Modifier.weight(1f))
        if (action != null) Text(action, style = T.smallM, color = P.brand, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

/** Aro con hueco abajo: cuánto llevas, con el porcentaje en el centro. */
@Composable
fun Ring(pct: Float, size: Dp, stroke: Dp, color: Color, label: String? = null) {
    val p = P
    val a = grown(pct.coerceIn(0f, 1f))
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx(); val r = Size(this.size.width - sw, this.size.height - sw); val o = Offset(sw / 2, sw / 2)
            val st = Stroke(sw, cap = StrokeCap.Round)
            drawArc(p.surface2, 135f, 270f, false, o, r, style = st)
            if (a.value > 0f) drawArc(color, 135f, 270f * a.value.coerceIn(0f, 1f), false, o, r, style = st)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(pct * 100).toInt()}%", style = if (size > 80.dp) T.big else T.smallM)
            if (label != null) Text(label, style = T.axis, color = p.muted)
        }
    }
}

/** Valor que crece una sola vez al aparecer y luego sigue los cambios. Se lee al dibujar: no recompone. */
@Composable
fun grown(v: Float): Animatable<Float, *> {
    val a = remember { Animatable(if (quieto()) v else 0f) }
    LaunchedEffect(v) { if (quieto()) a.snapTo(v) else a.animateTo(v, spring(dampingRatio = 0.85f, stiffness = 90f)) }
    return a
}

@Composable
fun Bar(pct: Float, color: Color, height: Dp = 6.dp) {
    val a = grown(pct.coerceIn(0f, 1f)); val p = P
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(p.surface2, cornerRadius = r)
        if (a.value > 0f) drawRoundRect(color, size = Size((size.width * a.value).coerceIn(size.height, size.width), size.height), cornerRadius = r)
    }
}

@Composable
fun CatDot(c: Category, size: Dp = 40.dp) {
    val p = P
    // Sobre la luz el disco va claro: los emojis oscuros se pierden en un disco azul.
    val disc = if (p.glass) androidx.compose.ui.graphics.lerp(Color(c.color), Color.White, 0.55f).copy(alpha = 0.92f) else Color(c.color).copy(alpha = if (p.dark) 0.24f else 0.18f)
    Box(Modifier.size(size).clip(CircleShape).background(disc), contentAlignment = Alignment.Center) {
        Text(c.emoji, style = TextStyle(fontSize = (size.value * 0.42f).sp), color = if (p.glass) Color(0xFF101C4A) else p.ink)
    }
}

/** Esfera con un ícono suave: abre una fila de ajustes. */
@Composable
fun Bubble(icon: ImageVector, tint: Color = P.ink, bg: Color = P.surface2, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size * 0.5f), tint) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TxRow(t: Tx, cat: Category, onHold: () -> Unit, onClick: () -> Unit) {
    val p = P; val v = LocalView.current
    Row(
        Modifier.fillMaxWidth().then(if (p.glass) Modifier else Modifier.background(p.surface)).combinedClickable(onLongClickLabel = "Más opciones", onLongClick = { Vibra.elige(v); onHold() }, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatDot(cat)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = T.bodyM, maxLines = 1)
            val sub = buildString {
                if (t.pending) append("Por confirmar · ")
                append(cat.name)
                if (t.account.isNotBlank()) append(" · ").append(t.account)
                if (t.source == Source.NOTIF) append(" · auto")
            }
            Text(sub, style = T.small, color = if (t.pending) p.warn else p.muted, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(t.signed, T.num, if (t.kind == Kind.INCOME) p.good else p.ink, sign = true)
            Text(Dates.time(t.ts), style = T.small, color = p.muted)
        }
    }
}

/** Qué hace deslizar una fila: se elige en Ajustes. */
class SwipeDo(val icon: ImageVector, val label: String, val color: Color, val run: () -> Unit)

/** Fila que se desliza: una acción a cada lado. Vibra al cruzar el punto en que se activa. */
@Composable
fun Swipeable(right: SwipeDo?, left: SwipeDo?, content: @Composable () -> Unit) {
    if (right == null && left == null) { content(); return }
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope(); val view = LocalView.current; val p = P
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 84.dp.toPx() }
    var past by remember { mutableStateOf(false) }
    val side by remember { derivedStateOf { if (x.value > 0.5f) 1 else if (x.value < -0.5f) -1 else 0 } }
    Box(Modifier.fillMaxWidth().draggable(rememberDraggableState { d ->
        // Pasado el punto de activación opone resistencia.
        val n = x.value + d * if (abs(x.value) > edge) 0.35f else 1f
        val lim = if (n > 0 && right == null || n < 0 && left == null) 0f else n
        scope.launch { x.snapTo(lim) }
        if ((abs(lim) >= edge) != past) { past = !past; Vibra.limite(view) }
    }, Orientation.Horizontal, onDragStopped = {
        val act = if (past) (if (x.value > 0) right else left) else null
        past = false
        if (act != null) { Vibra.guarda(view); act.run() }
        x.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 380f))
    })) {
        val act = if (side > 0) right else if (side < 0) left else null
        if (act != null) Row(Modifier.matchParentSize().background(if (past) act.color else p.surface2).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (side > 0) Arrangement.Start else Arrangement.End) {
            val c = if (past) (if (p.dark) Color.Black else Color.White) else p.muted
            Icon(act.icon, act.label, Modifier.size(22.dp), c)
        }
        Box(Modifier.graphicsLayer { translationX = x.value }.then(if (p.glass && side != 0) Modifier.background(p.solid) else Modifier)) { content() }
    }
}

/** Etiqueta: 32 de alto, responde en 48. Lo elegido va relleno e invertido. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, leading: String? = null) {
    val p = P; val v = LocalView.current
    Row(
        Modifier.clip(CircleShape).background(if (selected) p.ink else p.surface2).clickable(role = Role.Button) { Vibra.elige(v); onClick() }.semantics { this.selected = selected }.height(32.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            if (p.glass && !selected) Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xD9FFFFFF)), contentAlignment = Alignment.Center) { Text(leading, style = T.small.copy(fontSize = 12.sp), color = Color(0xFF101C4A)) }
            else Text(leading, style = T.small)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = T.smallM, color = if (selected) p.bg else p.ink, maxLines = 1)
    }
}

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, icon: ImageVector? = null, tint: Color? = null, onClick: () -> Unit) {
    val p = P
    val c = tint ?: if (primary) p.bg else p.ink
    Row(
        modifier.press(onClick).clip(CircleShape).background(if (primary) p.ink else p.surface2).height(48.dp).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), c); Spacer(Modifier.width(8.dp)) }
        Text(text, style = T.bodyM, color = c, maxLines = 1)
    }
}

/** Esfera de una sola acción. */
@Composable
fun IconBtn(icon: ImageVector, desc: String, tint: Color = P.ink, bg: Color = Color.Transparent, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, Modifier.size(22.dp), tint)
    }
}

/** Selector: 40 por fuera, 32 por dentro. La marca resbala con resorte. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = P; val v = LocalView.current
    val x by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.74f, stiffness = 420f), label = "seg")
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(p.surface2).drawBehind {
        val pad = 4.dp.toPx(); val w = (size.width - 2 * pad) / options.size; val h = size.height - 2 * pad
        drawRoundRect(p.ink, Offset(pad + w * x, pad), Size(w, h), CornerRadius(h / 2))
    }.padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).height(32.dp).clip(CircleShape).clickable(role = Role.Tab) { if (i != selected) { Vibra.elige(v); onSelect(i) } }.semantics { this.selected = i == selected }, contentAlignment = Alignment.Center) {
                Text(o, style = T.smallM, color = if (i == selected) p.bg else p.muted, maxLines = 1)
            }
        }
    }
}

/** Con los montos ocultos, las respuestas tampoco los dicen. */
private val cifra = Regex("[-+]?\\$\\s?\\d(?:[\\d.,]*\\d)?(?:\\s?[kM]\\b)?")
fun veil(t: String, hide: Boolean) = if (hide) cifra.replace(t, Regex.escapeReplacement("$ ••••")) else t

/** Escribes 18500 y se lee $18.500, en el mismo campo. */
private object Pesos : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || raw.any { !it.isDigit() }) return TransformedText(text, OffsetMapping.Identity)
        val out = StringBuilder("$"); val at = IntArray(raw.length + 1)
        raw.forEachIndexed { i, c -> if (i > 0 && (raw.length - i) % 3 == 0) out.append('.'); at[i] = out.length; out.append(c) }
        at[raw.length] = out.length
        return TransformedText(AnnotatedString(out.toString()), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = at[offset.coerceIn(0, raw.length)]
            override fun transformedToOriginal(offset: Int) = at.indexOfFirst { it >= offset }.let { if (it < 0) raw.length else it }
        })
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, style: TextStyle = T.body, minLines: Int = 1, number: Boolean = false, pesos: Boolean = false, center: Boolean = false, bg: Color? = null,
          onSend: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val p = P
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(bg ?: if (p.dark && !p.glass) p.surface2 else p.surface).heightIn(min = 48.dp).padding(start = 18.dp, end = if (trailing == null) 18.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
            if (value.isEmpty()) Text(hint, style = style, color = p.faint, textAlign = if (center) TextAlign.Center else null, modifier = Modifier.fillMaxWidth())
            BasicTextField(value, onChange, textStyle = style.copy(color = p.ink, textAlign = if (center) TextAlign.Center else TextAlign.Unspecified), cursorBrush = SolidColor(p.brand), minLines = minLines, singleLine = number || pesos || onSend != null,
                visualTransformation = if (pesos) Pesos else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (number || pesos) KeyboardType.Number else KeyboardType.Text, imeAction = if (onSend != null) ImeAction.Send else ImeAction.Default),
                keyboardActions = KeyboardActions(onSend = { onSend?.invoke() }), modifier = Modifier.fillMaxWidth())
        }
        trailing?.invoke()
    }
}

/** Los movimientos de un día en una tarjeta: fecha en letra de máquina con el neto del día, filas separadas por líneas finas. */
@Composable
fun DayCard(day: Long, now: Long, list: List<Tx>, s: Snapshot, modifier: Modifier = Modifier, right: ((Tx) -> SwipeDo?)? = null, left: ((Tx) -> SwipeDo?)? = null, onHold: (Tx) -> Unit = {}, onOpen: (Tx) -> Unit) {
    val p = P
    Column(modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Dates.dayLabel(day, now).uppercase(), style = T.mono, color = p.label, modifier = Modifier.weight(1f))
            val net = remember(list) { list.sumOf { if (it.pending) 0L else it.signed } }
            Text(money(net, LocalHide.current, true), style = T.mono, color = p.muted)
        }
        Panel(Modifier.fillMaxWidth(), pad = 0.dp) {
            val p = P
            Column {
                list.forEachIndexed { i, t ->
                    if (i > 0) Hairline(start = 64.dp, end = 12.dp)
                    androidx.compose.runtime.key(t.id) { Swipeable(right?.invoke(t), left?.invoke(t)) { TxRow(t, s.cat(t.category), { onHold(t) }) { onOpen(t) } } }
                }
            }
        }
    }
}

/**
 * Pantalla con título grande que se pliega: al bajar, el título pasa a una barra fija arriba.
 * [onBack] pone la esfera de volver (pantallas que nacen de un botón).
 */
@Composable
fun Screen(title: String, sub: String? = null, onBack: (() -> Unit)? = null, state: LazyListState = rememberLazyListState(), bottom: Dp = 120.dp, trailing: @Composable () -> Unit = {}, content: LazyListScope.() -> Unit) {
    val p = P
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val folded by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 90 } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + if (onBack != null) 56.dp else 8.dp, bottom = bottom)) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = T.title, maxLines = 2)
                        if (sub != null) { Spacer(Modifier.height(2.dp)); Text(sub, style = T.small, color = p.muted) }
                    }
                    trailing()
                }
            }
            content()
        }
        val a by animateFloatAsState(if (folded) 1f else 0f, spring(stiffness = 500f), label = "fold")
        // Barra de vidrio mate: aparece con el título pequeño cuando el grande ya pasó.
        if (p.luz != 0) Box(Modifier.fillMaxSize().graphicsLayer { alpha = a }.fondo { (top + 52.dp).toPx() })
        Box(Modifier.fillMaxWidth().height(top + 52.dp).graphicsLayer { alpha = a }.then(if (p.luz != 0) Modifier else Modifier.background(p.bg.copy(alpha = 0.985f))).drawBehind { drawRect(p.line, Offset(0f, size.height - 1f), Size(size.width, 1f)) }
            .padding(top = top), contentAlignment = Alignment.Center) { if (folded || a > 0.01f) Text(title, style = T.sheet.copy(fontSize = 20.sp), maxLines = 1) }
        if (onBack != null) Box(Modifier.padding(start = 8.dp, top = top + 2.dp)) { IconBtn(Ico.Back, "Volver", onClick = onBack) }
    }
}
