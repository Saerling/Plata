package com.saerling.plata.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)) {
        item { Box(Modifier.statusBarsPadding()) { ScreenHeader("Estadísticas", "${Dates.short(start)} – ${Dates.short(end - 1)}") } }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Este ciclo", "Ciclo anterior", "3 meses", "12 meses").forEachIndexed { i, l -> Chip(l, i == range, { range = i }) }
            }
        }
        item {
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Donut(byCat.map { Color(it.first.color) to it.second.toFloat() }, Modifier.size(132.dp))
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Gastaste", style = T.small, color = p.muted)
                        MoneyText(total, T.big)
                        Spacer(Modifier.height(8.dp))
                        Text("Ingresos ${money(income, LocalHide.current)}", style = T.small, color = p.accent)
                        Text("Promedio diario ${money(total / days, LocalHide.current)}", style = T.small, color = p.muted)
                        if (income > 0) Text("Ahorro ${((income - total) * 100 / income).coerceIn(-999, 100)} % de lo que entró", style = T.small, color = if (income >= total) p.accent else p.expense)
                    }
                }
            }
        }
        if (byCat.isNotEmpty()) item {
            SectionTitle("Por categoría")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    byCat.take(8).forEach { (c, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CatDot(c, 32.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row {
                                    Text(c.name, style = T.bodyM, color = p.ink, modifier = Modifier.weight(1f))
                                    Text(money(v, LocalHide.current), style = T.num, color = p.ink)
                                }
                                Spacer(Modifier.height(5.dp))
                                Bar(if (total > 0) v.toFloat() / total else 0f, Color(c.color), 4.dp)
                            }
                        }
                    }
                }
            }
        }
        if (daily != null && daily.any { it > 0 }) item {
            SectionTitle("Día a día")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) { Bars(daily.map { it.toFloat() }, p.ink, Modifier.fillMaxWidth().height(110.dp), highlight = if (range == 0) ((now - start) / Dates.DAY).toInt() else -1) }
        }
        item {
            SectionTitle("Últimos 6 ciclos")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column {
                    Pairs(months.map { it.second.toFloat() to it.third.toFloat() }, Modifier.fillMaxWidth().height(120.dp))
                    Spacer(Modifier.height(8.dp))
                    Row { months.forEach { Text(Dates.monthName(it.first).take(3), style = T.label, color = p.faint, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(p.accent)); Text("  Ingresos   ", style = T.small, color = p.muted)
                        Box(Modifier.size(8.dp).clip(CircleShape).background(p.expense)); Text("  Gastos", style = T.small, color = p.muted)
                    }
                }
            }
        }
        if (ants.isNotEmpty()) item {
            SectionTitle("Gasto hormiga")
            Panel(Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🐜", style = T.h2.copy(fontSize = androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp)))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            MoneyText(ants.sumOf { it.amount }, T.big)
                            Text("${ants.size} compras pequeñas · ${if (total > 0) ants.sumOf { it.amount } * 100 / total else 0} % de tus gastos", style = T.small, color = p.muted)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Al año serían unos ${Money.short(ants.sumOf { it.amount } * 365 / days)} si sigues a este ritmo.", style = T.small, color = p.muted)
                }
            }
        }
        if (merchants.isNotEmpty()) item {
            SectionTitle("Dónde más gastas")
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    merchants.forEachIndexed { i, (m, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", style = T.label, color = p.faint, modifier = Modifier.width(22.dp))
                            Text(m, style = T.body, color = p.ink, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(money(v, LocalHide.current), style = T.num, color = p.ink)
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
                        Row { Text(acc, style = T.body, color = p.ink, modifier = Modifier.weight(1f)); Text(money(v, LocalHide.current), style = T.num, color = p.ink) }
                    }
                }
            }
        }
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
