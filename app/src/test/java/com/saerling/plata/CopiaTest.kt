package com.saerling.plata

import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Backup
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Money
import com.saerling.plata.data.Nube
import com.saerling.plata.data.Settings
import com.saerling.plata.data.SwipeAct
import com.saerling.plata.data.ThemeMode
import com.saerling.plata.ui.firstEmoji
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CopiaTest {
    /** Tu copia en archivo devuelve también los ajustes y lo aprendido, pero nunca la clave. */
    @Test fun laCopiaDevuelveTodoMenosLaClave() {
        val base = Muestra.conCambios()
        val s = base.copy(rules = mapOf("tostao" to "Gasto hormiga"), settings = base.settings.copy(aiKey = "CLAVE", fare = 4100, prices = mapOf("Huevos" to 18_000L),
            theme = ThemeMode.NORD, swipeRight = SwipeAct.EDIT, lunchOut = true))
        val txt = Backup.toJson(s, full = true)
        assertFalse(txt.contains("CLAVE"))
        val r = Backup.fromJson(txt)
        assertEquals(s.rules, r.rules)
        assertEquals(s.settings.copy(aiKey = "MIA"), r.settings!!(Settings(aiKey = "MIA", onboarded = true)))
        assertEquals(s.txs.size, r.tx.size); assertEquals(s.fund.size, r.fund.size)
    }

    @Test fun laNubeNoLlevaAjustesNiReglas() {
        val p = Nube.payload(Muestra.snap().copy(rules = mapOf("tostao" to "Gasto hormiga")))
        assertFalse(p.contains("\"settings\"")); assertFalse(p.contains("\"rules\""))
    }

    /** La medianoche rápida da lo mismo que un Calendar, también donde hay cambio de horario. */
    @Test fun medianoche() {
        val old = TimeZone.getDefault()
        try {
            for (z in listOf("America/Bogota", "America/Santiago", "Europe/Madrid", "Asia/Kolkata")) {
                TimeZone.setDefault(TimeZone.getTimeZone(z))
                var t = 1_767_225_600_000L
                repeat(1500) {
                    val c = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                    assertEquals("$z $t", c.timeInMillis, Dates.startOfDay(t))
                    t += 7 * 3_600_000L + 1234
                }
            }
        } finally { TimeZone.setDefault(old) }
    }

    /** El widget, el Inicio y el asistente salen de la misma cuenta. */
    @Test fun elAsistenteDiceLoMismoQueElInicio() {
        val s = Muestra.snap()
        assertTrue(Asistente.answer("¿Cuánto me queda?", s).contains(Money.fmt(s.today().plan.today)))
    }

    /** El CSV que Plata exporta vuelve con la misma fecha y hora, y leerlo dos veces da lo mismo. */
    @Test fun elCsvEsEstable() {
        val s = Muestra.snap(); val csv = Backup.toCsv(s.txs)
        val a = Backup.fromCsv(csv) { _, _ -> "Otros" }; Thread.sleep(5); val b = Backup.fromCsv(csv) { _, _ -> "Otros" }
        assertEquals(a, b); assertEquals(s.txs.map { it.ts / 60_000 }, a.map { it.ts / 60_000 }); assertEquals(s.txs.map { it.signed }, a.map { it.signed })
    }

    @Test fun horasDeOtrasApps() {
        fun h(s: String) = Calendar.getInstance().apply { timeInMillis = Backup.fromCsv("fecha,monto\n$s,5000") { _, _ -> "Otros" }.single().ts }.let { it.get(Calendar.HOUR_OF_DAY) * 100 + it.get(Calendar.MINUTE) }
        assertEquals(1405, h("2026-12-18T14:05:33")); assertEquals(1505, h("18/12/2026 3:05 p. m.")); assertEquals(5, h("18/12/2026 12:05 a. m.")); assertEquals(1200, h("18/12/2026"))
    }

    @Test fun montosOcultosEnRespuestas() {
        assertEquals("Te quedan \$ •••• y \$ ••••.", com.saerling.plata.ui.veil("Te quedan \$1.230.200 y -\$36,1k.", true))
    }

    /** Al escribir otro emoji, queda el último y entero. */
    @Test fun ultimoEmoji() { assertEquals("🏠", firstEmoji("🍔🏠")); assertEquals("", firstEmoji("")) }
}
