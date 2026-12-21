package com.saerling.plata

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

    private fun shot(name: String, snap: Snapshot = s, dark: Boolean = false, content: @Composable (Snapshot) -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { PlataTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { content(snap) } }
        repeat(12) { rule.mainClock.advanceTimeBy(250) }
        rule.onRoot().captureRoboImage("build/capturas/$name.png")
    }

    @Test fun inicio() = shot("01-inicio") { App(it, NoActions) }
    @Test fun inicioOscuro() = shot("02-inicio-oscuro", dark = true) { App(it, NoActions) }
    @Test fun plan() = shot("03-plan") { App(it, NoActions, initialTab = Tab.PLAN) }
    @Test fun estadisticas() = shot("04-estadisticas") { App(it, NoActions, initialTab = Tab.STATS) }
    @Test fun estadisticasOscuro() = shot("05-estadisticas-oscuro", dark = true) { App(it, NoActions, initialTab = Tab.STATS) }
    @Test fun buscar() = shot("06-buscar") { App(it, NoActions, initialTab = Tab.SEARCH) }
    @Test fun asistente() = shot("07-asistente") { App(it, NoActions, overlay = Overlay.Ask("¿Puedo gastar $80.000 hoy?")) }
    @Test fun registro() = shot("08-registro") { App(it, NoActions, overlay = Overlay.Add(text = "almuerzo 18000\nuber 12.500 ayer\n+ venta 120k")) }
    @Test fun ajustes() = shot("09-ajustes") { App(it, NoActions, overlay = Overlay.Settings) }
    @Config(qualifiers = "w411dp-h3200dp-mdpi") @Test fun ajustesNube() = shot("20-conectar-claude", s.copy(settings = s.settings.copy(cloudOn = true))) { App(it, NoActions, overlay = Overlay.Settings) }
    @Test fun bienvenida() = shot("10-bienvenida", s.copy(settings = Settings())) { App(it, NoActions) }
    @Test fun fondo() = shot("12-fondo") { App(it, NoActions, overlay = Overlay.Fund) }
    @Test fun fondoOscuro() = shot("13-fondo-oscuro", dark = true) { App(it, NoActions, overlay = Overlay.Fund) }
    @Test fun actualizacion() = shot("14-actualizacion") { App(it, NoActions, update = com.saerling.plata.sys.Release(9, "0.1.9", "Fondo de emergencia y diseño nuevo", "", 0)) }
    @Test fun simular() = shot("15-simular") { App(it, NoActions, overlay = Overlay.Simulate) }
    @Test fun asistenteRinde() = shot("16-asistente-rinde") { App(it, NoActions, overlay = Overlay.Ask("¿Qué comidas me rinden para varios días?")) }
    @Test fun cambios() = shot("17-hasta-el-pago", Muestra.conCambios()) { App(it, NoActions, initialTab = Tab.PLAN) }
    @Test fun cambiosInicio() = shot("18-inicio-con-cambios", Muestra.conCambios()) { App(it, NoActions) }
    @Test fun cambiosAsistente() = shot("19-asistente-en-cuenta", Muestra.conCambios()) { App(it, NoActions, overlay = Overlay.Ask("¿Qué tienes en cuenta?")) }
    @Test fun vacio() = shot("11-vacio", Snapshot(settings = Settings(onboarded = true), loaded = true)) { App(it, NoActions) }
}
