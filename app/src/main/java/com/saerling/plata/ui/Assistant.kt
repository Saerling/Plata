package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Ia
import com.saerling.plata.data.Snapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Assistant(s: Snapshot, a: Actions, initial: String, close: () -> Unit, onSmart: () -> Unit) {
    val p = P
    val chat = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val ai = s.settings.aiEnabled && s.settings.aiKey.isNotBlank()
    var thinking by remember { mutableStateOf(false) }
    fun ask(q: String) {
        if (q.isBlank() || thinking) return
        val history = chat.toList()
        chat += true to q.trim()
        input = ""
        // «Hasta el 30 no pago pasajes», «me pagan el 30»…: se guarda y el plan se recalcula, sin internet.
        a.plan(q)?.let { chat += false to it; return }
        if (!ai) { chat += false to Asistente.answer(q, s); return }
        thinking = true
        scope.launch {
            val r = try { withContext(Dispatchers.IO) { Ia.ask(s.settings.aiKey, s.settings.aiModel, s, history, q) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Asistente.answer(q, s) + "\n\n(No pude hablar con Gemini; te respondí con los cálculos de Plata.)" }
            chat += false to r
            thinking = false
        }
    }
    LaunchedEffect(initial) { if (initial.isNotBlank()) ask(initial) }
    LaunchedEffect(chat.size, thinking) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size + if (thinking) 1 else 0) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) { IconBtn(Ico.Back, "Volver", onClick = close) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "hello") {
                Column {
                    // El signo despierta cuando te responde.
                    Sign(72.dp, p.ink, awake = chat.isNotEmpty() && !thinking)
                    Spacer(Modifier.height(12.dp))
                    Text("Hola, soy Plata", style = T.title)
                    Spacer(Modifier.height(6.dp))
                    Text("Pregúntame lo que quieras sobre tu dinero: cuánto gastaste y en qué, si te alcanza para algo o cómo ahorrar más. Respondo con tus propios números" + if (ai) ", con ayuda de Gemini." else ", sin internet.", color = p.muted)
                    if (chat.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Asistente.sugerencias.forEach { q ->
                                Box(Modifier.clip(RoundedCornerShape(20.dp)).background((p.card ?: p).surface).clickable(role = Role.Button) { ask(q) }.padding(horizontal = 16.dp, vertical = 12.dp)) { Text(q, color = (p.card ?: p).ink) }
                            }
                        }
                    }
                }
            }
            items(chat.size) { i ->
                val (mine, text) = chat[i]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(20.dp)).background(if (mine) p.ink else (p.card ?: p).surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(if (mine) text else veil(text, s.settings.hideAmounts), color = if (mine) p.bg else (p.card ?: p).ink)
                    }
                }
            }
            if (thinking) item(key = "wait") {
                Row(Modifier.clip(RoundedCornerShape(20.dp)).background((p.card ?: p).surface).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Orbit((p.card ?: p).ink); Spacer(Modifier.width(10.dp)); Text("Pensando", color = (p.card ?: p).muted)
                }
            }
            item(key = "smart") {
                Panel(Modifier.fillMaxWidth().padding(top = 8.dp), onClick = onSmart) {
                    val p = P
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Ico.Pencil, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Registro inteligente", style = T.bodyM)
                            Text("Escribe libremente, dicta o toma una foto a un recibo y yo los anoto.", style = T.small, color = p.muted)
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(12.dp)) {
            Field(input, { input = it }, "Pregunta sobre tu dinero…", bg = if (p.dark && !p.glass) p.surface2 else p.surface, onSend = { ask(input) }) {
                IconBtn(Ico.Mic, "Dictar pregunta") { a.voice { ask(it) } }
                Box(Modifier.padding(4.dp)) { IconBtn(Ico.Send, "Enviar", tint = p.bg, bg = p.ink, size = 40.dp) { ask(input) } }
            }
        }
    }
}
