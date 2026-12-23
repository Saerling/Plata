package com.saerling.plata

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import com.saerling.plata.data.Settings
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.ThemeMode
import com.saerling.plata.ui.App
import com.saerling.plata.ui.NoActions
import com.saerling.plata.ui.Overlay
import com.saerling.plata.ui.PlataTheme
import com.saerling.plata.ui.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Una captura por pantalla con datos de ejemplo; GitHub Actions las publica en la rama «capturas». */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CapturasTest {
    @get:Rule val rule = createComposeRule()
    private val s = Muestra.snap()

    private fun shot(name: String, snap: Snapshot = s, theme: ThemeMode = ThemeMode.LIGHT, content: @Composable (Snapshot) -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { PlataTheme(theme) { content(snap) } }
        repeat(12) { rule.mainClock.advanceTimeBy(250) }
        rule.onRoot().captureRoboImage("build/capturas/$name.png")
    }
    private val noche = ThemeMode.DARK

    @Test fun portada() = shot("00-portada") { App(it, NoActions) }
    /** Un impulso corto deja la portada; un arrastre corto y lento vuelve a ella. */
    @Config(qualifiers = "w384dp-h832dp-450dpi")
    @Test fun portadaSeAsienta() {
        shot("27-tras-deslizar-lento") { App(it, NoActions) }
        fun espera() = repeat(10) { rule.mainClock.advanceTimeBy(200) }
        rule.onRoot().performTouchInput { swipe(Offset(500f, 1500f), Offset(500f, 1250f), 900) }; espera()
        rule.onNodeWithText("¿Y si gasto…?").assertDoesNotExist()
        rule.onRoot().performTouchInput { swipe(Offset(500f, 1500f), Offset(500f, 1100f), 80) }; espera()
        rule.onNodeWithText("¿Y si gasto…?").assertIsDisplayed()
        // El encabezado ya es el de día: el ícono pequeño ofrece volver a la portada.
        rule.onNodeWithContentDescription("Volver a la portada").assertHasClickAction()
        rule.onRoot().captureRoboImage("build/capturas/27-tras-deslizar.png")
        rule.onRoot().performTouchInput { swipe(Offset(500f, 1100f), Offset(500f, 1500f), 80) }; espera()
        rule.onNodeWithText("¿Y si gasto…?").assertDoesNotExist()
    }
    /** El primer gesto recién abierta, con la luz todavía moviéndose, también baja de la portada. */
    @Test fun primerGesto() {
        rule.mainClock.autoAdvance = false
        rule.setContent { PlataTheme(ThemeMode.LIGHT) { App(s, NoActions) } }
        repeat(6) { rule.mainClock.advanceTimeBy(100) }
        rule.onRoot().performTouchInput { swipe(Offset(500f, 1700f), Offset(500f, 700f), 250) }
        repeat(20) { rule.mainClock.advanceTimeBy(100) }
        rule.onNodeWithText("¿Y si gasto…?").assertIsDisplayed()
        rule.onNodeWithContentDescription("Volver a la portada").assertHasClickAction()
    }
    /** Al bajar, el título pequeño queda sobre la misma luz y la lista se desvanece debajo, sin corte. */
    @Test fun planPlegado() {
        shot("28-plan-plegado") { App(it, NoActions, initialTab = Tab.PLAN) }
        rule.onRoot().performTouchInput { swipe(Offset(500f, 1700f), Offset(500f, 900f), 600) }
        repeat(10) { rule.mainClock.advanceTimeBy(200) }
        rule.onRoot().captureRoboImage("build/capturas/28-plan-plegado.png")
    }
    /** A medio deslizar, la fila de vidrio tapa la acción que hay debajo. */
    @Test fun filaDeslizada() {
        shot("29-fila-deslizada") { App(it, NoActions, initialTab = Tab.SEARCH) }
        rule.onNodeWithText("Uber").performTouchInput { down(center); repeat(12) { moveBy(Offset(30f, 0f), 16) } }
        repeat(4) { rule.mainClock.advanceTimeBy(100) }
        rule.onRoot().captureRoboImage("build/capturas/29-fila-deslizada.png")
    }
    @Test fun inicio() = shot("01-inicio") { App(it, NoActions, startBelow = true) }
    @Test fun inicioOscuro() = shot("02-inicio-oscuro", theme = noche) { App(it, NoActions, startBelow = true) }
    @Config(qualifiers = "w411dp-h3000dp-mdpi") @Test fun inicioEntero() = shot("21-inicio-entero") { App(it, NoActions, startBelow = true) }
    @Test fun inicioNord() = shot("22-inicio-nord", theme = ThemeMode.NORD) { App(it, NoActions, startBelow = true) }
    @Test fun plan() = shot("03-plan") { App(it, NoActions, initialTab = Tab.PLAN) }
    @Config(qualifiers = "w411dp-h2600dp-mdpi") @Test fun planEntero() = shot("23-plan-entero", theme = noche) { App(it, NoActions, initialTab = Tab.PLAN) }
    @Test fun estadisticas() = shot("04-estadisticas") { App(it, NoActions, initialTab = Tab.STATS) }
    @Test fun estadisticasOscuro() = shot("05-estadisticas-oscuro", theme = noche) { App(it, NoActions, initialTab = Tab.STATS) }
    @Config(qualifiers = "w411dp-h2600dp-mdpi") @Test fun estadisticasEntero() = shot("24-estadisticas-entero") { App(it, NoActions, initialTab = Tab.STATS) }
    @Config(qualifiers = "w411dp-h2600dp-mdpi") @Test fun estadisticasNord() = shot("30-estadisticas-nord", theme = ThemeMode.NORD) { App(it, NoActions, initialTab = Tab.STATS) }
    @Test fun buscar() = shot("06-buscar") { App(it, NoActions, initialTab = Tab.SEARCH) }
    @Test fun asistente() = shot("07-asistente") { App(it, NoActions, overlay = Overlay.Ask("¿Puedo gastar $80.000 hoy?")) }
    @Test fun registro() = shot("08-registro") { App(it, NoActions, startBelow = true, overlay = Overlay.Add(text = "almuerzo 18000\nuber 12.500 ayer\n+ venta 120k")) }
    @Test fun detalle() = shot("25-detalle") { App(it, NoActions, startBelow = true, overlay = Overlay.Peek(it.txs[1])) }
    @Test fun editar() = shot("26-editar") { App(it, NoActions, startBelow = true, overlay = Overlay.Edit(it.txs[1])) }
    @Test fun ajustes() = shot("09-ajustes") { App(it, NoActions, overlay = Overlay.Settings) }
    @Config(qualifiers = "w411dp-h3200dp-mdpi") @Test fun ajustesNube() = shot("20-ajustes-entero", s.copy(settings = s.settings.copy(cloudOn = true))) { App(it, NoActions, overlay = Overlay.Settings) }
    @Test fun bienvenida() = shot("10-bienvenida", s.copy(settings = Settings())) { App(it, NoActions) }
    @Test fun fondo() = shot("12-fondo") { App(it, NoActions, overlay = Overlay.Fund) }
    @Test fun fondoOscuro() = shot("13-fondo-oscuro", theme = noche) { App(it, NoActions, overlay = Overlay.Fund) }
    @Test fun actualizacion() = shot("14-actualizacion") { App(it, NoActions, startBelow = true, update = com.saerling.plata.sys.Release(9, "0.1.9", "Fondo de emergencia y diseño nuevo", "", 0)) }
    @Test fun simular() = shot("15-simular") { App(it, NoActions, startBelow = true, overlay = Overlay.Simulate) }
    @Test fun asistenteRinde() = shot("16-asistente-rinde") { App(it, NoActions, overlay = Overlay.Ask("¿Qué comidas me rinden para varios días?")) }
    @Test fun cambios() = shot("17-hasta-el-pago", Muestra.conCambios()) { App(it, NoActions, initialTab = Tab.PLAN) }
    @Test fun cambiosInicio() = shot("18-inicio-con-cambios", Muestra.conCambios()) { App(it, NoActions, startBelow = true) }
    @Test fun cambiosAsistente() = shot("19-asistente-en-cuenta", Muestra.conCambios()) { App(it, NoActions, overlay = Overlay.Ask("¿Qué tienes en cuenta?")) }
    @Test fun vacio() = shot("11-vacio", Snapshot(settings = Settings(onboarded = true), loaded = true)) { App(it, NoActions, startBelow = true) }
}
