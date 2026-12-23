@file:OptIn(ExperimentalLayoutApi::class)

package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx

@Composable
fun Search(s: Snapshot, a: Actions, now: Long, onOverlay: (Overlay?) -> Unit) {
    val p = P
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var q by rememberSaveable { mutableStateOf("") }
    var period by rememberSaveable { mutableIntStateOf(0) }
    var state by rememberSaveable { mutableIntStateOf(0) }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var rec by rememberSaveable { mutableIntStateOf(0) }
    var catList by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val cats = remember(catList) { catList.toSet() }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val cur = Dates.cycleStart(now, s.settings.cycleDay)
    val results = remember(s.txs, q, period, state, type, rec, cats, cur) {
        val ql = q.trim()
        val digits = ql.filter { it.isDigit() }
        val prev = Dates.addMonths(cur, -1)
        s.txs.filter { t ->
            (period == 2 || (period == 0 && t.ts >= cur) || (period == 1 && t.ts in prev until cur)) &&
                (state == 0 || (state == 1 && !t.pending) || (state == 2 && t.pending)) &&
                (type == 0 || (type == 1 && t.kind == Kind.EXPENSE) || (type == 2 && t.kind == Kind.INCOME)) &&
                (rec == 0 || (rec == 1 && t.source == Source.RECURRING) || (rec == 2 && t.source != Source.RECURRING)) &&
                (cats.isEmpty() || t.category in cats) &&
                (ql.isEmpty() || t.merchant.contains(ql, true) || t.note.contains(ql, true) || t.category.contains(ql, true) ||
                    t.account.contains(ql, true) || (digits.isNotEmpty() && t.amount.toString().contains(digits)))
        }
    }
    val byDay = remember(results) { results.groupBy { Dates.startOfDay(it.ts) }.toList() }
    val active = listOf(period != 0, state != 0, type != 0, rec != 0, cats.isNotEmpty()).count { it }

    val counts = remember(s.txs) { s.txs.groupingBy { it.category }.eachCount() }
    val right = swipe(s.settings.swipeRight, a) { onOverlay(Overlay.Edit(it)) }
    val left = swipe(s.settings.swipeLeft, a) { onOverlay(Overlay.Edit(it)) }

    Screen("Buscar", trailing = { IconBtn(Ico.Sliders, if (active > 0) "Filtros, $active activos" else "Filtros", tint = if (active > 0) p.brand else p.ink) { showFilters = !showFilters } }) {
        item {
            Field(q, { q = it }, "Comercio, categoría, banco o monto", onSend = { kb?.hide() }, trailing = { if (q.isNotEmpty()) IconBtn(Ico.Close, "Limpiar", tint = p.muted) { q = "" } else Box(Modifier.padding(end = 16.dp)) { Icon(Ico.Search, null, Modifier.size(20.dp), p.muted) } })
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Este ciclo", "Anterior", "Todo").forEachIndexed { i, l -> Chip(l, period == i, { period = i }) }
            }
        }
        if (showFilters) item {
            Panel(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Group("Periodo", listOf("Este ciclo", "Ciclo anterior", "Todo"), period) { period = it }
                    Group("Estado", listOf("Todos", "Confirmados", "Pendientes"), state) { state = it }
                    Group("Tipo", listOf("Todos", "Gastos", "Ingresos"), type) { type = it }
                    Group("Recurrentes", listOf("Todos", "Solo recurrentes", "No recurrentes"), rec) { rec = it }
                    Text("CATEGORÍAS", style = T.mono, color = p.label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        s.cats.forEach { c ->
                            val n = counts[c.name] ?: 0
                            if (n > 0) Chip("${c.name} $n", c.name in cats, { catList = ArrayList(if (c.name in cats) cats - c.name else cats + c.name) }, c.emoji)
                        }
                    }
                    if (active > 0) PillButton("Limpiar filtros", Modifier.fillMaxWidth(), primary = false) { period = 0; state = 0; type = 0; rec = 0; catList = arrayListOf() }
                    })
                }
            }
        }
        item {
            // Resumen de lo que muestra la búsqueda: gastos, ingresos y neto, con la proporción en una barra.
            val done = results.filter { !it.pending }
            val out = done.filter { it.kind == Kind.EXPENSE }.sumOf { it.amount }
            val inc = done.filter { it.kind == Kind.INCOME }.sumOf { it.amount }
            Panel(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${results.size} ${if (results.size == 1) "MOVIMIENTO" else "MOVIMIENTOS"}", style = T.mono, color = p.label, modifier = Modifier.weight(1f))
                        Text("NETO ", style = T.mono, color = p.muted)
                        MoneyText(inc - out, T.num, if (inc >= out) p.good else p.ink, sign = true)
                    }
                    if (out + inc > 0) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (out > 0) Box(Modifier.weight(out.toFloat()).fillMaxSize().background(p.ink))
                            if (inc > 0) Box(Modifier.weight(inc.toFloat()).fillMaxSize().background(p.good))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Text("Gastos ", style = T.small, color = p.muted); MoneyText(out, T.small, p.ink)
                            Spacer(Modifier.weight(1f))
                            Text("Ingresos ", style = T.small, color = p.muted); MoneyText(inc, T.small, p.good)
                        }
                    }
                }
            }
        }
        if (results.isEmpty()) item {
            Text(if (q.isBlank() && active == 0) "Aún no hay movimientos en este periodo." else if (q.isBlank()) "Nada coincide con estos filtros. Prueba quitando alguno." else "Nada coincide con «${q.trim()}». Prueba con otra palabra o quita filtros.",
                style = T.small, color = p.muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 18.dp))
        }
        items(byDay, key = { "d" + it.first }) { (day, list) -> DayCard(day, list, s, Modifier.animateItem(), right, left, { onOverlay(Overlay.Peek(it)) }) { onOverlay(Overlay.Edit(it)) } }
    }
}

@Composable
private fun Group(label: String, options: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Text(label.uppercase(), style = T.mono, color = P.label)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEachIndexed { i, o -> Chip(o, i == sel, { onSel(i) }) } }
}
