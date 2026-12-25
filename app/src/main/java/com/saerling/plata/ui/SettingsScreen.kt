@file:OptIn(ExperimentalLayoutApi::class)

package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saerling.plata.BuildConfig
import com.saerling.plata.data.Category
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Market
import com.saerling.plata.data.Money
import com.saerling.plata.data.Nube
import com.saerling.plata.data.Settings
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.SwipeAct
import com.saerling.plata.data.ThemeMode
import com.saerling.plata.sys.Release

private const val MODEL = "gemini-3.6-flash"

private enum class Ask { BUDGET, CATEGORY, WIPE, RIGHT, LEFT }

@Composable
fun SettingsScreen(s: Snapshot, a: Actions, update: Release? = null, close: () -> Unit) {
    val p = P
    val st = s.settings
    val hide = LocalHide.current
    var ask by remember { mutableStateOf<Ask?>(null) }
    var name by remember(st.name) { mutableStateOf(st.name) }
    val access = a.notificationAccess()
    val down = a.readerDown()
    val last = a.readerLast()
    val reader = when {
        !access -> "Desactivado. Toca para darle permiso a Plata en Android."
        down -> "Desconectado. Toca, apágalo y vuelve a encenderlo."
        last == null -> "Activo. Todavía no le ha llegado ningún aviso con plata."
        else -> "Activo. Último aviso: ${last.second}, ${java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale("es", "CO")).format(java.util.Date(last.first))}: ${last.third}."
    }
    // El nombre se guarda al salir por cualquier camino: la flecha, el gesto de atrás o cerrar.
    val latest by rememberUpdatedState(name)
    DisposableEffect(Unit) { onDispose { val n = latest.trim(); a.settings { if (it.name == n) it else it.copy(name = n) } } }

    /** Fila de − valor + que cambia un ajuste entre dos topes. */
    fun step(icon: ImageVector, title: String, value: String, now: Long, by: Long, min: Long, max: Long, set: (Settings, Long) -> Settings): @Composable () -> Unit = {
        Stepper(icon, title, value, now > min, now < max) { d -> a.settings { set(it, (now + d * by).coerceIn(min, max)) } }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Screen("Ajustes", onBack = close, bottom = 48.dp) {
            item(key = "me") {
                // Perfil: inicial grande, nombre y la promesa de privacidad a la vista.
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(p.ink), contentAlignment = Alignment.Center) {
                            Text(name.trim().take(1).uppercase().ifBlank { "P" }, style = T.sheet, color = p.bg)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Field(name, { name = it.take(30) }, "¿Cómo te llamo?", bg = p.surface2)
                            Spacer(Modifier.height(6.dp))
                            Text(if (st.cloudOn) "Copia privada en la nube activa" else "Tus datos se quedan en este teléfono", style = T.small, color = p.muted, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
            group("Detección automática", "Bancolombia, Nequi, Daviplata, Davivienda, Nu, BBVA, Banco de Bogotá, Occidente, Popular, AV Villas, Colpatria, Itaú, Falabella, Lulo, RappiPay, Movii, dale!, Caja Social, Bre-B, y los SMS de tu banco.",
                { Item(Ico.Bell, "Leer avisos de bancos", reader) { a.openNotificationAccess() } },
                { Item(Ico.Zap, "Que el teléfono no lo duerma", "En Samsung: Batería, elige «Sin restricciones».") { a.openBattery() } },
                { ToggleRow("Registrar sin preguntar", "Si está apagado, cada pago llega como «por confirmar».", st.autoConfirm, Ico.Zap) { v -> a.settings { it.copy(autoConfirm = v) } } },
                { ToggleRow("Avisarme cada movimiento", "Notificación con botones Agregar e Ignorar.", st.notifyDetections, Ico.Check) { v -> a.settings { it.copy(notifyDetections = v) }; if (v) a.requestPostNotifications() } },
                { ToggleRow("Buscar en cualquier app", "Para bancos que no reconozca. Consume un poco más.", st.anyApp, Ico.Layers) { v -> a.settings { it.copy(anyApp = v) } } },
                step(Ico.Bug, "Gasto hormiga hasta", Money.fmt(st.antLimit), st.antLimit, 5_000, 5_000, 500_000) { x, v -> x.copy(antLimit = v) })
            group("Ciclo y presupuesto", null,
                step(Ico.Calendar, "Día de corte", "${st.cycleDay}", st.cycleDay.toLong(), 1, 1, 28) { x, v -> x.copy(cycleDay = v.toInt()) },
                { Item(Ico.Wallet, "Presupuesto por ciclo", if (st.budget > 0) money(st.budget, hide) else "Automático, según tus ingresos") { ask = Ask.BUDGET } },
                { Item(Ico.Tag, "Categorías", "${s.cats.size} categorías · toca para agregar una") { ask = Ask.CATEGORY } })
            group("Cómo comes", "Comida al día con este perfil: ${Money.fmt(Market.foodDay(st.food))}. El corrientazo en Bogotá va de $14.000 a $18.000 en 2026, según Acodres.",
                { ToggleRow("Desayuno afuera", if (st.breakfastOut) "Lo compras" else "Lo haces en casa, unos ${Money.fmt(Market.homeBreakfast(st.prices))}", st.breakfastOut, Ico.Coffee) { v -> a.settings { it.copy(breakfastOut = v) } } },
                if (st.breakfastOut) step(Ico.Tag, "Precio del desayuno", Money.fmt(st.breakfastPrice), st.breakfastPrice, 500, 0, 200_000) { x, v -> x.copy(breakfastPrice = v) } else null,
                { ToggleRow("Almuerzo afuera", if (st.lunchOut) "Corrientazo" else "Lo llevas de casa, unos ${Money.fmt(Market.homeMain(st.prices))}", st.lunchOut, Ico.Food) { v -> a.settings { it.copy(lunchOut = v) } } },
                if (st.lunchOut) step(Ico.Tag, "Precio del almuerzo", Money.fmt(st.lunchPrice), st.lunchPrice, 500, 0, 200_000) { x, v -> x.copy(lunchPrice = v) } else null,
                { ToggleRow("Comida afuera", if (st.dinnerOut) "La compras" else "La haces en casa", st.dinnerOut, Ico.Home2) { v -> a.settings { it.copy(dinnerOut = v) } } },
                if (st.dinnerOut) step(Ico.Tag, "Precio de la comida", Money.fmt(st.dinnerPrice), st.dinnerPrice, 500, 0, 200_000) { x, v -> x.copy(dinnerPrice = v) } else null,
                step(Ico.Gift, "Onces o mecato al día", Money.fmt(st.snack), st.snack, 500, 0, 200_000) { x, v -> x.copy(snack = v) })
            group("Lo necesario para el mes", "El pasaje de TransMilenio y SITP en 2026 es de $3.550 según la Alcaldía. Los arriendos y servicios salen de tus pagos programados en Plan.",
                step(Ico.Ticket, "Pasaje", Money.fmt(st.fare), st.fare, 50, 0, 50_000) { x, v -> x.copy(fare = v) },
                step(Ico.Bus, "Viajes al día", "${st.trips}", st.trips.toLong(), 1, 0, 8) { x, v -> x.copy(trips = v.toInt()) },
                step(Ico.Calendar, "Días con transporte", "${st.transportDays}/sem", st.transportDays.toLong(), 1, 0, 7) { x, v -> x.copy(transportDays = v.toInt()) },
                step(Ico.Umbrella, "Para imprevistos", "${st.bufferPct} %", st.bufferPct.toLong(), 1, 0, 30) { x, v -> x.copy(bufferPct = v.toInt()) })
            group("Deslizar un movimiento", "Mantén presionado un movimiento para ver su detalle.",
                { Item(Ico.Swipe, "Hacia la derecha", st.swipeRight.label) { ask = Ask.RIGHT } },
                { Item(Ico.Swipe, "Hacia la izquierda", st.swipeLeft.label) { ask = Ask.LEFT } })
            item(key = "look") {
                SectionTitle("Apariencia")
                Segmented(listOf("Sistema", "Día", "Noche", "Nord"), st.theme.ordinal) { i -> a.settings { it.copy(theme = ThemeMode.entries[i]) } }
            }
            group("Privacidad", null,
                { ToggleRow("Ocultar montos", "También desde el ojo en Inicio.", st.hideAmounts, Ico.EyeOff) { v -> a.settings { it.copy(hideAmounts = v) } } },
                { ToggleRow("Bloquear con huella o PIN", "Se pide al abrir la app.", st.lock, Ico.Lock) { v -> a.settings { it.copy(lock = v) } } })
            item(key = "ai") {
                SectionTitle("Asistente con IA")
                var key by remember(st.aiKey) { mutableStateOf(st.aiKey) }
                var model by remember(st.aiModel) { mutableStateOf(st.aiModel) }
                Panel(Modifier.fillMaxWidth(), pad = 0.dp) {
                    Column {
                        ToggleRow("Usar Gemini con mi clave", "Responde preguntas libres con tus números. Sin clave, Plata responde con sus cálculos, sin internet.", st.aiEnabled, Ico.Sparkles) { v ->
                            a.settings { it.copy(aiEnabled = v, aiKey = key.trim(), aiModel = model.trim().ifBlank { MODEL }) }
                        }
                        if (st.aiEnabled) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                            Field(key, { key = it.trim() }, "Clave de la API de Gemini", bg = p.surface2)
                            Spacer(Modifier.height(8.dp))
                            Field(model, { model = it.trim() }, "Modelo ($MODEL)", bg = p.surface2)
                            Spacer(Modifier.height(8.dp))
                            PillButton("Guardar y probar", Modifier.fillMaxWidth(), primary = false) {
                                val m = model.trim().ifBlank { MODEL }
                                a.settings { it.copy(aiKey = key.trim(), aiModel = m) }
                                a.testAi(key.trim(), m)
                            }
                        }
                    }
                }
                Note("Si lo activas, cada pregunta envía a Google un resumen: totales del ciclo, el plan del mes, cómo comes, precios y tus últimos 40 movimientos (fecha, comercio, categoría y monto). Nunca el texto de los avisos del banco ni números de cuenta.")
            }
            item(key = "cloud") {
                SectionTitle("Conectar con Claude")
                val status by Nube.status.collectAsState()
                Rows(
                    { ToggleRow("Copia privada en la nube", "Se actualiza sola con cada movimiento para que Claude pueda consultarla.", st.cloudOn, Ico.Cloud) { v -> a.cloud(v) } },
                    if (st.cloudOn) ({ Item(Ico.Copy, "Copiar código de enlace", "Pégalo en tu chat con Claude para autorizar este teléfono. Solo una vez.") { a.cloudCode() } }) else null,
                    if (st.cloudOn) ({ Item(Ico.Refresh, "Actualizar ahora", status) { a.cloudRetry() } }) else null,
                )
                Note("Apagado, no se envía nada. Encendido, sube tus movimientos, programados, metas, fondo y presupuesto a tu base en Neon. Nunca el texto de los avisos del banco ni tu clave de Gemini. Claude no puede cambiar nada en la app. Al apagarlo se borra la copia.")
            }
            group("Tus datos", null,
                { Item(Ico.File, "Exportar a Excel o Sheets (CSV)", "Todos tus movimientos") { a.exportCsv() } },
                { Item(Ico.Download, "Copia de seguridad (JSON)", "Todo, con tus ajustes. Guárdala en Drive, en tu correo o donde quieras") { a.exportJson() } },
                { Item(Ico.Upload, "Importar", "Una copia de Plata o un CSV de otra app") { a.importFile() } },
                { Item(Ico.Trash, "Borrar todo", "Movimientos, programados, metas y fondo", danger = true) { ask = Ask.WIPE } })
            group("Actualizaciones", null,
                { if (update != null) Item(Ico.Download, "Instalar Plata ${update.name}", update.notes.ifBlank { "Se descarga y Android te pide confirmar" }) { a.installUpdate() }
                  else Item(Ico.Refresh, "Buscar actualizaciones", "Tienes la versión ${BuildConfig.VERSION_NAME}") { a.checkUpdate() } },
                { ToggleRow("Buscar al abrir la app", "Una consulta pequeña a GitHub, como mucho cada 12 horas.", st.autoUpdate, Ico.Search) { v -> a.settings { it.copy(autoUpdate = v) } } })
            item(key = "foot") {
                Spacer(Modifier.height(8.dp))
                Note("Plata ${BuildConfig.VERSION_NAME} · sin cuentas ni anuncios. ${if (st.cloudOn) "Tus datos viven en este teléfono y en tu copia privada de la nube." else "Tus datos viven solo en este teléfono."}")
            }
        }
    }

    val q = ask ?: return
    Grow({ ask = null }) { c ->
        when (q) {
            Ask.BUDGET -> AmountCard("Presupuesto por ciclo", "Déjalo en 0 para calcularlo con tus ingresos.", st.budget, c) { v -> a.settings { it.copy(budget = v) } }
            Ask.CATEGORY -> CategoryCard(s, a, c)
            Ask.WIPE -> {
                CardHead("¿Borrar todo?", c)
                Text("Se eliminan tus movimientos, programados, metas y fondo de este teléfono. No se puede deshacer; exporta una copia antes si la quieres.", color = p.muted)
                CardActions("Cancelar", c, "Borrar", danger = true) { a.wipe(); c() }
            }
            Ask.RIGHT, Ask.LEFT -> {
                val right = q == Ask.RIGHT
                CardHead(if (right) "Al deslizar a la derecha" else "Al deslizar a la izquierda", c)
                SwipeAct.entries.forEach { act ->
                    val on = act == if (right) st.swipeRight else st.swipeLeft
                    Row(Modifier.fillMaxWidth().clip(CircleShape).clickable(role = Role.RadioButton) { a.settings { if (right) it.copy(swipeRight = act) else it.copy(swipeLeft = act) }; c() }.height(48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(act.label, style = T.bodyM, modifier = Modifier.weight(1f))
                        if (on) Icon(Ico.Check, "Elegido", Modifier.size(20.dp), p.brand)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(s: Snapshot, a: Actions, close: () -> Unit) {
    val view = LocalView.current
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(Kind.EXPENSE) }
    val colors = remember { listOf(0xFFE07A5F, 0xFF81B29A, 0xFF6D9DC5, 0xFF9C89B8, 0xFFD4A373, 0xFFE5989B, 0xFF52796F, 0xFFADB5BD) }
    var color by remember { mutableLongStateOf(colors[0]) }
    CardHead("Nueva categoría", close)
    Segmented(listOf("Gasto", "Ingreso"), kind.ordinal) { kind = Kind.entries[it] }
    Spacer(Modifier.height(10.dp))
    Field(name, { name = it.take(28) }, "Nombre")
    Spacer(Modifier.height(8.dp))
    Field(emoji, { emoji = firstEmoji(it) }, "Emoji (opcional)")
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        colors.forEach { c ->
            Box(Modifier.size(38.dp).clip(CircleShape).clickable { color = c }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(c)), contentAlignment = Alignment.Center) { if (c == color) Icon(Ico.Check, "Elegido", Modifier.size(16.dp), Color.White) }
            }
        }
    }
    CardActions("Crear", {
        val n = name.trim()
        when {
            n.isBlank() -> { Vibra.error(view); a.toast("Escribe el nombre") }
            // Repetir un nombre pisaba el tope y el color de la categoría que ya existía.
            s.cats.any { it.name.equals(n, true) } -> { Vibra.error(view); a.toast("Ya tienes una categoría «$n»") }
            else -> { Vibra.guarda(view); a.saveCategory(Category(n, emoji.ifBlank { "•" }, color, kind)); close() }
        }
    })
}

/** El último emoji escrito, entero: muchos ocupan más de dos caracteres. */
internal fun firstEmoji(t: String): String {
    if (t.isEmpty()) return ""
    val b = java.text.BreakIterator.getCharacterInstance().apply { setText(t) }
    val end = b.last(); val start = b.previous()
    return if (start == java.text.BreakIterator.DONE) t else t.substring(start, end)
}

/** Un grupo de ajustes: una tarjeta, líneas finas entre filas y una nota debajo. */
private fun LazyListScope.group(title: String, note: String?, vararg rows: (@Composable () -> Unit)?) = item(key = title) {
    SectionTitle(title)
    Rows(*rows)
    if (note != null) Note(note)
}

@Composable
private fun Rows(vararg rows: (@Composable () -> Unit)?) = Panel(Modifier.fillMaxWidth(), pad = 0.dp) {
    Column { rows.filterNotNull().forEachIndexed { i, r -> if (i > 0) Hairline(start = 60.dp, end = 12.dp); r() } }
}

@Composable
private fun Note(text: String) = Text(text, style = T.small, color = P.muted, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))

@Composable
private fun Item(icon: ImageVector, title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Bubble(icon, if (danger) p.expense else p.ink)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = T.bodyM, color = if (danger) p.expense else p.ink)
            Text(sub, style = T.small, color = p.muted)
        }
    }
}

@Composable
fun ToggleRow(title: String, sub: String?, value: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    val p = P
    val (src, pressed) = rememberPressed()
    Row(Modifier.fillMaxWidth().toggles(value, src, onChange).heightIn(min = 52.dp).padding(horizontal = if (icon == null) 4.dp else 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Bubble(icon); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = T.bodyM)
            if (sub != null) Text(sub, style = T.small, color = p.muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(value, pressed = pressed)
    }
}

@Composable
private fun Stepper(icon: ImageVector, title: String, value: String, less: Boolean, more: Boolean, onStep: (Int) -> Unit) {
    val p = P; val v = LocalView.current
    fun go(d: Int, ok: Boolean) { if (ok) { Vibra.elige(v); onStep(d) } else Vibra.limite(v) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Bubble(icon)
        Spacer(Modifier.width(12.dp))
        Text(title, style = T.bodyM, modifier = Modifier.weight(1f))
        // En el tope el botón se apaga, no desaparece.
        IconBtn(Ico.Minus, "Menos: $title", tint = if (less) p.ink else p.faint, bg = p.surface2, size = 40.dp) { go(-1, less) }
        Rolling(value, T.num, p.ink, Modifier.padding(horizontal = 10.dp))
        IconBtn(Ico.Plus, "Más: $title", tint = if (more) p.ink else p.faint, bg = p.surface2, size = 40.dp) { go(1, more) }
    }
}
