@file:OptIn(ExperimentalLayoutApi::class)

package com.saerling.plata.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.Stats
import com.saerling.plata.data.Tx
import com.saerling.plata.data.Verdict
import com.saerling.plata.detect.BankParser
import com.saerling.plata.detect.Draft
import com.saerling.plata.detect.QuickParser

@Composable
fun AddCard(s: Snapshot, a: Actions, o: Overlay.Add, close: () -> Unit) {
    var mode by remember { mutableIntStateOf(if (o.smart) 0 else 1) }
    CardHead("Registrar", close)
    Segmented(listOf("Registro inteligente", "Manual"), mode) { mode = it }
    Spacer(Modifier.height(14.dp))
    if (mode == 0) SmartAdd(s, a, o.text, close) else TxForm(s, a, null, o.kind, close)
}

@Composable
private fun SmartAdd(s: Snapshot, a: Actions, initial: String, close: () -> Unit) {
    val p = P; val view = LocalView.current
    var text by remember(initial) { mutableStateOf(initial) }
    var photo by remember { mutableStateOf<Draft?>(null) }
    val drafts = remember(text, photo) {
        val bank = if (text.length > 20) BankParser.parse("compartido", null, null, text) else null
        val fromText = if (bank != null) listOf(Draft(bank.amount, bank.kind, bank.merchant.ifBlank { bank.bank }, System.currentTimeMillis()))
        else QuickParser.parse(text)
        (listOfNotNull(photo) + fromText).map { it.copy(category = it.category ?: a.guess(it.text, it.kind)) }
    }
    Field(text, { text = it }, "almuerzo 18000\nuber 12.500 ayer\n+ salario 2,5M", minLines = 3)
    Spacer(Modifier.height(8.dp))
    Text("Varios a la vez, uno por línea o con comas. Entiendo «18k», «2,5M», «ayer», «el lunes» y «+» para ingresos.", style = T.small, color = p.muted, modifier = Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton("Dictar", Modifier.weight(1f), primary = false, icon = Ico.Mic) { a.voice { heard -> text = (text.trimEnd() + "\n" + heard).trim() } }
        PillButton("Recibo", Modifier.weight(1f), primary = false, icon = Ico.Camera) { a.photo(false) { photo = it ?: photo } }
        IconBtn(Ico.Image, "Elegir foto de la galería", bg = p.surface2) { a.photo(true) { photo = it ?: photo } }
    }
    if (drafts.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Text("ASÍ LO ENTENDÍ", style = T.mono, color = p.label)
        Spacer(Modifier.height(8.dp))
        Panel(Modifier.fillMaxWidth(), pad = 0.dp) {
            val p = P
            Column {
                drafts.forEachIndexed { i, d ->
                    if (i > 0) Hairline(start = 58.dp, end = 12.dp)
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val cat = d.category.orEmpty()
                        CatDot(s.cat(cat), 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.text.ifBlank { cat }, style = T.bodyM, maxLines = 1)
                            Text("$cat · ${Dates.dayLabel(d.ts)}", style = T.small, color = p.muted, maxLines = 1)
                        }
                        Text(Money.fmt(if (d.kind == Kind.INCOME) d.amount else -d.amount, true), style = T.num, color = if (d.kind == Kind.INCOME) p.good else p.ink)
                        if (d.amount == photo?.amount && i == 0) IconBtn(Ico.Close, "Quitar el recibo", tint = p.muted, size = 40.dp) { photo = null }
                    }
                }
            }
        }
    }
    CardFoot { PillButton(if (drafts.size > 1) "Agregar ${drafts.size} movimientos" else "Agregar", Modifier.fillMaxWidth()) {
        if (drafts.isEmpty()) { Vibra.error(view); a.toast("Escribe al menos un monto") } else {
            Vibra.guarda(view)
            a.addDrafts(drafts, if (photo != null && drafts.size == 1) Source.PHOTO else Source.TEXT); close()
        }
    } }
}

@Composable
fun EditCard(s: Snapshot, a: Actions, t: Tx, close: () -> Unit) {
    CardHead(if (t.pending) "¿Lo agrego?" else "Movimiento", close)
    TxForm(s, a, t, t.kind, close)
}

/** Mantener presionado: el detalle completo del movimiento y qué hacer con él, sin salir de la lista. */
@Composable
fun PeekCard(s: Snapshot, a: Actions, t: Tx, close: () -> Unit) {
    val p = P
    CardHead(t.title, close)
    MoneyText(t.signed, T.hero, if (t.kind == Kind.INCOME) p.good else p.ink, sign = true)
    Spacer(Modifier.height(6.dp))
    val rows = listOfNotNull(
        t.category, "${Dates.dayLabel(t.ts)}, ${Dates.time(t.ts)}",
        listOf(t.account, t.method, t.source.label).filter { it.isNotBlank() }.joinToString(" · "), t.note.takeIf { it.isNotBlank() && it != t.title },
    )
    rows.forEach { Text(it, style = T.small, color = p.muted) }
    // En lo que va del ciclo, con el mismo comercio.
    if (t.merchant.isNotBlank()) {
        val n = remember(s.txs, t) { val from = Dates.cycleStart(System.currentTimeMillis(), s.settings.cycleDay); s.txs.filter { !it.pending && it.ts >= from && it.kind == t.kind && it.merchant.equals(t.merchant, true) } }
        if (n.size > 1) Text("${n.size} veces este ciclo, ${money(n.sumOf { it.amount }, LocalHide.current)} en total", style = T.small, color = p.muted)
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton("Repetir", Modifier.weight(1f), primary = false, icon = Ico.Repeat) { repeatToday(a, t); close() }
        IconBtn(Ico.Trash, "Borrar", tint = p.expense, bg = p.surface2) { deleteWithUndo(a, t); close() }
        PillButton("Editar", Modifier.weight(1f), icon = Ico.Pencil) { Next.edit = t; close() }
    }
}

@Composable
fun TxForm(s: Snapshot, a: Actions, initial: Tx?, kind0: Kind, close: () -> Unit) {
    val p = P; val view = LocalView.current
    var kind by remember(initial) { mutableStateOf(initial?.kind ?: kind0) }
    var amount by remember(initial) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var merchant by remember(initial) { mutableStateOf(initial?.merchant ?: "") }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }
    var cat by remember(initial) { mutableStateOf(initial?.category ?: "") }
    var ts by remember(initial) { mutableLongStateOf(initial?.ts ?: System.currentTimeMillis()) }
    var picking by remember { mutableStateOf(false) }
    val value = amount.toLongOrNull() ?: 0
    val guessed = remember(merchant, kind) { if (merchant.length >= 3) a.guess(merchant, kind) else null }
    val effectiveCat = cat.ifBlank { guessed ?: if (kind == Kind.INCOME) "Otros ingresos" else "Otros" }

    Segmented(listOf("Gasto", "Ingreso"), kind.ordinal) { kind = Kind.entries[it]; if (s.catMap[cat]?.kind != kind) cat = "" }
    Spacer(Modifier.height(14.dp))
    Field(amount, { v -> amount = v.filter { it.isDigit() }.trimStart('0').take(12) }, "$0", style = T.hero, pesos = true, center = true, bg = Color.Transparent)
    Spacer(Modifier.height(8.dp))
    Field(merchant, { merchant = it }, if (kind == Kind.INCOME) "¿De dónde vino?" else "¿Dónde o en qué?")
    Spacer(Modifier.height(16.dp))
    Text("CATEGORÍA", style = T.mono, color = p.label)
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        s.cats.filter { it.kind == kind }.forEach { c -> Chip(c.name, c.name == effectiveCat, { cat = c.name }, c.emoji) }
    }
    Spacer(Modifier.height(16.dp))
    Text("FECHA", style = T.mono, color = p.label)
    Spacer(Modifier.height(10.dp))
    val now = System.currentTimeMillis()
    val today = Dates.startOfDay(now); val yesterday = Dates.startOfDay(today - Dates.DAY / 2)
    val day = Dates.startOfDay(ts)
    val other = day != today && day != yesterday
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Hoy", day == today, { ts = now; picking = false })
        Chip("Ayer", day == yesterday, { ts = now - Dates.DAY; picking = false })
        Chip(if (other) Dates.dayLabel(ts) else "Otra fecha", other, { picking = !picking })
    }
    // Al cambiar de día se conserva la hora.
    if (picking) MonthPicker(ts, now) { d -> ts = d + (ts - day); picking = false }
    Spacer(Modifier.height(14.dp))
    Field(note, { note = it }, "Nota (opcional)")
    if (initial != null && initial.raw.isNotBlank()) {
        Spacer(Modifier.height(16.dp))
        Text("AVISO DEL BANCO", style = T.mono, color = p.label)
        Spacer(Modifier.height(8.dp))
        Text(initial.raw, style = T.small, color = p.muted, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface2).padding(12.dp), maxLines = 8)
    }
    CardFoot { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (initial != null) IconBtn(Ico.Trash, "Borrar", tint = p.expense, bg = p.surface2) { deleteWithUndo(a, initial); close() }
        PillButton(if (initial?.pending == true) "Confirmar" else "Guardar", Modifier.weight(1f)) {
            if (value <= 0) { Vibra.error(view); a.toast("Escribe el monto"); return@PillButton }
            Vibra.guarda(view)
            val base = initial ?: Tx(amount = value, kind = kind, category = effectiveCat)
            a.save(base.copy(amount = value, kind = kind, category = effectiveCat, merchant = merchant.trim(), note = note.trim(), ts = ts, pending = false))
            close()
        }
    } }
}

/** Fondo de emergencia: apartar, usar, meta y porcentaje automático de cada ingreso. */
@Composable
fun FundScreen(s: Snapshot, a: Actions, now: Long, close: () -> Unit) {
    val p = P; val view = LocalView.current
    val e = remember(s, now) { s.today(now) }.fund
    var mode by remember { mutableIntStateOf(0) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf(false) }
    val hide = LocalHide.current
    Box(Modifier.imePadding()) {
        Screen("Fondo de emergencia", "Para imprevistos: salud, un daño, quedarte sin ingresos.", onBack = close, bottom = 48.dp) {
            item {
                Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        CountingMoney(e.balance, T.hero, p.ink)
                        Text(
                            if (e.avgMonth > 0) "Cubre ${String.format(java.util.Locale("es"), "%.1f", e.months)} meses de tus gastos (${money(e.avgMonth, hide)} al mes)"
                            else "Registra unos días de gastos y te digo cuántos meses cubre",
                            style = T.small, color = p.muted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Ring(e.pct, 72.dp, 7.dp, p.good)
                }
                Spacer(Modifier.height(8.dp))
                Panel(Modifier.fillMaxWidth(), onClick = { editTarget = true }) {
                    val p = P
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Meta", style = T.small, color = p.muted)
                            Text(money(e.target, hide), style = T.num)
                        }
                        Text(if (s.settings.fundTarget > 0) "Cambiar" else "Sugerida: 3 meses", style = T.smallM, color = p.brand)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Segmented(listOf("Apartar", "Usar"), mode) { mode = it }
                Spacer(Modifier.height(10.dp))
                Field(amount, { v -> amount = v.filter { it.isDigit() }.take(12) }, "Monto", pesos = true, style = T.big)
                Spacer(Modifier.height(8.dp))
                Field(note, { note = it }, if (mode == 0) "Nota (opcional)" else "¿Para qué emergencia?")
                Spacer(Modifier.height(10.dp))
                PillButton(if (mode == 0) "Apartar al fondo" else "Usar del fondo", Modifier.fillMaxWidth()) {
                    val v = amount.toLongOrNull() ?: 0
                    when {
                        v <= 0 -> { Vibra.error(view); a.toast("Escribe el monto") }
                        mode == 1 && v > e.balance -> { Vibra.error(view); a.toast(if (s.settings.hideAmounts) "El fondo no tiene tanto" else "El fondo tiene ${Money.fmt(e.balance)}") }
                        else -> { Vibra.guarda(view); a.addFund(if (mode == 0) v else -v, note.trim().ifBlank { if (mode == 0) "Aporte" else "Emergencia" }); amount = ""; note = "" }
                    }
                }
                SectionTitle("Apartar solo de cada ingreso")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 5, 10, 15, 20).forEach { pct -> Chip(if (pct == 0) "No" else "$pct %", s.settings.fundPct == pct, { a.settings { it.copy(fundPct = pct) } }) }
                }
                Spacer(Modifier.height(10.dp))
                Text("Cuando confirmes un ingreso, Plata suma ese porcentaje al fondo.", style = T.small, color = p.muted, modifier = Modifier.padding(horizontal = 4.dp))
                if (s.fund.isNotEmpty()) SectionTitle("Historial")
            }
            items(s.fund, key = { it.id }) { m ->
                Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.note.ifBlank { if (m.amount > 0) "Aporte" else "Retiro" }, style = T.bodyM, maxLines = 1)
                        Text(Dates.dayLabel(m.ts), style = T.small, color = p.muted)
                    }
                    Text(money(m.amount, hide, true), style = T.num, color = if (m.amount > 0) p.good else p.expense)
                    IconBtn(Ico.Close, "Quitar movimiento del fondo", tint = p.muted) { a.deleteFund(m.id); Notice.show("Quitaste ${m.note.ifBlank { "un movimiento" }}", "Deshacer") { a.restoreFund(m) } }
                }
                Hairline(start = 4.dp)
            }
        }
    }
    if (editTarget) Grow({ editTarget = false }) { c ->
        AmountCard("Meta del fondo", "Lo usual es de 3 a 6 meses de gastos: ${money(e.suggested, hide)} a ${money(e.avgMonth * 6, hide)}. Deja 0 para la sugerida.", s.settings.fundTarget, c) { v -> a.settings { it.copy(fundTarget = v) } }
    }
}

/** Simulador: antes de un gasto grande, cómo quedarían la comida, los pasajes y lo libre hasta el corte. */
@Composable
fun SimulateCard(s: Snapshot, now: Long, close: () -> Unit) {
    val p = P
    var amount by remember { mutableStateOf("") }
    val v = amount.toLongOrNull() ?: 0
    val before = remember(s, now) { s.today(now) }.plan
    val after = remember(s, v, now) { if (v == 0L) before else Stats.survival(s, v, now) }
    val hide = LocalHide.current
    CardHead("¿Y si gasto…?", close, "Escribe el monto y te digo cómo queda el resto del mes, poniendo primero lo necesario.")
    Field(amount, { n -> amount = n.filter { it.isDigit() }.take(12) }, "$0", pesos = true, style = T.big)
    Spacer(Modifier.height(12.dp))
    if (!before.known) { Text("Aún no sé cuánta plata tienes este ciclo. Registra tu ingreso o fija tu presupuesto en Plan.", color = p.muted); return }
    Panel(Modifier.fillMaxWidth()) {
        val p = P
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row { Spacer(Modifier.weight(1f)); listOf("AHORA", "DESPUÉS").forEach { Text(it, style = T.axis, color = p.muted, modifier = Modifier.width(92.dp), textAlign = TextAlign.End) } }
            Compare("Hoy puedes gastar", before.today, after.today, hide)
            Compare("Comida al día", before.foodDay, after.foodDay, hide)
            Compare("Libre al día", before.freeDay, after.freeDay, hide)
            Compare(if (before.payday > 0) "Libre hasta el pago" else "Libre hasta el corte", maxOf(0L, before.free), maxOf(0L, after.free), hide)
        }
    }
    if (v > 0) {
        Spacer(Modifier.height(14.dp))
        val tone = when (after.verdict) { Verdict.OK -> p.good; Verdict.TIGHT -> p.warn; Verdict.SHORT -> p.expense }
        val verdict = remember(s, v, now) { Asistente.canSpend(s, v, now) }
        Text(if (hide) when (after.verdict) { Verdict.OK -> "Sí puedes: lo necesario sigue cubierto."; Verdict.TIGHT -> "Puedes, pero quedas justo ${Asistente.until(after)}."; Verdict.SHORT -> "Mejor no: no cubrirías lo necesario." } else verdict, color = tone)
    }
    if (before.free > 0) {
        Spacer(Modifier.height(10.dp))
        Text("Lo máximo que puedes gastar sin tocar lo necesario: ${money(before.free, hide)}.", style = T.small, color = p.muted)
    }
}

@Composable
private fun Compare(label: String, a: Long, b: Long, hide: Boolean) {
    val p = P
    // Las cifras de ocho dígitos se abrevian para que no se corten.
    fun m(v: Long) = if (!hide && kotlin.math.abs(v) >= 10_000_000) Money.short(v) else money(v, hide)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Text(m(a), style = T.small, color = p.muted, modifier = Modifier.width(92.dp), textAlign = TextAlign.End, maxLines = 1)
        Text(m(b), style = T.num, color = if (b < a) p.expense else p.ink, modifier = Modifier.width(92.dp), textAlign = TextAlign.End, maxLines = 1)
    }
}
