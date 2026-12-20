package com.saerling.plata.data

import kotlin.math.max

/**
 * Ritmo del gasto del día a día (sin pagos fijos): cuánto llevas frente a lo que tocaba hasta hoy
 * si repartieras parejo lo que tenías para vivir desde el inicio del ciclo hasta el pago.
 */
data class Pace(val spent: Long, val shouldHave: Long, val total: Long, val elapsed: Float) {
    /** Positivo: gastaste menos de lo que tocaba. */
    val delta: Long get() = shouldHave - spent
    val spentFrac: Float get() = if (total > 0) (spent.toFloat() / total).coerceIn(0f, 1f) else 0f
    /** 0 = vas bien, 1 = vas justo (hasta 5 % por encima), 2 = vas rápido. */
    val level: Int get() = when { delta >= 0 -> 0; -delta <= total / 20 -> 1; else -> 2 }
}

enum class UpKind { PAY, CUT, DUE, RESERVE }

/** Algo que viene: el pago, el corte, un fijo o plata apartada. */
data class Upcoming(val ts: Long, val label: String, val amount: Long, val kind: UpKind)

data class Point(val ts: Long, val balance: Long)

/** El saldo del ciclo hasta hoy y lo que se espera hasta el pago, con lo que viene en el camino. */
data class Outlook(val past: List<Point>, val future: List<Point>, val events: List<Upcoming>, val end: Long) {
    val endBalance: Long get() = future.lastOrNull()?.balance ?: past.lastOrNull()?.balance ?: 0
}

object Ahead {
    /** Movimientos que son pagos fijos programados: no cuentan para el ritmo del día a día. */
    private fun isFixed(t: Tx) = t.recurringId != 0L || t.source == Source.RECURRING

    /**
     * [cycleTxs] movimientos confirmados del ciclo; [remaining] lo que queda hoy; [fixedLeft] los fijos que faltan.
     * Null si todavía no hay con qué medir (sin ingreso ni presupuesto, o el ciclo recién empieza).
     */
    fun pace(cycleTxs: List<Tx>, start: Long, end: Long, now: Long, remaining: Long, fixedLeft: Long, known: Boolean, adjusts: List<Adjust> = emptyList()): Pace? {
        if (!known || end <= start) return null
        // Un fijo pagado por transferencia ("ya pagué el arriendo") tampoco es gasto del día a día.
        val paid = Market.live(adjusts, now).filter { it.kind == AdjKind.SKIP && it.label.isNotBlank() }
        fun saidPaid(t: Tx) = paid.any { Market.sameThing(it.label, t.merchant.ifBlank { t.note }) || Market.sameThing(it.label, t.category) }
        val spent = cycleTxs.filter { it.kind == Kind.EXPENSE && !it.pending && it.ts in start..now && !isFixed(it) && !saidPaid(it) }.sumOf { it.amount }
        val total = spent + max(0, remaining - fixedLeft)
        if (total <= 0) return null
        val elapsed = ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f)
        if (elapsed < 0.02f) return null
        return Pace(spent, (total * elapsed).toLong(), total, elapsed)
    }

    /**
     * Lo que viene desde hoy hasta [until]: fijos (descontado lo ya pagado), plata apartada con fecha, el pago y el corte.
     */
    fun events(dues: List<Due>, adjusts: List<Adjust>, payday: Long, paydayAmount: Long, cycleEnd: Long, now: Long, until: Long): List<Upcoming> {
        val t0 = Dates.startOfDay(now)
        val adj = Market.live(adjusts, now)
        val out = ArrayList<Upcoming>()
        Market.effectiveDues(dues, adj, until).filter { it.ts >= t0 }.forEach { out += Upcoming(it.ts, it.name, it.amount, UpKind.DUE) }
        adj.filter { it.kind == AdjKind.RESERVE && it.from >= t0 && it.from < until }
            .forEach { out += Upcoming(it.from, it.label.ifBlank { "Plata apartada" }, it.amount, UpKind.RESERVE) }
        when {
            payday in t0 until until -> out += Upcoming(payday, "Te pagan", paydayAmount, UpKind.PAY)
            cycleEnd in t0 until until -> out += Upcoming(cycleEnd, "Corte del ciclo", 0, UpKind.CUT)
        }
        return out.sortedBy { it.ts }
    }

    /**
     * Saldo de cada día del ciclo hasta hoy y la proyección hasta el pago: cada día sale lo del plan (comida, pasajes y lo libre)
     * y cada fijo o apartado sale el día que toca; lo que no tiene fecha sale hoy. [balanceNow] es lo disponible ahora.
     */
    fun outlook(cycleTxs: List<Tx>, fund: List<FundMove>, start: Long, now: Long, balanceNow: Long, v: Survival, events: List<Upcoming>): Outlook {
        val t0 = Dates.startOfDay(now)
        val moves = cycleTxs.filter { !it.pending && it.ts in start..now }.map { it.ts to it.signed } +
            fund.filter { it.ts in start..now }.map { it.ts to -it.amount }
        // La línea arranca el día que entró la plata del ciclo (antes de eso el saldo no dice nada), y como mucho 31 días atrás.
        val firstIncome = cycleTxs.filter { !it.pending && it.kind == Kind.INCOME && it.ts in start..now }.minOfOrNull { it.ts }
        var day = maxOf(Dates.startOfDay(firstIncome ?: start), Dates.startOfDay(t0 - 31 * Dates.DAY), Dates.startOfDay(start))
        val past = ArrayList<Point>()
        while (day < t0) {
            val next = Dates.startOfDay(day + Dates.DAY + Dates.DAY / 4)
            // Saldo al cerrar ese día (se dibuja al empezar el siguiente, igual que la proyección): lo de ahora menos todo lo que pasó después.
            past += Point(next, balanceNow - moves.filter { it.first >= next }.sumOf { it.second })
            day = next
        }
        // El punto de ahora (si un cierre cae justo en este instante, lo reemplaza).
        if (past.isNotEmpty() && past.last().ts >= now) past[past.size - 1] = Point(now, balanceNow) else past += Point(now, balanceNow)

        val future = ArrayList<Point>()
        val end = if (v.end > 0) Dates.startOfDay(v.end) else t0
        if (v.known && end > t0) {
            val dated = events.filter { (it.kind == UpKind.DUE || it.kind == UpKind.RESERVE) && it.ts < end }
            val datedSum = dated.sumOf { it.amount }
            // Si lo fechado no cuadra con los fijos del plan, se ajusta para que el total sea el mismo.
            val scale = if (datedSum > v.fixed && datedSum > 0) v.fixed.toDouble() / datedSum else 1.0
            val undated = max(0, v.fixed - datedSum)
            // Hoy va con lo de hoy; el resto de días reparte lo que queda de comida y pasajes.
            val avg = (v.food + v.transport - v.foodDay - v.transportDay) / max(1, v.daysLeft - 1) + v.freeDay
            // Lo que falta por gastar hoy; lo apartado para hoy que ya gastaste no se cobra otra vez (sale de los apartados de hoy).
            // La proyección usa lo que cuesta el plan completo (así muestra cuánto faltaría si no alcanza).
            val today0 = max(0, v.foodDay + v.transportDay + v.freeDay + v.reservedToday - v.spentToday)
            var bal = balanceNow
            var d = t0
            var i = 0
            while (d < end && i < 70) {
                val next = Dates.startOfDay(d + Dates.DAY + Dates.DAY / 4)
                val spend = if (i == 0) today0 + undated else avg
                val items = dated.filter { Dates.startOfDay(it.ts) == d }.sumOf { (it.amount * scale).toLong() } - (if (i == 0) v.reservedToday else 0)
                bal -= spend + items
                future += Point(next, bal)
                d = next; i++
            }
        }
        return Outlook(past, future, events, end)
    }
}
