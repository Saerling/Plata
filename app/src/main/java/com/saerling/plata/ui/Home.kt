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
    val week = remember(s.txs) { Stats.daily(s, Dates.startOfDay(System.currentTimeMillis()) - 6 * Dates.DAY, Dates.startOfDay(System.currentTimeMillis()) + Dates.DAY) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)) {
        item(key = "head") {
            Row(Modifier.statusBarsPadding().padding(top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo()
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(greeting(s.settings.name), style = T.bodyM, color = p.ink)
                    Text("Ciclo de ${Dates.monthName(sum.start).lowercase()} · ${sum.daysLeft} días al corte", style = T.small, color = p.muted)
                }
                IconBtn(if (s.settings.hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Ocultar montos") {
                    a.settings { it.copy(hideAmounts = !it.hideAmounts) }
                }
                IconBtn(Icons.Rounded.AutoAwesome, "Pregúntale a Plata") { onOverlay(Overlay.Ask()) }
                Box(Modifier.size(36.dp).clip(CircleShape).background(p.accentSoft).clickable { onOverlay(Overlay.Settings) }, contentAlignment = Alignment.Center) {
                    Text(s.settings.name.take(1).uppercase().ifBlank { "P" }, style = T.bodyM, color = p.accent)
                }
            }
        }
        item(key = "hero") {
            Box(Modifier.appear(0)) { Hero(s, sum, emergency) { onOverlay(Overlay.Fund) } }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.appear(1)) { TodayCard(survival, week, realFood, onSimulate = { onOverlay(Overlay.Simulate) }, onAsk = { onOverlay(Overlay.Ask("¿Cuánto puedo gastar hoy y en qué?")) }) }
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


/** Tarjeta principal: lo disponible del ciclo, su composición y el fondo de emergencia, en una sola pieza oscura. */
@Composable
fun Hero(s: Snapshot, sum: com.saerling.plata.data.Summary, e: com.saerling.plata.data.Emergency, onFund: () -> Unit) {
    val p = P
    val ink = if (p.dark) p.surface else androidx.compose.ui.graphics.Color(0xFF15171A)
    val on = androidx.compose.ui.graphics.Color(0xFFF4F3EF)
    val dim = on.copy(alpha = 0.56f)
    val hide = LocalHide.current
    val glow = androidx.compose.ui.graphics.Brush.radialGradient(
        listOf(p.accent.copy(alpha = 0.34f), androidx.compose.ui.graphics.Color.Transparent),
        center = androidx.compose.ui.geometry.Offset(900f, -80f), radius = 820f,
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(ink).background(glow)
            .border(1.dp, on.copy(alpha = if (p.dark) 0.06f else 0f), RoundedCornerShape(28.dp)),
    ) {
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("Disponible este ciclo", style = T.small, color = dim)
                    Spacer(Modifier.height(6.dp))
                    CountingMoney(sum.available, T.hero, on)
                }
                if (sum.budget > 0) Box(Modifier.padding(top = 2.dp)) { HeroRing(sum.usedPct, on) }
            }
            Spacer(Modifier.height(14.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Ingresos", style = T.small, color = dim)
                    Text(money(sum.income, hide), style = T.num, color = on)
                }
                Column(Modifier.weight(1f)) {
                    Text("Gastos", style = T.small, color = dim)
                    Text(money(sum.expense, hide), style = T.num, color = on)
                }
                Column(Modifier.weight(1f)) {
                    Text("Al fondo", style = T.small, color = dim)
                    Text(money(sum.fundNet, hide), style = T.num, color = on)
                }
            }
            if (sum.byCat.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                // Composición del gasto: una barra segmentada con los colores de cada categoría.
                Row(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    val top = sum.byCat.take(6)
                    val rest = sum.expense - top.sumOf { it.total }
                    top.forEach { c -> Box(Modifier.weight(c.total.toFloat().coerceAtLeast(1f)).fillMaxSize().background(androidx.compose.ui.graphics.Color(c.cat.color))) }
                    if (rest > 0) Box(Modifier.weight(rest.toFloat()).fillMaxSize().background(on.copy(alpha = 0.2f)))
                }
                Spacer(Modifier.height(8.dp))
                Text(sum.byCat.take(3).joinToString("  ·  ") { "${it.cat.emoji} ${it.cat.name}" }, style = T.small, color = dim, maxLines = 1)
            }
        }
        // Fondo de emergencia: dentro del balance, separado por una línea fina.
        Box(Modifier.fillMaxWidth().height(1.dp).background(on.copy(alpha = 0.08f)))
        Row(Modifier.fillMaxWidth().clickable(onClick = onFund).padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(on.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, null, tint = p.accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Fondo de emergencia", style = T.small, color = dim)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(money(e.balance, hide), style = T.num.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)), color = on)
                    Text(
                        if (e.balance <= 0) "  Empieza hoy" else "  " + String.format(java.util.Locale("es"), "%.1f", e.months) + " meses cubiertos",
                        style = T.small, color = if (e.balance > 0) p.accent else dim,
                    )
                }
                Spacer(Modifier.height(7.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(on.copy(alpha = 0.1f))) {
                    Box(Modifier.fillMaxWidth(e.pct.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(p.accent))
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = dim)
        }
    }
}

@Composable
private fun HeroRing(pct: Float, on: androidx.compose.ui.graphics.Color) {
    val p = P
    val a by androidx.compose.animation.core.animateFloatAsState(pct.coerceIn(0f, 1f), androidx.compose.animation.core.tween(900, easing = Smooth), label = "hring")
    val color = when { pct >= 1f -> p.expense; pct >= 0.8f -> p.warn; else -> p.accent }
    Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(62.dp)) {
            val sw = 6.dp.toPx()
            val r = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
            val o = androidx.compose.ui.geometry.Offset(sw / 2, sw / 2)
            drawArc(on.copy(alpha = 0.12f), -90f, 360f, false, o, r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
            drawArc(color, -90f, 360f * a, false, o, r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(pct * 100).toInt()}%", style = T.label, color = on)
            Text("usado", style = T.label.copy(fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp)), color = on.copy(alpha = 0.5f))
        }
    }
}


/** "Hoy puedes gastar": lo necesario primero (comida y pasajes) y lo libre aparte, dicho en una frase clara. */
@Composable
fun TodayCard(v: com.saerling.plata.data.Survival, week: LongArray, realFood: Long?, onSimulate: () -> Unit, onAsk: () -> Unit) {
    val p = P
    val hide = LocalHide.current
    val tone = if (!v.known) p.faint else when (v.verdict) { com.saerling.plata.data.Verdict.OK -> p.accent; com.saerling.plata.data.Verdict.TIGHT -> p.warn; com.saerling.plata.data.Verdict.SHORT -> p.expense }
    Panel(Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(tone))
                Spacer(Modifier.width(8.dp))
                Text("Hoy puedes gastar", style = T.small, color = p.muted, modifier = Modifier.weight(1f))
                Text(if (v.payday > 0) "${v.daysLeft} días al pago" else "${v.daysLeft} días al corte", style = T.small, color = p.faint)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                CountingMoney(v.today, T.big.copy(fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp)), p.ink, Modifier.weight(1f))
                Bars(week.map { it.toFloat() }, p.faint, Modifier.size(84.dp, 30.dp), highlight = week.size - 1)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Part("🍲", "Comida", money(v.foodDay, hide), Modifier.weight(1f))
                Part("🚌", "Pasajes", money(v.transportDay, hide), Modifier.weight(1f))
                Part("✨", "Libre", money(v.freeDay, hide), Modifier.weight(1f))
            }
            if (realFood != null) {
                Spacer(Modifier.height(6.dp))
                Text("En el último mes gastaste ${money(realFood, hide)} al día en comida" + if (realFood > v.foodDay * 12 / 10) ", más que el plan." else ".", style = T.small, color = if (realFood > v.foodDay * 12 / 10) p.warn else p.faint)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (!v.known) "Registra tu ingreso del mes o fija un presupuesto en Plan, y te digo cuánto puedes gastar en comida, pasajes y gustos."
                else when (v.verdict) {
                    com.saerling.plata.data.Verdict.OK -> "Lo necesario está cubierto ${com.saerling.plata.data.Asistente.until(v)}: ${money(v.fixed, hide)} ${if (v.reserved > 0) "de pagos fijos y lo que vas a gastar" else "de pagos fijos"}, comida, pasajes y ${money(v.buffer, hide)} para imprevistos."
                    com.saerling.plata.data.Verdict.TIGHT -> "Vas justo: alcanza para comida, pasajes y pagos fijos, pero no para gustos hasta que entre plata."
                    com.saerling.plata.data.Verdict.SHORT -> "No alcanza para lo básico: faltan ${money(v.shortfall, hide)}. Prioriza pagos fijos y mercado; cocina para varios días."
                },
                style = T.small, color = if (!v.known || v.verdict == com.saerling.plata.data.Verdict.OK) p.muted else tone,
            )
            val told = remember(v.adjusts) { v.adjusts.filter { it.kind != com.saerling.plata.data.AdjKind.PAYDAY }.map { com.saerling.plata.data.Market.describe(it) } }
            if (told.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Contando: " + told.take(2).joinToString("; ") { it.replaceFirstChar { c -> c.lowercase() } } + if (told.size > 2) " y ${told.size - 2} más." else ".",
                    style = T.small, color = p.faint, maxLines = 2)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("¿Y si gasto…?", Modifier.weight(1f), primary = false, onClick = onSimulate)
                PillButton("Cómo rendirla", Modifier.weight(1f), primary = false, onClick = onAsk)
            }
        }
    }
}

@Composable
private fun Part(emoji: String, label: String, value: String, modifier: Modifier) {
    val p = P
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.surface2).padding(horizontal = 10.dp, vertical = 9.dp)) {
        Text("$emoji $label", style = T.label, color = p.muted, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, style = T.num, color = p.ink, maxLines = 1)
    }
}
