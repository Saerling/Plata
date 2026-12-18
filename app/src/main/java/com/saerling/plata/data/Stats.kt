package com.saerling.plata.data

import kotlin.math.max

data class CatSum(val cat: Category, val total: Long, val count: Int, val budget: Long)

data class Summary(
    val start: Long,
    val end: Long,
    val income: Long,
    val expense: Long,
    val budget: Long,
    val upcoming: Long,
    val safeToday: Long,
    val left: Long,
    val daysLeft: Int,
    val usedPct: Float,
    val byCat: List<CatSum>,
    val antTotal: Long,
    val antCount: Int,
    val prevExpense: Long,
    /** Lo apartado al fondo (neto) en este ciclo: sale de lo disponible. */
    val fundNet: Long,
) {
    val available: Long get() = income - expense - fundNet
}

data class AheadView(val pace: Pace?, val outlook: Outlook)

data class Emergency(val balance: Long, val target: Long, val suggested: Long, val avgMonth: Long, val months: Float, val pct: Float)

object Stats {
    fun inRange(txs: List<Tx>, start: Long, end: Long) = txs.filter { !it.pending && it.ts in start until end }

    fun summary(s: Snapshot, now: Long = System.currentTimeMillis()): Summary {
        val st = s.settings
        val start = Dates.cycleStart(now, st.cycleDay)
        val end = Dates.addMonths(start, 1)
        val txs = inRange(s.txs, start, end)
        val income = txs.filter { it.kind == Kind.INCOME }.sumOf { it.amount }
        val expenses = txs.filter { it.kind == Kind.EXPENSE }
        val expense = expenses.sumOf { it.amount }
        val prevStart = Dates.addMonths(start, -1)
        val prevExpense = inRange(s.txs, prevStart, start).filter { it.kind == Kind.EXPENSE }.sumOf { it.amount }
        val prevIncome = inRange(s.txs, prevStart, start).filter { it.kind == Kind.INCOME }.sumOf { it.amount }
        val catBudgets = s.cats.filter { it.kind == Kind.EXPENSE }.sumOf { it.budget }
        val budget = when {
            st.budget > 0 -> st.budget
            catBudgets > 0 -> catBudgets
            else -> max(income, prevIncome)
        }
        // Cada fecha que falte antes del corte cuenta (un pago semanal puede caer 4 veces).
        val upcoming = s.recurring.filter { it.active && it.kind == Kind.EXPENSE }.sumOf { r ->
            var n = 0L; var t = r.next; var guard = 0
            while (t < now && guard++ < 1000) t = Dates.next(t, r.period)
            while (t < end && n < 40) { n++; t = Dates.next(t, r.period) }
            n * r.amount
        } +
            if (pending) s.pending.filter { it.kind == Kind.EXPENSE && it.ts in start until end }.sumOf { it.amount }
        val left = budget - expense - upcoming
        val today0 = Dates.startOfDay(now)
        val daysLeft = max(1, ((end - today0) / Dates.DAY).toInt())
        // Lo de hoy se descuenta entero del cupo de hoy, no repartido entre los días que faltan.
        val spentToday = expenses.filter { it.ts >= today0 }.sumOf { it.amount }
        val safeToday = max(0, (budget - (expense - spentToday) - upcoming) / daysLeft - spentToday)
        val byCat = expenses.groupBy { it.category }.map { (name, l) ->
            val c = s.cat(name); CatSum(c, l.sumOf { it.amount }, l.size, c.budget)
        }.sortedByDescending { it.total }
        val ants = expenses.filter { it.category == "Gasto hormiga" || it.amount <= st.antLimit }
        return Summary(start, end, income, expense, budget, upcoming, if (budget > 0) safeToday else 0, left, daysLeft,
            if (budget > 0) (expense.toFloat() / budget).coerceIn(0f, 1.5f) else 0f, byCat, ants.sumOf { it.amount }, ants.size, prevExpense,
            s.fund.filter { it.ts in start until end }.sumOf { it.amount })
    }

    /** Fondo de emergencia: saldo, meta y cuántos meses de gastos cubre (promedio de los últimos 3 ciclos con datos). */
    fun emergency(s: Snapshot, now: Long = System.currentTimeMillis()): Emergency {
        val m = months(s, 4, now).dropLast(1).map { it.third }.filter { it > 0 }
        val avg = if (m.isNotEmpty()) m.sum() / m.size else summary(s, now).expense
        val suggested = avg * 3
        val target = if (s.settings.fundTarget > 0) s.settings.fundTarget else suggested
        val bal = s.fundBalance
        return Emergency(bal, target, suggested, avg, if (avg > 0) bal.toFloat() / avg else 0f, if (target > 0) (bal.toFloat() / target).coerceIn(0f, 1f) else 0f)
    }

    /** Plan de supervivencia del ciclo con lo que queda; [spend] simula un gasto extra antes de calcular. */
    fun survival(s: Snapshot, spend: Long = 0, now: Long = System.currentTimeMillis()): Survival {
        val sum = summary(s, now)
        val st = s.settings
        val today0 = Dates.startOfDay(now)
        // Lo de hoy se suma de vuelta para repartir desde el inicio del día y luego se descuenta entero del cupo de hoy.
        val spentToday = s.txs.filter { !it.pending && it.kind == Kind.EXPENSE && it.ts >= today0 }.sumOf { it.amount }
        val money = (if (sum.income > 0) sum.available else sum.budget - sum.expense - sum.fundNet) + spentToday - spend
        val end = Market.endOf(st.adjusts, sum.end, now)
        return Market.planDays(money, now, end, dues(s, now, end), st.fare, st.trips, st.transportDays, st.bufferPct, st.food,
            st.adjusts, spentToday + spend, sum.income > 0 || sum.budget > 0)
    }

    /** Ritmo del mes, saldo hasta el pago y lo que viene, para el Inicio. */
    fun ahead(s: Snapshot, v: Survival, now: Long = System.currentTimeMillis()): AheadView {
        val sum = summary(s, now)
        val t0 = Dates.startOfDay(now)
        val end = if (v.end > 0) v.end else sum.end
        val until = maxOf(end + Dates.DAY, t0 + 12 * Dates.DAY)
        val cycle = inRange(s.txs, sum.start, sum.end)
        val remaining = v.money - v.spentToday
        // Lo que viene son los fijos; los movimientos por confirmar ya pasaron (igual cuentan en el plan, salen hoy).
        val events = Ahead.events(dues(s, now, until, pending = false), s.settings.adjusts, v.payday, v.paydayAmount, sum.end, now, until)
        return AheadView(
            Ahead.pace(cycle, sum.start, end, now, remaining, v.fixed, v.known, s.settings.adjusts),
            Ahead.outlook(cycle, s.fund, sum.start, now, remaining, v, events),
        )
    }

    /** Cada pago fijo o pendiente que cae antes de [end] (un semanal puede caer varias veces). */
    fun dues(s: Snapshot, now: Long, end: Long, pending: Boolean = true): List<Due> {
        val out = ArrayList<Due>()
        for (r in s.recurring) if (r.active && r.kind == Kind.EXPENSE) {
            var t = r.next; var guard = 0
            while (t < now && guard++ < 1000) t = Dates.next(t, r.period)
            var n = 0
            while (t < end && n++ < 40) { out += Due(t, r.amount, r.name); t = Dates.next(t, r.period) }
        }
        if (pending) s.pending.filter { it.kind == Kind.EXPENSE && it.ts >= Dates.cycleStart(now, s.settings.cycleDay) && it.ts < end }.forEach { out += Due(it.ts, it.amount, it.merchant.ifBlank { it.category }) }
        return out
    }

    /** Lo que de verdad gastas al día en comida (restaurantes, mercado, gasto hormiga), con 14+ días de datos; null si aún no hay. */
    fun realFoodDay(s: Snapshot, now: Long = System.currentTimeMillis()): Long? {
        val from = now - 30 * Dates.DAY
        val food = setOf("Restaurantes", "Mercado")
        val l = s.txs.filter { !it.pending && it.kind == Kind.EXPENSE && it.ts >= from && it.category in food }
        val first = s.txs.filter { !it.pending && it.ts >= from }.minOfOrNull { it.ts } ?: return null
        val days = ((now - first) / Dates.DAY).toInt()
        if (days < 14 || l.isEmpty()) return null
        return l.sumOf { it.amount } / days
    }

    /** Gasto por día del ciclo (para la gráfica de barras). */
    fun daily(s: Snapshot, start: Long, end: Long): LongArray {
        val n = max(1, ((end - start) / Dates.DAY).toInt())
        val out = LongArray(n)
        for (t in s.txs) if (!t.pending && t.kind == Kind.EXPENSE && t.ts in start until end) {
            val i = ((t.ts - start) / Dates.DAY).toInt().coerceIn(0, n - 1); out[i] += t.amount
        }
        return out
    }

    /** Totales de los últimos [months] ciclos, del más viejo al actual: (ingresos, gastos). */
    fun months(s: Snapshot, months: Int, now: Long = System.currentTimeMillis()): List<Triple<Long, Long, Long>> {
        val cur = Dates.cycleStart(now, s.settings.cycleDay)
        return (months - 1 downTo 0).map { k ->
            val a = Dates.addMonths(cur, -k); val b = Dates.addMonths(a, 1)
            val l = inRange(s.txs, a, b)
            Triple(a, l.filter { it.kind == Kind.INCOME }.sumOf { it.amount }, l.filter { it.kind == Kind.EXPENSE }.sumOf { it.amount })
        }
    }

    fun topMerchants(txs: List<Tx>, n: Int = 5) = txs.filter { it.kind == Kind.EXPENSE && it.merchant.isNotBlank() }
        .groupBy { it.merchant }.map { it.key to it.value.sumOf { t -> t.amount } }.sortedByDescending { it.second }.take(n)

    /** Gastos que se repiten cada mes con el mismo comercio y monto parecido: candidatos a suscripción. */
    fun detectRecurring(s: Snapshot): List<Pair<String, Long>> {
        val known = s.recurring.map { it.name.lowercase() }.toSet()
        return s.txs.filter { it.kind == Kind.EXPENSE && it.merchant.isNotBlank() && !it.pending }
            .groupBy { it.merchant.lowercase() }
            .filter { (k, l) -> k !in known && l.size >= 2 && l.map { Dates.monthName(it.ts) }.distinct().size >= 2 &&
                l.maxOf { it.amount } - l.minOf { it.amount } <= l.maxOf { it.amount } / 10 }
            .map { it.value.first().merchant to it.value.first().amount }
            .take(5)
    }
}
