package com.saerling.plata

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.takahirom.roborazzi.captureRoboImage
import com.saerling.plata.data.Settings
import com.saerling.plata.data.ThemeMode
import com.saerling.plata.ui.App
import com.saerling.plata.ui.Fondo
import com.saerling.plata.ui.NoActions
import com.saerling.plata.ui.Overlay
import com.saerling.plata.ui.P
import com.saerling.plata.ui.PlataTheme
import com.saerling.plata.ui.T
import com.saerling.plata.ui.Tab
import com.saerling.plata.ui.Text
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Muestra: cada pantalla con el fondo de hoy (0), todo sobre la luz (1) y la luz con tarjetas (2). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class FondoTest(private val f: Int, private val th: String, private val scr: String) {
    @get:Rule val rule = createComposeRule()

    companion object {
        private val todas = listOf("portada", "inicio", "plan", "datos", "buscar", "registro", "detalle", "editar", "simular", "ajustes", "fondo", "asistente", "bienvenida")
        private val pocas = listOf("portada", "inicio", "plan", "datos", "buscar", "ajustes", "registro")
        private val largas = listOf("L-inicio", "L-plan", "L-datos", "L-ajustes", "L-fondo", "L-vacio")
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}")
        fun casos(): List<Array<Any>> = listOf(0, 1, 2).flatMap { f ->
            (todas + (if (f == 0) emptyList() else largas) + "video").map { arrayOf<Any>(f, "dia", it) } +
                (pocas + if (f == 0) emptyList() else listOf("L-inicio", "L-datos")).flatMap { s -> listOf(arrayOf<Any>(f, "noche", s), arrayOf<Any>(f, "nord", s)) }
        }
    }

    private var insets: () -> Unit = {}
    @Composable private fun Barras(c: Color) = Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 9.dp)) { Text("7:15", style = T.smallM, color = c) }
    }

    @Composable private fun Marco(oscura: () -> Boolean, content: @Composable () -> Unit) {
        val v = LocalView.current; val d = LocalDensity.current
        SideEffect { insets = { with(d) { ViewCompat.dispatchApplyWindowInsets(v, WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 36.dp.roundToPx(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 14.dp.roundToPx())).build()) } } }
        Box { content(); Barras(if (oscura()) Color.White else P.ink) }
    }

    @Test fun captura() {
        Fondo = f
        val s = Muestra.snap()
        val mode = when (th) { "noche" -> ThemeMode.DARK; "nord" -> ThemeMode.NORD; else -> ThemeMode.LIGHT }
        val n = scr.removePrefix("L-")
        if (scr == "video") RuntimeEnvironment.setQualifiers("w411dp-h891dp-hdpi")
        if (scr.startsWith("L-")) RuntimeEnvironment.setQualifiers("w411dp-h2900dp-mdpi")
        rule.mainClock.autoAdvance = false
        var azul by mutableStateOf(false)
        rule.setContent {
            var o by remember { mutableStateOf(when (n) {
                "registro" -> Overlay.Add(text = "almuerzo 18000\nuber 12.500 ayer\n+ venta 120k")
                "detalle" -> Overlay.Peek(s.txs[1]); "editar" -> Overlay.Edit(s.txs[1]); "simular" -> Overlay.Simulate
                "ajustes" -> Overlay.Settings; "fondo" -> Overlay.Fund; "asistente" -> Overlay.Ask("¿Puedo gastar $80.000 hoy?")
                else -> null
            }) }
            val snap = when (n) { "bienvenida" -> s.copy(settings = Settings()); "vacio" -> com.saerling.plata.data.Snapshot(settings = Settings(onboarded = true), loaded = true); else -> s }
            PlataTheme(mode) {
                Marco({ azul }) {
                    App(snap, NoActions, initialTab = when (n) { "plan" -> Tab.PLAN; "datos" -> Tab.STATS; "buscar" -> Tab.SEARCH; else -> Tab.HOME },
                        overlay = o, startBelow = n !in listOf("portada", "bienvenida", "video"), onLightBars = { azul = !it }, onOverlay = { o = it })
                }
            }
        }
        rule.mainClock.advanceTimeBy(100); rule.runOnUiThread { insets() }; rule.mainClock.advanceTimeBy(100)
        if (scr != "video") {
            repeat(if (n == "portada") 34 else 14) { rule.mainClock.advanceTimeBy(250) }
            rule.onRoot().captureRoboImage("build/fondo/$f-$th-$scr.png"); return
        }
        repeat(32) { rule.mainClock.advanceTimeBy(250) }
        var k = 0
        fun cuadros(c: Int) = repeat(c) { rule.mainClock.advanceTimeBy(33); rule.onRoot().captureRoboImage("build/fondo/video-$f/%04d.png".format(k++)) }
        fun desliza(dy: Float, pasos: Int = 11) {
            rule.onRoot().performTouchInput { down(Offset(width * 0.5f, height * if (dy < 0) 0.72f else 0.4f)) }
            repeat(pasos) { rule.onRoot().performTouchInput { moveBy(Offset(0f, dy / pasos), 16) }; cuadros(1) }
            rule.onRoot().performTouchInput { up() }
        }
        fun toca(d: String) { rule.onNodeWithContentDescription(d).performTouchInput { down(center) }; cuadros(1); rule.onNodeWithContentDescription(d).performTouchInput { up() } }
        cuadros(18); desliza(-560f); cuadros(34)
        desliza(-420f); cuadros(30)
        toca("Plan"); cuadros(26); desliza(-420f); cuadros(28); toca("Estadísticas"); cuadros(32); toca("Buscar"); cuadros(32)
        toca("Inicio"); cuadros(28); toca("Ajustes"); cuadros(40)
    }
}
