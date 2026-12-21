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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.saerling.plata.BuildConfig
import com.saerling.plata.data.Category
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.ThemeMode

@Composable
fun SettingsScreen(s: Snapshot, a: Actions, update: com.saerling.plata.sys.Release? = null, onClose: () -> Unit) {
    val p = P
    val st = s.settings
    var dialog by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf(st.name) }
    val access = a.notificationAccess()

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") { if (name != st.name) a.settings { it.copy(name = name.trim()) }; onClose() }
                Text("Ajustes", style = T.title, color = p.ink, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.height(14.dp))
            // Perfil: inicial grande, nombre y la promesa de privacidad a la vista.
            Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(p.ink), contentAlignment = Alignment.Center) {
                        Text(name.trim().take(1).uppercase().ifBlank { "P" }, style = T.sheet, color = p.bg)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Field(name, { name = it }, "¿Cómo te llamo?")
                        Spacer(Modifier.height(6.dp))
                        Text(if (st.cloudOn) "COPIA PRIVADA EN LA NUBE ACTIVA" else "TUS DATOS SE QUEDAN EN ESTE TELÉFONO", style = T.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)), color = p.muted)
                    }
                }
            }
        }
        item { SectionTitle("Detección automática") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Item("Leer avisos de bancos", if (access) "Activo. Solo se leen avisos con montos de bancos y billeteras." else "Desactivado. Toca para darle permiso a Plata en Android.") { a.openNotificationAccess() }
                    Toggle("Registrar sin preguntar", "Si está apagado, cada pago llega como «por confirmar».", st.autoConfirm) { v -> a.settings { it.copy(autoConfirm = v) } }
                    Toggle("Avisarme cada movimiento", "Notificación con botones Agregar e Ignorar.", st.notifyDetections) { v -> a.settings { it.copy(notifyDetections = v) }; if (v) a.requestPostNotifications() }
                    Toggle("Buscar en cualquier app", "Para bancos que no reconozca. Consume un poco más.", st.anyApp) { v -> a.settings { it.copy(anyApp = v) } }
                    Stepper("Gasto hormiga hasta", Money.fmt(st.antLimit), { a.settings { it.copy(antLimit = (it.antLimit - 5_000).coerceAtLeast(5_000)) } }) { a.settings { it.copy(antLimit = it.antLimit + 5_000) } }
                }
            }
            Text("Bancolombia, Nequi, Daviplata, Davivienda, Nu, BBVA, Banco de Bogotá, Occidente, Popular, AV Villas, Colpatria, Itaú, Falabella, Lulo, RappiPay, Movii, dale!, Caja Social, Bre-B, y los SMS de tu banco.",
                style = T.small, color = p.faint, modifier = Modifier.padding(8.dp))
        }
        item { SectionTitle("Ciclo y presupuesto") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Stepper("Día de corte", "día ${st.cycleDay}", { a.settings { it.copy(cycleDay = (it.cycleDay - 1).coerceAtLeast(1)) } }) { a.settings { it.copy(cycleDay = (it.cycleDay + 1).coerceAtMost(28)) } }
                    Item("Presupuesto por ciclo", if (st.budget > 0) Money.fmt(st.budget) else "Automático, según tus ingresos") { dialog = "budget" }
                    Item("Categorías", "${s.cats.size} categorías · toca para agregar una") { dialog = "cat" }
                }
            }
        }
        item { SectionTitle("Cómo comes") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Toggle("Desayuno afuera", if (st.breakfastOut) "Lo compras" else "Lo haces en casa, unos ${Money.fmt(com.saerling.plata.data.Market.homeBreakfast(st.prices))}", st.breakfastOut) { v -> a.settings { it.copy(breakfastOut = v) } }
                    if (st.breakfastOut) Stepper("Precio del desayuno", Money.fmt(st.breakfastPrice), { a.settings { it.copy(breakfastPrice = (it.breakfastPrice - 500).coerceAtLeast(0)) } }) { a.settings { it.copy(breakfastPrice = it.breakfastPrice + 500) } }
                    Toggle("Almuerzo afuera", if (st.lunchOut) "Corrientazo" else "Lo llevas de casa, unos ${Money.fmt(com.saerling.plata.data.Market.homeMain(st.prices))}", st.lunchOut) { v -> a.settings { it.copy(lunchOut = v) } }
                    if (st.lunchOut) Stepper("Precio del almuerzo", Money.fmt(st.lunchPrice), { a.settings { it.copy(lunchPrice = (it.lunchPrice - 500).coerceAtLeast(0)) } }) { a.settings { it.copy(lunchPrice = it.lunchPrice + 500) } }
                    Toggle("Comida afuera", if (st.dinnerOut) "La compras" else "La haces en casa", st.dinnerOut) { v -> a.settings { it.copy(dinnerOut = v) } }
                    if (st.dinnerOut) Stepper("Precio de la comida", Money.fmt(st.dinnerPrice), { a.settings { it.copy(dinnerPrice = (it.dinnerPrice - 500).coerceAtLeast(0)) } }) { a.settings { it.copy(dinnerPrice = it.dinnerPrice + 500) } }
                    Stepper("Onces o mecato al día", Money.fmt(st.snack), { a.settings { it.copy(snack = (it.snack - 500).coerceAtLeast(0)) } }) { a.settings { it.copy(snack = it.snack + 500) } }
                }
            }
            Text("Comida al día con este perfil: ${Money.fmt(com.saerling.plata.data.Market.foodDay(st.food))}. El corrientazo en Bogotá va de \$14.000 a \$18.000 en 2026, según Acodres.",
                style = T.small, color = p.faint, modifier = Modifier.padding(8.dp))
        }
        item { SectionTitle("Lo necesario para el mes") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Stepper("Pasaje", Money.fmt(st.fare), { a.settings { it.copy(fare = (it.fare - 50).coerceAtLeast(0)) } }) { a.settings { it.copy(fare = it.fare + 50) } }
                    Stepper("Viajes al día", "${st.trips}", { a.settings { it.copy(trips = (it.trips - 1).coerceAtLeast(0)) } }) { a.settings { it.copy(trips = (it.trips + 1).coerceAtMost(8)) } }
                    Stepper("Días con transporte", "${st.transportDays}/sem", { a.settings { it.copy(transportDays = (it.transportDays - 1).coerceAtLeast(0)) } }) { a.settings { it.copy(transportDays = (it.transportDays + 1).coerceAtMost(7)) } }
                    Stepper("Para imprevistos", "${st.bufferPct} %", { a.settings { it.copy(bufferPct = (it.bufferPct - 1).coerceAtLeast(0)) } }) { a.settings { it.copy(bufferPct = (it.bufferPct + 1).coerceAtMost(30)) } }
                }
            }
            Text("El pasaje de TransMilenio y SITP en 2026 es de $3.550 según la Alcaldía. Los arriendos y servicios salen de tus pagos programados en Plan.",
                style = T.small, color = p.faint, modifier = Modifier.padding(8.dp))
        }
        item { SectionTitle("Asistente con IA") }
        item {
            var key by remember(st.aiKey) { mutableStateOf(st.aiKey) }
            var model by remember(st.aiModel) { mutableStateOf(st.aiModel) }
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Toggle("Usar Gemini con mi clave", "Responde preguntas libres con tus números. Sin clave, Plata responde con sus cálculos, sin internet.", st.aiEnabled) { v ->
                        a.settings { it.copy(aiEnabled = v, aiKey = key.trim(), aiModel = model.trim().ifBlank { "gemini-3.6-flash" }) }
                    }
                    if (st.aiEnabled) Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Field(key, { key = it.trim() }, "Clave de la API de Gemini")
                        Spacer(Modifier.height(8.dp))
                        Field(model, { model = it.trim() }, "Modelo (gemini-3.6-flash)")
                        Spacer(Modifier.height(8.dp))
                        PillButton("Guardar y probar", Modifier.fillMaxWidth(), primary = false) {
                            a.settings { it.copy(aiKey = key.trim(), aiModel = model.trim().ifBlank { "gemini-3.6-flash" }) }
                            a.testAi(key.trim(), model.trim().ifBlank { "gemini-3.6-flash" })
                        }
                    }
                }
            }
            Text("Si lo activas, cada pregunta envía a Google un resumen: totales del ciclo, el plan del mes, cómo comes, precios y tus últimos 40 movimientos (fecha, comercio, categoría y monto). Nunca el texto de los avisos del banco ni números de cuenta.",
                style = T.small, color = p.faint, modifier = Modifier.padding(8.dp))
        }
        item { SectionTitle("Conectar con Claude") }
        item {
            val status by com.saerling.plata.data.Nube.status.collectAsState()
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Toggle("Copia privada en la nube", "Se actualiza sola con cada movimiento para que Claude pueda consultarla.", st.cloudOn) { v -> a.cloud(v) }
                    if (st.cloudOn) {
                        Item("Copiar código de enlace", "Pégalo en tu chat con Claude para autorizar este teléfono. Solo una vez.") { a.cloudCode() }
                        Item("Actualizar ahora", status) { a.cloudRetry() }
                    }
                }
            }
            Text("Apagado, no se envía nada. Encendido, sube tus movimientos, programados, metas, fondo y presupuesto a tu base en Neon. Nunca el texto de los avisos del banco ni tu clave de Gemini. Claude no puede cambiar nada en la app. Al apagarlo se borra la copia.",
                style = T.small, color = p.faint, modifier = Modifier.padding(8.dp))
        }
        item { SectionTitle("Privacidad") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Toggle("Ocultar montos", "También desde el ojo en Inicio.", st.hideAmounts) { v -> a.settings { it.copy(hideAmounts = v) } }
                    Toggle("Bloquear con huella o PIN", "Se pide al abrir la app.", st.lock) { v -> a.settings { it.copy(lock = v) } }
                }
            }
        }
        item { SectionTitle("Apariencia") }
        item {
            Segmented(listOf("Sistema", "Claro", "Oscuro"), st.theme.ordinal) { i -> a.settings { it.copy(theme = ThemeMode.entries[i]) } }
        }
        item { SectionTitle("Tus datos") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    Item("Exportar a Excel o Sheets (CSV)", "Todos tus movimientos") { a.exportCsv() }
                    Item("Copia de seguridad (JSON)", "Guárdala en Drive, en tu correo o donde quieras") { a.exportJson() }
                    Item("Importar", "Una copia de Plata o un CSV de otra app") { a.importFile() }
                    Item("Borrar todo", "Movimientos, programados y metas", danger = true) { dialog = "wipe" }
                }
            }
        }
        item { SectionTitle("Actualizaciones") }
        item {
            Panel(Modifier.fillMaxWidth(), pad = 6.dp) {
                Column {
                    if (update != null) Item("Instalar Plata ${update.name}", update.notes.ifBlank { "Se descarga y Android te pide confirmar" }) { a.installUpdate() }
                    else Item("Buscar actualizaciones", "Tienes la versión ${BuildConfig.VERSION_NAME}") { a.checkUpdate() }
                    Toggle("Buscar al abrir la app", "Una consulta pequeña a GitHub, como mucho cada 12 horas.", st.autoUpdate) { v -> a.settings { it.copy(autoUpdate = v) } }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Plata ${BuildConfig.VERSION_NAME} · sin cuentas ni anuncios. ${if (st.cloudOn) "Tus datos viven en este teléfono y en tu copia privada de la nube." else "Tus datos viven solo en este teléfono."}", style = T.small, color = p.faint, modifier = Modifier.padding(horizontal = 8.dp))
            Spacer(Modifier.height(40.dp))
        }
    }

    when (dialog) {
        "budget" -> AmountDialog("Presupuesto por ciclo", "Déjalo en 0 para calcularlo con tus ingresos.", st.budget, onDismiss = { dialog = null }) { v -> a.settings { it.copy(budget = v) }; dialog = null }
        "wipe" -> AlertDialog(onDismissRequest = { dialog = null }, containerColor = p.bg,
            title = { Text("¿Borrar todo?", style = T.sheet, color = p.ink) },
            text = { Text("Se eliminan tus movimientos, programados y metas de este teléfono. No se puede deshacer; exporta una copia antes si la quieres.", style = T.body, color = p.muted) },
            confirmButton = { TextButton({ a.wipe(); dialog = null }) { Text("Borrar", color = p.expense) } },
            dismissButton = { TextButton({ dialog = null }) { Text("Cancelar", color = p.muted) } })
        "cat" -> CategoryDialog(a) { dialog = null }
    }
}

@Composable
private fun CategoryDialog(a: Actions, onClose: () -> Unit) {
    val p = P
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(Kind.EXPENSE) }
    val colors = listOf(0xFFE07A5F, 0xFF81B29A, 0xFF6D9DC5, 0xFF9C89B8, 0xFFD4A373, 0xFFE5989B, 0xFF52796F, 0xFFADB5BD)
    var color by remember { mutableStateOf(colors[0]) }
    AlertDialog(onDismissRequest = onClose, containerColor = p.bg, title = { Text("Nueva categoría", style = T.sheet, color = p.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Segmented(listOf("Gasto", "Ingreso"), kind.ordinal) { kind = Kind.entries[it] }
                Field(name, { name = it }, "Nombre")
                Field(emoji, { emoji = it.take(2) }, "Emoji (opcional)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEach { c -> Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c)).clickable { color = c }.let { if (c == color) it.background(Color.Transparent) else it }) {
                        if (c == color) Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White).align(Alignment.Center))
                    } }
                }
            }
        },
        confirmButton = { TextButton({ if (name.isNotBlank()) { a.saveCategory(Category(name.trim(), emoji.ifBlank { "•" }, color, kind)); onClose() } }) { Text("Crear", color = p.accent) } },
        dismissButton = { TextButton(onClose) { Text("Cancelar", color = p.muted) } })
}

@Composable
private fun Item(title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    val p = P
    Column(Modifier.fillMaxWidth().clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(title, style = T.bodyM, color = if (danger) p.expense else p.ink)
        Text(sub, style = T.small, color = p.muted)
    }
}

@Composable
private fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = T.bodyM, color = p.ink)
            Text(sub, style = T.small, color = p.muted)
        }
        Spacer(Modifier.width(10.dp))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = Color.White, uncheckedTrackColor = p.surface2, uncheckedBorderColor = p.line, uncheckedThumbColor = p.faint))
    }
}

@Composable
private fun Stepper(title: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = T.bodyM, color = p.ink, modifier = Modifier.weight(1f))
        IconBtn(Icons.Rounded.Remove, "Menos", bg = p.surface2, onClick = onMinus)
        Text(value, style = T.num, color = p.ink, modifier = Modifier.padding(horizontal = 10.dp))
        IconBtn(Icons.Rounded.Add, "Más", bg = p.surface2, onClick = onPlus)
    }
}
