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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Snapshot

@Composable
fun Assistant(s: Snapshot, a: Actions, initial: String, onClose: () -> Unit, onSmart: () -> Unit) {
    val p = P
    val chat = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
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
        chat += false to "Pensando…"
        scope.launch {
            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.saerling.plata.data.Ia.ask(s.settings.aiKey, s.settings.aiModel, s, history, q) }
            }
            chat[chat.lastIndex] = false to r.getOrElse { Asistente.answer(q, s) + "\n\n(No pude hablar con Gemini; te respondí con los cálculos de Plata.)" }
            thinking = false
        }
    }
    LaunchedEffect(initial) { if (initial.isNotBlank()) ask(initial) }
    LaunchedEffect(chat.size) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size + 1) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", onClick = onClose)
            Spacer(Modifier.weight(1f))
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column {
                    Logo(44.dp)
                    Spacer(Modifier.height(18.dp))
                    Text("Hola, soy Plata.", style = T.title, color = p.ink)
                    Spacer(Modifier.height(6.dp))
                    Text("Pregúntame lo que quieras sobre tu dinero: cuánto gastaste y en qué, si te alcanza para algo o cómo ahorrar más. Respondo con tus propios números" + (if (ai) ", con ayuda de Gemini." else ", sin internet.") + "", style = T.body, color = p.muted)
                    Spacer(Modifier.height(16.dp))
                    if (chat.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Asistente.sugerencias.forEach { q ->
                            Box(Modifier.clip(RoundedCornerShape(18.dp)).background(p.surface).clickable { ask(q) }.padding(horizontal = 14.dp, vertical = 11.dp)) {
                                Text(q, style = T.body, color = p.ink)
                            }
                        }
                    }
                }
            }
            itemsIndexed(chat) { _, (mine, text) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (mine) p.ink else p.surface).padding(horizontal = 14.dp, vertical = 11.dp)) {
                        Text(text, style = T.body, color = if (mine) p.bg else p.ink)
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth().padding(top = 8.dp), pad = 14.dp, onClick = onSmart) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(p.accentSoft), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent, modifier = Modifier.size(20.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Registro inteligente", style = T.bodyM, color = p.ink)
                            Text("Escribe libremente, dicta o toma una foto a un recibo y yo los anoto.", style = T.small, color = p.muted)
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(12.dp).clip(CircleShape).background(p.surface).padding(start = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Field(input, { input = it }, "Pregunta sobre tu dinero…") }
            IconBtn(Icons.Rounded.Mic, "Dictar pregunta") { a.voice { ask(it) } }
            IconBtn(Icons.AutoMirrored.Rounded.Send, "Enviar", tint = p.bg, bg = p.ink) { ask(input) }
        }
    }
}
