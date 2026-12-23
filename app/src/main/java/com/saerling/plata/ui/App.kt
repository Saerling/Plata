package com.saerling.plata.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Adjust
import com.saerling.plata.data.Category
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Settings
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.SwipeAct
import com.saerling.plata.data.Tx
import com.saerling.plata.detect.Draft
import com.saerling.plata.sys.Release

/** Todo lo que la interfaz puede pedir. La actividad lo conecta al repositorio; las pruebas usan [NoActions]. */
interface Actions {
    fun save(t: Tx) {}
    fun confirm(t: Tx) {}
    fun confirmAll() {}
    fun delete(t: Tx) {}
    fun restore(t: Tx) {}
    fun addDrafts(list: List<Draft>, source: Source) {}
    fun guess(text: String, kind: Kind): String = if (kind == Kind.INCOME) "Otros ingresos" else "Otros"
    fun settings(f: (Settings) -> Settings) {}
    fun saveCategory(c: Category) {}
    fun deleteCategory(name: String) {}
    fun saveRecurring(r: Recurring) {}
    fun deleteRecurring(id: Long) {}
    fun saveGoal(g: Goal) {}
    fun deleteGoal(id: Long) {}
    fun voice(onText: (String) -> Unit) {}
    fun photo(fromGallery: Boolean, onResult: (Draft?) -> Unit) {}
    fun exportJson() {}
    fun exportCsv() {}
    fun importFile() {}
    fun openNotificationAccess() {}
    fun notificationAccess(): Boolean = true
    fun requestPostNotifications() {}
    fun wipe() {}
    fun addFund(amount: Long, note: String) {}
    fun checkUpdate() {}
    fun testAi(key: String, model: String) {}
    fun installUpdate() {}
    fun deleteFund(id: Long) {}
    fun restoreFund(m: com.saerling.plata.data.FundMove) {}
    fun toast(msg: String) {}
    fun cloud(on: Boolean) {}
    fun cloudRetry() {}
    fun cloudCode() {}
    /** Si el texto cuenta algo de los próximos días, lo guarda y devuelve la respuesta; null si es otra cosa. */
    fun plan(text: String): String? = null
    fun setAdjusts(l: List<Adjust>) {}
}

object NoActions : Actions

enum class Tab(val label: String, val word: String) { HOME("Inicio", "Inicio"), PLAN("Plan", "Plan"), STATS("Estadísticas", "Datos"), SEARCH("Buscar", "Buscar") }

private fun Tab.icon(): ImageVector = when (this) { Tab.HOME -> Ico.House; Tab.PLAN -> Ico.Target; Tab.STATS -> Ico.Chart; Tab.SEARCH -> Ico.Search }

sealed interface Overlay {
    data class Add(val text: String = "", val smart: Boolean = true, val kind: Kind = Kind.EXPENSE) : Overlay
    data class Edit(val tx: Tx) : Overlay
    /** Mantener presionado un movimiento: su detalle y lo que se puede hacer con él. */
    data class Peek(val tx: Tx) : Overlay
    data class Ask(val q: String = "") : Overlay
    data object Settings : Overlay
    data object Fund : Overlay
    data object Simulate : Overlay
}

/** Pantalla raíz. [overlay] permite abrir directo un panel (desde el widget, un atajo o una notificación); [now] cambia al volver a la app. */
@Composable
fun App(s: Snapshot, a: Actions, initialTab: Tab = Tab.HOME, overlay: Overlay? = null, update: Release? = null, now: Long = remember { System.currentTimeMillis() },
        startBelow: Boolean = false, onLightBars: (Boolean) -> Unit = {}, onOverlay: (Overlay?) -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var homeAgain by remember { mutableIntStateOf(0) }
    /** ¿Se ve la portada azul? De eso depende el color de la barra y de los íconos del sistema. */
    var cover by remember { mutableStateOf(initialTab == Tab.HOME && !startBelow) }
    val p = P
    val layers = remember { Layers() }
    val bars = LocalView.current
    CompositionLocalProvider(LocalHide provides s.settings.hideAmounts, LocalLayers provides layers) {
        // La luz se sosiega sola al dejar la portada, sin recomponer la pantalla.
        val meta = if (tab == Tab.HOME && cover || !s.loaded || !s.settings.onboarded) 0f else 1f
        remember { luzCalma = meta }
        if (p.luz != 0) {
            LaunchedEffect(meta) { if (quieto()) luzCalma = meta else androidx.compose.animation.core.Animatable(luzCalma).animateTo(meta, tween(420)) { luzCalma = value } }
            LaunchedEffect(Unit) { luzCorre() }
        }
        Box(Modifier.fillMaxSize().fondo().trackTouch()) {
            // Mientras carga se ve la misma portada, sin cifras: nada de «$0» por un instante.
            if (!s.loaded) { SideEffect { onLightBars(false) }; Box(if (p.luz != 0) Modifier.fillMaxSize() else Modifier.fillMaxSize().light()) { Cover(null, null, 0L, false) }; return@Box }
            if (!s.settings.onboarded) { SideEffect { onLightBars(false) }; Onboarding(a); NoticePill(Modifier.align(Alignment.BottomCenter), 96.dp); return@Box }
            val blue = tab == Tab.HOME && cover && layers.list.none { it.full }
            SideEffect { onLightBars(!blue && !p.dark) }

            val base = if (layers.list.isEmpty()) Modifier else Modifier.clearAndSetSemantics {}
            Box(Modifier.fillMaxSize().then(base)) {
                val keep = rememberSaveableStateHolder()
                AnimatedContent(tab, transitionSpec = {
                    (fadeIn(tween(180)) + slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 420f)) { (if (targetState.ordinal > initialState.ordinal) 1 else -1) * it / 12 }) togetherWith fadeOut(tween(110))
                }, label = "tab") { t ->
                    keep.SaveableStateProvider(t.name) {
                        when (t) {
                            Tab.HOME -> Home(s, a, now, homeAgain, startBelow, onOverlay, update, onCover = { cover = it }) { tab = it }
                            Tab.PLAN -> Plan(s, a, now) { onOverlay(Overlay.Fund) }
                            Tab.STATS -> StatsScreen(s, now)
                            Tab.SEARCH -> Search(s, a, now, onOverlay)
                        }
                    }
                }
                Dock(tab, tab == Tab.HOME && cover, Modifier.align(Alignment.BottomCenter), onTab = { if (it == tab) homeAgain++ else tab = it }, onAdd = { onOverlay(Overlay.Add()) })
            }

            when (overlay) {
                null -> {}
                is Overlay.Add -> Grow({ onOverlay(null) }) { close -> AddCard(s, a, overlay, close) }
                is Overlay.Edit -> Grow({ onOverlay(null) }) { close -> EditCard(s, a, overlay.tx, close) }
                is Overlay.Peek -> Grow({ if (Next.edit != null) { val t = Next.edit!!; Next.edit = null; onOverlay(Overlay.Edit(t)) } else onOverlay(null) }) { close -> PeekCard(s, a, overlay.tx, close) }
                Overlay.Simulate -> Grow({ onOverlay(null) }) { close -> SimulateCard(s, now, close) }
                Overlay.Fund -> Grow({ onOverlay(null) }, full = true) { close -> FundScreen(s, a, now, close) }
                is Overlay.Ask -> Grow({ onOverlay(null) }, full = true) { close -> Assistant(s, a, overlay.q, close) { onOverlay(Overlay.Add()) } }
                Overlay.Settings -> Grow({ onOverlay(null) }, full = true) { close -> SettingsScreen(s, a, update, close) }
            }
            if (overlay == null && layers.list.isEmpty() && tab != Tab.HOME) BackHandler { tab = Tab.HOME }
            LayerHost(layers)
            val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            // Con el teclado abierto, el aviso va encima de él.
            val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            NoticePill(Modifier.align(Alignment.BottomCenter), if (ime > nav) ime + 12.dp else nav + if (layers.list.isEmpty()) 76.dp else 16.dp)
        }
    }
}

/** Del detalle a la edición: se abre cuando el detalle termina de cerrarse. */
internal object Next { var edit: Tx? = null }

/** Las acciones de deslizar que el usuario eligió. */
@Composable
fun swipe(which: SwipeAct, a: Actions, onEdit: (Tx) -> Unit): (Tx) -> SwipeDo? {
    val p = P
    return { t ->
        when (which) {
            SwipeAct.NONE -> null
            SwipeAct.REPEAT -> SwipeDo(Ico.Repeat, "Repetir hoy", p.brand) { repeatToday(a, t) }
            SwipeAct.EDIT -> SwipeDo(Ico.Pencil, "Editar", p.brand) { onEdit(t) }
            SwipeAct.DELETE -> SwipeDo(Ico.Trash, "Borrar", p.expense) { deleteWithUndo(a, t) }
        }
    }
}

fun repeatToday(a: Actions, t: Tx) {
    a.toast("Anotado otra vez: ${t.title}")
    a.save(t.copy(id = 0, ts = System.currentTimeMillis(), source = Source.MANUAL, pending = false, recurringId = 0, raw = "", method = ""))
}

fun deleteWithUndo(a: Actions, t: Tx) {
    a.delete(t)
    Notice.show("Borraste ${t.title}", "Deshacer") { a.restore(t) }
}

/** Barra de vidrio mate: 52 de alto a 12 del borde. La pestaña elegida muestra su palabra; agregar va en su propia esfera. */
@Composable
fun Dock(tab: Tab, onCover: Boolean, modifier: Modifier, onTab: (Tab) -> Unit, onAdd: () -> Unit) {
    val p = P; val v = LocalView.current
    val t by animateFloatAsState(if (onCover) 1f else 0f, tween(220), label = "dock")
    val ink = lerp(p.ink, Color.White, t)
    val glass = lerp(p.dock, Color(0x2EFFFFFF), t)
    val edge = lerp(if (p.dark) Color(0x1FFFFFFF) else p.line, Color(0x40FFFFFF), t)
    // Entre tarjetas blancas, una esfera blanca se pierde: ahí va en el azul de la app.
    val azul = p.card != null && p.luz == 1
    val mas = if (azul) Color(0xFF1F4FD8) else p.ink
    val shade = if (p.dark || onCover) 0.dp else 10.dp
    Row(modifier.navigationBarsPadding().padding(bottom = 12.dp, start = 12.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.shadow(shade, CircleShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000)).clip(CircleShape).background(glass).border(1.dp, edge, CircleShape).height(52.dp).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { e ->
                val sel = e == tab
                val w by animateDpAsState(if (sel) 84.dp else 58.dp, spring(dampingRatio = 0.7f, stiffness = 420f), label = "tabw")
                Box(
                    Modifier.width(w).height(40.dp).clip(CircleShape).background(if (sel) ink.copy(alpha = 0.13f) else Color.Transparent)
                        .clickable(role = Role.Tab) { if (!sel) Vibra.elige(v); onTab(e) }.semantics { contentDescription = e.label; selected = sel },
                    contentAlignment = Alignment.Center,
                ) { if (sel) Text(e.word, style = T.tab, color = ink, maxLines = 1, modifier = Modifier.clearAndSetSemantics {}) else Icon(e.icon(), null, Modifier.size(22.dp), ink) }
            }
        }
        Box(
            Modifier.press { Vibra.elige(v); onAdd() }.shadow(shade, CircleShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000)).size(52.dp).clip(CircleShape)
                .background(lerp(mas, Color(0x2EFFFFFF), t)).border(1.dp, lerp(if (azul) Color(0x59FFFFFF) else mas, Color(0x40FFFFFF), t), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Ico.Plus, "Agregar movimiento", tint = lerp(if (azul) Color.White else p.bg, Color.White, t)) }
    }
}
