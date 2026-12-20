package com.saerling.plata

import com.saerling.plata.data.*
import com.saerling.plata.detect.PlanParser
import org.junit.Test
import org.junit.Assert.*
import java.util.Calendar

/** Frases sueltas del día a día: cada una debe volverse un cambio de solo ese día (salvo que diga otra fecha). */
class FrasesTest {
    val now = Calendar.getInstance().apply { set(2026, 11, 20, 13, 0, 0) }.timeInMillis
    val t0 = Dates.startOfDay(now)
    fun one(s: String): Adjust = PlanParser.parse(s, now, listOf("Arriendo"))!!.adds.single()

    @Test fun comidas() {
        val cases = mapOf(
            "ya tengo cena hoy" to 4, "hoy me gastaron el almuerzo" to 2, "hoy me invitaron a almorzar" to 2, "ya almorcé" to 2,
            "ya cené" to 4, "hoy no ceno" to 4, "no voy a almorzar hoy" to 2, "mi mamá me hizo el almuerzo" to 2,
            "el almuerzo de hoy me lo pagó mi novia" to 2, "hoy me dieron desayuno" to 1, "hoy no gasto en comida" to 7,
            "esta noche ceno donde mi novia" to 4, "ya comí" to 2,
        )
        cases.forEach { (s, mask) ->
            val a = one(s)
            assertEquals(s, AdjKind.MEAL_FREE, a.kind); assertEquals(s, mask, a.meal)
            assertEquals(s, t0, a.from); assertTrue(s, a.until in t0 + Dates.DAY / 2..t0 + Dates.DAY * 3 / 2)
        }
        assertTrue(one("mañana me invitan a cenar").from > t0)
        assertEquals(AdjKind.MEAL_HOME, one("hoy solo voy a cenar en casa").kind)
        // Lo contrario no se toma como comida resuelta.
        listOf("no tengo cena", "hoy no tengo almuerzo", "me pago el almuerzo yo", "tengo almuerzo afuera").forEach { s ->
            val r = PlanParser.parse(s, now, emptyList())
            assertTrue(s, r == null || r.adds.none { it.kind == AdjKind.MEAL_FREE })
        }
        assertEquals(Long.MAX_VALUE, one("no desayuno nunca").until)
    }

    @Test fun pasajes() {
        listOf("hoy voy en bici", "hoy me llevan en carro", "hoy no necesito pasajes").forEach { s ->
            val a = one(s); assertEquals(s, AdjKind.NO_TRANSPORT, a.kind); assertEquals(s, t0, a.from); assertTrue(s, a.until < t0 + 2 * Dates.DAY)
        }
        assertTrue(one("mañana camino a la u").from > t0)
    }
}
