package com.saerling.plata.data

import java.util.Calendar

object Money {
    /** 36165 → "$36.165". Sin java.text para no cargar formateadores en cada fila. */
    fun fmt(v: Long, sign: Boolean = false): String {
        val neg = v < 0
        val s = StringBuilder(kotlin.math.abs(v).toString())
        var i = s.length - 3
        while (i > 0) { s.insert(i, '.'); i -= 3 }
        val p = when { neg -> "-"; sign && v > 0 -> "+"; else -> "" }
        return "$p$$s"
    }

    /** Forma corta para gráficas: 1.2M, 850k. */
    fun short(v: Long): String {
        val a = kotlin.math.abs(v)
        val p = if (v < 0) "-" else ""
        return when {
            a >= 1_000_000 -> p + "$" + trim(a / 1_000_000.0) + "M"
            a >= 1_000 -> p + "$" + trim(a / 1_000.0) + "k"
            else -> p + "$" + a
        }
    }

    private fun trim(d: Double): String {
        val r = Math.round(d * 10) / 10.0
        return if (r % 1.0 == 0.0) r.toLong().toString() else r.toString().replace('.', ',')
    }
}

/** Fechas sin java.time pesado en arranque (minSdk 26 lo tiene, pero Calendar basta y es más barato aquí). */
object Dates {
    val months = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    val days = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    const val DAY = 86_400_000L

    /** Medianoche local. Se llama miles de veces al agrupar movimientos: sin crear un Calendar salvo si ese día hubo cambio de horario. */
    fun startOfDay(ts: Long): Long {
        val z = java.util.TimeZone.getDefault()
        val off = z.getOffset(ts)
        val day = Math.floorDiv(ts + off, DAY) * DAY - off
        return if (z.getOffset(day) == off) day else slowStart(ts)
    }

    private fun slowStart(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Inicio del ciclo que contiene [ts], con el día de corte que elija el usuario (1 = mes calendario). */
    fun cycleStart(ts: Long, startDay: Int): Long {
        val c = Calendar.getInstance().apply { timeInMillis = startOfDay(ts) }
        val d = startDay.coerceIn(1, 28)
        if (c.get(Calendar.DAY_OF_MONTH) < d) c.add(Calendar.MONTH, -1)
        c.set(Calendar.DAY_OF_MONTH, d)
        return c.timeInMillis
    }

    fun addMonths(ts: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = ts; add(Calendar.MONTH, n) }.timeInMillis

    fun dayLabel(ts: Long, now: Long = System.currentTimeMillis()): String {
        val d = startOfDay(ts)
        val t = startOfDay(now)
        return when (d) {
            t -> "Hoy"
            t - DAY -> "Ayer"
            else -> {
                val c = Calendar.getInstance().apply { timeInMillis = ts }
                days[c.get(Calendar.DAY_OF_WEEK) - 1].replaceFirstChar { it.uppercase() } + ", " + c.get(Calendar.DAY_OF_MONTH) + " " +
                    months[c.get(Calendar.MONTH)].take(3)
            }
        }
    }

    fun short(ts: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = ts }
        return "${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)].take(3)}"
    }

    fun time(ts: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = ts }
        val h = c.get(Calendar.HOUR); val m = c.get(Calendar.MINUTE)
        return "${if (h == 0) 12 else h}:${m.toString().padStart(2, '0')} ${if (c.get(Calendar.AM_PM) == 0) "a. m." else "p. m."}"
    }

    fun monthName(ts: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = ts }
        return months[c.get(Calendar.MONTH)].replaceFirstChar { it.uppercase() }
    }

    fun next(ts: Long, p: Period): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        when (p) {
            Period.WEEKLY -> add(Calendar.DAY_OF_YEAR, 7)
            Period.BIWEEKLY -> add(Calendar.DAY_OF_YEAR, 15)
            Period.MONTHLY -> add(Calendar.MONTH, 1)
            Period.YEARLY -> add(Calendar.YEAR, 1)
        }
    }.timeInMillis
}
