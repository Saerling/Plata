package com.saerling.plata.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.AdjKind
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Market
import com.saerling.plata.data.Snapshot

private val examples = listOf("Me pagan el 30", "Hasta el viernes no pago pasajes", "Ya pagué el arriendo", "El 24 gasto 150k en regalos", "Me dan el almuerzo esta semana")

/** "Hasta el próximo pago": lo que le cuentas a Plata de los días que vienen, en tus palabras, y cómo cambia el plan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanChanges(s: Snapshot, a: Actions, now: Long, modifier: Modifier = Modifier) {
    val p = P
    val hide = LocalHide.current
    val v = remember(s, now) { s.today(now) }.plan
    val list = remember(s.settings.adjusts, now) { Market.live(s.settings.adjusts, now).sortedBy { it.kind.ordinal } }
    var input by rememberSaveable { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    fun send() {
        val t = input.trim()
        if (t.isEmpty()) return
        answer = a.plan(t) ?: "No entendí eso como algo que cambie los próximos días. Prueba con algo como «hasta el 30 no pago pasajes» o «el 24 gasto 150k en regalos»."
        input = ""
    }
    Panel(modifier.fillMaxWidth()) {
        val p = P
        Column(Modifier.animateContentSize()) {
            Text(
                if (v.payday > 0) "Te pagan el ${Dates.short(v.payday)}${if (v.paydayAmount > 0) " (${money(v.paydayAmount, hide)})" else ""} · reparto en ${v.daysLeft} ${if (v.daysLeft == 1) "día" else "días"}"
                else "Reparto hasta el corte (${v.daysLeft} ${if (v.daysLeft == 1) "día" else "días"}). Dime cuándo te pagan si es otro día.",
                style = T.small, color = p.muted,
            )
            if (v.known) {
                Spacer(Modifier.height(4.dp))
                Text("Hoy ${money(v.today, hide)} · libre ${money(maxOf(0, v.free), hide)} ${Asistente.until(v)}")
            }
            if (list.isNotEmpty()) Spacer(Modifier.height(8.dp))
            list.forEach { adj ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon(adj.kind), null, Modifier.size(18.dp), p.muted)
                    Spacer(Modifier.width(10.dp))
                    Text(Market.describe(adj, now, hide), style = T.small, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
                    IconBtn(Ico.Close, "Quitar", tint = p.muted, size = 44.dp) { a.setAdjusts(s.settings.adjusts - adj); answer = "" }
                }
            }
            Spacer(Modifier.height(10.dp))
            Field(input, { input = it }, "Dile a Plata qué cambia…", bg = p.surface2, onSend = { send() }) { IconBtn(Ico.Send, "Agregar", tint = if (input.isBlank()) p.faint else p.brand) { send() } }
            if (answer.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(veil(answer, hide), style = T.small, color = p.muted)
            }
            if (list.isEmpty() && answer.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    examples.forEach { e -> Chip(e, false, onClick = { input = e }) }
                }
            }
        }
    }
}

private fun icon(k: AdjKind) = when (k) {
    AdjKind.PAYDAY -> Ico.Wallet
    AdjKind.NO_TRANSPORT -> Ico.Bus
    AdjKind.MEAL_HOME -> Ico.Home2
    AdjKind.MEAL_FREE -> Ico.Gift
    AdjKind.MEAL_OUT -> Ico.Food
    AdjKind.SKIP -> Ico.Check
    AdjKind.RESERVE -> Ico.Pin
}
