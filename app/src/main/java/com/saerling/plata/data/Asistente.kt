package com.saerling.plata.data

import com.saerling.plata.detect.QuickParser
import java.util.Locale

/**
 * Asistente que responde con tus propios números, en el teléfono y sin internet.
 * No es un modelo de lenguaje: entiende las preguntas más comunes y calcula la respuesta exacta.
 */
object Asistente {
    val sugerencias = listOf(
        "¿Cuánto puedo gastar hoy y en qué?",
        "¿Puedo gastar $80.000 sin descuadrar el mes?",
        "¿Qué comidas me rinden para varios días?",
        "¿Qué compro en el mercado para que me rinda?",
        "¿Qué me puedo dar y qué no?",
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

        if (l.contains("puedo") && (l.contains("gastar") || l.contains("comprar") || l.contains("pagar") || l.contains("darme"))) {
            val want = QuickParser.parse(q.replace("?", ""), now).maxOfOrNull { it.amount }
            return if (want != null) canSpend(s, want, now) else todayText(s, now)
        }
        // Preguntas sobre lo ya gastado («¿cuánto gasté en comida?») van a las sumas de abajo, no a los consejos.
        val past = Regex("(gaste|gastado|llevo|pague|gastamos|se me fue)").containsMatchIn(l)
        if (!past && Regex("(lujo|darme|me puedo dar|no puedo|gustos?|antojo|capricho)").containsMatchIn(l)) return treats(s, now)
        if (!past && Regex("(mercado|que compro|lista de compra|cuanto compro|que debo comprar)").containsMatchIn(l)) return shoppingText(s, now)
        if (!past && Regex("(receta|cocin|almuerzo|que como|comidas?|que hago de comer|rinda.*dias|varios dias)").containsMatchIn(l)) return mealsText(s)
        if (!past && Regex("(rend|estir|economiz|sobreviv|aguant|llegar a fin)").containsMatchIn(l)) return stretchText(s, now)
        if (!past && Regex("(alcanza|diario|diariamente|por dia|al dia|cada dia|para que me)").containsMatchIn(l)) return todayText(s, now)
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

    private fun f(v: Long) = Money.fmt(v)

    /** Lo de hoy, dicho claro: comida, pasajes y libre. */
    fun todayText(s: Snapshot, now: Long): String {
        val v = Stats.survival(s, now = now)
        if (!v.known) return "No te queda plata registrada para este ciclo. Registra tu ingreso o tu presupuesto en Plan y te armo el plan del mes."
        return when (v.verdict) {
            Verdict.OK -> "Hoy puedes gastar unos ${f(v.today)}: ${f(v.foodDay)} en comida, ${f(v.transportDay)} en pasajes y ${f(v.freeDay)} libres para lo que quieras. Ya aparté ${f(v.fixed)} de pagos fijos y ${f(v.buffer)} para imprevistos hasta el corte (${v.daysLeft} días)."
            Verdict.TIGHT -> "Estás justo: con ${f(v.money)} cubres lo necesario hasta el corte, pero casi no sobra. Por día: ${f(v.foodDay)} en comida y ${f(v.transportDay)} en pasajes. Mejor nada de gustos hasta que entre plata."
            Verdict.SHORT -> "No alcanza para lo básico: te faltan unos ${f(v.shortfall)} para comida, pasajes y pagos fijos hasta el corte. Prioriza pagos fijos y mercado, cocina en olla para varios días y evita cualquier gasto que no sea necesario."
        }
    }

    fun canSpend(s: Snapshot, want: Long, now: Long): String {
        val before = Stats.survival(s, now = now)
        val after = Stats.survival(s, want, now)
        if (!before.known) return "Aún no sé cuánta plata tienes este ciclo. Registra tu ingreso o fija tu presupuesto en Plan."
        return when (after.verdict) {
            Verdict.OK -> "Sí puedes gastar ${f(want)}. Lo necesario sigue cubierto y te quedarían ${f(after.free)} libres, unos ${f(after.freeDay)} al día (antes ${f(before.freeDay)})."
            Verdict.TIGHT -> "Puedes, pero quedas justo: la comida (${f(after.foodDay)} al día) y los pasajes siguen cubiertos, aunque no te sobraría para gustos hasta el corte."
            Verdict.SHORT -> "Mejor no: con ese gasto de ${f(want)} te faltarían ${f(after.shortfall)} para comida, pasajes y pagos fijos hasta el corte." +
                if (before.verdict != Verdict.SHORT && before.free > 0) " Lo máximo que puedes gastar sin tocar lo necesario es ${f(before.free)}." else ""
        }
    }

    fun treats(s: Snapshot, now: Long): String {
        val v = Stats.survival(s, now = now)
        if (v.verdict == Verdict.SHORT) return "Este ciclo no te puedes dar gustos: lo que tienes no cubre lo básico. Ni domicilios ni salidas; cocina en casa y lleva almuerzo."
        val yes = Market.treats.filter { it.second <= v.freeDay }.map { it.first }
        val week = Market.treats.filter { it.second > v.freeDay && it.second <= v.free / 4 }.map { it.first }
        val no = Market.treats.filter { it.second > v.free / 4 }.map { it.first }
        return buildString {
            append("Te quedan ${f(max0(v.free))} libres hasta el corte, unos ${f(v.freeDay)} al día.")
            if (yes.isNotEmpty()) append("\n\nTodos los días puedes: ${yes.joinToString().lowercase()}.")
            if (week.isNotEmpty()) append("\n\nUna vez por semana: ${week.joinToString().lowercase()}.")
            if (no.isNotEmpty()) append("\n\nNo te alcanza ahora: ${no.joinToString().lowercase()}.")
            append("\n\nLos precios de los gustos son aproximados.")
        }
    }

    fun mealsText(s: Snapshot): String {
        val c = Market.costs(s.settings.prices)
        val mains = c.filter { it.r.meal == Meal.MAIN }.take(3)
        val b = c.firstOrNull { it.r.meal == Meal.BREAKFAST }
        return buildString {
            append("Comidas que rinden para varios días, de la más barata a la más cara:")
            mains.forEach { append("\n\n${it.r.emoji} ${it.r.name}: ${it.r.portions} porciones por ${f(it.total)}, unos ${f(it.perPortion)} el plato. Dura ${it.r.keepsDays} días. ${it.r.tip}") }
            if (b != null) append("\n\nDesayuno: ${b.r.name}, ${f(b.perPortion)}.")
            append("\n\nPrecios estimados de tienda de descuento; corrígelos en Plan › Mercado que rinde.")
        }
    }

    fun shoppingText(s: Snapshot, now: Long): String {
        val v = Stats.survival(s, now = now)
        val days = minOf(7, v.daysLeft)
        val sh = Market.shopping(days, v.foodDay * days, s.settings.prices)
        return buildString {
            append("Mercado para $days días por unos ${f(sh.total)}. En esos días consumes unos ${f(sh.used)}.")
            if (sh.leftoverNames.isNotEmpty()) append(" Te sobra para la semana siguiente: ${sh.leftoverNames.joinToString()}.")
            if (sh.used > v.foodDay * days) append(" Ojo: pasa tu cupo de comida de ${f(v.foodDay * days)}.")
            sh.lines.forEach { append("\n• ${it.packs} × ${it.item.name} (${it.item.pack}): ${f(it.cost)}") }
            append("\n\nCon eso cocinas: " + sh.menu.joinToString { it.r.name.lowercase() } + ".")
        }
    }

    fun stretchText(s: Snapshot, now: Long): String {
        val v = Stats.survival(s, now = now)
        val cheap = Market.costs(s.settings.prices).filter { it.r.meal == Meal.MAIN }.take(2)
        return buildString {
            append(todayText(s, now))
            append("\n\nPara que te rinda:")
            append("\n• Cocina una olla para 3 o 4 días: ${cheap.joinToString { "${it.r.name.lowercase()} (${f(it.perPortion)} el plato)" }}.")
            append("\n• Lleva almuerzo: comer afuera cuesta unos ${f(16_000)} contra ${f(cheap.firstOrNull()?.perPortion ?: 0)} en casa.")
            append("\n• Compra granos, arroz y huevos por paquete grande en el D1 o Ara; la fruta y verdura, en plaza.")
            if (s.settings.trips > 0) append("\n• Agrupa vueltas para usar el transbordo gratis de 125 minutos.")
            if (v.verdict != Verdict.OK) append("\n• Pausa suscripciones y domicilios hasta el próximo ingreso.")
        }
    }

    private fun max0(v: Long) = if (v < 0) 0 else v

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
