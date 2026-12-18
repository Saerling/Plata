@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx
import com.saerling.plata.detect.BankParser
import com.saerling.plata.detect.Draft
import com.saerling.plata.detect.QuickParser

@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val p = P
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.bg, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(CircleShape).background(p.line)) }) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 18.dp)) {
            content()
        }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, style: TextStyle = T.body, minLines: Int = 1, number: Boolean = false) {
    val p = P
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface).padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(hint, style = style, color = p.faint)
        BasicTextField(value, onChange, textStyle = style.copy(color = p.ink), cursorBrush = SolidColor(p.accent), minLines = minLines,
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(p.surface2).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).clip(CircleShape).background(if (i == selected) p.surface else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { onSelect(i) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(o, style = T.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = if (i == selected) p.ink else p.muted)
            }
        }
    }
}

@Composable
fun AddSheet(s: Snapshot, a: Actions, o: Overlay.Add, onDismiss: () -> Unit) {
    var mode by remember { mutableStateOf(if (o.smart) 0 else 1) }
    Sheet(onDismiss) {
        Segmented(listOf("Registro inteligente", "Manual"), mode) { mode = it }
        Spacer(Modifier.height(16.dp))
        if (mode == 0) SmartAdd(s, a, o.text, onDismiss) else TxForm(s, a, null, o.kind, onDismiss)
    }
}

@Composable
private fun SmartAdd(s: Snapshot, a: Actions, initial: String, onDone: () -> Unit) {
    val p = P
    var text by remember { mutableStateOf(initial) }
    var photo by remember { mutableStateOf<Draft?>(null) }
    val drafts = remember(text, photo) {
        val bank = if (text.length > 20) BankParser.parse("compartido", null, null, text) else null
        val fromText = if (bank != null) listOf(Draft(bank.amount, bank.kind, bank.merchant.ifBlank { bank.bank }, System.currentTimeMillis()))
        else QuickParser.parse(text)
        (listOfNotNull(photo) + fromText).map { it.copy(category = it.category ?: a.guess(it.text, it.kind)) }
    }
    Text("Escribe o pega varios a la vez", style = T.sheet, color = p.ink)
    Spacer(Modifier.height(4.dp))
    Text("Un movimiento por línea o separados por comas. Entiendo «18k», «2,5M», «ayer», «el lunes» y «+» para ingresos.", style = T.small, color = p.muted)
    Spacer(Modifier.height(12.dp))
    Field(text, { text = it }, "almuerzo 18000\nuber 12.500 ayer\n+ salario 2,5M", minLines = 4)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton("Dictar", Modifier.weight(1f), primary = false, icon = Icons.Rounded.Mic) { a.voice { heard -> text = (text.trimEnd() + "\n" + heard).trim() } }
        PillButton("Recibo", Modifier.weight(1f), primary = false, icon = Icons.Rounded.CameraAlt) { a.photo(false) { photo = it } }
        IconBtn(Icons.Rounded.Image, "Elegir foto de la galería", bg = p.surface2) { a.photo(true) { photo = it } }
    }
    if (drafts.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Text("ASÍ LO ENTENDÍ", style = T.mono, color = p.label)
        Spacer(Modifier.height(6.dp))
        Panel(Modifier.fillMaxWidth(), pad = 8.dp) {
            Column {
                drafts.forEach { d ->
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CatDot(s.cat(d.category!!), 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.text.ifBlank { d.category }, style = T.bodyM, color = p.ink, maxLines = 1)
                            Text(d.category + " · " + Dates.dayLabel(d.ts), style = T.small, color = p.muted)
                        }
                        Text(Money.fmt(if (d.kind == Kind.INCOME) d.amount else -d.amount, true), style = T.num, color = if (d.kind == Kind.INCOME) p.accent else p.ink)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    PillButton(if (drafts.size > 1) "Agregar ${drafts.size} movimientos" else "Agregar", Modifier.fillMaxWidth(), icon = Icons.Rounded.AutoAwesome) {
        if (drafts.isEmpty()) a.toast("Escribe al menos un monto") else {
            a.addDrafts(drafts, if (photo != null && drafts.size == 1) Source.PHOTO else Source.TEXT); onDone()
        }
    }
}

@Composable
fun EditSheet(s: Snapshot, a: Actions, t: Tx, onDismiss: () -> Unit) {
    Sheet(onDismiss) { TxForm(s, a, t, t.kind, onDismiss) }
}

@Composable
fun TxForm(s: Snapshot, a: Actions, initial: Tx?, kind0: Kind, onDone: () -> Unit) {
    val p = P
    var kind by remember(initial) { mutableStateOf(initial?.kind ?: kind0) }
    var amount by remember(initial) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var merchant by remember(initial) { mutableStateOf(initial?.merchant ?: "") }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }
    var cat by remember(initial) { mutableStateOf(initial?.category ?: "") }
    var ts by remember(initial) { mutableLongStateOf(initial?.ts ?: System.currentTimeMillis()) }
    var picking by remember { mutableStateOf(false) }
    val value = amount.filter { it.isDigit() }.toLongOrNull() ?: 0
    val guessed = remember(merchant, kind) { if (merchant.length >= 3) a.guess(merchant, kind) else null }
    val effectiveCat = cat.ifBlank { guessed ?: if (kind == Kind.INCOME) "Otros ingresos" else "Otros" }

    Segmented(listOf("Gasto", "Ingreso"), kind.ordinal) { kind = Kind.entries[it]; if (s.catMap[cat]?.kind != kind) cat = "" }
    Spacer(Modifier.height(18.dp))
    Text(if (value == 0L) "$0" else Money.fmt(value), style = T.hero.copy(fontSize = 46.sp, textAlign = TextAlign.Center),
        color = if (value == 0L) p.faint else if (kind == Kind.INCOME) p.accent else p.ink, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    Field(amount, { v -> amount = v.filter { it.isDigit() }.take(12) }, "Monto", number = true)
    Spacer(Modifier.height(8.dp))
    Field(merchant, { merchant = it }, if (kind == Kind.INCOME) "¿De dónde vino?" else "¿Dónde o en qué?")
    Spacer(Modifier.height(16.dp))
    Text("CATEGORÍA", style = T.mono, color = p.label)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        s.cats.filter { it.kind == kind }.forEach { c -> Chip(c.name, c.name == effectiveCat, { cat = c.name }, c.emoji) }
    }
    Spacer(Modifier.height(16.dp))
    Text("FECHA", style = T.mono, color = p.label)
    Spacer(Modifier.height(8.dp))
    val today = Dates.startOfDay(System.currentTimeMillis())
    val day = Dates.startOfDay(ts)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip("Hoy", day == today, { ts = System.currentTimeMillis() })
        Chip("Ayer", day == today - Dates.DAY, { ts = System.currentTimeMillis() - Dates.DAY })
        Chip(if (day < today - Dates.DAY) Dates.short(ts) else "Otra fecha", day < today - Dates.DAY, { picking = true })
    }
    Spacer(Modifier.height(12.dp))
    Field(note, { note = it }, "Nota (opcional)")
    if (initial?.raw?.isNotBlank() == true) {
        Spacer(Modifier.height(12.dp))
        Text("AVISO DEL BANCO", style = T.mono, color = p.label)
        Spacer(Modifier.height(4.dp))
        Text(initial.raw, style = T.small, color = p.muted, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(12.dp).heightIn(max = 120.dp))
    }
    Spacer(Modifier.height(18.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (initial != null) IconBtn(Icons.Rounded.DeleteOutline, "Borrar", tint = p.expense, bg = p.surface2) { a.delete(initial); onDone() }
        PillButton(if (initial?.pending == true) "Confirmar" else "Guardar", Modifier.weight(1f)) {
            if (value <= 0) { a.toast("Escribe el monto"); return@PillButton }
            val base = initial ?: Tx(amount = value, kind = kind, category = effectiveCat)
            a.save(base.copy(amount = value, kind = kind, category = effectiveCat, merchant = merchant.trim(), note = note.trim(), ts = ts, pending = false))
            onDone()
        }
    }
    if (picking) {
        val st = rememberDatePickerState(initialSelectedDateMillis = ts)
        DatePickerDialog(onDismissRequest = { picking = false }, confirmButton = {
            TextButton({ st.selectedDateMillis?.let { ts = it + 12 * 3_600_000L }; picking = false }) { Text("Listo") }
        }) { DatePicker(st) }
    }
}

/** Fondo de emergencia: apartar, usar, meta y porcentaje automático de cada ingreso. */
@Composable
fun FundSheet(s: Snapshot, a: Actions, onDismiss: () -> Unit) {
    val p = P
    val e = remember(s.fund, s.txs, s.settings) { com.saerling.plata.data.Stats.emergency(s) }
    var mode by remember { mutableStateOf(0) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf(false) }
    val hide = LocalHide.current
    Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, null, tint = p.accent)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Fondo de emergencia", style = T.sheet, color = p.ink)
                Text("Para imprevistos: salud, un daño, quedarte sin ingresos.", style = T.small, color = p.muted)
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CountingMoney(e.balance, T.hero, p.ink)
                Text(
                    if (e.avgMonth > 0) "Cubre ${String.format(java.util.Locale("es"), "%.1f", e.months)} meses de tus gastos (${money(e.avgMonth, hide)} al mes)"
                    else "Registra unos días de gastos y te digo cuántos meses cubre",
                    style = T.small, color = p.muted,
                )
            }
            Ring(e.pct, 66.dp, 7.dp)
        }
        Spacer(Modifier.height(14.dp))
        Panel(Modifier.fillMaxWidth(), pad = 14.dp, onClick = { editTarget = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Meta", style = T.small, color = p.muted)
                    Text(money(e.target, hide), style = T.num, color = p.ink)
                }
                Text(if (s.settings.fundTarget > 0) "Cambiar" else "Sugerida: 3 meses", style = T.small, color = p.accent)
            }
        }
        Spacer(Modifier.height(18.dp))
        Segmented(listOf("Apartar", "Usar"), mode) { mode = it }
        Spacer(Modifier.height(10.dp))
        Field(amount, { v -> amount = v.filter { it.isDigit() }.take(12) }, "Monto", number = true, style = T.big)
        Spacer(Modifier.height(8.dp))
        Field(note, { note = it }, if (mode == 0) "Nota (opcional)" else "¿Para qué emergencia?")
        Spacer(Modifier.height(10.dp))
        PillButton(if (mode == 0) "Apartar al fondo" else "Usar del fondo", Modifier.fillMaxWidth()) {
            val v = amount.toLongOrNull() ?: 0
            when {
                v <= 0 -> a.toast("Escribe el monto")
                mode == 1 && v > e.balance -> a.toast("El fondo tiene ${Money.fmt(e.balance)}")
                else -> { a.addFund(if (mode == 0) v else -v, note.trim().ifBlank { if (mode == 0) "Aporte" else "Emergencia" }); amount = ""; note = "" }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("APARTAR SOLO DE CADA INGRESO", style = T.mono, color = p.label)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 5, 10, 15, 20).forEach { pct -> Chip(if (pct == 0) "No" else "$pct %", s.settings.fundPct == pct, { a.settings { it.copy(fundPct = pct) } }) }
        }
        Spacer(Modifier.height(4.dp))
        Text("Cuando confirmes un ingreso, Plata suma ese porcentaje al fondo.", style = T.small, color = p.faint)
        if (s.fund.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("HISTORIAL", style = T.mono, color = p.label)
            Spacer(Modifier.height(4.dp))
            s.fund.take(15).forEach { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.note.ifBlank { if (m.amount > 0) "Aporte" else "Retiro" }, style = T.bodyM, color = p.ink, maxLines = 1)
                        Text(Dates.dayLabel(m.ts), style = T.small, color = p.faint)
                    }
                    Text(money(m.amount, hide, true), style = T.num, color = if (m.amount > 0) p.accent else p.expense)
                    IconBtn(Icons.Rounded.Close, "Quitar movimiento del fondo", tint = p.faint) { a.deleteFund(m.id) }
                }
            }
        }
    }
    if (editTarget) AmountDialog("Meta del fondo", "Lo usual es de 3 a 6 meses de gastos: ${Money.fmt(e.suggested)} a ${Money.fmt(e.avgMonth * 6)}. Deja 0 para la sugerida.", s.settings.fundTarget,
        onDismiss = { editTarget = false }) { v -> a.settings { it.copy(fundTarget = v) }; editTarget = false }
}


/** Simulador: antes de un gasto grande, cómo quedarían la comida, los pasajes y lo libre hasta el corte. */
@Composable
fun SimulateSheet(s: Snapshot, a: Actions, onDismiss: () -> Unit) {
    val p = P
    var amount by remember { mutableStateOf("") }
    val v = amount.toLongOrNull() ?: 0
    val before = remember(s) { com.saerling.plata.data.Stats.survival(s) }
    val after = remember(s, v) { com.saerling.plata.data.Stats.survival(s, v) }
    val hide = LocalHide.current
    Sheet(onDismiss) {
        Text("¿Y si gasto…?", style = T.sheet, color = p.ink)
        Text("Escribe el monto y te digo cómo queda el resto del mes, poniendo primero lo necesario.", style = T.small, color = p.muted)
        Spacer(Modifier.height(14.dp))
        Field(amount, { n -> amount = n.filter { it.isDigit() }.take(12) }, "$0", number = true, style = T.big)
        Spacer(Modifier.height(16.dp))
        Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row { Text("", modifier = Modifier.weight(1f)); Text("Ahora", style = T.label, color = p.faint, modifier = Modifier.width(96.dp), textAlign = TextAlign.End); Text("Después", style = T.label, color = p.faint, modifier = Modifier.width(96.dp), textAlign = TextAlign.End) }
                Compare("Hoy puedes gastar", before.today, after.today, hide)
                Compare("🍲 Comida al día", before.foodDay, after.foodDay, hide)
                Compare("✨ Libre al día", before.freeDay, after.freeDay, hide)
                Compare(if (before.payday > 0) "Libre hasta el pago" else "Libre hasta el corte", maxOf(0L, before.free), maxOf(0L, after.free), hide)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (v > 0) {
            val tone = when (after.verdict) { com.saerling.plata.data.Verdict.OK -> p.accent; com.saerling.plata.data.Verdict.TIGHT -> p.warn; else -> p.expense }
            val verdict = remember(s, v) { com.saerling.plata.data.Asistente.canSpend(s, v, System.currentTimeMillis()) }
            Text(if (hide) when (after.verdict) { com.saerling.plata.data.Verdict.OK -> "Sí puedes: lo necesario sigue cubierto."; com.saerling.plata.data.Verdict.TIGHT -> "Puedes, pero quedas justo ${com.saerling.plata.data.Asistente.until(after)}."; else -> "Mejor no: no cubrirías lo necesario." } else verdict,
                style = T.body, color = tone)
        }
        if (before.free > 0) {
            Spacer(Modifier.height(10.dp))
            Text("Lo máximo que puedes gastar sin tocar lo necesario: ${money(before.free, hide)}.", style = T.small, color = p.muted)
        }
    }
}

@Composable
private fun Compare(label: String, a: Long, b: Long, hide: Boolean) {
    val p = P
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = T.body, color = p.ink, modifier = Modifier.weight(1f))
        Text(money(a, hide), style = T.num, color = p.muted, modifier = Modifier.width(96.dp), textAlign = TextAlign.End)
        Text(money(b, hide), style = T.num, color = if (b < a) p.expense else p.ink, modifier = Modifier.width(96.dp), textAlign = TextAlign.End)
    }
}
