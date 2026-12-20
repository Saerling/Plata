package com.saerling.plata

import com.saerling.plata.data.*
import org.junit.Test
import org.junit.Assert.*
import java.util.Calendar
class SplitTest {
    val now = Calendar.getInstance().apply { set(2026, 11, 20, 13, 0, 0) }.timeInMillis
    val end = Dates.startOfDay(Calendar.getInstance().apply { set(2027, 0, 1, 12, 0, 0) }.timeInMillis)
    @Test fun shortCase() {
        val noBus = Adjust(AdjKind.NO_TRANSPORT, 0, Long.MAX_VALUE, anchor = end)
        val v = Market.planDays(86_917, now, end, emptyList(), 3_550, 2, 5, 10, FoodProfile(), listOf(noBus))
        assertEquals(Verdict.SHORT, v.verdict)
        assertEquals(v.today, v.splitFood + v.splitBus + v.splitFree)
        assertEquals(0, v.splitFree); assertEquals(v.today, v.splitFood)
        println("short today=${v.today} foodDay=${v.foodDay} days=${v.daysLeft}")
    }
    @Test fun shortNoGustos() {
        val lunch = Adjust(AdjKind.MEAL_FREE, Dates.startOfDay(now), Dates.startOfDay(now + Dates.DAY + Dates.DAY / 4), 0, 2)
        listOf(emptyList(), listOf(lunch)).forEach { adj ->
            val v = Market.planDays(250_000, now, end, emptyList(), 3_550, 2, 5, 10, FoodProfile(), adj)
            assertEquals(Verdict.SHORT, v.verdict); assertEquals(0, v.splitFree)
            assertEquals(v.today, v.splitFood + v.splitBus)
            assertTrue(v.today <= v.foodDay + v.transportDay)
        }
    }
    @Test fun shortWithFixed() {
        val v = Market.planDays(300_000, now, end, listOf(Due(now + Dates.DAY, 200_000, "Arriendo")), 3_550, 2, 5, 10, FoodProfile(), emptyList())
        assertEquals(Verdict.SHORT, v.verdict)
        assertEquals((300_000 - 200_000) / v.daysLeft.toLong(), v.today)
    }
    @Test fun okCase() {
        val v = Market.planDays(2_000_000, now, end, emptyList(), 3_550, 2, 5, 10, FoodProfile(), emptyList())
        assertEquals(Verdict.OK, v.verdict)
        assertEquals(v.foodDay, v.splitFood); assertEquals(v.freeDay, v.splitFree)
        assertEquals(v.today, v.splitFood + v.splitBus + v.splitFree)
    }
    @Test fun dinnerCovered() {
        val dinner = Adjust(AdjKind.MEAL_FREE, Dates.startOfDay(now), Dates.startOfDay(now + Dates.DAY + Dates.DAY / 4), 0, 4)
        val lunchOut = FoodProfile(dinnerOut = true)
        val a = Market.planDays(2_000_000, now, end, emptyList(), 3_550, 2, 5, 10, lunchOut, emptyList())
        val b = Market.planDays(2_000_000, now, end, emptyList(), 3_550, 2, 5, 10, lunchOut, listOf(dinner))
        assertEquals(14_000, a.foodDay - b.foodDay)
    }
}
