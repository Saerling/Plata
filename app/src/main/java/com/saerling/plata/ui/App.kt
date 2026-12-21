package com.saerling.plata.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Category
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Settings
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx
import com.saerling.plata.detect.Draft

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
    fun toast(msg: String) {}
    fun cloud(on: Boolean) {}
    fun cloudRetry() {}
    fun cloudCode() {}
    /** Si el texto cuenta algo de los próximos días, lo guarda y devuelve la respuesta; null si es otra cosa. */
    fun plan(text: String): String? = null
    fun setAdjusts(l: List<com.saerling.plata.data.Adjust>) {}
}

object NoActions : Actions

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Inicio", Icons.Rounded.Home), PLAN("Plan", Icons.Rounded.TrackChanges), STATS("Estadísticas", Icons.Rounded.BarChart), SEARCH("Buscar", Icons.Rounded.Search)
}

sealed interface Overlay {
    data class Add(val text: String = "", val smart: Boolean = true, val kind: Kind = Kind.EXPENSE) : Overlay
    data class Edit(val tx: Tx) : Overlay
    data class Ask(val q: String = "") : Overlay
    data object Settings : Overlay
    data object Fund : Overlay
    data object Simulate : Overlay
}

/** Pantalla raíz. [initial] permite abrir directo un panel (desde el widget, un atajo o una notificación). */
@Composable
fun App(s: Snapshot, a: Actions, initialTab: Tab = Tab.HOME, overlay: Overlay? = null, update: com.saerling.plata.sys.Release? = null, onOverlay: (Overlay?) -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val p = P
    CompositionLocalProvider(LocalHide provides s.settings.hideAmounts) {
        Box(Modifier.fillMaxSize().background(p.bg)) {
            if (!s.settings.onboarded && s.loaded) {
                Onboarding(s, a)
                return@Box
            }
            AnimatedContent(tab, transitionSpec = {
                (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { (if (targetState.ordinal > initialState.ordinal) 1 else -1) * it / 12 }) togetherWith fadeOut(tween(120))
            }, label = "tab") { t ->
                when (t) {
                    Tab.HOME -> Home(s, a, onOverlay, update) { tab = it }
                    Tab.PLAN -> Plan(s, a) { onOverlay(Overlay.Fund) }
                    Tab.STATS -> StatsScreen(s)
                    Tab.SEARCH -> Search(s) { onOverlay(Overlay.Edit(it)) }
                }
            }
            Dock(tab, Modifier.align(Alignment.BottomCenter), onTab = { tab = it }, onAdd = { onOverlay(Overlay.Add()) })

            AnimatedVisibility(overlay is Overlay.Ask || overlay is Overlay.Settings, enter = slideInVertically(tween(280)) { it / 8 } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(200)) { it / 8 } + fadeOut(tween(160))) {
                Box(Modifier.fillMaxSize().background(p.bg)) {
                    when (overlay) {
                        is Overlay.Ask -> Assistant(s, a, overlay.q, onClose = { onOverlay(null) }, onSmart = { onOverlay(Overlay.Add()) })
                        Overlay.Settings -> SettingsScreen(s, a, update) { onOverlay(null) }
                        else -> {}
                    }
                }
            }
            when (overlay) {
                is Overlay.Add -> AddSheet(s, a, overlay, onDismiss = { onOverlay(null) })
                is Overlay.Edit -> EditSheet(s, a, overlay.tx, onDismiss = { onOverlay(null) })
                Overlay.Fund -> FundSheet(s, a, onDismiss = { onOverlay(null) })
                Overlay.Simulate -> SimulateSheet(s, a, onDismiss = { onOverlay(null) })
                else -> {}
            }
            if (overlay != null) BackHandler { onOverlay(null) }
            else if (tab != Tab.HOME) BackHandler { tab = Tab.HOME }
        }
    }
}

/** Barra inferior flotante y centrada, tipo dock, con el botón de agregar en medio. */
@Composable
fun Dock(tab: Tab, modifier: Modifier, onTab: (Tab) -> Unit, onAdd: () -> Unit) {
    val p = P
    Row(
        modifier.navigationBarsPadding().padding(bottom = 12.dp)
            .shadow(if (p.dark) 0.dp else 18.dp, CircleShape, ambientColor = p.ink.copy(alpha = 0.12f), spotColor = p.ink.copy(alpha = 0.12f))
            .clip(CircleShape).background(p.dock).border(1.dp, p.line, CircleShape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEachIndexed { i, t ->
            if (i == 2) {
                Box(Modifier.padding(horizontal = 4.dp).size(50.dp).clip(CircleShape).background(p.ink).press(onAdd), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, "Agregar movimiento", tint = p.bg, modifier = Modifier.size(26.dp))
                }
            }
            val sel = t == tab
            // La pestaña activa se ensancha y muestra su nombre, como un dock.
            Row(
                Modifier.clip(CircleShape).background(if (sel) p.surface2 else androidx.compose.ui.graphics.Color.Transparent).clickable { onTab(t) }
                    .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f))
                    .padding(horizontal = if (sel) 14.dp else 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, t.label, tint = if (sel) p.ink else p.faint, modifier = Modifier.size(21.dp))
                if (sel) {
                    Spacer(Modifier.width(6.dp))
                    Text(if (t == Tab.STATS) "Datos" else t.label, style = T.label.copy(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp)), color = p.ink, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String, sub: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.padding(start = 4.dp, end = 0.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = T.title, color = P.ink)
            if (sub != null) { Spacer(Modifier.height(2.dp)); Text(sub, style = T.small, color = P.muted) }
        }
        trailing()
        Spacer(Modifier.width(2.dp))
    }
}
