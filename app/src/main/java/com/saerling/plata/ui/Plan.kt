@file:OptIn(ExperimentalLayoutApi::class)

package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Category
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Period
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Stats

private sealed interface PlanEdit {
    data object Budget : PlanEdit
    data class Cat(val c: Category) : PlanEdit
    data class Rec(val r: Recurring) : PlanEdit
    data class Gol(val g: Goal) : PlanEdit
    data class Contribute(val g: Goal) : PlanEdit
    data object Prices : PlanEdit
}

@Composable
fun Plan(s: Snapshot, a: Actions, onFund: () -> Unit = {}) {
    val p = P
    val sum = remember(s) { Stats.summary(s) }
    val spentBy = remember(sum) { sum.byCat.associate { it.cat.name to it.total } }
    val suggestions = remember(s.txs, s.recurring) { Stats.detectRecurring(s) }
    var edit by remember { mutableStateOf<PlanEdit?>(null) }
    val fixed = s.recurring.filter { it.active && it.kind == Kind.EXPENSE }.sumOf { Asistente.perMonth(it) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)) {
        item { Box(Modifier.statusBarsPadding()) { ScreenHeader("Plan", "Presupuesto, pagos programados y metas") } }
        item {
            Spacer(Modifier.height(8.dp))
            Panel(Modifier.fillMaxWidth().appear(0), onClick = { edit = PlanEdit.Budget }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BudgetRing(sum.usedPct, Modifier.size(104.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PRESUPUESTO DEL CICLO", style = T.mono, color = p.label)
                        Spacer(Modifier.height(4.dp))
                        MoneyText(sum.expense, T.big)
                        Text("de ${money(sum.budget, LocalHide.current)}", style = T.small, color = p.muted)
                        Spacer(Modifier.height(6.dp))
                        val leftB = sum.budget - sum.expense
                        Text(if (sum.budget <= 0) "Sin presupuesto todavía" else if (leftB >= 0) "Te quedan ${money(leftB, LocalHide.current)}" else "${money(-leftB, LocalHide.current)} por encima",
                            style = T.small, color = if (leftB < 0) p.expense else p.ink)
                    }
                }
            }
            Text(
                if (s.settings.budget > 0) "Fijo en ${money(s.settings.budget, LocalHide.current)} · toca para cambiarlo"
                else if (sum.budget > 0) "Calculado con tus ingresos o topes por categoría · toca para fijarlo"
                else "Toca para fijar cuánto quieres gastar por ciclo",
                style = T.small, color = p.muted, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { edit = PlanEdit.Budget }.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
            )
        }
        item {
            SectionTitle("Hasta el próximo pago")
            PlanChanges(s, a, Modifier.appear(1))
        }
        item {
            val e = remember(s.fund, s.txs, s.settings) { Stats.emergency(s) }
            SectionTitle("Fondo de emergencia")
            Panel(Modifier.fillMaxWidth().appear(1), onClick = onFund) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        MoneyText(e.balance, T.big)
                        Text("  de ${money(e.target, LocalHide.current)}", style = T.body, color = p.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    Bar(e.pct, p.accent, 8.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(if (s.settings.fundPct > 0) "Apartas el ${s.settings.fundPct} % de cada ingreso" else "Toca para apartar o activar un porcentaje automático", style = T.small, color = p.faint)
                }
            }
        }
        item {
            SectionTitle("Topes por categoría")
            val withCap = s.cats.filter { it.kind == Kind.EXPENSE && (it.budget > 0 || (spentBy[it.name] ?: 0) > 0) }
            if (withCap.isNotEmpty()) Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    withCap.forEachIndexed { i, c ->
                        val spent = spentBy[c.name] ?: 0
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(p.line))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { edit = PlanEdit.Cat(c) }.padding(horizontal = 10.dp, vertical = 11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(c.color)))
                                Spacer(Modifier.width(8.dp))
                                Text(c.name, style = T.bodyM, color = p.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text(money(spent, LocalHide.current), style = T.num, color = p.ink)
                                Text(if (c.budget > 0) " / " + (if (LocalHide.current) "••••" else Money.short(c.budget)) else " · sin tope", style = T.small, color = p.muted)
                            }
                            Spacer(Modifier.height(6.dp))
                            val pct = if (c.budget > 0) spent.toFloat() / c.budget else 0f
                            CapBar(if (c.budget > 0) pct else 0f, if (pct >= 1f) p.expense else if (pct >= 0.8f) p.warn else androidx.compose.ui.graphics.Color(c.color), c.budget > 0, 5.dp)
                        }
                    }
                }
            }
        }
        item {
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.cats.filter { it.kind == Kind.EXPENSE && it.budget == 0L && (spentBy[it.name] ?: 0) == 0L }.take(8).forEach { c ->
                    Chip("+ ${c.name}", false, { edit = PlanEdit.Cat(c) }, c.emoji)
                }
            }
        }
        item { SectionTitle("Programados · ${money(fixed, LocalHide.current)}/mes", "Agregar") { edit = PlanEdit.Rec(Recurring(name = "", amount = 0, kind = Kind.EXPENSE, category = "Suscripciones", period = Period.MONTHLY, next = System.currentTimeMillis() + Dates.DAY)) } }
        if (suggestions.isNotEmpty()) items(suggestions, key = { "s" + it.first }) { (name, amt) ->
            Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp), pad = 14.dp, onClick = {
                a.saveRecurring(Recurring(name = name, amount = amt, kind = Kind.EXPENSE, category = a.guess(name, Kind.EXPENSE), period = Period.MONTHLY, next = Dates.addMonths(System.currentTimeMillis(), 1)))
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("¿$name es un pago fijo?", style = T.bodyM, color = p.ink)
                        Text("Se repite cada mes por ${money(amt, LocalHide.current)}. Toca para programarlo.", style = T.small, color = p.muted)
                    }
                    Icon(Icons.Rounded.Add, null, tint = p.accent)
                }
            }
        }
        if (s.recurring.isEmpty()) item { Text("Arriendo, servicios, Netflix, el gym… Agrégalos y Plata los descuenta de lo que puedes gastar antes de que lleguen.", style = T.small, color = p.muted, modifier = Modifier.padding(4.dp)) }
        if (s.recurring.isNotEmpty()) item {
            val t0 = Dates.startOfDay(System.currentTimeMillis())
            val ordered = remember(s.recurring) { s.recurring.sortedWith(compareBy({ !it.active }, { it.next })) }
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    ordered.forEachIndexed { i, r ->
                        val days = ((Dates.startOfDay(r.next) - t0) / Dates.DAY).toInt()
                        val c = java.util.Calendar.getInstance().apply { timeInMillis = r.next }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { edit = PlanEdit.Rec(r) }.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            // Fecha como en un calendario: día grande, mes en mono.
                            Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${c.get(java.util.Calendar.DAY_OF_MONTH)}", style = T.big.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)),
                                    color = if (!r.active) p.faint else if (days <= 3) p.label else p.ink)
                                Text(Dates.short(r.next).substringAfter(' ').uppercase(), style = T.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)), color = p.muted)
                            }
                            Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(34.dp).background(p.line))
                            Column(Modifier.weight(1f)) {
                                Text(r.name, style = T.bodyM, color = if (r.active) p.ink else p.faint, maxLines = 1)
                                Text("${r.period.label} · ${if (!r.active) "pausado" else if (days <= 0) "hoy" else if (days == 1) "mañana" else "en $days días"}",
                                    style = T.small, color = if (r.active && days <= 3) p.warn else p.muted)
                            }
                            MoneyText(if (r.kind == Kind.INCOME) r.amount else -r.amount, T.num, if (r.kind == Kind.INCOME) p.accent else p.ink, sign = true)
                        }
                        if (i < ordered.size - 1) Box(Modifier.fillMaxWidth().padding(start = 64.dp, end = 10.dp).height(1.dp).background(p.line))
                    }
                }
            }
        }
        item {
            val v = remember(s) { Stats.survival(s) }
            val days = minOf(7, v.daysLeft)
            val f = s.settings.food
            val homeBudget = com.saerling.plata.data.Market.homeDay(f) * days
            val shop = remember(f, days) { com.saerling.plata.data.Market.shopping(days, homeBudget, f.prices, f.mainsAtHome, !f.breakfastOut) }
            SectionTitle("Mercado que rinde · $days días", "Precios") { edit = PlanEdit.Prices }
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        MoneyText(shop.total, T.big)
                        Text("  para lo que cocinas en casa", style = T.small, color = p.muted)
                    }
                    Text("Consumes unos ${money(shop.used, LocalHide.current)} en $days días; lo demás queda en la despensa.", style = T.small, color = p.muted)
                    Spacer(Modifier.height(10.dp))
                    shop.lines.forEach { l ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text("${l.packs} × ${l.item.name}", style = T.body, color = p.ink, modifier = Modifier.weight(1f))
                            Text(l.item.pack, style = T.small, color = p.faint, modifier = Modifier.padding(end = 10.dp))
                            Text(money(l.cost, LocalHide.current), style = T.num, color = p.ink)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("CON ESTO COCINAS", style = T.mono, color = p.label)
                    (shop.menu + listOfNotNull(shop.breakfast)).forEach { rc ->
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                            Text(rc.r.emoji, style = T.h2)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rc.r.name, style = T.bodyM, color = p.ink)
                                Text("${rc.r.portions} porciones · ${money(rc.perPortion, LocalHide.current)} el plato · dura ${rc.r.keepsDays} día${if (rc.r.keepsDays > 1) "s" else ""}", style = T.small, color = p.muted)
                                Text(rc.r.tip, style = T.small, color = p.faint)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val est = com.saerling.plata.data.Market.items.count { !it.verified }
                    Text("Precios del D1 leídos en d1.com.co el ${com.saerling.plata.data.Market.PRICES_DATE}; $est son estimados (los que no se veían en la página). Corrígelos con tu recibo y el plan se recalcula.", style = T.small, color = p.faint)
                }
            }
        }
        item { SectionTitle("Metas de ahorro", "Nueva") { edit = PlanEdit.Gol(Goal(name = "", emoji = "🎯", target = 0, saved = 0)) } }
        if (s.goals.isEmpty()) item { Text("Un viaje, un portátil, el fondo de emergencias. Ponle nombre y monto y ve sumando.", style = T.small, color = p.muted, modifier = Modifier.padding(4.dp)) }
        items(s.goals, key = { "g" + it.id }) { g ->
            Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { edit = PlanEdit.Contribute(g) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.emoji, style = T.h2)
                        Spacer(Modifier.width(10.dp))
                        Text(g.name, style = T.bodyM, color = p.ink, modifier = Modifier.weight(1f))
                        Text(if (g.target > 0) "${(g.saved * 100 / g.target).coerceAtMost(999)} %" else "", style = T.small, color = p.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    Bar(if (g.target > 0) g.saved.toFloat() / g.target else 0f)
                    Spacer(Modifier.height(8.dp))
                    Text("${money(g.saved, LocalHide.current)} de ${money(g.target, LocalHide.current)}" +
                        if (g.deadline > 0 && g.target > g.saved) {
                            val months = ((g.deadline - System.currentTimeMillis()) / (30 * Dates.DAY)).coerceAtLeast(1)
                            " · ahorra ${Money.short((g.target - g.saved) / months)} al mes"
                        } else "", style = T.small, color = p.muted)
                }
            }
        }
    }

    when (val e = edit) {
        null -> {}
        PlanEdit.Budget -> AmountDialog("Presupuesto por ciclo", "Déjalo en 0 para calcularlo con tus ingresos.", s.settings.budget, onDismiss = { edit = null }) { v -> a.settings { it.copy(budget = v) }; edit = null }
        is PlanEdit.Cat -> AmountDialog("Tope para ${e.c.name}", "Te aviso cuando llegues al 80 %.", e.c.budget, onDismiss = { edit = null }) { v -> a.saveCategory(e.c.copy(budget = v)); edit = null }
        is PlanEdit.Rec -> RecurringDialog(s, e.r, a) { edit = null }
        is PlanEdit.Gol -> GoalDialog(e.g, a) { edit = null }
        PlanEdit.Prices -> PricesDialog(s, a) { edit = null }
        is PlanEdit.Contribute -> AmountDialog("Abonar a ${e.g.name}", "Suma a lo ahorrado. Usa un número negativo para retirar.", 0, allowNegative = true, onDismiss = { edit = null },
            extra = { TextButton({ edit = PlanEdit.Gol(e.g) }) { Text("Editar meta") } }) { v -> a.saveGoal(e.g.copy(saved = (e.g.saved + v).coerceAtLeast(0))); edit = null }
    }
}

@Composable
fun AmountDialog(title: String, hint: String, initial: Long, allowNegative: Boolean = false, onDismiss: () -> Unit, extra: @Composable () -> Unit = {}, onSave: (Long) -> Unit) {
    val p = P
    var v by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    AlertDialog(onDismissRequest = onDismiss, containerColor = p.bg, title = { Text(title, style = T.sheet, color = p.ink) },
        text = {
            Column {
                Text(hint, style = T.small, color = p.muted)
                Spacer(Modifier.height(12.dp))
                Field(v, { n -> v = n.filter { it.isDigit() || (allowNegative && it == '-') }.take(13) }, "$0", number = true, style = T.big)
                Spacer(Modifier.height(4.dp))
                val n = v.toLongOrNull() ?: 0
                if (n != 0L) Text(Money.fmt(n), style = T.small, color = p.muted)
            }
        },
        confirmButton = { TextButton({ onSave(v.toLongOrNull() ?: 0) }) { Text("Guardar", color = p.accent) } },
        dismissButton = { Row { extra(); TextButton(onDismiss) { Text("Cancelar", color = p.muted) } } })
}

@Composable
private fun RecurringDialog(s: Snapshot, r: Recurring, a: Actions, onClose: () -> Unit) {
    val p = P
    var name by remember { mutableStateOf(r.name) }
    var amount by remember { mutableStateOf(if (r.amount > 0) r.amount.toString() else "") }
    var kind by remember { mutableStateOf(r.kind) }
    var period by remember { mutableStateOf(r.period) }
    var cat by remember { mutableStateOf(r.category) }
    var auto by remember { mutableStateOf(r.autoAdd) }
    var days by remember { mutableStateOf(((r.next - Dates.startOfDay(System.currentTimeMillis())) / Dates.DAY).coerceAtLeast(0).toString()) }
    AlertDialog(onDismissRequest = onClose, containerColor = p.bg, title = { Text(if (r.id == 0L) "Nuevo pago programado" else r.name, style = T.sheet, color = p.ink, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        text = {
            Column {
                Segmented(listOf("Gasto", "Ingreso"), kind.ordinal) { kind = Kind.entries[it] }
                Spacer(Modifier.height(10.dp))
                Field(name, { name = it }, "Nombre (Netflix, arriendo…)")
                Spacer(Modifier.height(8.dp))
                Field(amount, { v -> amount = v.filter { it.isDigit() }.take(12) }, "Monto", number = true)
                Spacer(Modifier.height(8.dp))
                Field(days, { v -> days = v.filter { it.isDigit() }.take(3) }, "¿En cuántos días es el próximo?", number = true)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Period.entries.forEach { Chip(it.label, it == period, { period = it }) }
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.cats.filter { it.kind == kind }.take(10).forEach { Chip(it.name, it.name == cat, { cat = it.name }, it.emoji) }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Registrarlo solo, sin preguntar", style = T.small, color = p.ink, modifier = Modifier.weight(1f))
                    Switch(auto, { auto = it }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
                }
            }
        },
        confirmButton = {
            TextButton({
                val v = amount.toLongOrNull() ?: 0
                if (name.isNotBlank() && v > 0) {
                    a.saveRecurring(r.copy(name = name.trim(), amount = v, kind = kind, period = period, category = cat, autoAdd = auto,
                        next = Dates.startOfDay(System.currentTimeMillis()) + (days.toLongOrNull() ?: 0) * Dates.DAY + 9 * 3_600_000L))
                    onClose()
                } else a.toast("Escribe nombre y monto")
            }) { Text("Guardar", color = p.accent) }
        },
        dismissButton = {
            Row {
                if (r.id != 0L) TextButton({ a.deleteRecurring(r.id); onClose() }) { Text("Borrar", color = p.expense) }
                TextButton(onClose) { Text("Cancelar", color = p.muted) }
            }
        })
}

@Composable
private fun GoalDialog(g: Goal, a: Actions, onClose: () -> Unit) {
    val p = P
    var name by remember { mutableStateOf(g.name) }
    var emoji by remember { mutableStateOf(g.emoji) }
    var target by remember { mutableStateOf(if (g.target > 0) g.target.toString() else "") }
    var months by remember { mutableStateOf(if (g.deadline > 0) ((g.deadline - System.currentTimeMillis()) / (30 * Dates.DAY)).coerceAtLeast(1).toString() else "") }
    AlertDialog(onDismissRequest = onClose, containerColor = p.bg, title = { Text(if (g.id == 0L) "Nueva meta" else g.name, style = T.sheet, color = p.ink, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("🎯", "✈️", "💻", "🏠", "🚗", "🎓", "🛟", "🎁").forEach { e ->
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (e == emoji) p.surface2 else androidx.compose.ui.graphics.Color.Transparent).clickable { emoji = e }, contentAlignment = Alignment.Center) { Text(e) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Field(name, { name = it }, "Nombre de la meta")
                Spacer(Modifier.height(8.dp))
                Field(target, { v -> target = v.filter { it.isDigit() }.take(12) }, "Monto objetivo", number = true)
                Spacer(Modifier.height(8.dp))
                Field(months, { v -> months = v.filter { it.isDigit() }.take(3) }, "¿En cuántos meses? (opcional)", number = true)
            }
        },
        confirmButton = {
            TextButton({
                val t = target.toLongOrNull() ?: 0
                if (name.isNotBlank() && t > 0) {
                    a.saveGoal(g.copy(name = name.trim(), emoji = emoji, target = t, deadline = months.toLongOrNull()?.let { System.currentTimeMillis() + it * 30 * Dates.DAY } ?: 0))
                    onClose()
                } else a.toast("Escribe nombre y monto")
            }) { Text("Guardar", color = p.accent) }
        },
        dismissButton = {
            Row {
                if (g.id != 0L) TextButton({ a.deleteGoal(g.id); onClose() }) { Text("Borrar", color = p.expense) }
                TextButton(onClose) { Text("Cancelar", color = p.muted) }
            }
        })
}


@Composable
private fun PricesDialog(s: Snapshot, a: Actions, onClose: () -> Unit) {
    val p = P
    val list = remember(s.settings.prices) { com.saerling.plata.data.Market.priced(s.settings.prices) }
    val edits = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    AlertDialog(onDismissRequest = onClose, containerColor = p.bg, title = { Text("Precios de tu tienda", style = T.sheet, color = p.ink) },
        text = {
            LazyColumn(Modifier.height(420.dp)) {
                items(list, key = { it.id }) { i ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(i.name, style = T.bodyM, color = p.ink)
                            Text(i.pack + if (i.verified) " · D1" else " · estimado", style = T.small, color = p.faint)
                        }
                        Box(Modifier.width(120.dp)) { Field(edits[i.id] ?: i.price.toString(), { v -> edits[i.id] = v.filter { it.isDigit() }.take(8) }, "$", number = true) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                val merged = s.settings.prices.toMutableMap()
                edits.forEach { (k, v) -> v.toLongOrNull()?.takeIf { it > 0 }?.let { merged[k] = it } }
                a.settings { it.copy(prices = merged) }; onClose()
            }) { Text("Guardar", color = p.accent) }
        },
        dismissButton = {
            Row {
                TextButton({ a.settings { it.copy(prices = emptyMap()) }; onClose() }) { Text("Restaurar", color = p.muted) }
                TextButton(onClose) { Text("Cancelar", color = p.muted) }
            }
        })
}

/** Anillo del presupuesto: cuánto del ciclo ya se gastó, con el porcentaje en el centro. */
@Composable
private fun BudgetRing(pct: Float, modifier: Modifier) {
    val p = P
    val a by androidx.compose.animation.core.animateFloatAsState(pct.coerceIn(0f, 1f), androidx.compose.animation.core.tween(900, easing = Smooth), label = "bring")
    val color = when { pct >= 1f -> p.expense; pct >= 0.8f -> p.warn; else -> p.accent }
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val sw = 9.dp.toPx()
            val r = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
            val o = androidx.compose.ui.geometry.Offset(sw / 2, sw / 2)
            drawArc(p.surface2, 135f, 270f, false, o, r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            if (a > 0f) drawArc(color, 135f, 270f * a, false, o, r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(pct * 100).toInt()}%", style = T.big, color = p.ink)
            Text("USADO", style = T.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)), color = p.muted)
        }
    }
}
