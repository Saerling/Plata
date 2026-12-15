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
    Text("Escribe o pega varios a la vez", style = T.h2, color = p.ink)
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
        Text("Así lo entendí", style = T.label, color = p.muted)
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
    Text("Categoría", style = T.label, color = p.muted)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        s.cats.filter { it.kind == kind }.forEach { c -> Chip(c.name, c.name == effectiveCat, { cat = c.name }, c.emoji) }
    }
    Spacer(Modifier.height(16.dp))
    Text("Fecha", style = T.label, color = p.muted)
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
        Text("Aviso del banco", style = T.label, color = p.muted)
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
