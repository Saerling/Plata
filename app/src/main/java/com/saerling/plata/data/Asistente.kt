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
        "¿Qué tienes en cuenta para estos días?",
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

        if (Regex("(que (tienes|tenes) en cuenta|que te dije|que cambia|que sabes de (los|estos) (proximos )?dias|que estas contando|cuando me pagan)").containsMatchIn(l)) return planList(s, now)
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
            return if (subs.isEmpty() && cat == 0L) "No tengo suscripciones registradas. Agrégalas en Plan › Programados y las descuento de lo que puedes gastar antes de que lleguen."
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
            // Las mismas cuentas del Inicio: dos respuestas distintas para lo mismo no sirven.
            val v = Stats.survival(s, now = now)
            if (!v.known) return "Llevas ${Money.fmt(sum.expense)} gastados y ${Money.fmt(sum.income)} de ingresos este ciclo."
            return "Te quedan ${Money.fmt(maxOf(0, v.money - v.spentToday))} ${until(v)} (${v.daysLeft} ${if (v.daysLeft == 1) "día" else "días"}). Hoy puedes gastar ${Money.fmt(v.today)}." +
                if (sum.budget > 0) " Ya usaste el ${(sum.usedPct * 100).toInt()} % del presupuesto." else ""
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
        return realFoodNote(s, now).let { note -> when (v.verdict) {
            Verdict.OK -> "Hoy puedes gastar unos ${f(v.today)}: ${f(v.foodDay)} en comida (${foodLine(s)}), ${f(v.transportDay)} en pasajes y ${f(v.freeDay)} libres para lo que quieras. ${setAside(v)} ${until(v)} (${v.daysLeft} días)."
            Verdict.TIGHT -> "Estás justo: con ${f(v.money)} cubres lo necesario ${until(v)}, pero casi no sobra. Por día: ${f(v.foodDay)} en comida y ${f(v.transportDay)} en pasajes. Mejor nada de gustos hasta que entre plata."
            Verdict.SHORT -> (if (s.settings.lunchOut) "Si llevas almuerzo de casa en vez de comprarlo, ahorras unos ${f(s.settings.lunchPrice - Market.homeMain(s.settings.prices))} al día. " else "") + "No alcanza para lo básico: te faltan unos ${f(v.shortfall)} para comida, pasajes y pagos fijos ${until(v)}. ${if (v.today <= 0) "Hoy no hay nada para gastar: lo que tienes va a los pagos fijos." else "Hoy te tocan ${f(v.today)}: ${f(v.splitFood)} para comer" + (if (v.splitBus > 0) " y ${f(v.splitBus)} para pasajes" else "") + " (comer completo cuesta ${f(v.foodDay)})."} Prioriza pagos fijos y mercado, cocina en olla para varios días y evita cualquier gasto que no sea necesario."
        } + note + counting(v) }
    }

    /** "hasta que te paguen el 30 dic" o "hasta el corte". */
    fun until(v: Survival): String = if (v.payday > 0) "hasta que te paguen el ${Dates.short(v.payday)}" else "hasta el corte"

    private fun setAside(v: Survival): String {
        val fijos = v.fixed - v.reserved
        val parts = listOfNotNull(
            "${f(fijos)} de pagos fijos".takeIf { fijos > 0 },
            "${f(v.reserved)} para lo que me dijiste que vas a gastar".takeIf { v.reserved > 0 },
            "${f(v.buffer)} para imprevistos".takeIf { v.buffer > 0 },
        )
        if (parts.isEmpty()) return "No hay pagos fijos ni colchón que apartar"
        return "Ya aparté " + (if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " y " + parts.last())
    }

    private fun counting(v: Survival): String {
        val l = v.adjusts.filter { it.kind != AdjKind.PAYDAY }
        return if (l.isEmpty()) "" else "\n\nTengo en cuenta: " + l.joinToString("; ") { Market.describe(it).replaceFirstChar { c -> c.lowercase() } } + "."
    }

    /**
     * Si el mensaje cuenta algo de los días que vienen («hasta el 30 no pago pasajes»), devuelve la lista nueva y la respuesta.
     * null si es una pregunta normal.
     */
    fun applyPlan(text: String, s: Snapshot, now: Long = System.currentTimeMillis()): Pair<List<Adjust>, String>? {
        val fixed = s.recurring.filter { it.active && it.kind == Kind.EXPENSE }.map { it.name }
        val r = com.saerling.plata.detect.PlanParser.parse(text, now, fixed) ?: return null
        val before = Stats.survival(s, now = now)
        var list = Market.live(s.settings.adjusts, now)
        val removed = when {
            r.clear -> list.also { list = emptyList() }
            r.remove != null -> list.filter(r.remove).also { gone -> list = list - gone.toSet() }
            else -> emptyList()
        }
        for (a in r.adds) {
            // Una sola fecha de pago; para lo demás, lo nuevo reemplaza a lo mismo dicho antes.
            list = when (a.kind) {
                AdjKind.PAYDAY -> list.filter { it.kind != AdjKind.PAYDAY }
                AdjKind.RESERVE, AdjKind.SKIP -> list.filter { !(it.kind == a.kind && Market.sameThing(it.label, a.label) && it.from == a.from) }
                else -> list.filter { !(it.kind == a.kind && it.meal == a.meal && it.from == a.from) }
            } + a
        }
        // Lo dicho sin fecha vale hasta el pago (o el corte) que rige ahora.
        val endNow = Market.endOf(list, Stats.summary(s, now).end, now)
        list = list.map { if (it.kind != AdjKind.PAYDAY && (it.until == Long.MAX_VALUE && it.kind != AdjKind.RESERVE || it.kind == AdjKind.RESERVE && it.from == 0L)) it.copy(anchor = endNow) else it }
        if (r.byLabel && removed.isEmpty()) return null // «borra el último gasto» no es de esto: que responda el asistente normal.
        val after = Stats.survival(s.copy(settings = s.settings.copy(adjusts = list)), now = now)
        val out = StringBuilder()
        if (r.adds.isNotEmpty()) out.append("Listo, lo tengo en cuenta:\n").append(r.adds.joinToString("\n") { "• " + Market.describe(it, now) })
        if (removed.isNotEmpty()) { if (out.isNotEmpty()) out.append("\n\n"); out.append(if (r.clear) "Borré todo lo que me habías dicho (${removed.size})." else "Quité: " + removed.joinToString("; ") { Market.describe(it, now) } + ".") }
        else if ((r.clear || r.remove != null) && r.adds.isEmpty()) out.append("No tenía nada de eso en cuenta.")
        r.notes.forEach { if (out.isNotEmpty()) out.append("\n\n"); out.append(it) }
        if (after.known && (after.today != before.today || after.free != before.free || after.verdict != before.verdict)) {
            out.append("\n\n")
            out.append(when (after.verdict) {
                Verdict.SHORT -> "Con esto te faltan unos ${f(after.shortfall)} para lo necesario ${until(after)}."
                else -> "Ahora hoy puedes gastar unos ${f(after.today)} (antes ${f(before.today)})" +
                    (if (after.verdict == Verdict.OK) " y te quedan ${f(after.free)} libres ${until(after)}." else ", pero quedas justo: nada de gustos por ahora.")
            })
        }
        return list to out.toString()
    }

    /** Lo que Plata tiene en cuenta ahora mismo. */
    fun planList(s: Snapshot, now: Long): String {
        val l = Market.live(s.settings.adjusts, now)
        if (l.isEmpty()) return "Por ahora no me has dicho nada especial para los próximos días. Puedes decirme cosas como «me pagan el 30», «hasta el viernes no pago pasajes», «ya pagué el arriendo» o «el 24 voy a gastar 150k en regalos»."
        val v = Stats.survival(s, now = now)
        return "Esto tengo en cuenta ${until(v)}:\n" + l.joinToString("\n") { "• " + Market.describe(it, now) } +
            "\n\nPara quitar algo, dime «olvida lo de los pasajes» o «borra todo», o hazlo en Plan."
    }

    fun realFoodNote(s: Snapshot, now: Long): String {
        val real = Stats.realFoodDay(s, now) ?: return ""
        val plan = Stats.survival(s, now = now).foodDay
        return when {
            real > plan * 12 / 10 -> " Ojo: en el último mes de verdad gastaste unos ${f(real)} al día en comida, más que el plan."
            real < plan * 8 / 10 -> " En el último mes gastaste unos ${f(real)} al día en comida, menos que el plan: vas bien."
            else -> ""
        }
    }

    fun canSpend(s: Snapshot, want: Long, now: Long): String {
        val before = Stats.survival(s, now = now)
        val after = Stats.survival(s, want, now)
        if (!before.known) return "Aún no sé cuánta plata tienes este ciclo. Registra tu ingreso o fija tu presupuesto en Plan."
        return when (after.verdict) {
            Verdict.OK -> "Sí puedes gastar ${f(want)}. Lo necesario sigue cubierto y te quedarían ${f(after.free)} libres, unos ${f(after.freeDay)} al día (antes ${f(before.freeDay)})."
            Verdict.TIGHT -> "Puedes, pero quedas justo: la comida (${f(after.foodDay)} al día) y los pasajes siguen cubiertos, aunque no te sobraría para gustos ${until(after)}."
            Verdict.SHORT -> "Mejor no: con ese gasto de ${f(want)} te faltarían ${f(after.shortfall)} para comida, pasajes y pagos fijos ${until(after)}." +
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
            append("Te quedan ${f(max0(v.free))} libres ${until(v)}, unos ${f(v.freeDay)} al día.")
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
            append("\n\nCon precios del D1 del ${Market.PRICES_DATE}, más sazón y gas. Corrígelos en Plan › Mercado que rinde.")
        }
    }

    fun shoppingText(s: Snapshot, now: Long): String {
        val v = Stats.survival(s, now = now)
        val days = minOf(7, v.daysLeft)
        val fp = s.settings.food
        if (fp.mainsAtHome == 0 && fp.breakfastOut) return "Según tu perfil comes todo afuera, así que no hay mercado que armar. Si cocinas alguna comida, cámbialo en Ajustes › Cómo comes."
        val sh = Market.shopping(days, Market.homeDay(fp) * days, fp.prices, fp.mainsAtHome, !fp.breakfastOut)
        return buildString {
            append("Mercado para $days días por unos ${f(sh.total)}. En esos días consumes unos ${f(sh.used)}.")
            if (sh.leftoverNames.isNotEmpty()) append(" Te sobra para la semana siguiente: ${sh.leftoverNames.joinToString()}.")

            sh.lines.forEach { append("\n• ${it.packs} × ${it.item.name} (${it.item.pack}): ${f(it.cost)}") }
            val cook = (sh.menu + listOfNotNull(sh.breakfast)).joinToString { it.r.name.lowercase() }
            if (cook.isNotEmpty()) append("\n\nCon eso cocinas: $cook.")
        }
    }

    fun stretchText(s: Snapshot, now: Long): String {
        val v = Stats.survival(s, now = now)
        val cheap = Market.costs(s.settings.prices).filter { it.r.meal == Meal.MAIN }.take(2)
        return buildString {
            append(todayText(s, now))
            append("\n\nPara que te rinda:")
            append("\n• Cocina una olla para 3 o 4 días: ${cheap.joinToString { "${it.r.name.lowercase()} (${f(it.perPortion)} el plato)" }}.")
            append("\n• Lleva almuerzo: el corrientazo en Bogotá va de ${f(14_000)} a ${f(18_000)} (Acodres, 2026) y uno de casa te sale en unos ${f(Market.homeMain(s.settings.prices))}.")
            append("\n• Compra granos, arroz y huevos por paquete grande en el D1 o Ara; la fruta y verdura, en plaza.")
            if (s.settings.trips > 0) append("\n• Agrupa vueltas para usar el transbordo gratis de 125 minutos.")
            if (v.verdict != Verdict.OK) append("\n• Pausa suscripciones y domicilios hasta el próximo ingreso.")
        }
    }

    /** "almuerzo afuera $14.000, desayuno y comida en casa". */
    fun foodLine(s: Snapshot): String {
        val p = s.settings.food
        val out = listOfNotNull(if (p.breakfastOut) "desayuno ${f(p.breakfastPrice)}" else null, if (p.lunchOut) "almuerzo ${f(p.lunchPrice)}" else null, if (p.dinnerOut) "comida ${f(p.dinnerPrice)}" else null)
        val home = listOfNotNull(if (!p.breakfastOut) "desayuno" else null, if (!p.lunchOut) "almuerzo" else null, if (!p.dinnerOut) "comida" else null)
        return listOfNotNull(if (out.isNotEmpty()) out.joinToString(", ") + " afuera" else null, if (home.isNotEmpty()) home.joinToString(" y ") + " en casa" else null,
            if (p.snack > 0) "onces ${f(p.snack)}" else null).joinToString("; ")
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
