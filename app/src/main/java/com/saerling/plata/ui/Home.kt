package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Stats
import com.saerling.plata.data.Tx

@Composable
fun Home(s: Snapshot, a: Actions, onOverlay: (Overlay?) -> Unit, update: com.saerling.plata.sys.Release? = null, onTab: (Tab) -> Unit) {
    val p = P
    val sum = remember(s.txs, s.settings, s.recurring, s.cats) { Stats.summary(s) }
    val recent = remember(s.txs) { s.txs.filter { !it.pending }.take(40).groupBy { Dates.startOfDay(it.ts) }.toList() }
    val pending = s.pending
    val access = a.notificationAccess()
    val emergency = remember(s.fund, s.txs, s.settings) { Stats.emergency(s) }
    val survival = remember(s) { Stats.survival(s) }
    val realFood = remember(s) { Stats.realFoodDay(s) }
    val ahead = remember(s, survival) { Stats.ahead(s, survival) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)) {
        item(key = "head") {
            Row(Modifier.statusBarsPadding().padding(top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(dateLabel(), style = T.mono, color = p.label, modifier = Modifier.weight(1f).padding(start = 4.dp))
                IconBtn(if (s.settings.hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Ocultar montos") {
                    a.settings { it.copy(hideAmounts = !it.hideAmounts) }
                }
                IconBtn(Icons.Rounded.AutoAwesome, "Pregúntale a Plata") { onOverlay(Overlay.Ask()) }
                Box(Modifier.size(36.dp).clip(CircleShape).background(p.surface2).clickable { onOverlay(Overlay.Settings) }, contentAlignment = Alignment.Center) {
                    Text(s.settings.name.take(1).uppercase().ifBlank { "P" }, style = T.bodyM, color = p.ink)
                }
            }
            if (access) Fresh(s.txs, Modifier.padding(start = 4.dp, bottom = 4.dp))
        }
        item(key = "hero") {
            Box(Modifier.appear(0)) { TodayHero(survival, sum.end) }
        }
        if (ahead.pace != null) item(key = "pace") {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.appear(1)) { PaceCard(ahead.pace) }
        }
        item(key = "split") {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.appear(2)) {
                SplitToday(survival, realFood, onSimulate = { onOverlay(Overlay.Simulate) }, onAsk = { onOverlay(Overlay.Ask("¿Cuánto puedo gastar hoy y en qué?")) })
            }
        }
        if (survival.known && ahead.outlook.past.size + ahead.outlook.future.size > 2) item(key = "line") {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.appear(3)) { OutlookCard(ahead.outlook, survival.payday > 0) }
        }
        if (survival.known) item(key = "soon") {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.appear(4)) { Soon(ahead.outlook.events) { onTab(Tab.PLAN) } }
        }
        item(key = "fund") {
            Spacer(Modifier.height(14.dp))
            FundRow(emergency) { onOverlay(Overlay.Fund) }
        }
        if (update != null) item(key = "upd") {
            Spacer(Modifier.height(10.dp))
            Panel(Modifier.fillMaxWidth().appear(2), pad = 14.dp, onClick = { a.installUpdate() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SystemUpdate, null, tint = p.accent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Plata ${update.name} disponible", style = T.bodyM, color = p.ink)
                        Text(update.notes.ifBlank { "Toca para descargarla e instalarla" }, style = T.small, color = p.muted, maxLines = 2)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Actualizar", style = T.small, color = p.accent)
                }
            }
        }
        if (!access) item(key = "access") {
            Spacer(Modifier.height(10.dp))
            Panel(Modifier.fillMaxWidth(), onClick = { a.openNotificationAccess() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.NotificationsActive, null, tint = p.accent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Activa la detección automática", style = T.bodyM, color = p.ink)
                        Text("Plata lee el aviso del banco cuando pagas y anota el gasto. Todo se queda en tu teléfono.", style = T.small, color = p.muted)
                    }
                }
            }
        }
        if (pending.isNotEmpty()) {
            item(key = "pend-h") { SectionTitle("Por confirmar · ${pending.size}", if (pending.size > 1) "Agregar todos" else null) { a.confirmAll() } }
            items(pending.take(5), key = { "p" + it.id }) { t -> PendingCard(t, s, a, Modifier.animateItem()) { onOverlay(Overlay.Edit(t)) } }
        }
        item(key = "mov-h") { SectionTitle("Movimientos", "Ver todo") { onTab(Tab.SEARCH) } }
        if (recent.isEmpty()) item(key = "empty") { EmptyHint { onOverlay(Overlay.Add()) } }
        recent.forEach { (day, list) ->
            item(key = "d$day") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp, bottom = 2.dp)) {
                    Text(Dates.dayLabel(day).uppercase(), style = T.label.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em)), color = p.faint, modifier = Modifier.weight(1f))
                    val net = list.sumOf { it.signed }
                    Text(money(net, LocalHide.current, true), style = T.label, color = p.faint)
                }
            }
            items(list, key = { it.id }) { t -> Box(Modifier.animateItem()) { TxRow(t, s.cat(t.category)) { onOverlay(Overlay.Edit(t)) } } }
        }
    }
}

private fun greeting(name: String): String {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val g = when (h) { in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" }
    return if (name.isBlank()) g else "$g, $name"
}

@Composable
fun Logo(size: androidx.compose.ui.unit.Dp = 36.dp) {
    val p = P
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(p.ink), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(size * 0.55f)) {
            val w = this.size.width; val h = this.size.height
            val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f, h * 0.8f); lineTo(w * 0.38f, h * 0.42f); lineTo(w * 0.6f, h * 0.62f); lineTo(w, h * 0.15f) }
            drawPath(path, p.accent, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.14f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

@Composable
fun SafeCard(safe: Long, left: Long, days: Int, budget: Long, pct: Float, week: LongArray, onClick: () -> Unit) {
    val p = P
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (left < 0) p.expense else p.accent))
                Spacer(Modifier.width(8.dp))
                Text("Seguro para gastar hoy", style = T.small, color = p.muted, modifier = Modifier.weight(1f))
                if (budget > 0) Text("${(pct * 100).toInt()} % usado", style = T.small, color = p.faint)
            }
            Spacer(Modifier.height(8.dp))
            if (budget > 0) {
                Row(verticalAlignment = Alignment.Bottom) {
                    CountingMoney(safe, T.big, p.ink, Modifier.weight(1f))
                    // Últimos 7 días: hoy resaltado.
                    Bars(week.map { it.toFloat() }, p.faint, Modifier.size(84.dp, 30.dp), highlight = week.size - 1)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (left >= 0) "Te quedan ${money(left, LocalHide.current)} para $days días, contando lo programado."
                    else "Vas ${money(-left, LocalHide.current)} por encima del presupuesto.",
                    style = T.small, color = p.muted,
                )
                Spacer(Modifier.height(12.dp))
                Bar(pct, when { pct >= 1f -> p.expense; pct >= 0.8f -> p.warn; else -> p.accent })
            } else {
                Text("Define tu presupuesto o registra un ingreso y te digo cuánto puedes gastar cada día.", style = T.body, color = p.ink)
            }
        }
    }
}

@Composable
fun PendingCard(t: Tx, s: Snapshot, a: Actions, modifier: Modifier = Modifier, onEdit: () -> Unit) {
    val p = P
    Panel(modifier.fillMaxWidth().padding(bottom = 8.dp), pad = 14.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(CircleShape).background(p.accentSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text("Movimiento detectado", style = T.label, color = p.accent)
                }
                Spacer(Modifier.weight(1f))
                Text(t.account.ifBlank { t.source.label } + " · " + Dates.time(t.ts), style = T.small, color = p.faint)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onEdit)) {
                CatDot(s.cat(t.category), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = T.bodyM, color = p.ink, maxLines = 1)
                    Text(t.category + if (t.method.isNotBlank()) " · " + t.method else "", style = T.small, color = p.muted)
                }
                MoneyText(t.signed, T.big.copy(fontWeight = FontWeight.SemiBold), if (t.kind == Kind.INCOME) p.accent else p.ink, sign = true)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Descartar", Modifier.weight(1f), primary = false) { a.delete(t) }
                PillButton(if (t.kind == Kind.INCOME) "Agregar ingreso" else "Agregar gasto", Modifier.weight(1.4f)) { a.confirm(t) }
            }
        }
    }
}

@Composable
fun EmptyHint(onAdd: () -> Unit) {
    val p = P
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Aún no hay movimientos", style = T.bodyM, color = p.ink)
        Spacer(Modifier.height(4.dp))
        Text("Paga con tu banco y aparecerán solos, o escríbelos aquí.", style = T.small, color = p.muted)
        Spacer(Modifier.height(14.dp))
        Box(Modifier.clip(CircleShape).border(1.dp, p.line, CircleShape).clickable(onClick = onAdd).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text("Agregar el primero", style = T.small, color = p.ink)
        }
    }
}
