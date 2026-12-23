@file:OptIn(ExperimentalLayoutApi::class)

package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Category
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Market
import com.saerling.plata.data.Money
import com.saerling.plata.data.Period
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Stats
import java.util.Calendar

private sealed interface PlanEdit {
    data object Budget : PlanEdit
    data class Cat(val c: Category) : PlanEdit
    data class Rec(val r: Recurring) : PlanEdit
    data class Gol(val g: Goal) : PlanEdit
    data class Contribute(val g: Goal) : PlanEdit
    data object Prices : PlanEdit
}

@Composable
fun Plan(s: Snapshot, a: Actions, now: Long, onFund: () -> Unit = {}) {
    val p = P
    val hide = LocalHide.current
    val h = remember(s, now) { s.today(now) }
    val sum = h.sum
    val spentBy = remember(sum) { sum.byCat.associate { it.cat.name to it.total } }
    val suggestions = remember(s.txs, s.recurring) { Stats.detectRecurring(s) }
    var edit by remember { mutableStateOf<PlanEdit?>(null) }
    val fixed = remember(s.recurring) { s.recurring.filter { it.active && it.kind == Kind.EXPENSE }.sumOf { Asistente.perMonth(it) } }

    Box(Modifier.fillMaxSize().imePadding()) { Screen("Plan", "Presupuesto, pagos programados y metas") {
        item(key = "budget") {
            Panel(Modifier.fillMaxWidth().appear(0), onClick = { edit = PlanEdit.Budget }) {
                val p = P
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(sum.usedPct, 104.dp, 9.dp, when { sum.usedPct >= 1f -> p.expense; sum.usedPct >= 0.8f -> p.warn; else -> p.good }, "USADO")
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PRESUPUESTO DEL CICLO", style = T.mono, color = p.label)
                        Spacer(Modifier.height(4.dp))
                        MoneyText(sum.expense, T.big)
                        Text("de ${money(sum.budget, hide)}", style = T.small, color = p.muted)
                        Spacer(Modifier.height(6.dp))
                        val left = sum.budget - sum.expense
                        Text(if (sum.budget <= 0) "Sin presupuesto todavía" else if (left >= 0) "Te quedan ${money(left, hide)}" else "${money(-left, hide)} por encima",
                            style = T.small, color = if (left < 0) p.expense else p.ink)
                    }
                }
            }
            Text(
                if (s.settings.budget > 0) "Fijo en ${money(s.settings.budget, hide)} · toca para cambiarlo"
                else if (sum.budget > 0) "Calculado con tus ingresos o topes por categoría · toca para fijarlo"
                else "Toca para fijar cuánto quieres gastar por ciclo",
                style = T.small, color = p.muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
        item(key = "changes") {
            SectionTitle("Hasta el próximo pago")
            PlanChanges(s, a, now, Modifier.appear(1))
        }
        item(key = "fund") {
            SectionTitle("Fondo de emergencia")
            Panel(Modifier.fillMaxWidth().appear(2), onClick = onFund) {
                val p = P
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        MoneyText(h.fund.balance, T.big)
                        Text("  de ${money(h.fund.target, hide)}", color = p.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    Bar(h.fund.pct, p.good, 8.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(if (s.settings.fundPct > 0) "Apartas el ${s.settings.fundPct} % de cada ingreso" else "Toca para apartar o activar un porcentaje automático", style = T.small, color = p.muted)
                }
            }
        }
        item(key = "caps") {
            SectionTitle("Topes por categoría")
            val withCap = s.cats.filter { it.kind == Kind.EXPENSE && (it.budget > 0 || (spentBy[it.name] ?: 0) > 0) }
            if (withCap.isNotEmpty()) Panel(Modifier.fillMaxWidth(), pad = 0.dp) {
                val p = P
                Column {
                    withCap.forEachIndexed { i, c ->
                        val spent = spentBy[c.name] ?: 0
                        if (i > 0) Hairline(16.dp, 16.dp)
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Cambiar el tope") { edit = PlanEdit.Cat(c) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(tono(c.color)))
                                Spacer(Modifier.width(10.dp))
                                Text(c.name, style = T.bodyM, modifier = Modifier.weight(1f), maxLines = 1)
                                Spacer(Modifier.width(8.dp))
                                Text(money(spent, hide), style = T.num)
                                Text(if (c.budget > 0) " de ${if (hide) "••••" else Money.short(c.budget)}" else "", style = T.small, color = p.muted)
                            }
                            Spacer(Modifier.height(8.dp))
                            if (c.budget > 0) CapBar(spent.toFloat() / c.budget, when { spent > c.budget -> p.expense; spent * 10 >= c.budget * 8 -> p.warn; else -> tono(c.color) }, true)
                            else Text("Sin tope · toca para ponerle uno", style = T.small, color = p.muted)
                        }
                    }
                }
            }
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                s.cats.filter { it.kind == Kind.EXPENSE && it.budget == 0L && (spentBy[it.name] ?: 0) == 0L }.take(8).forEach { c ->
                    Chip("+ ${c.name}", false, { edit = PlanEdit.Cat(c) }, c.emoji)
                }
            }
        }
        item(key = "rec-h") {
            SectionTitle("Programados · ${money(fixed, hide)}/mes", "Agregar") {
                edit = PlanEdit.Rec(Recurring(name = "", amount = 0, kind = Kind.EXPENSE, category = "Suscripciones", period = Period.MONTHLY, next = now + Dates.DAY))
            }
        }
        items(suggestions, key = { "s" + it.first }) { (name, amt) ->
            Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = {
                a.saveRecurring(Recurring(name = name, amount = amt, kind = Kind.EXPENSE, category = a.guess(name, Kind.EXPENSE), period = Period.MONTHLY, next = Dates.addMonths(now, 1)))
            }) {
                val p = P
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("¿$name es un pago fijo?", style = T.bodyM)
                        Text("Se repite cada mes por ${money(amt, hide)}. Toca para programarlo.", style = T.small, color = p.muted)
                    }
                    Icon(Ico.Plus, null, Modifier.size(22.dp), p.brand)
                }
            }
        }
        item(key = "rec") {
            if (s.recurring.isEmpty()) Text("Arriendo, servicios, Netflix, el gym… Agrégalos y Plata los descuenta de lo que puedes gastar antes de que lleguen.", style = T.small, color = p.muted, modifier = Modifier.padding(4.dp))
            else {
                val t0 = Dates.startOfDay(now)
                val ordered = remember(s.recurring) { s.recurring.sortedWith(compareBy({ !it.active }, { it.next })) }
                Panel(Modifier.fillMaxWidth(), pad = 0.dp) {
                    val p = P
                    Column {
                        ordered.forEachIndexed { i, r ->
                            if (i > 0) Hairline(start = 74.dp, end = 16.dp)
                            val days = ((Dates.startOfDay(r.next) - t0 + Dates.DAY / 2) / Dates.DAY).toInt()
                            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { edit = PlanEdit.Rec(r) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                // Fecha como en un calendario: día grande, mes en letra de máquina.
                                Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    val d = Dates.short(r.next)
                                    Text(d.substringBefore(' '), style = T.big, color = if (!r.active) p.faint else if (days <= 3) p.label else p.ink)
                                    Text(d.substringAfter(' ').uppercase(), style = T.axis, color = p.muted)
                                }
                                Box(Modifier.padding(start = 8.dp, end = 10.dp).width(1.dp).height(34.dp).background(p.line))
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, style = T.bodyM, color = if (r.active) p.ink else p.faint, maxLines = 1)
                                    Text("${r.period.label} · ${if (!r.active) "pausado" else if (days <= 0) "hoy" else if (days == 1) "mañana" else "en $days días"}", style = T.small, color = if (r.active && days <= 3) p.warn else p.muted)
                                }
                                MoneyText(if (r.kind == Kind.INCOME) r.amount else -r.amount, T.num, if (r.kind == Kind.INCOME) p.good else p.ink, sign = true)
                            }
                        }
                    }
                }
            }
        }
        item(key = "market") { MarketPanel(s, h.plan.daysLeft) { edit = PlanEdit.Prices } }
        item(key = "goals-h") {
            SectionTitle("Metas de ahorro", "Nueva") { edit = PlanEdit.Gol(Goal(name = "", emoji = "🎯", target = 0, saved = 0)) }
            if (s.goals.isEmpty()) Text("Un viaje, un portátil, el fondo de emergencias. Ponle nombre y monto y ve sumando.", style = T.small, color = p.muted, modifier = Modifier.padding(4.dp))
        }
        items(s.goals, key = { "g" + it.id }) { g ->
            Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { edit = PlanEdit.Contribute(g) }) {
                val p = P
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.emoji)
                        Spacer(Modifier.width(10.dp))
                        Text(g.name, style = T.bodyM, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(if (g.target > 0) "${(g.saved * 100 / g.target).coerceAtMost(999)} %" else "", style = T.small, color = p.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    Bar(if (g.target > 0) g.saved.toFloat() / g.target else 0f, p.good)
                    Spacer(Modifier.height(8.dp))
                    Text("${money(g.saved, hide)} de ${money(g.target, hide)}" +
                        if (g.deadline > 0 && g.target > g.saved && !hide) {
                            val months = ((g.deadline - now) / (30 * Dates.DAY)).coerceAtLeast(1)
                            " · ahorra ${Money.short((g.target - g.saved) / months)} al mes"
                        } else "", style = T.small, color = p.muted)
                }
            }
        }
    } }

    val e = edit ?: return
    Grow({ edit = null }) { close ->
        when (e) {
            PlanEdit.Budget -> AmountCard("Presupuesto por ciclo", "Déjalo en 0 para calcularlo con tus ingresos.", s.settings.budget, close) { v -> a.settings { it.copy(budget = v) } }
            is PlanEdit.Cat -> AmountCard("Tope para ${e.c.name}", "Te aviso cuando llegues al 80 %.", e.c.budget, close) { v -> a.saveCategory(e.c.copy(budget = v)) }
            is PlanEdit.Rec -> RecurringCard(s, e.r, a, now, close)
            is PlanEdit.Gol -> GoalCard(e.g, a, now, close)
            PlanEdit.Prices -> PricesCard(s, a, close)
            is PlanEdit.Contribute -> {
                // «Editar meta» cambia la misma tarjeta, sin cerrar ni abrir otra.
                var full by remember { mutableStateOf(false) }
                if (full) GoalCard(e.g, a, now, close)
                else AmountCard("Abonar a ${e.g.name}", "Suma a lo ahorrado. Usa un número negativo para retirar.", 0, close, allowNegative = true, extra = "Editar meta", onExtra = { full = true }) { v ->
                    a.saveGoal(e.g.copy(saved = (e.g.saved + v).coerceAtLeast(0)))
                }
            }
        }
    }
}

@Composable
private fun MarketPanel(s: Snapshot, daysLeft: Int, onPrices: () -> Unit) {
    val p = P; val hide = LocalHide.current
    val days = minOf(7, daysLeft)
    val f = s.settings.food
    val shop = remember(f, days) { Market.shopping(days, Market.homeDay(f) * days, f.prices, f.mainsAtHome, !f.breakfastOut) }
    SectionTitle("Mercado que rinde · $days ${if (days == 1) "día" else "días"}", "Precios", onPrices)
    Panel(Modifier.fillMaxWidth()) {
        val p = P
        if (shop.lines.isEmpty()) { Text("Según tu perfil comes todo afuera, así que no hay mercado que armar. Si cocinas alguna comida, cámbialo en Ajustes › Cómo comes.", style = T.small, color = p.muted); return@Panel }
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                MoneyText(shop.total, T.big)
                Text("  para lo que cocinas en casa", style = T.small, color = p.muted)
            }
            Text("Consumes unos ${money(shop.used, hide)} en $days ${if (days == 1) "día" else "días"}; lo demás queda en la despensa.", style = T.small, color = p.muted)
            Spacer(Modifier.height(10.dp))
            shop.lines.forEach { l ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${l.packs} × ${l.item.name}", modifier = Modifier.weight(1f), maxLines = 1)
                    Text(l.item.pack, style = T.small, color = p.muted, modifier = Modifier.padding(horizontal = 10.dp))
                    Text(money(l.cost, hide), style = T.num)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("CON ESTO COCINAS", style = T.mono, color = p.label)
            (shop.menu + listOfNotNull(shop.breakfast)).forEach { rc ->
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                    Text(rc.r.emoji)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rc.r.name, style = T.bodyM)
                        Text("${rc.r.portions} ${if (rc.r.portions == 1) "porción" else "porciones"} · ${money(rc.perPortion, hide)} el plato · dura ${rc.r.keepsDays} ${if (rc.r.keepsDays > 1) "días" else "día"}", style = T.small, color = p.muted)
                        Text(rc.r.tip, style = T.small, color = p.muted)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val est = remember { Market.items.count { !it.verified } }
            Text("Precios del D1 leídos en d1.com.co el ${Market.PRICES_DATE}; $est son estimados (los que no se veían en la página). Corrígelos con tu recibo y el plan se recalcula.", style = T.small, color = p.muted)
        }
    }
}

/** Tarjeta para escribir un monto. */
@Composable
fun AmountCard(title: String, hint: String, initial: Long, close: () -> Unit, allowNegative: Boolean = false, extra: String? = null, onExtra: () -> Unit = {}, onSave: (Long) -> Unit) {
    val view = LocalView.current
    var v by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    CardHead(title, close, hint)
    Field(v, { n -> v = (if (allowNegative && n.startsWith("-")) "-" else "") + n.filter { it.isDigit() }.take(12) }, "$0", number = !allowNegative, style = T.big)
    val n = v.toLongOrNull() ?: 0
    Spacer(Modifier.height(6.dp))
    Text(if (n != 0L) Money.fmt(n) else " ", style = T.small, color = P.muted, modifier = Modifier.padding(start = 18.dp))
    CardActions("Guardar", { Vibra.guarda(view); onSave(n); close() }, extra, onSecondary = onExtra)
}

@Composable
private fun RecurringCard(s: Snapshot, r: Recurring, a: Actions, now: Long, close: () -> Unit) {
    val view = LocalView.current
    var name by remember { mutableStateOf(r.name) }
    var amount by remember { mutableStateOf(if (r.amount > 0) r.amount.toString() else "") }
    var kind by remember { mutableStateOf(r.kind) }
    var period by remember { mutableStateOf(r.period) }
    var cat by remember { mutableStateOf(r.category) }
    var auto by remember { mutableStateOf(r.autoAdd) }
    var active by remember { mutableStateOf(r.active) }
    var next by remember { mutableStateOf(Dates.startOfDay(r.next)) }
    var picking by remember { mutableStateOf(false) }
    CardHead(if (r.id == 0L) "Nuevo pago programado" else r.name, close)
    Segmented(listOf("Gasto", "Ingreso"), kind.ordinal) { i -> kind = Kind.entries[i]; if (s.catMap[cat]?.kind != kind) cat = s.cats.firstOrNull { it.kind == kind }?.name ?: cat }
    Spacer(Modifier.height(10.dp))
    Field(name, { name = it }, "Nombre (Netflix, arriendo…)")
    Spacer(Modifier.height(8.dp))
    Field(amount, { v -> amount = v.filter { it.isDigit() }.take(12) }, "Monto", pesos = true)
    Spacer(Modifier.height(16.dp))
    Text("PRÓXIMO PAGO", style = T.mono, color = P.label)
    Spacer(Modifier.height(8.dp))
    Chip(Dates.dayLabel(next), picking, { picking = !picking })
    if (picking) MonthPicker(next, now) { next = it; picking = false }
    Spacer(Modifier.height(14.dp))
    Segmented(Period.entries.map { it.label }, period.ordinal) { period = Period.entries[it] }
    Spacer(Modifier.height(14.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        s.cats.filter { it.kind == kind }.forEach { Chip(it.name, it.name == cat, { cat = it.name }, it.emoji) }
    }
    Spacer(Modifier.height(8.dp))
    ToggleRow("Registrarlo solo, sin preguntar", null, auto) { auto = it }
    if (r.id != 0L) ToggleRow("Activo", if (active) null else "Pausado: no se registra ni se descuenta", active) { active = it }
    CardActions("Guardar", {
        val v = amount.toLongOrNull() ?: 0
        if (name.isBlank() || v <= 0) { Vibra.error(view); a.toast("Escribe nombre y monto") }
        else {
            Vibra.guarda(view)
            // Conserva la hora si la fecha no cambió; si es nueva, a las 9 de la mañana.
            var at = if (r.id != 0L && next == Dates.startOfDay(r.next)) r.next else next + 9 * 3_600_000L
            // Al reactivar uno pausado, sigue desde la próxima fecha: los cobros de la pausa no se registran.
            if (active && !r.active) while (at < Dates.startOfDay(now)) at = Dates.next(at, period)
            a.saveRecurring(r.copy(name = name.trim(), amount = v, kind = kind, period = period, category = cat, autoAdd = auto, active = active, next = at))
            close()
        }
    }, if (r.id != 0L) "Borrar" else null, danger = true) { a.deleteRecurring(r.id); close(); Notice.show("Borraste ${r.name}", "Deshacer") { a.saveRecurring(r.copy(id = 0)) } }
}

@Composable
private fun GoalCard(g: Goal, a: Actions, now: Long, close: () -> Unit) {
    val p = P; val view = LocalView.current
    var name by remember { mutableStateOf(g.name) }
    var emoji by remember { mutableStateOf(g.emoji) }
    var target by remember { mutableStateOf(if (g.target > 0) g.target.toString() else "") }
    val months0 = remember { if (g.deadline > 0) ((g.deadline - now) / (30 * Dates.DAY)).coerceAtLeast(1).toString() else "" }
    var months by remember { mutableStateOf(months0) }
    CardHead(if (g.id == 0L) "Nueva meta" else g.name, close)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("🎯", "✈️", "💻", "🏠", "🚗", "🎓", "🛟", "🎁").forEach { e ->
            Box(Modifier.size(38.dp).clip(CircleShape).background(if (e == emoji) p.surface2 else Color.Transparent).clickable { emoji = e }, contentAlignment = Alignment.Center) { Text(e) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Field(name, { name = it }, "Nombre de la meta")
    Spacer(Modifier.height(8.dp))
    Field(target, { v -> target = v.filter { it.isDigit() }.take(12) }, "Monto objetivo", pesos = true)
    Spacer(Modifier.height(8.dp))
    Field(months, { v -> months = v.filter { it.isDigit() }.take(3) }, "¿En cuántos meses? (opcional)", number = true)
    CardActions("Guardar", {
        val t = target.toLongOrNull() ?: 0
        if (name.isBlank() || t <= 0) { Vibra.error(view); a.toast("Escribe nombre y monto") }
        else {
            Vibra.guarda(view)
            // Si no tocaste los meses, la fecha límite queda como estaba.
            val end = if (months == months0) g.deadline else months.toLongOrNull()?.takeIf { it > 0 }?.let { now + it * 30 * Dates.DAY } ?: 0
            a.saveGoal(g.copy(name = name.trim(), emoji = emoji, target = t, deadline = end)); close()
        }
    }, if (g.id != 0L) "Borrar" else null, danger = true) { a.deleteGoal(g.id); close(); Notice.show("Borraste ${g.name}", "Deshacer") { a.saveGoal(g.copy(id = 0)) } }
}

@Composable
private fun PricesCard(s: Snapshot, a: Actions, close: () -> Unit) {
    val p = P
    val list = remember(s.settings.prices) { Market.priced(s.settings.prices) }
    val edits = remember { mutableStateMapOf<String, String>() }
    CardHead("Precios de tu tienda", close, "Corrígelos con lo que ves en tu tienda.")
    list.forEach { i ->
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(i.name, style = T.bodyM, maxLines = 1)
                Text(i.pack + if (i.verified) " · D1" else " · estimado", style = T.small, color = p.muted)
            }
            Box(Modifier.width(116.dp)) { Field(edits[i.id] ?: i.price.toString(), { v -> edits[i.id] = v.filter { it.isDigit() }.take(8) }, "$0", pesos = true) }
        }
    }
    CardActions("Guardar", {
        val merged = s.settings.prices.toMutableMap()
        edits.forEach { (k, v) -> v.toLongOrNull()?.takeIf { it > 0 }?.let { merged[k] = it } }
        a.settings { it.copy(prices = merged) }; close()
    }, "Restaurar") { a.settings { it.copy(prices = emptyMap()) }; close() }
}

/** Calendario de un mes, propio: el día elegido en relleno y hoy con su punto. */
@Composable
fun MonthPicker(selected: Long, now: Long, onPick: (Long) -> Unit) {
    val p = P; val v = LocalView.current
    val sel = Dates.startOfDay(selected); val today = Dates.startOfDay(now)
    var month by remember { mutableStateOf(Dates.cycleStart(sel, 1)) }
    val c = Calendar.getInstance().apply { timeInMillis = month }
    val n = c.getActualMaximum(Calendar.DAY_OF_MONTH); val lead = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ico.Left, "Mes anterior", size = 44.dp) { month = Dates.addMonths(month, -1) }
            Text("${Dates.monthName(month)} ${c.get(Calendar.YEAR)}", style = T.sheet.copy(fontSize = T.tab.fontSize), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconBtn(Ico.Right, "Mes siguiente", size = 44.dp) { month = Dates.addMonths(month, 1) }
        }
        Row { "LMXJVSD".forEach { Text("$it", style = T.axis, color = p.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        (0 until lead + n).chunked(7).forEach { week ->
            Row {
                week.forEach { i ->
                    val d = i - lead + 1
                    if (d < 1) Spacer(Modifier.weight(1f)) else {
                        val ts = Calendar.getInstance().apply { timeInMillis = month; set(Calendar.DAY_OF_MONTH, d) }.timeInMillis
                        Box(Modifier.weight(1f).height(42.dp).clip(CircleShape).clickable(role = Role.Button) { Vibra.elige(v); onPick(ts) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(if (ts == sel) p.ink else Color.Transparent), contentAlignment = Alignment.Center) {
                                Text("$d", style = T.small, color = if (ts == sel) p.bg else if (ts == today) p.brand else p.ink)
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
