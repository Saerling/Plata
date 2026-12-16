package com.saerling.plata.data

import com.saerling.plata.detect.QuickParser
import java.util.Locale

/**
 * Asistente que responde con tus propios números, en el teléfono y sin internet.
 * No es un modelo de lenguaje: entiende las preguntas más comunes y calcula la respuesta exacta.
 */
object Asistente {
    val sugerencias = listOf(
        "¿Cuál fue mi gasto más grande este mes?",
        "¿Cuánto he gastado en Restaurantes los últimos 3 meses?",
        "¿Puedo gastar $80.000 hoy sin afectar mi presupuesto?",
        "¿Qué puedo hacer para ahorrar más?",
        "¿Cuánto se me va en gastos hormiga?",
        "¿Cuánto pago en suscripciones?",
        "¿Cómo va mi fondo de emergencia?",
    )

    private fun norm(s: String) = s.lowercase(Locale.ROOT).replace('á', 'a').replace('é', 'e').replace('í', 'i').replace('ó', 'o').replace('ú', 'u')

    fun answer(q: String, s: Snapshot, now: Long = System.currentTimeMillis()): String {
        val l = norm(q)
        val sum = Stats.summary(s, now)
        val months = Regex("(\\d+) mes").find(l)?.groupValues?.get(1)?.toIntOrNull()
        val range: Pair<Long, Long> = when {
            months != null -> Dates.addMonths(sum.start, -(months - 1)) to sum.end
            l.contains("semana") -> now - 7 * Dates.DAY to now + 1
            l.contains("hoy") && !l.contains("puedo") -> Dates.startOfDay(now) to now + 1
            l.contains("ano") || l.contains("año") -> now - 365 * Dates.DAY to now + 1
            l.contains("mes pasado") -> Dates.addMonths(sum.start, -1) to sum.start
            else -> sum.start to sum.end
        }
        val txs = Stats.inRange(s.txs, range.first, range.second)
        val exp = txs.filter { it.kind == Kind.EXPENSE }
        val label = when {
            months != null -> "en los últimos $months meses"
            l.contains("semana") -> "en los últimos 7 días"
            l.contains("hoy") -> "hoy"
            l.contains("mes pasado") -> "el mes pasado"
            else -> "en este ciclo"
        }

        if (l.contains("puedo") && (l.contains("gastar") || l.contains("comprar") || l.contains("pagar"))) {
            val want = QuickParser.parse(q.replace("?", ""), now).maxOfOrNull { it.amount } ?: return "¿Cuánto quieres gastar? Escríbelo con el monto, por ejemplo «¿Puedo gastar $50.000 hoy?»."
            if (sum.budget <= 0) return "Aún no tengo un presupuesto para comparar. Fíjalo en Plan o registra tus ingresos y te digo."
            return when {
                want <= sum.safeToday -> "Sí. Hoy puedes gastar hasta ${Money.fmt(sum.safeToday)} sin salirte del plan, y ${Money.fmt(want)} cabe con holgura."
                want <= sum.left -> "Puedes, pero te pasas del ritmo diario (${Money.fmt(sum.safeToday)}). Te quedarían ${Money.fmt(sum.left - want)} para ${sum.daysLeft} días, unos ${Money.fmt((sum.left - want) / sum.daysLeft)} diarios."
                else -> "Mejor no: te quedan ${Money.fmt(maxOf(0, sum.left))} libres hasta el corte y ${Money.fmt(want)} te sacaría del presupuesto por ${Money.fmt(want - sum.left)}."
            }
        }
        if (l.contains("mas grande") || l.contains("mayor") || l.contains("mas caro")) {
            val t = exp.maxByOrNull { it.amount } ?: return "No tienes gastos $label."
            return "Tu gasto más grande $label fue ${t.title}: ${Money.fmt(t.amount)}, el ${Dates.short(t.ts)} (${t.category})."
        }
        if (l.contains("hormiga") || l.contains("pequen")) {
            val ants = exp.filter { it.category == "Gasto hormiga" || it.amount <= s.settings.antLimit }
            val tot = ants.sumOf { it.amount }
            return "Llevas ${ants.size} gastos hormiga $label por ${Money.fmt(tot)}." + if (tot > 0) " Si los bajas a la mitad, ahorras unos ${Money.fmt(tot / 2)} al mes." else ""
        }
        if (l.contains("suscrip")) {
            val subs = s.recurring.filter { it.active && it.kind == Kind.EXPENSE }
            val month = subs.sumOf { perMonth(it) }
            val cat = exp.filter { it.category == "Suscripciones" }.sumOf { it.amount }
            return if (subs.isEmpty() && cat == 0L) "No tengo suscripciones registradas. Agrégalas en Plan › Programados y te aviso antes de cada cobro."
            else "Pagas unos ${Money.fmt(maxOf(month, cat))} al mes en suscripciones y pagos fijos" + if (subs.isNotEmpty()) ": " + subs.take(5).joinToString { "${it.name} ${Money.fmt(it.amount)}" } + "." else "."
        }
        if (l.contains("emergencia") || l.contains("fondo") || l.contains("colchon")) {
            val e = Stats.emergency(s, now)
            if (e.balance <= 0) return "Aún no tienes fondo de emergencia. Lo recomendado es juntar unos ${Money.fmt(e.suggested)} (3 meses de tus gastos). Puedes apartar desde Inicio o activar un porcentaje automático de cada ingreso."
            val months = String.format(java.util.Locale("es"), "%.1f", e.months)
            return "Tu fondo de emergencia tiene ${Money.fmt(e.balance)}: cubre unos $months meses de gastos. Vas en el ${(e.pct * 100).toInt()} % de la meta de ${Money.fmt(e.target)}."
        }
        if (l.contains("ahorr") || l.contains("consejo") || l.contains("recort")) return tips(s, sum)
        if (l.contains("ingres") || l.contains("gane") || l.contains("me pagaron")) {
            val inc = txs.filter { it.kind == Kind.INCOME }
            return "Tus ingresos $label suman ${Money.fmt(inc.sumOf { it.amount })} en ${inc.size} movimientos."
        }
        if (l.contains("queda") || l.contains("saldo") || l.contains("disponible") || l.contains("alcanza")) {
            if (sum.budget <= 0) return "Llevas ${Money.fmt(sum.expense)} gastados e ${Money.fmt(sum.income)} de ingresos este ciclo."
            return "Te quedan ${Money.fmt(maxOf(0, sum.left))} hasta el corte (${sum.daysLeft} días), unos ${Money.fmt(sum.safeToday)} por día. Ya usaste el ${(sum.usedPct * 100).toInt()} % del presupuesto."
        }
        // ¿cuánto en <categoría o comercio>?
        val cat = s.cats.firstOrNull { l.contains(norm(it.name)) }
        if (cat != null) {
            val l2 = txs.filter { it.category == cat.name }
            return "En ${cat.name} llevas ${Money.fmt(l2.sumOf { it.amount })} $label (${l2.size} movimientos)."
        }
        val merchant = s.txs.map { it.merchant }.filter { it.length >= 3 }.distinct().firstOrNull { l.contains(norm(it)) }
        if (merchant != null) {
            val l2 = txs.filter { it.merchant == merchant }
            return "En $merchant llevas ${Money.fmt(l2.sumOf { it.amount })} $label (${l2.size} veces)."
        }
        if (l.contains("gast") || l.contains("resumen") || l.contains("como voy")) {
            val top = exp.groupBy { it.category }.map { it.key to it.value.sumOf { t -> t.amount } }.sortedByDescending { it.second }.take(3)
            return "Has gastado ${Money.fmt(exp.sumOf { it.amount })} $label." + if (top.isNotEmpty()) " Lo que más pesa: " + top.joinToString { "${it.first} ${Money.fmt(it.second)}" } + "." else ""
        }
        return "Puedo responderte cuánto gastaste y en qué, si te alcanza para algo, tus gastos hormiga, suscripciones o cómo ahorrar. Prueba con una de las sugerencias."
    }

    fun perMonth(r: Recurring): Long = when (r.period) {
        Period.WEEKLY -> r.amount * 52 / 12
        Period.BIWEEKLY -> r.amount * 2
        Period.MONTHLY -> r.amount
        Period.YEARLY -> r.amount / 12
    }

    fun tips(s: Snapshot, sum: Summary): String {
        val out = mutableListOf<String>()
        sum.byCat.firstOrNull()?.let { out += "Tu mayor gasto es ${it.cat.name} (${Money.fmt(it.total)}). Ponle un tope en Plan y te aviso al 80 %." }
        if (sum.antTotal > 0) out += "Los gastos hormiga suman ${Money.fmt(sum.antTotal)} en ${sum.antCount} compras; reducirlos a la mitad te deja ${Money.fmt(sum.antTotal / 2)}."
        val subs = s.recurring.filter { it.active && it.kind == Kind.EXPENSE }.sumOf { perMonth(it) }
        if (subs > 0) out += "Revisa tus pagos fijos: ${Money.fmt(subs)} al mes. Cancelar uno que no uses es ahorro seguro."
        if (sum.prevExpense > 0 && sum.expense > sum.prevExpense) out += "Vas ${Money.fmt(sum.expense - sum.prevExpense)} por encima del ciclo pasado."
        if (sum.income > 0) out += "Prueba la regla 50/30/20: separa ${Money.fmt(sum.income / 5)} para ahorro apenas te llegue el ingreso."
        if (out.isEmpty()) out += "Registra unos días de movimientos y te doy consejos con tus números."
        return out.joinToString("\n\n")
    }
}

private fun maxOf(a: Long, b: Long) = if (a > b) a else b
