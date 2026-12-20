package com.saerling.plata.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Emergency
import com.saerling.plata.data.Outlook
import com.saerling.plata.data.Pace
import com.saerling.plata.data.Source
import com.saerling.plata.data.Survival
import com.saerling.plata.data.Tx
import com.saerling.plata.data.UpKind
import com.saerling.plata.data.Upcoming
import com.saerling.plata.data.Verdict
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val wd = listOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")
private val wdLetter = listOf("D", "L", "M", "X", "J", "V", "S")
private fun weekday(ts: Long) = Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_WEEK) - 1
private fun dayOfMonth(ts: Long) = Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_MONTH)

/** "PLATA · VIE 18 DIC" */
fun dateLabel(now: Long = System.currentTimeMillis()) = "PLATA · ${wd[weekday(now)]} ${Dates.short(now)}".uppercase()

/** "mar 29" */
private fun dayShort(ts: Long) = "${wd[weekday(ts)]} ${dayOfMonth(ts)}"

private fun ago(ts: Long, now: Long = System.currentTimeMillis()): String {
    val m = max(0, (now - ts) / 60_000)
    return when {
        m < 1 -> "recién"
        m < 60 -> "hace $m min"
        m < 24 * 60 -> "hace ${m / 60} h"
        else -> "hace ${m / (24 * 60)} ${if (m / (24 * 60) == 1L) "día" else "días"}"
    }
}

/** De qué tan reciente es el dato: el último pago que Plata leyó solo. */
@Composable
fun Fresh(txs: List<Tx>, modifier: Modifier = Modifier) {
    val p = P
    val last = remember(txs) { txs.filter { it.source == Source.NOTIF }.maxByOrNull { it.ts } }
    val text = if (last == null) "Esperando el primer pago" else "Último aviso de ${last.account.ifBlank { "tu banco" }}, ${ago(last.ts)}"
    Row(modifier.border(1.dp, p.line, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (last == null) p.faint else p.accent))
        Spacer(Modifier.width(6.dp))
        Text(text, style = T.small.copy(fontSize = 12.sp), color = p.muted, maxLines = 1)
    }
}

/** Lo primero que ves: cuánto puedes gastar hoy, grande, y para cuántos días alcanza lo que queda. */
@Composable
fun TodayHero(v: Survival, cycleEnd: Long) {
    val p = P
    val hide = LocalHide.current
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
        Text(buildAnnotatedString { append("Hoy puedes "); withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append("gastar") } }, style = T.serif, color = p.ink)
        CountingMoney(v.today, T.giant, if (v.known && v.verdict == Verdict.SHORT) p.expense else p.ink)
        if (v.known) {
            // Para qué es esa plata, en una frase: sin esto no se sabe si es para comer, para pasajes o para gustos.
            Text(forWhat(v, hide), style = T.small.copy(fontSize = 14.sp), color = p.ink)
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(2.dp))
        val left = v.money - v.spentToday
        Text(
            if (!v.known) buildAnnotatedString { append("Registra tu ingreso del mes o fija un presupuesto en Plan, y te digo cuánto puedes gastar cada día.") }
            else buildAnnotatedString {
                append("Te quedan ${money(max(0, left), hide)} para ")
                withStyle(SpanStyle(color = p.ink, fontWeight = FontWeight.Medium)) { append("${v.daysLeft} ${if (v.daysLeft == 1) "día" else "días"}") }
                append(if (v.payday > 0) ". Te pagan el ${dayShort(v.payday)}." else ". Tu ciclo cierra el ${dayShort(cycleEnd)}.")
            },
            style = T.small.copy(fontSize = 14.sp), color = p.muted,
        )
    }
}

/** «Es para comida $X y pasajes $Y. Hoy no hay para gustos.» */
fun forWhat(v: Survival, hide: Boolean): String {
    if (v.today <= 0) return if (v.spentToday > 0) "Ya usaste lo de hoy. Mañana se vuelve a repartir." else "Hoy no queda nada libre: lo que hay es para los pagos fijos."
    val parts = listOfNotNull(
        "comida ${money(v.splitFood, hide)}".takeIf { v.splitFood > 0 },
        "pasajes ${money(v.splitBus, hide)}".takeIf { v.splitBus > 0 },
        "gustos ${money(v.splitFree, hide)}".takeIf { v.splitFree > 0 },
    )
    val list = if (parts.size <= 1) parts.joinToString("") else parts.dropLast(1).joinToString(", ") + " y " + parts.last()
    val head = "Es para $list."
    return when {
        v.verdict == Verdict.SHORT && v.splitFood < v.foodDay ->
            "$head Comer completo hoy cuesta ${money(v.foodDay, hide)}; no alcanza para ${if (v.transportDay > 0) "pasajes ni gustos" else "gustos"}."
        v.splitFree <= 0 -> "$head Hoy no hay para gustos."
        else -> head
    }
}

/** Medidor de ritmo: lo gastado en el día a día frente a lo que tocaba hasta hoy (la marca). */
@Composable
fun PaceCard(pace: Pace) {
    val p = P
    val hide = LocalHide.current
    val tone = when (pace.level) { 0 -> p.accent; 1 -> p.warn; else -> p.expense }
    val title = when (pace.level) { 0 -> "Vas bien"; 1 -> "Vas justo"; else -> "Vas rápido" }
    val line = if (pace.delta >= 0) "Gastaste ${money(pace.delta, hide)} menos de lo que tocaba hasta hoy."
    else "Vas ${money(-pace.delta, hide)} por encima de lo que tocaba hasta hoy."
    Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gauge(pace.spentFrac, pace.elapsed, tone, Modifier.size(150.dp, 86.dp).semantics { contentDescription = "$title. $line" })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("RITMO DEL MES", style = T.mono, color = p.label)
                Spacer(Modifier.height(4.dp))
                Text(title, style = T.serif.copy(fontSize = 26.sp, fontStyle = FontStyle.Italic, lineHeight = 28.sp), color = p.ink)
                Spacer(Modifier.height(4.dp))
                Text(line, style = T.small, color = p.muted)
            }
        }
    }
}

@Composable
private fun Gauge(value: Float, mark: Float, tone: Color, modifier: Modifier) {
    val p = P
    val a by animateFloatAsState(value.coerceIn(0f, 1f), tween(900, easing = Smooth), label = "gauge")
    Canvas(modifier) {
        val n = 41
        val cx = size.width / 2; val cy = size.height - 6.dp.toPx()
        val r1 = min(size.width / 2, size.height) - 8.dp.toPx(); val r2 = r1 - 13.dp.toPx()
        for (i in 0 until n) {
            val t = i / (n - 1f); val ang = PI * (1 - t)
            val c = cos(ang).toFloat(); val s = sin(ang).toFloat()
            drawLine(if (t <= a) tone else p.surface2, Offset(cx + r1 * c, cy - r1 * s), Offset(cx + r2 * c, cy - r2 * s),
                strokeWidth = (if (i % 5 == 0) 2.4f else 1.6f).dp.toPx(), cap = StrokeCap.Round)
        }
        // Marca: lo que tocaba haber gastado a esta altura.
        val ma = PI * (1 - mark.coerceIn(0f, 1f)); val mc = cos(ma).toFloat(); val ms = sin(ma).toFloat()
        drawLine(p.label, Offset(cx + (r1 + 5.dp.toPx()) * mc, cy - (r1 + 5.dp.toPx()) * ms), Offset(cx + (r2 - 3.dp.toPx()) * mc, cy - (r2 - 3.dp.toPx()) * ms),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        val na = PI * (1 - a); val nl = r2 - 7.dp.toPx()
        drawLine(p.ink, Offset(cx, cy), Offset(cx + nl * cos(na).toFloat(), cy - nl * sin(na).toFloat()), strokeWidth = 2.2f.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(p.ink, 4.5f.dp.toPx(), Offset(cx, cy))
    }
}

/** Cómo se reparte lo de hoy: comida y pasajes primero, lo libre aparte. */
@Composable
fun SplitToday(v: Survival, realFood: Long?, onSimulate: () -> Unit, onAsk: () -> Unit) {
    val p = P
    val hide = LocalHide.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        if (v.known) {
            val parts = listOf(v.splitFood to p.food, v.splitBus to p.bus, v.splitFree to p.accent).filter { it.first > 0 }
            if (parts.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    parts.forEach { (amt, c) -> Box(Modifier.weight(amt.toFloat()).fillMaxSize().background(c)) }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Legend("Comida", money(v.splitFood, hide) + if (v.verdict == Verdict.SHORT && v.splitFood < v.foodDay) " de ${money(v.foodDay, hide)}" else "")
                Legend("Pasajes", money(v.splitBus, hide)); Legend("Gustos", money(v.splitFree, hide))
            }
            if (realFood != null && realFood > v.foodDay * 12 / 10) {
                Spacer(Modifier.height(8.dp))
                Text("En el último mes gastaste ${money(realFood, hide)} al día en comida, más que el plan.", style = T.small, color = p.warn)
            }
            val warn = when (v.verdict) {
                Verdict.OK -> "Lo necesario está cubierto ${Asistente.until(v)}, con ${money(v.buffer, hide)} para imprevistos."
                Verdict.TIGHT -> "Vas justo: alcanza para comida, pasajes y pagos fijos, pero no para gustos hasta que entre plata."
                Verdict.SHORT -> "No alcanza para lo básico: faltan ${money(v.shortfall, hide)}. Prioriza pagos fijos y mercado; cocina para varios días."
            }
            Spacer(Modifier.height(8.dp))
            Text(warn, style = T.small, color = when (v.verdict) { Verdict.OK -> p.muted; Verdict.TIGHT -> p.warn; Verdict.SHORT -> p.expense })
            val told = remember(v.adjusts) { v.adjusts.filter { it.kind != com.saerling.plata.data.AdjKind.PAYDAY }.map { com.saerling.plata.data.Market.describe(it) } }
            if (told.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Contando: " + told.take(2).joinToString("; ") { it.replaceFirstChar { c -> c.lowercase() } } + if (told.size > 2) " y ${told.size - 2} más." else ".",
                    style = T.small, color = p.muted, maxLines = 2)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("¿Y si gasto…?", Modifier.weight(1f), primary = false, onClick = onSimulate)
            PillButton("Cómo rendirla", Modifier.weight(1f), primary = false, onClick = onAsk)
        }
    }
}

@Composable
private fun Legend(label: String, value: String) {
    val p = P
    Text(buildAnnotatedString { withStyle(SpanStyle(color = p.muted)) { append("$label ") }; append(value) }, style = T.small.copy(fontFeatureSettings = "tnum"), color = p.ink, maxLines = 1)
}

/** Línea del saldo: lo que pasó en el ciclo (línea llena) y lo que se espera hasta el pago (punteado). */
@Composable
fun OutlookCard(o: Outlook, payday: Boolean) {
    val p = P
    val hide = LocalHide.current
    val pts = remember(o) { o.past + o.future }
    val end = o.endBalance
    Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (payday) "TU SALDO HASTA EL PAGO" else "TU SALDO HASTA EL CORTE", style = T.mono, color = p.label, modifier = Modifier.weight(1f))
                if (o.future.isNotEmpty()) Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = p.muted)) { append(if (end >= 0) "llegas con " else "te faltarían ") }
                        withStyle(SpanStyle(color = if (end >= 0) p.ink else p.expense, fontWeight = FontWeight.Medium)) { append(money(kotlin.math.abs(end), hide)) }
                    },
                    style = T.small,
                )
            }
            Spacer(Modifier.height(10.dp))
            val desc = if (o.future.isNotEmpty()) "Saldo proyectado al ${dayShort(o.end)}: ${money(end, hide)}" else "Saldo del ciclo"
            Canvas(Modifier.fillMaxWidth().height(74.dp).semantics { contentDescription = desc }) {
                if (pts.size < 2) return@Canvas
                val t0 = pts.first().ts; val t1 = pts.last().ts
                val hi = max(pts.maxOf { it.balance }, 1L).toFloat()
                val lo = min(pts.minOf { it.balance }, 0L).toFloat()
                val padY = 6.dp.toPx()
                fun x(ts: Long) = 4.dp.toPx() + (size.width - 8.dp.toPx()) * ((ts - t0).toFloat() / max(1L, t1 - t0))
                fun y(b: Long) = padY + (size.height - 2 * padY) * (1f - (b - lo) / max(1f, hi - lo))
                // Línea del cero si se cruza.
                if (lo < 0) drawLine(p.expense.copy(alpha = 0.5f), Offset(0f, y(0)), Offset(size.width, y(0)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
                val past = o.past
                if (past.size >= 2) {
                    val line = Path().apply { past.forEachIndexed { i, pt -> if (i == 0) moveTo(x(pt.ts), y(pt.balance)) else lineTo(x(pt.ts), y(pt.balance)) } }
                    val area = Path().apply { addPath(line); lineTo(x(past.last().ts), size.height); lineTo(x(past.first().ts), size.height); close() }
                    drawPath(area, p.ink.copy(alpha = 0.07f))
                    drawPath(line, p.ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                val now = past.last()
                if (o.future.isNotEmpty()) {
                    val fut = Path().apply { moveTo(x(now.ts), y(now.balance)); o.future.forEach { lineTo(x(it.ts), y(it.balance)) } }
                    drawPath(fut, p.muted, style = Stroke(1.6f.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
                    // Lo que sale con fecha (fijos, apartados) sobre la línea punteada.
                    o.events.filter { (it.kind == UpKind.DUE || it.kind == UpKind.RESERVE) && it.ts < o.end }.forEach { e ->
                        val day = Dates.startOfDay(e.ts)
                        val pt = o.future.firstOrNull { it.ts > day } ?: return@forEach
                        drawCircle(p.food, 3.dp.toPx(), Offset(x(pt.ts), y(pt.balance)))
                    }
                    val last = o.future.last()
                    drawCircle(if (last.balance >= 0) p.accent else p.expense, 3.5f.dp.toPx(), Offset(x(last.ts), y(last.balance)))
                }
                drawCircle(p.surface, 4.dp.toPx(), Offset(x(now.ts), y(now.balance)))
                drawCircle(p.ink, 4.dp.toPx(), Offset(x(now.ts), y(now.balance)), style = Stroke(2.dp.toPx()))
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth()) {
                val axis = T.mono.copy(fontSize = 10.5.sp, letterSpacing = 0.04.sp)
                Text(Dates.short(pts.first().ts).uppercase(), style = axis, color = p.muted, modifier = Modifier.align(Alignment.CenterStart))
                if (o.future.isNotEmpty()) {
                    // "HOY" va debajo del punto de hoy; si queda pegado a un borde se omite para no montarse.
                    val now = o.past.last().ts
                    val frac = (now - pts.first().ts).toFloat() / max(1L, pts.last().ts - pts.first().ts)
                    if (frac in 0.18f..0.78f) Text("HOY", style = axis, color = p.muted, modifier = Modifier.align(androidx.compose.ui.BiasAlignment(frac * 2 - 1, 0f)))
                    Text("${dayOfMonth(o.end)} ${if (payday) "PAGO" else "CORTE"}", style = axis, color = p.muted, modifier = Modifier.align(Alignment.CenterEnd))
                } else Text("HOY", style = axis, color = p.muted, modifier = Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

/** Los próximos 12 días, con lo que viene marcado, y las dos cosas más cercanas dichas en palabras. */
@Composable
fun Soon(events: List<Upcoming>, onOpen: () -> Unit) {
    val p = P
    val hide = LocalHide.current
    val t0 = Dates.startOfDay(System.currentTimeMillis())
    val days = remember(t0) { generateSequence(t0) { Dates.startOfDay(it + Dates.DAY + Dates.DAY / 4) }.take(12).toList() }
    fun color(k: UpKind) = when (k) { UpKind.PAY -> p.accent; UpKind.CUT -> p.muted; else -> p.food }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen).padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text("LO QUE VIENE", style = T.mono, color = p.label)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.forEachIndexed { i, d ->
                val today = i == 0
                val ev = events.firstOrNull { Dates.startOfDay(it.ts) == d }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (today) p.ink else Color.Transparent)
                        .border(1.dp, if (today) p.ink else p.line, RoundedCornerShape(9.dp)).padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(wdLetter[weekday(d)], style = T.mono.copy(fontSize = 10.sp), color = if (today) p.bg.copy(alpha = 0.7f) else p.muted)
                    Text("${dayOfMonth(d)}", style = T.small.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = if (today) p.bg else p.ink)
                    Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(if (ev != null) color(ev.kind) else Color.Transparent))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val next = events.take(2)
        if (next.isEmpty()) Text("Nada fijo por ahora.", style = T.small, color = p.muted)
        next.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(color(e.kind)))
                Spacer(Modifier.width(8.dp))
                Text("${dayShort(e.ts).replaceFirstChar { it.uppercase() }} · ${e.label}", style = T.small, color = p.ink, maxLines = 1, modifier = Modifier.weight(1f))
                val amt = when (e.kind) {
                    UpKind.RESERVE -> "${money(e.amount, hide)} apartados"
                    UpKind.DUE -> money(e.amount, hide)
                    UpKind.PAY -> if (e.amount > 0) "+" + money(e.amount, hide) else ""
                    UpKind.CUT -> ""
                }
                if (amt.isNotEmpty()) Text(amt, style = T.small.copy(fontFeatureSettings = "tnum"), color = p.muted)
            }
        }
    }
}

/** El fondo de emergencia, siempre a un toque. */
@Composable
fun FundRow(e: Emergency, onFund: () -> Unit) {
    val p = P
    val hide = LocalHide.current
    Panel(Modifier.fillMaxWidth(), pad = 14.dp, onClick = onFund) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, null, tint = p.accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("FONDO DE EMERGENCIA", style = T.mono, color = p.label)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(money(e.balance, hide), style = T.num.copy(fontSize = 17.sp), color = p.ink)
                    Text(
                        if (e.balance <= 0) "  Empieza hoy" else "  " + String.format(java.util.Locale("es"), "%.1f", e.months) + " meses cubiertos",
                        style = T.small, color = if (e.balance > 0) p.accent else p.muted,
                    )
                }
                Spacer(Modifier.height(7.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(p.surface2)) {
                    Box(Modifier.fillMaxWidth(e.pct.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(p.accent))
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.muted)
        }
    }
}
