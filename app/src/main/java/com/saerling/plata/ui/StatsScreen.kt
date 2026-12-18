package com.saerling.plata.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Stats

@Composable
fun StatsScreen(s: Snapshot) {
    val p = P
    var range by remember { mutableIntStateOf(0) }
    val now = System.currentTimeMillis()
    val cur = Dates.cycleStart(now, s.settings.cycleDay)
    val (start, end) = when (range) {
        0 -> cur to Dates.addMonths(cur, 1)
        1 -> Dates.addMonths(cur, -1) to cur
        2 -> Dates.addMonths(cur, -2) to Dates.addMonths(cur, 1)
        else -> Dates.addMonths(cur, -11) to Dates.addMonths(cur, 1)
    }
    val txs = remember(s.txs, start, end) { Stats.inRange(s.txs, start, end) }
    val exp = remember(txs) { txs.filter { it.kind == Kind.EXPENSE } }
    val total = exp.sumOf { it.amount }
    val income = txs.filter { it.kind == Kind.INCOME }.sumOf { it.amount }
    val byCat = remember(exp) { exp.groupBy { it.category }.map { s.cat(it.key) to it.value.sumOf { t -> t.amount } }.sortedByDescending { it.second } }
    val daily = remember(s.txs, start, end, range) { if (range <= 1) Stats.daily(s, start, end) else null }
    val months = remember(s.txs) { Stats.months(s, 6) }
    val merchants = remember(exp) { Stats.topMerchants(exp) }
    val accounts = remember(exp) { exp.groupBy { it.account.ifBlank { "Manual / efectivo" } }.map { it.key to it.value.sumOf { t -> t.amount } }.sortedByDescending { it.second } }
    val ants = exp.filter { it.category == "Gasto hormiga" || it.amount <= s.settings.antLimit }
    val days = ((minOf(end, now) - start) / Dates.DAY).coerceAtLeast(1)

    val hide = LocalHide.current
    // Comparación con el periodo anterior del mismo largo, día por día (solo para un ciclo).
    val prevDaily = remember(s.txs, start, end, range) { if (range <= 1) Stats.daily(s, Dates.addMonths(start, -1), start) else null }
    val todayIdx = if (range == 0) ((now - start) / Dates.DAY).toInt() else (daily?.size ?: 1) - 1
    val prevSame = prevDaily?.let { pd -> pd.take(todayIdx + 1).sum() }
    val budgets = remember(s.cats) { s.cats.associate { it.name to it.budget } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)) {
        item { Box(Modifier.statusBarsPadding()) { ScreenHeader("Estadísticas", "${Dates.short(start)} – ${Dates.short(end - 1)}") } }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Este ciclo", "Ciclo anterior", "3 meses", "12 meses").forEachIndexed { i, l -> Chip(l, i == range, { range = i }) }
            }
        }
        // Resumen grande, sin tarjeta: lo gastado y cómo va frente al ciclo anterior.
        item {
            Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
                Text("GASTASTE", style = T.mono, color = p.label)
                CountingMoney(total, T.giant.copy(fontSize = androidx.compose.ui.unit.TextUnit(if (total < 10_000_000) 46f else 38f, androidx.compose.ui.unit.TextUnitType.Sp)), p.ink)
                if (prevSame != null && prevSame > 0) {
                    val diff = prevSame - total
                    val ref = if (range == 0) "que el ciclo anterior a esta altura." else "que el ciclo antes de ese."
                    Text(
                        if (diff >= 0) "${money(diff, hide)} menos $ref"
                        else "${money(-diff, hide)} más $ref",
                        style = T.small.copy(fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp)),
                        color = if (diff >= 0) p.accent else p.expense,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    MiniStat("ENTRÓ", money(income, hide), Modifier.weight(1f))
                    MiniStat("POR DÍA", money(total / days, hide), Modifier.weight(1f))
                    MiniStat("AHORRO", if (income > 0) "${((income - total) * 100 / income).coerceIn(-999, 100)} %" else "—", Modifier.weight(1f),
                        if (income > 0 && income < total) p.expense else p.ink)
                }
            }
        }
        if (daily != null && daily.any { it > 0 }) item {
            Spacer(Modifier.height(16.dp))
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("GASTO ACUMULADO", style = T.mono, color = p.label, modifier = Modifier.weight(1f))
                        Legend(p.ink, "Este"); if (prevDaily?.any { it > 0 } == true) { Spacer(Modifier.width(10.dp)); Legend(p.muted, "Anterior", dashed = true) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Cumulative(daily, prevDaily, todayIdx, Modifier.fillMaxWidth().height(110.dp))
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        val axis = T.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(10.5f, androidx.compose.ui.unit.TextUnitType.Sp))
                        Text(Dates.short(start).uppercase(), style = axis, color = p.muted, modifier = Modifier.weight(1f))
                        Text(Dates.short(end - 1).uppercase(), style = axis, color = p.muted)
                    }
                }
            }
        }
        if (byCat.isNotEmpty()) item {
            SectionTitle("Por categoría")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column {
                    // Composición de todo el gasto en una sola barra.
                    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        byCat.take(8).forEach { (c, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(1f)).fillMaxSize().background(Color(c.color))) }
                        val rest = total - byCat.take(8).sumOf { it.second }
                        if (rest > 0) Box(Modifier.weight(rest.toFloat()).fillMaxSize().background(p.surface2))
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        byCat.take(8).forEach { (c, v) ->
                            val cap = if (range <= 1) budgets[c.name] ?: 0 else 0
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(c.color)))
                                    Spacer(Modifier.width(8.dp))
                                    Text(c.name, style = T.bodyM, color = p.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Text(if (total > 0) "${v * 100 / total} %" else "", style = T.mono, color = p.muted)
                                    Spacer(Modifier.width(10.dp))
                                    Text(money(v, hide), style = T.num, color = p.ink)
                                }
                                Spacer(Modifier.height(6.dp))
                                // Con tope: la barra mide contra el tope y la marca es el tope. Sin tope: contra la categoría más grande.
                                val frac = if (cap > 0) v.toFloat() / cap else v.toFloat() / byCat.first().second.coerceAtLeast(1)
                                CapBar(frac, if (cap > 0 && v > cap) p.expense else Color(c.color), cap > 0)
                                if (cap > 0) Text(if (v <= cap) "Quedan ${money(cap - v, hide)} de ${money(cap, hide)}" else "${money(v - cap, hide)} por encima del tope de ${money(cap, hide)}",
                                    style = T.small, color = if (v > cap) p.expense else p.muted, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }
        if (daily != null && daily.any { it > 0 }) item {
            SectionTitle("Día a día")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) { DayGrid(daily, start, if (range == 0) todayIdx else -1) }
        }
        item {
            SectionTitle("Últimos 6 ciclos")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column {
                    Pairs(months.map { it.second.toFloat() to it.third.toFloat() }, Modifier.fillMaxWidth().height(120.dp))
                    Spacer(Modifier.height(8.dp))
                    Row { months.forEach { Text(Dates.monthName(it.first).take(3).uppercase(), style = T.mono, color = p.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) { Legend(p.accent, "Ingresos"); Spacer(Modifier.width(14.dp)); Legend(p.expense, "Gastos") }
                }
            }
        }
        if (ants.isNotEmpty()) item {
            SectionTitle("Gasto hormiga")
            Panel(Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        MoneyText(ants.sumOf { it.amount }, T.big)
                        Text("  en ${ants.size} compras pequeñas", style = T.small, color = p.muted)
                    }
                    Spacer(Modifier.height(8.dp))
                    CapBar(if (total > 0) ants.sumOf { it.amount }.toFloat() / total else 0f, p.warn, false)
                    Spacer(Modifier.height(8.dp))
                    Text("Son el ${if (total > 0) ants.sumOf { it.amount } * 100 / total else 0} % de tus gastos. Al año serían unos ${if (hide) "$ ••••" else Money.short(ants.sumOf { it.amount } * 365 / days)} si sigues a este ritmo.", style = T.small, color = p.muted)
                }
            }
        }
        if (merchants.isNotEmpty()) item {
            SectionTitle("Dónde más gastas")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val top = merchants.first().second.coerceAtLeast(1)
                    merchants.forEachIndexed { i, (m, v) ->
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("0${i + 1}", style = T.mono, color = p.label, modifier = Modifier.width(28.dp))
                                Text(m, style = T.body, color = p.ink, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(money(v, hide), style = T.num, color = p.ink)
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.padding(start = 28.dp)) { CapBar(v.toFloat() / top, p.ink.copy(alpha = 0.55f), false, 4.dp) }
                        }
                    }
                }
            }
        }
        if (accounts.size > 1) item {
            SectionTitle("Por banco o billetera")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    accounts.forEach { (acc, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(acc.uppercase(), style = T.mono, color = p.muted, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(if (total > 0) "${v * 100 / total} %  " else "", style = T.small, color = p.muted)
                            Text(money(v, hide), style = T.num, color = p.ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier, color: Color = P.ink) {
    Column(modifier) {
        Text(label, style = T.mono, color = P.muted)
        Spacer(Modifier.height(2.dp))
        Text(value, style = T.num, color = color, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun Legend(color: Color, label: String, dashed: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (dashed) 10.dp else 8.dp, if (dashed) 2.dp else 8.dp).clip(CircleShape).background(color))
        Text("  $label", style = T.small, color = P.muted)
    }
}

/** Barra con fondo; si [capped], la línea vertical al final es el tope (100 %) y lo que pasa de ahí se ve. */
@Composable
fun CapBar(frac: Float, color: Color, capped: Boolean, height: androidx.compose.ui.unit.Dp = 6.dp) {
    val p = P
    val a by animateFloatAsState(frac.coerceIn(0f, 1.5f), tween(700, easing = Smooth), label = "cap")
    Canvas(Modifier.fillMaxWidth().height(height + 4.dp)) {
        val h = height.toPx(); val y = (size.height - h) / 2
        // Con tope, el 100 % queda al 80 % del ancho para que se vea cuando te pasas.
        val full = if (capped) size.width * 0.8f else size.width
        drawRoundRect(p.surface2, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        val w = (full * a).coerceIn(if (a > 0f) h else 0f, size.width)
        if (w > 0f) drawRoundRect(color, Offset(0f, y), Size(w, h), CornerRadius(h / 2))
        if (capped) drawLine(p.ink, Offset(full, 0f), Offset(full, size.height), 1.5f.dp.toPx())
    }
}

/** Gasto acumulado del periodo (línea llena hasta hoy) contra el periodo anterior (punteado). */
@Composable
private fun Cumulative(cur: LongArray, prev: LongArray?, todayIdx: Int, modifier: Modifier) {
    val p = P
    val c = remember(cur.contentHashCode()) { cur.runningFold(0L) { acc, v -> acc + v }.drop(1) }
    val pr = remember(prev?.contentHashCode()) { prev?.runningFold(0L) { acc, v -> acc + v }?.drop(1) }
    Canvas(modifier) {
        val n = maxOf(c.size, pr?.size ?: 0).coerceAtLeast(2)
        val shown = c.take((todayIdx + 1).coerceIn(1, c.size))
        val hi = maxOf(shown.maxOrNull() ?: 0L, pr?.maxOrNull() ?: 0L, 1L).toFloat()
        fun x(i: Int) = size.width * i / (n - 1f)
        fun y(v: Long) = size.height - 4.dp.toPx() - (size.height - 8.dp.toPx()) * (v / hi)
        if (pr != null && pr.size >= 2) {
            val path = androidx.compose.ui.graphics.Path().apply { pr.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
            drawPath(path, p.muted, style = Stroke(1.6f.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
        }
        if (shown.size >= 2) {
            val line = androidx.compose.ui.graphics.Path().apply { shown.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
            val area = androidx.compose.ui.graphics.Path().apply { addPath(line); lineTo(x(shown.size - 1), size.height); lineTo(0f, size.height); close() }
            drawPath(area, p.ink.copy(alpha = 0.07f))
            drawPath(line, p.ink, style = Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        val li = shown.size - 1
        drawCircle(p.surface, 4.dp.toPx(), Offset(x(li), y(shown[li])))
        drawCircle(p.ink, 4.dp.toPx(), Offset(x(li), y(shown[li])), style = Stroke(2.dp.toPx()))
    }
}

/** Calendario del periodo: cada día un cuadro, más oscuro mientras más gastaste; hoy con borde. */
@Composable
private fun DayGrid(daily: LongArray, start: Long, todayIdx: Int) {
    val p = P
    val hide = LocalHide.current
    val max = (daily.maxOrNull() ?: 0L).coerceAtLeast(1L)
    // Lunes = 0: cuántos huecos van antes del primer día.
    val lead = (java.util.Calendar.getInstance().apply { timeInMillis = start }.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
    val cells = List(lead) { -1 } + daily.indices.toList()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, style = T.mono, color = p.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { i ->
                    if (i < 0) Spacer(Modifier.weight(1f).height(34.dp))
                    else {
                        val v = daily[i]
                        val future = todayIdx >= 0 && i > todayIdx
                        val t = if (future || v == 0L) 0f else 0.18f + 0.82f * (v.toFloat() / max)
                        Box(
                            Modifier.weight(1f).height(34.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .background(if (t == 0f) p.surface2.copy(alpha = if (future) 0.4f else 1f) else p.ink.copy(alpha = t))
                                .then(if (i == todayIdx) Modifier.border(1.5.dp, p.label, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(java.util.Calendar.getInstance().apply { timeInMillis = start + i * Dates.DAY + Dates.DAY / 2 }.get(java.util.Calendar.DAY_OF_MONTH).toString(),
                                style = T.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)),
                                color = if (t > 0.55f) p.bg else p.muted)
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        val busiest = daily.indices.maxByOrNull { daily[it] } ?: 0
        if (daily[busiest] > 0) Text("El día que más gastaste fue el ${java.util.Calendar.getInstance().apply { timeInMillis = start + busiest * Dates.DAY + Dates.DAY / 2 }.get(java.util.Calendar.DAY_OF_MONTH)}: ${money(daily[busiest], hide)}.",
            style = T.small, color = p.muted)
    }
}

@Composable
fun Donut(parts: List<Pair<Color, Float>>, modifier: Modifier) {
    val p = P
    val prog by animateFloatAsState(1f, tween(900), label = "donut")
    val total = parts.sumOf { it.second.toDouble() }.toFloat()
    Canvas(modifier) {
        val sw = size.minDimension * 0.14f
        val r = Size(size.width - sw, size.height - sw)
        val o = Offset(sw / 2, sw / 2)
        if (total <= 0f) { drawArc(p.surface2, 0f, 360f, false, o, r, style = Stroke(sw)); return@Canvas }
        var start = -90f
        val gap = if (parts.size > 1) 2.5f else 0f
        parts.forEach { (c, v) ->
            val sweep = 360f * v / total * prog
            drawArc(c, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, o, r, style = Stroke(sw))
            start += sweep
        }
    }
}

@Composable
fun Bars(values: List<Float>, color: Color, modifier: Modifier, highlight: Int = -1) {
    val p = P
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Canvas(modifier) {
        val n = values.size
        val slot = size.width / n
        val w = (slot * 0.62f).coerceAtLeast(2f)
        values.forEachIndexed { i, v ->
            val h = (v / max) * size.height
            val c = when { i == highlight -> p.accent; i > highlight && highlight >= 0 -> p.surface2; else -> color.copy(alpha = 0.85f) }
            drawRoundRect(if (v == 0f) p.surface2 else c, Offset(i * slot + (slot - w) / 2, size.height - h.coerceAtLeast(3f)), Size(w, h.coerceAtLeast(3f)), CornerRadius(w / 2))
        }
    }
}

@Composable
fun Pairs(values: List<Pair<Float, Float>>, modifier: Modifier) {
    val p = P
    val max = values.maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1f) ?: 1f
    Canvas(modifier) {
        val slot = size.width / values.size
        val w = slot * 0.24f
        values.forEachIndexed { i, (inc, exp) ->
            val x = i * slot + slot / 2
            val hi = inc / max * size.height; val he = exp / max * size.height
            drawRoundRect(p.accent, Offset(x - w - 2, size.height - hi.coerceAtLeast(3f)), Size(w, hi.coerceAtLeast(3f)), CornerRadius(w / 2))
            drawRoundRect(p.expense, Offset(x + 2, size.height - he.coerceAtLeast(3f)), Size(w, he.coerceAtLeast(3f)), CornerRadius(w / 2))
        }
    }
}
