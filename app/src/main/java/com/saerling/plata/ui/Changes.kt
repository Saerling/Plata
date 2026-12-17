package com.saerling.plata.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.AdjKind
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Market
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Stats

private val examples = listOf("Me pagan el 30", "Hasta el viernes no pago pasajes", "Ya pagué el arriendo", "El 24 gasto 150k en regalos", "Me dan el almuerzo esta semana")

/** "Hasta el próximo pago": lo que le cuentas a Plata de los días que vienen, en tus palabras, y cómo cambia el plan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanChanges(s: Snapshot, a: Actions, modifier: Modifier = Modifier) {
    val p = P
    val hide = LocalHide.current
    val now = remember(s) { System.currentTimeMillis() }
    val v = remember(s) { Stats.survival(s, now = now) }
    val list = remember(s.settings.adjusts) { Market.live(s.settings.adjusts, now).sortedBy { it.kind.ordinal } }
    var input by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    fun send() {
        val t = input.trim()
        if (t.isEmpty()) return
        answer = a.plan(t) ?: "No entendí eso como algo que cambie los próximos días. Prueba con algo como «hasta el 30 no pago pasajes» o «el 24 gasto 150k en regalos»."
        input = ""
    }
    Panel(modifier.fillMaxWidth().animateContentSize(), pad = 16.dp) {
        Column {
            Text(
                if (v.payday > 0) "Te pagan el ${Dates.short(v.payday)}${if (v.paydayAmount > 0) " (${money(v.paydayAmount, hide)})" else ""} · reparto en ${v.daysLeft} días"
                else "Reparto hasta el corte (${v.daysLeft} días). Dime cuándo te pagan si es otro día.",
                style = T.small, color = p.muted,
            )
            if (v.known) {
                Spacer(Modifier.height(4.dp))
                Text("Hoy ${money(v.today, hide)} · libre ${money(maxOf(0, v.free), hide)} ${Asistente.until(v)}", style = T.body, color = p.ink)
            }
            val rows = list.filter { it.kind != AdjKind.PAYDAY }
            if (rows.isNotEmpty() || list.any { it.kind == AdjKind.PAYDAY }) Spacer(Modifier.height(10.dp))
            list.forEach { adj ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(icon(adj.kind), style = T.body)
                    Spacer(Modifier.width(8.dp))
                    Text(Market.describe(adj, now), style = T.small, color = p.ink, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { a.setAdjusts(s.settings.adjusts - adj); answer = "" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "Quitar", tint = p.faint, modifier = Modifier.size(17.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface2).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(vertical = 13.dp)) {
                    if (input.isEmpty()) Text("Dile a Plata qué cambia…", style = T.body, color = p.faint)
                    BasicTextField(input, { input = it }, textStyle = T.body.copy(color = p.ink), cursorBrush = SolidColor(p.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
                        modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.size(46.dp).clip(CircleShape).clickable { send() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Send, "Agregar", tint = if (input.isBlank()) p.faint else p.accent, modifier = Modifier.size(19.dp))
                }
            }
            if (answer.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(answer, style = T.small, color = p.muted)
            }
            if (list.isEmpty() && answer.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    examples.forEach { e -> Chip(e, false, onClick = { input = e }) }
                }
            }
        }
    }
}

private fun icon(k: AdjKind) = when (k) {
    AdjKind.PAYDAY -> "💸"
    AdjKind.NO_TRANSPORT -> "🚌"
    AdjKind.MEAL_HOME -> "🍲"
    AdjKind.MEAL_FREE -> "🎁"
    AdjKind.MEAL_OUT -> "🍽️"
    AdjKind.SKIP -> "✅"
    AdjKind.RESERVE -> "📌"
}
