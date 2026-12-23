package com.saerling.plata.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Tx
import com.saerling.plata.sys.Release
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun Home(s: Snapshot, a: Actions, now: Long, again: Int, startBelow: Boolean, onOverlay: (Overlay?) -> Unit, update: Release? = null, onCover: (Boolean) -> Unit = {}, onTab: (Tab) -> Unit) {
    val p = P
    val hide = s.settings.hideAmounts
    // Todo lo calculado llega listo del hilo de datos: la pantalla solo dibuja.
    val h = remember(s, now) { s.today(now) }
    val recent = remember(s.txs) { s.txs.asSequence().filter { !it.pending }.take(40).groupBy { Dates.startOfDay(it.ts) }.toList() }
    val pending = s.pending
    val access = a.notificationAccess()
    val list = rememberLazyListState(if (startBelow) 1 else 0)
    val scope = rememberCoroutineScope()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val right = swipe(s.settings.swipeRight, a) { onOverlay(Overlay.Edit(it)) }
    val left = swipe(s.settings.swipeLeft, a) { onOverlay(Overlay.Edit(it)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverH = maxHeight
        val density = LocalDensity.current
        val coverPx = with(density) { coverH.toPx() }
        val headPx = with(density) { (top + 56.dp).toPx() }
        fun gone() = if (list.firstVisibleItemIndex > 0) coverPx else list.firstVisibleItemScrollOffset.toFloat()
        val onBlue by remember(coverPx, headPx) { derivedStateOf { gone() < coverPx * 0.3f } }
        val headBlue by remember(coverPx, headPx) { derivedStateOf { gone() < coverPx - headPx - 1f } }
        LaunchedEffect(onBlue) { onCover(onBlue) }
        suspend fun toCover() = list.animateScrollToItem(0)
        suspend fun below() = list.animateScrollToItem(1, -headPx.toInt())
        if (startBelow) LaunchedEffect(headPx) { list.scrollToItem(1, -headPx.toInt()) }
        // Tocar «Inicio» estando en Inicio: baja de la portada, o vuelve a ella.
        var served by remember { mutableIntStateOf(again) }
        LaunchedEffect(again) { if (again != served) { served = again; if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 40) below() else toCover() } }
        // A medio camino, la portada decide según el impulso y hasta dónde llegaste: vuelve entera o deja paso.
        val decay = ScrollableDefaults.flingBehavior()
        val settle = remember(list, decay, coverPx, headPx) { CoverSettle(list, decay, coverPx * 0.3f, coverPx - headPx) }

        // Si quedó a medias sin un gesto (cambiaste de pestaña o giraste el teléfono), se acomoda al volver.
        LaunchedEffect(coverPx, headPx) {
            val o = list.firstVisibleItemScrollOffset
            if (list.firstVisibleItemIndex == 0 && o > 0 && o < coverPx - headPx - 1f) { if (o < coverPx * 0.3f) list.scrollToItem(0) else list.scrollToItem(1, -headPx.toInt()) }
        }
        if (headBlue && p.luz == 0) Box(Modifier.fillMaxSize().light { coverPx - gone() + 72.dp.toPx() })
        LazyColumn(
            Modifier.fillMaxSize().drawBehind {
                val y = coverPx - gone()
                // Ya abajo, el fondo es el de la app: no se pinta dos veces.
                if (p.luz == 0 && y > 0f && y < size.height) {
                    val fade = 72.dp.toPx()
                    drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg), y, y + fade), Offset(0f, y), Size(size.width, fade))
                    val y1 = y + fade
                    if (y1 < size.height) drawRect(p.bg, Offset(0f, y1), Size(size.width, size.height - y1))
                }
            },
            list, contentPadding = PaddingValues(bottom = 96.dp + nav), flingBehavior = settle,
        ) {
            item(key = "cover") {
                Box(Modifier.fillMaxWidth().height(coverH)) {
                    val last = s.txs.firstOrNull { it.pending } ?: s.txs.maxByOrNull { it.id }
                    Cover(
                        base = if (!h.plan.known) Said("Hola", "Registra tu ingreso y te digo cuánto gastar") else Said(money(h.plan.today, hide), "puedes gastar hoy"),
                        news = last?.let { Said(money(it.signed, hide, true), it.title) },
                        // Solo cambia cuando entra un movimiento; editar o confirmar no lo despierta.
                        newsKey = remember(s.txs) { s.txs.maxOfOrNull { it.id } ?: 0L }, sayNow = pending.isNotEmpty(),
                    )
                    // Lo que espera por ti, a un toque; si no hay nada, solo la flecha.
                    val waiting = when {
                        pending.isNotEmpty() -> if (pending.size == 1) "1 movimiento por confirmar" else "${pending.size} movimientos por confirmar"
                        !access -> "Activa la detección automática"
                        update != null -> "Hay una versión nueva"
                        else -> null
                    }
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp + nav).clip(CircleShape).then(if (waiting != null) Modifier.background(if (p.luz != 0) Color(0x80101C4A) else Color(0x2EFFFFFF)) else Modifier)
                            .clickable(role = Role.Button, onClickLabel = "Ver lo que sigue") { scope.launch { if (waiting != null && list.layoutInfo.totalItemsCount > 1) { list.animateScrollToItem(2 + (if (pending.isEmpty()) 0 else (if (update != null) 1 else 0) + (if (!access) 1 else 0)), -headPx.toInt()) } else below() } }
                            .height(44.dp).padding(start = if (waiting != null) 16.dp else 12.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (waiting != null) { Text(waiting, style = T.smallM, color = Color.White); Spacer(Modifier.width(6.dp)) }
                        Icon(Ico.Down, if (waiting == null) "Seguir hacia abajo" else null, Modifier.size(22.dp), Color.White)
                    }
                }
            }
            item(key = "hero") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(dateLabel(now), style = T.mono, color = p.label, modifier = Modifier.padding(start = 4.dp))
                        Spacer(Modifier.weight(1f))
                        if (access) Fresh(s.txs, now)
                    }
                    TodayHero(h.plan, h.sum.end, onSimulate = { onOverlay(Overlay.Simulate) }, onAsk = { onOverlay(Overlay.Ask("¿Cuánto puedo gastar hoy y en qué?")) })
                }
            }
            if (update != null) item(key = "upd") {
                Notify(Ico.Download, "Plata ${update.name} disponible", update.notes.ifBlank { "Toca para descargarla e instalarla" }, "Actualizar") { a.installUpdate() }
            }
            if (!access) item(key = "access") {
                Notify(Ico.Bell, "Activa la detección automática", "Plata lee el aviso del banco cuando pagas y anota el gasto. Todo se queda en tu teléfono.") { a.openNotificationAccess() }
            }
            if (pending.isNotEmpty()) {
                item(key = "pend-h") { Box(Modifier.padding(horizontal = 16.dp)) { SectionTitle("Por confirmar · ${pending.size}", if (pending.size > 1) "Agregar todos" else null) { a.confirmAll() } } }
                items(pending.take(5), key = { "p" + it.id }) { t -> PendingCard(t, s, a, Modifier.animateItem()) { onOverlay(Overlay.Edit(t)) } }
            }
            if (h.ahead.pace != null) item(key = "pace") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { PaceCard(h.ahead.pace) } }
            if (h.plan.known) item(key = "split") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { SplitToday(h.plan, h.realFood) } }
            if (h.plan.known && h.ahead.outlook.past.size + h.ahead.outlook.future.size > 2) item(key = "line") {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { OutlookCard(h.ahead.outlook, h.plan.payday > 0) }
            }
            if (h.plan.known) item(key = "soon") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) { Soon(h.ahead.outlook.events, now) { onTab(Tab.PLAN) } } }
            item(key = "fund") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { FundRow(h.fund) { onOverlay(Overlay.Fund) } } }
            item(key = "mov-h") { Box(Modifier.padding(horizontal = 16.dp)) { SectionTitle("Movimientos", "Ver todo") { onTab(Tab.SEARCH) } } }
            if (recent.isEmpty()) item(key = "empty") { Box(Modifier.fillParentMaxHeight(0.6f)) { EmptyHint { onOverlay(Overlay.Add()) } } }
            items(recent, key = { "d" + it.first }) { (day, l) ->
                DayCard(day, now, l, s, Modifier.animateItem().padding(horizontal = 16.dp), right, left, { onOverlay(Overlay.Peek(it)) }) { onOverlay(Overlay.Edit(it)) }
            }
        }

        // Arriba, siempre en el mismo sitio: ocultar montos, preguntar y ajustes.
        val t by animateFloatAsState(if (headBlue) 1f else 0f, spring(stiffness = 500f), label = "head")
        val c = lerp(p.ink, Color.White, t)
        if (p.luz != 0) { if (t < 1f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - t; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.fondo { (top + 80.dp).toPx() }
            .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), (top + 54.dp).toPx(), (top + 80.dp).toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }) }
        else Box(Modifier.fillMaxWidth().height(top + 80.dp).graphicsLayer { alpha = 1f - t }.background(Brush.verticalGradient(0f to p.bg, 0.68f to p.bg, 1f to p.bg.copy(alpha = 0f))))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = top + 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { alpha = 1f - t; val z = 0.6f + 0.4f * (1f - t); scaleX = z; scaleY = z }) {
                Mark(36.dp, if (headBlue) null else ({ scope.launch { toCover() } }))
            }
            Spacer(Modifier.weight(1f))
            IconBtn(if (hide) Ico.EyeOff else Ico.Eye, if (hide) "Mostrar montos" else "Ocultar montos", tint = c) { a.settings { it.copy(hideAmounts = !it.hideAmounts) } }
            IconBtn(Ico.Sparkles, "Pregúntale a Plata", tint = c) { onOverlay(Overlay.Ask()) }
            IconBtn(Ico.User, "Ajustes", tint = c) { onOverlay(Overlay.Settings) }
        }
    }
}

/** El impulso normal de la lista, menos sobre la portada: ahí nunca se queda a medias. Va dentro del mismo gesto, así que no pelea con el dedo. */
private class CoverSettle(private val list: LazyListState, private val normal: FlingBehavior, private val half: Float, private val end: Float) : FlingBehavior {
    private fun at() = if (list.firstVisibleItemIndex > 0) Float.MAX_VALUE else list.firstVisibleItemScrollOffset.toFloat()

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val v = if (at() < end - 1f) initialVelocity else with(normal) { performFling(initialVelocity) }
        val o = at()
        if (o < 1f || o >= end - 1f) return v
        val on = if (abs(v) > 600f) v > 0 else o >= half
        val far = if (on) end - o else -o
        // Con poco camino por delante, un impulso fuerte se pasaría y rebotaría.
        val v0 = v.coerceIn(-16f * abs(far), 16f * abs(far))
        var last = 0f
        AnimationState(0f, initialVelocity = v0).animateTo(far, spring(stiffness = 260f)) {
            val d = value - last; last = value
            if (abs(d - scrollBy(d)) > 0.5f) cancelAnimation()
        }
        return 0f
    }
}

/** El ícono de Plata en pequeño: el signo sobre su luz. */
@Composable
fun Mark(size: androidx.compose.ui.unit.Dp, onClick: (() -> Unit)? = null) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).light(moving = false).then(if (P.luz != 0) Modifier.border(1.dp, Color(0x59FFFFFF), RoundedCornerShape(size * 0.3f)) else Modifier).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Volver a la portada", onClick = onClick).semantics { contentDescription = "Volver a la portada" } else Modifier), contentAlignment = Alignment.Center) {
        Sign(size * 0.66f, Color.White)
    }
}

@Composable
private fun Notify(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, action: String? = null, onClick: () -> Unit) {
    val p = P
    Panel(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), onClick = onClick) {
        val p = P
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(icon, p.brand, p.brandSoft, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = T.bodyM)
                Text(body, style = T.small, color = p.muted, maxLines = 3)
            }
            if (action != null) { Spacer(Modifier.width(8.dp)); Text(action, style = T.smallM, color = p.brand) }
        }
    }
}

@Composable
fun PendingCard(t: Tx, s: Snapshot, a: Actions, modifier: Modifier = Modifier, onEdit: () -> Unit) {
    val p = P
    Panel(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        val p = P
        Column {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Editar", onClick = onEdit), verticalAlignment = Alignment.CenterVertically) {
                CatDot(s.cat(t.category), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = T.bodyM, maxLines = 1)
                    Text(listOf(t.category, t.account.ifBlank { t.source.label }, t.method, Dates.time(t.ts)).filter { it.isNotBlank() }.joinToString(" · "), style = T.small, color = p.muted, maxLines = 2)
                    if (t.note.isNotBlank()) Text(t.note, style = T.small, color = if (t.method == "USD") p.warn else p.muted, maxLines = 2)
                }
                Spacer(Modifier.width(8.dp))
                MoneyText(t.signed, T.big, if (t.kind == Kind.INCOME) p.good else p.ink, sign = true)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Descartar", Modifier.weight(1f), primary = false) { deleteWithUndo(a, t) }
                PillButton(if (t.kind == Kind.INCOME) "Agregar ingreso" else "Agregar gasto", Modifier.weight(1.4f)) { a.confirm(t) }
            }
        }
    }
}

@Composable
fun EmptyHint(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Aún no hay movimientos", style = T.sheet)
        Spacer(Modifier.height(4.dp))
        Text("Paga con tu banco y aparecerán solos, o escríbelos aquí.", style = T.small, color = P.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        PillButton("Agregar el primero", primary = false, onClick = onAdd)
    }
}
