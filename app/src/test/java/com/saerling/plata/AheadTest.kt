package com.saerling.plata

import com.saerling.plata.data.*
import org.junit.Test
import org.junit.Assert.*
import java.util.Calendar

class AheadTest {
    val now = Calendar.getInstance().apply { set(2026, 11, 18, 10, 0, 0) }.timeInMillis // viernes 18 dic
    fun d(m: Int, day: Int, y: Int = 2026) = Dates.startOfDay(Calendar.getInstance().apply { set(y, m - 1, day, 12, 0, 0) }.timeInMillis)
    val start = d(12, 1)
    val pay = Adjust(AdjKind.PAYDAY, d(12, 29), Long.MAX_VALUE, 1_200_000)
    val gifts = Adjust(AdjKind.RESERVE, d(12, 24), Long.MAX_VALUE, 150_000, label = "regalos")
    val rent = Due(d(12, 26), 400_000, "Arriendo")

    fun plan(money: Long, adj: List<Adjust>, dues: List<Due> = listOf(rent)) =
        Market.planDays(money, now, Market.endOf(adj, d(1, 1, 2027), now), dues, 3_550, 2, 5, 10, FoodProfile(), adj)

    @Test fun eventsSortedAndSkipped() {
        val ev = Ahead.events(listOf(rent), listOf(pay, gifts), d(12, 29), 1_200_000, d(1, 1, 2027), now, d(12, 30))
        assertEquals(listOf(UpKind.RESERVE, UpKind.DUE, UpKind.PAY), ev.map { it.kind })
        assertEquals("regalos", ev[0].label)
        // "ya pagué el arriendo": el fijo desaparece de lo que viene.
        val skip = Adjust(AdjKind.SKIP, 0, Long.MAX_VALUE, 0, label = "arriendo", anchor = d(12, 29))
        val ev2 = Ahead.events(listOf(rent), listOf(pay, skip), d(12, 29), 0, d(1, 1, 2027), now, d(12, 30))
        assertEquals(listOf(UpKind.PAY), ev2.map { it.kind })
        // Sin pago dicho: aparece el corte.
        val ev3 = Ahead.events(emptyList(), emptyList(), 0, 0, d(12, 25), now, d(12, 30))
        assertEquals(UpKind.CUT, ev3.single().kind)
    }

    @Test fun outlookEndsWhereThePlanSays() {
        val money = 1_010_200L
        val v = plan(money, listOf(pay, gifts))
        val ev = Ahead.events(listOf(rent), listOf(pay, gifts), v.payday, v.paydayAmount, d(1, 1, 2027), now, d(12, 30))
        val txs = listOf(Tx(1, 1_500_000, Kind.INCOME, "Salario", ts = d(12, 13) + 3_600_000), Tx(2, 489_800, Kind.EXPENSE, "Mercado", ts = d(12, 15) + 3_600_000))
        val o = Ahead.outlook(txs, emptyList(), start, now, money, v, ev)
        assertEquals(d(12, 14), o.past.first().ts) // cierre del día que entró la plata
        assertEquals(1_500_000, o.past.first().balance)
        assertEquals(money, o.past.last().balance)
        assertEquals(v.daysLeft, o.future.size)
        assertEquals(d(12, 29), o.future.last().ts)
        assertEquals(now, o.past.last().ts)
        // Lo que queda al final cuadra con el plan (± redondeo del promedio diario).
        val expected = money - v.fixed - v.food - v.transport - v.freeDay * v.daysLeft
        assertTrue("end=${o.endBalance} expected≈$expected", kotlin.math.abs(o.endBalance - expected) < 50)
        // El día de los regalos baja más que un día normal.
        val i24 = o.future.indexOfFirst { it.ts == d(12, 25) }
        val drop24 = o.future[i24 - 1].balance - o.future[i24].balance
        val drop23 = o.future[i24 - 2].balance - o.future[i24 - 1].balance
        assertTrue(drop24 > drop23 + 100_000)
        println("fin=${o.endBalance} plan: fixed=${v.fixed} food=${v.food} transport=${v.transport} free=${v.free} buffer=${v.buffer}")
    }

    @Test fun shortEndsAtShortfall() {
        val v = plan(300_000, listOf(pay, gifts))
        assertEquals(Verdict.SHORT, v.verdict)
        val ev = Ahead.events(listOf(rent), listOf(pay, gifts), v.payday, v.paydayAmount, d(1, 1, 2027), now, d(12, 30))
        val o = Ahead.outlook(emptyList(), emptyList(), start, now, 300_000, v, ev)
        assertTrue("end=${o.endBalance} short=${v.shortfall}", kotlin.math.abs(o.endBalance + v.shortfall) < 50)
    }

    @Test fun reservedTodayNotTwice() {
        val today = Adjust(AdjKind.RESERVE, Dates.startOfDay(now), Long.MAX_VALUE, 100_000, label = "regalo")
        val money = 1_000_000L
        val v = Market.planDays(money + 150_000, now, d(12, 29), emptyList(), 3_550, 2, 5, 10, FoodProfile(), listOf(pay, today), spentToday = 150_000)
        val ev = Ahead.events(emptyList(), listOf(pay, today), v.payday, 0, d(1, 1, 2027), now, d(12, 30))
        val o = Ahead.outlook(emptyList(), emptyList(), start, now, money, v, ev)
        val expected = v.money - v.fixed - v.food - v.transport - v.freeDay * v.daysLeft
        assertTrue("end=${o.endBalance} expected≈$expected", kotlin.math.abs(o.endBalance - expected) < 50)
    }

    @Test fun pace() {
        val txs = listOf(
            Tx(1, 300_000, Kind.EXPENSE, "Mercado", ts = d(12, 5)),
            Tx(2, 400_000, Kind.EXPENSE, "Vivienda", ts = d(12, 2), recurringId = 7), // fijo: no cuenta
        )
        val pc = Ahead.pace(txs, start, d(12, 29), now, 900_000, 100_000, true)!!
        assertEquals(300_000, pc.spent)
        assertEquals(1_100_000, pc.total)
        assertTrue(pc.elapsed in 0.6f..0.66f)
        assertTrue(pc.delta > 0); assertEquals(0, pc.level)
        assertNull(Ahead.pace(txs, start, d(12, 29), now, 900_000, 0, false))
        val fast = Ahead.pace(listOf(Tx(1, 1_000_000, Kind.EXPENSE, "Ropa", ts = d(12, 3))), start, d(12, 29), now, 200_000, 0, true)!!
        assertEquals(2, fast.level)
        // Arriendo pagado por transferencia y dicho "ya pagué el arriendo": no cuenta como gasto del día a día.
        val rentTx = Tx(3, 400_000, Kind.EXPENSE, "Vivienda", merchant = "Arriendo", ts = d(12, 2))
        val skip = Adjust(AdjKind.SKIP, 0, Long.MAX_VALUE, 0, label = "arriendo", anchor = d(12, 29))
        assertEquals(300_000, Ahead.pace(listOf(txs[0], rentTx), start, d(12, 29), now, 900_000, 100_000, true, listOf(pay, skip))!!.spent)
    }

    @Test fun refactorKeepsSkipMath() {
        val partial = Adjust(AdjKind.SKIP, 0, Long.MAX_VALUE, 300_000, label = "arriendo", anchor = d(12, 29))
        val v = plan(1_000_000, listOf(pay, partial))
        assertEquals(100_000, v.fixed)
        assertEquals(300_000, v.skipped)
        val full = plan(1_000_000, listOf(pay, partial.copy(amount = 0)))
        assertEquals(0, full.fixed); assertEquals(400_000, full.skipped)
    }
}
