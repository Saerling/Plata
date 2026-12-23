package com.saerling.plata.data

import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Un producto de mercado con su presentación y precio de referencia (editable por el usuario). */
data class Item(val id: String, val name: String, val pack: String, val price: Long, val verified: Boolean = false)

enum class Meal { BREAKFAST, MAIN }

/** Receta que rinde: cuántas porciones da y cuántos días aguanta en la nevera. [use] = fracción de cada paquete. */
data class Recipe(val name: String, val emoji: String, val meal: Meal, val portions: Int, val keepsDays: Int, val use: List<Pair<String, Double>>, val tip: String)

data class RecipeCost(val r: Recipe, val total: Long, val perPortion: Long)

data class ShopLine(val item: Item, val packs: Int, val cost: Long, val usedQty: Double = packs.toDouble())

data class Shopping(val days: Int, val lines: List<ShopLine>, val total: Long, val menu: List<RecipeCost>, val breakfast: RecipeCost?, val used: Long) {
    /** Lo que sobra en la despensa para la semana siguiente (paquetes enteros que no se acaban). */
    val leftover: Long get() = total - used
    /** Productos de los que sobra al menos un tercio del paquete. */
    val leftoverNames: List<String> get() = lines.filter { it.packs - it.usedQty >= 0.33 }.map { it.item.name.lowercase() }
}

enum class Verdict { OK, TIGHT, SHORT }

/** Cómo come el usuario: qué comidas compra afuera y a qué precio. Almuerzo corriente en Bogotá 2026: $14.000-$18.000 (Acodres). */
data class FoodProfile(
    val breakfastOut: Boolean = false, val lunchOut: Boolean = true, val dinnerOut: Boolean = false,
    val breakfastPrice: Long = 8_000, val lunchPrice: Long = 14_000, val dinnerPrice: Long = 14_000,
    val snack: Long = 3_000, val prices: Map<String, Long> = emptyMap(),
) {
    val mainsAtHome: Int get() = (if (lunchOut) 0 else 1) + (if (dinnerOut) 0 else 1)
}

/** Cómo queda el mes: primero lo necesario, luego imprevistos y al final lo libre. */
data class Survival(
    val money: Long,          // lo que queda hasta el corte
    val daysLeft: Int,
    val fixed: Long,          // pagos fijos/pendientes que faltan (arriendo, servicios…)
    val transport: Long,      // pasajes hasta el corte
    val food: Long,           // comida mínima hasta el corte, cocinando en casa
    val buffer: Long,         // colchón para imprevistos
    val free: Long,           // lo que sobra para gustos (puede ser negativo)
    val verdict: Verdict,
    val spentToday: Long = 0,
    /** false si no hay ingreso ni presupuesto registrados: no se puede opinar todavía. */
    val known: Boolean = true,
    /** Hasta cuándo se reparte (el próximo pago o el corte); 0 si no se sabe. */
    val end: Long = 0,
    /** Lo apartado para gastos que dijiste que vienen (regalos, matrícula…), incluido en [fixed]. */
    val reserved: Long = 0,
    /** Comida y pasajes de hoy según lo que dijiste (pueden ser 0); -1 = usar el promedio. */
    val todayFood: Long = -1, val todayTransport: Long = -1,
    /** Lo apartado para hoy que ya se gastó: no se descuenta dos veces. */
    val reservedToday: Long = 0,
    /** Lo que se dejó de contar porque dijiste que ya lo pagaste o que no lo pagas. */
    val skipped: Long = 0,
    val payday: Long = 0, val paydayAmount: Long = 0,
    val adjusts: List<Adjust> = emptyList(),
) {
    val needs: Long get() = fixed + transport + food
    val foodDay: Long get() = if (todayFood >= 0) todayFood else food / max(1, daysLeft)
    val transportDay: Long get() = if (todayTransport >= 0) todayTransport else transport / max(1, daysLeft)
    /** Si vas justo, no hay plata para gustos aunque sobre algo: eso queda como colchón. */
    val freeDay: Long get() = if (verdict == Verdict.OK) max(0, free) / max(1, daysLeft) else 0
    /**
     * Lo que puede salir hoy sin poner en riesgo lo necesario, menos lo que ya gastaste hoy.
     * Si no alcanza, es lo que queda después de los pagos fijos repartido parejo entre los días que faltan.
     */
    val today: Long get() = max(0, (if (verdict == Verdict.SHORT) min(max(0, money - fixed) / max(1, daysLeft), foodDay + transportDay) else foodDay + transportDay + freeDay) + reservedToday - spentToday)

    /** Para qué es [today]: primero comida, luego pasajes; lo que sobre es para gustos solo si vas bien (si no, queda en comida). Suman [today]. */
    val splitBus: Long get() = min(today - min(today, foodDay), transportDay)
    val splitFree: Long get() = if (verdict == Verdict.OK) today - min(today, foodDay) - splitBus else 0
    val splitFood: Long get() = today - splitBus - splitFree
    val shortfall: Long get() = if (verdict == Verdict.SHORT) max(0, needs - money) else 0
}

object Market {
    /**
     * Precios de referencia de tienda de descuento (D1, Ara, Isimo) en Bogotá, dic 2026.
     * Son estimados: no se pudieron leer en la página del D1. El usuario los corrige en la app con lo que ve en su tienda.
     */
    /** Fecha en que se leyeron los precios marcados como verificados en d1.com.co. */
    const val PRICES_DATE = "16 dic 2026"

    val items = listOf(
        Item("arroz", "Arroz Albar", "2,5 kg", 9_750, true), Item("lentejas", "Lenteja", "500 g", 1_590, true),
        Item("frijol", "Fríjol", "500 g", 4_500), Item("garbanzo", "Garbanzo", "500 g", 3_900), Item("pasta", "Pasta", "500 g", 2_600),
        Item("avena", "Avena en hojuelas", "500 g", 3_200), Item("huevos", "Huevo AA", "30 unidades", 16_490, true),
        Item("aceite", "Aceite vegetal", "3 litros", 19_490, true), Item("papa", "Papa capira", "2,5 kg", 11_900, true),
        Item("platano", "Plátano", "1 kg", 3_650, true), Item("cebolla", "Cebolla cabezona", "1 kg", 3_700, true),
        Item("tomate", "Tomate chonto", "1 kg", 4_600, true), Item("pollo", "Trozos de pechuga", "500 g", 9_490, true),
        Item("carne", "Carne molida 85/15", "500 g", 15_700, true), Item("atun", "Atún en agua", "170 g", 4_450, true),
        Item("leche", "Leche entera", "900 ml", 3_150, true), Item("queso", "Queso mozzarella", "400 g", 10_500, true),
        Item("banano", "Banano", "1 unidad", 500, true), Item("arepas", "Arepas", "5 unidades", 3_500), Item("pan", "Pan tajado", "1 paquete", 5_500),
        Item("cafe", "Café", "250 g", 9_500), Item("azucar", "Azúcar", "1 kg", 3_350, true), Item("panela", "Panela", "1 kg", 6_450, true),
        Item("zanahoria", "Zanahoria", "1 kg", 2_800),
    )

    /** Cantidades de un plato de verdad (350-450 g), no de muestra; [use] es la fracción de cada paquete. */
    val recipes = listOf(
        Recipe("Lentejas con arroz, plátano y huevo", "🍲", Meal.MAIN, 4, 3,
            listOf("lentejas" to 1.0, "arroz" to 0.16, "platano" to 0.5, "huevos" to 4 / 30.0, "cebolla" to 0.15, "tomate" to 0.2, "aceite" to 0.03),
            "Haz la olla el domingo: dura 3 días en la nevera y se congela bien."),
        Recipe("Fríjoles con arroz, plátano y huevo", "🫘", Meal.MAIN, 5, 4,
            listOf("frijol" to 1.0, "arroz" to 0.2, "platano" to 0.75, "huevos" to 5 / 30.0, "cebolla" to 0.15, "tomate" to 0.2, "aceite" to 0.03),
            "Remoja el fríjol la noche anterior: se cocina en la mitad del tiempo y gastas menos gas."),
        Recipe("Arroz con pollo y verduras", "🍗", Meal.MAIN, 4, 3,
            listOf("pollo" to 1.0, "arroz" to 0.16, "zanahoria" to 0.3, "cebolla" to 0.15, "tomate" to 0.1, "aceite" to 0.02),
            "Con 500 g de pechuga en trozos salen 4 platos con buena porción."),
        Recipe("Pasta boloñesa", "🍝", Meal.MAIN, 4, 3,
            listOf("pasta" to 1.0, "carne" to 1.0, "tomate" to 0.4, "cebolla" to 0.15, "aceite" to 0.01),
            "Rinde 4 platos y se recalienta muy bien para llevar."),
        Recipe("Garbanzos con papa y arroz", "🥘", Meal.MAIN, 5, 4,
            listOf("garbanzo" to 1.0, "papa" to 0.25, "arroz" to 0.16, "tomate" to 0.2, "cebolla" to 0.15, "aceite" to 0.02),
            "Mucha proteína por poco: llena y aguanta hasta 4 días."),
        Recipe("Tortilla de papa con arroz", "🥔", Meal.MAIN, 3, 2,
            listOf("papa" to 0.3, "huevos" to 6 / 30.0, "arroz" to 0.08, "cebolla" to 0.1, "aceite" to 0.03),
            "Sirve de almuerzo o cena y se come fría al otro día."),
        Recipe("Pasta con atún y tomate", "🐟", Meal.MAIN, 4, 2,
            listOf("pasta" to 1.0, "atun" to 2.0, "tomate" to 0.3, "cebolla" to 0.1, "aceite" to 0.01),
            "Lista en 15 minutos: buena para los días sin tiempo."),
        Recipe("Huevos pericos, arepa y café con leche", "🍳", Meal.BREAKFAST, 1, 1,
            listOf("huevos" to 2 / 30.0, "arepas" to 0.2, "tomate" to 0.05, "cebolla" to 0.03, "leche" to 0.22, "cafe" to 0.04, "azucar" to 0.015, "aceite" to 0.003),
            "Desayuno completo por menos de lo que cuesta un tinto y una empanada afuera."),
        Recipe("Avena con leche y banano", "🥣", Meal.BREAKFAST, 1, 1,
            listOf("avena" to 0.1, "leche" to 0.28, "banano" to 1.0, "panela" to 0.02),
            "Llena hasta el almuerzo y se prepara en 5 minutos."),
    )

    /** Sazón, gas y lo que se pierde: lo cocinado en casa cuesta algo más que la suma de ingredientes. */
    const val HOME_OVERHEAD = 1.35

    /** Fruta, jugo o sopita que acompaña el plato fuerte. */
    const val SIDE = 800L

    /** Gustos típicos con precio aproximado, para decir qué te puedes dar y qué no. */
    val treats = listOf(
        "Un tinto en la calle" to 3_000L, "Una cerveza" to 5_000L, "Un almuerzo corriente afuera" to 14_000L,
        "Una entrada a cine" to 18_000L, "Un domicilio de comida rápida" to 30_000L, "Una salida a comer" to 50_000L,
    )

    fun priced(over: Map<String, Long>): List<Item> = items.map { i -> over[i.id]?.let { i.copy(price = it) } ?: i }

    fun cost(r: Recipe, prices: Map<String, Item>): RecipeCost {
        val total = r.use.sumOf { (id, f) -> ((prices[id]?.price ?: 0) * f).toLong() }
        return RecipeCost(r, total, total / r.portions)
    }

    fun costs(over: Map<String, Long>): List<RecipeCost> {
        val p = priced(over).associateBy { it.id }
        return recipes.map { cost(it, p) }.sortedBy { it.perPortion }
    }

    /** Plato de desayuno y plato fuerte hechos en casa, con sazón y gas. */
    fun homeBreakfast(over: Map<String, Long>): Long =
        ((costs(over).filter { it.r.meal == Meal.BREAKFAST }.minOfOrNull { it.perPortion } ?: 0) * HOME_OVERHEAD).toLong()

    fun homeMain(over: Map<String, Long>): Long {
        // Promedio de todas las recetas (no solo las más baratas): no se come lenteja todos los días.
        val mains = costs(over).filter { it.r.meal == Meal.MAIN }.map { it.perPortion }
        return ((if (mains.isEmpty()) 0.0 else mains.average()) * HOME_OVERHEAD).toLong() + SIDE
    }

    /** Lo que se gasta al día en lo que se cocina en casa (para la lista de mercado). */
    fun homeDay(f: FoodProfile): Long = (if (f.breakfastOut) 0 else homeBreakfast(f.prices)) + homeMain(f.prices) * f.mainsAtHome

    /** Comida de un día según cómo comes: cada comida en casa o afuera, más onces o mecato. */
    fun foodDay(f: FoodProfile): Long {
        val hb = homeBreakfast(f.prices); val hm = homeMain(f.prices)
        return (if (f.breakfastOut) f.breakfastPrice else hb) + (if (f.lunchOut) f.lunchPrice else hm) + (if (f.dinnerOut) f.dinnerPrice else hm) + f.snack
    }

    /** Lista de mercado para [days] días con las recetas más baratas en rotación, sin pasarse de [budget] si se puede. */
    fun shopping(days: Int, budget: Long, over: Map<String, Long>, mainsPerDay: Int = 2, breakfastAtHome: Boolean = true): Shopping {
        val items = priced(over).associateBy { it.id }
        val c = costs(over)
        val breakfast = c.firstOrNull { it.r.meal == Meal.BREAKFAST }
        var mains = c.filter { it.r.meal == Meal.MAIN }.take(4)
        fun build(menu: List<RecipeCost>): Shopping {
            val need = HashMap<String, Double>()
            val portionsNeeded = days * mainsPerDay
            var made = 0
            var i = 0
            val used = mutableListOf<RecipeCost>()
            while (made < portionsNeeded && menu.isNotEmpty()) {
                val rc = menu[i % menu.size]; i++
                used += rc
                rc.r.use.forEach { (id, f) -> need[id] = (need[id] ?: 0.0) + f }
                made += rc.r.portions
            }
            if (breakfast != null && breakfastAtHome) breakfast.r.use.forEach { (id, f) -> need[id] = (need[id] ?: 0.0) + f * days }
            val lines = need.mapNotNull { (id, q) ->
                val it = items[id] ?: return@mapNotNull null
                val packs = max(1, ceil(q - 0.05).toInt())
                ShopLine(it, packs, it.price * packs, q)
            }.sortedByDescending { it.cost }
            val usedValue = need.entries.sumOf { (id, q) -> ((items[id]?.price ?: 0) * q).toLong() }
            return Shopping(days, lines, lines.sumOf { it.cost }, used.distinctBy { it.r.name }, if (breakfastAtHome) breakfast else null, usedValue)
        }
        var s = build(mains)
        // Si se pasa del presupuesto, quita la receta más cara y vuelve a armar.
        while (budget > 0 && s.used > budget && mains.size > 2) { mains = mains.dropLast(1); s = build(mains) }
        return s
    }

    /** El plan del mes con lo que queda: primero lo necesario. */
    fun plan(money: Long, daysLeft: Int, fixed: Long, fare: Long, trips: Int, transportDaysPerWeek: Int, bufferPct: Int, food: FoodProfile, spentToday: Long = 0, known: Boolean = true): Survival {
        val d = max(1, daysLeft)
        val transportDays = ceil(d * transportDaysPerWeek / 7.0).toLong()
        val transport = transportDays * trips * fare
        val foodTotal = foodDay(food) * d
        val afterNeeds = money - fixed - transport - foodTotal
        val buffer = max(0, min(afterNeeds, money * bufferPct / 100))
        val free = afterNeeds - buffer
        val verdict = when {
            afterNeeds < 0 -> Verdict.SHORT
            free < money / 20 -> Verdict.TIGHT
            else -> Verdict.OK
        }
        return Survival(money, d, fixed, transport, foodTotal, buffer, free, verdict, spentToday, known)
    }

    /** Fin del reparto: el próximo pago que dijiste (si viene) o el corte del ciclo. */
    fun endOf(adjusts: List<Adjust>, cycleEnd: Long, now: Long): Long {
        val t0 = Dates.startOfDay(now)
        // Una fecha de pago a más de dos meses no tiene sentido para repartir lo de este ciclo.
        val pay = adjusts.filter { it.kind == AdjKind.PAYDAY && it.from > t0 && it.from <= t0 + 62 * Dates.DAY }.minOfOrNull { it.from }
        return pay ?: cycleEnd
    }

    /**
     * Lo que aún cuenta: quita lo vencido. Lo dicho "hasta el próximo pago" (sin fecha) vence cuando pasa el pago o el corte
     * que había al decirlo ([Adjust.anchor]), salvo que siga habiendo una fecha de pago por delante.
     */
    fun live(adjusts: List<Adjust>, now: Long): List<Adjust> {
        val t0 = Dates.startOfDay(now)
        val payAhead = adjusts.any { it.kind == AdjKind.PAYDAY && it.from > t0 && it.from <= t0 + 62 * Dates.DAY }
        fun open(a: Adjust) = payAhead || a.anchor > t0
        return adjusts.filter {
            when (it.kind) {
                AdjKind.PAYDAY -> it.from > t0
                AdjKind.RESERVE -> if (it.from == 0L) open(it) else it.from >= t0
                AdjKind.SKIP -> if (it.until == Long.MAX_VALUE) open(it) else it.until > t0
                else -> if (it.until == Long.MAX_VALUE) open(it) else it.until > t0
            }
        }
    }

    /** Lunes = 0 … domingo = 6. */
    private fun weekIdx(ts: Long): Int = (Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_WEEK) + 5) % 7

    /**
     * El plan día por día hasta [end] con lo que le dijiste a Plata: días sin pasaje, comidas en casa o que te dan,
     * pagos fijos que ya hiciste y plata apartada para algo. Primero lo necesario, luego imprevistos y al final lo libre.
     */
    fun planDays(
        money: Long, now: Long, end: Long, dues: List<Due>, fare: Long, trips: Int, transportDaysPerWeek: Int, bufferPct: Int,
        food: FoodProfile, adjusts: List<Adjust>, spentToday: Long = 0, known: Boolean = true,
    ): Survival {
        val t0 = Dates.startOfDay(now)
        val adj = live(adjusts, now)
        val d = max(1, ((Dates.startOfDay(end) - t0 + Dates.DAY / 2) / Dates.DAY).toInt())
        val hb = homeBreakfast(food.prices); val hm = homeMain(food.prices)
        var transport = 0L; var foodTotal = 0L; var todayFood = 0L; var todayTransport = 0L
        var day = t0
        for (i in 0 until d) {
            val on = adj.filter { it.from <= day && day < it.until }
            val noBus = on.any { it.kind == AdjKind.NO_TRANSPORT }
            val bus = if (!noBus && (transportDaysPerWeek >= 7 || weekIdx(day) < transportDaysPerWeek)) trips * fare else 0L
            fun meal(bit: Int, out: Boolean, outPrice: Long, home: Long): Long {
                val o = on.lastOrNull { it.meal and bit != 0 && it.kind in MEALS }
                return when (o?.kind) {
                    AdjKind.MEAL_FREE -> 0
                    AdjKind.MEAL_HOME -> home
                    AdjKind.MEAL_OUT -> outPrice
                    else -> if (out) outPrice else home
                }
            }
            val allFree = on.any { it.kind == AdjKind.MEAL_FREE && it.meal and 7 == 7 }
            val f = meal(1, food.breakfastOut, food.breakfastPrice, hb) + meal(2, food.lunchOut, food.lunchPrice, hm) +
                meal(4, food.dinnerOut, food.dinnerPrice, hm) + if (allFree) 0 else food.snack
            transport += bus; foodTotal += f
            if (i == 0) { todayFood = f; todayTransport = bus }
            // Siguiente día por calendario (respeta cambios de horario).
            day = Dates.startOfDay(day + Dates.DAY + Dates.DAY / 4)
        }
        // Pagos fijos que faltan, menos los que dijiste que ya pagaste o que no pagas.
        val fixedDues = effectiveDues(dues, adj, end)
        var fixed = fixedDues.sumOf { it.amount }
        val skipped = dues.filter { it.ts < end }.sumOf { it.amount } - fixed
        val reserves = adj.filter { it.kind == AdjKind.RESERVE && (it.from == 0L || it.from < end) }
        val todayRes = reserves.filter { it.from == t0 }.sumOf { it.amount }
        // Lo apartado para hoy sigue en lo fijo (money ya suma de vuelta lo gastado hoy); solo no se descuenta dos veces del cupo de hoy.
        val reservedToday = min(todayRes, spentToday)
        val reserved = reserves.sumOf { it.amount }
        fixed += reserved
        val afterNeeds = money - fixed - transport - foodTotal
        val buffer = max(0, min(afterNeeds, money * bufferPct / 100))
        val free = afterNeeds - buffer
        val verdict = when {
            afterNeeds < 0 -> Verdict.SHORT
            free < money / 20 -> Verdict.TIGHT
            else -> Verdict.OK
        }
        val pay = adj.firstOrNull { it.kind == AdjKind.PAYDAY && it.from == end }
        return Survival(money, d, fixed, transport, foodTotal, buffer, free, verdict, spentToday, known, end, reserved,
            todayFood, todayTransport, reservedToday, skipped, pay?.from ?: 0, pay?.amount ?: 0, adj)
    }

    /**
     * Los pagos fijos que faltan antes de [end], ya descontado lo que dijiste que pagaste o que no pagas.
     * "Ya pagué el arriendo" quita solo el próximo cobro; "ya pagué 300k del arriendo" descuenta esa parte una sola vez.
     */
    fun effectiveDues(dues: List<Due>, adj: List<Adjust>, end: Long): List<Due> {
        val skips = adj.filter { it.kind == AdjKind.SKIP }
        val partial = HashMap<Adjust, Long>()
        val usedSkip = HashSet<Adjust>()
        val out = ArrayList<Due>()
        for (due in dues.sortedBy { it.ts }) {
            if (due.ts >= end) continue
            val sk = skips.firstOrNull { (it.until == Long.MAX_VALUE || due.ts < it.until) && sameThing(it.label, due.name) && (it.amount > 0 || it !in usedSkip) }
            if (sk == null) { out += due; continue }
            if (sk.amount <= 0) { usedSkip += sk; continue }
            val usedPart = partial[sk] ?: 0
            val cut = min(due.amount, max(0, sk.amount - usedPart))
            partial[sk] = usedPart + cut
            if (due.amount - cut > 0) out += due.copy(amount = due.amount - cut)
        }
        return out
    }

    private val MEALS = setOf(AdjKind.MEAL_HOME, AdjKind.MEAL_FREE, AdjKind.MEAL_OUT)

    fun norm(s: String): String = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9ñ ]"), " ").replace(Regex("\\s+"), " ").trim()

    /** "arriendo" ~ "Arriendo apto", "netflix" ~ "Netflix Premium", "el gym" ~ "Gimnasio". */
    private val alias = listOf(
        setOf("gym", "gimnasio", "bodytech", "smartfit", "smart fit"), setOf("luz", "energia", "enel", "codensa"), setOf("agua", "acueducto"),
        setOf("gas", "vanti"), setOf("internet", "wifi", "etb", "fibra"), setOf("celular", "plan", "movil", "minutos"),
        setOf("arriendo", "renta", "alquiler", "pieza", "habitacion", "cuarto"), setOf("u", "universidad", "matricula", "semestre"),
    )

    fun sameThing(said: String, name: String): Boolean {
        val a = norm(said); val b = norm(name)
        val aw = a.split(' ').toSet(); val bw = b.split(' ').toSet()
        if (alias.any { g -> aw.any { it in g } && (bw.any { it in g } || g.any { b.contains(it) && it.length >= 4 }) }) return true
        if (a.isEmpty() || b.isEmpty()) return false
        if (a.contains(b) || b.contains(a)) return true
        val words = a.split(' ').filter { it.length >= 4 }
        return words.any { w -> b.split(' ').any { it.length >= 4 && (it.startsWith(w.take(5)) || w.startsWith(it.take(5))) } }
    }

    /** Una línea clara de cada cosa que tienes en cuenta. */
    fun describe(a: Adjust, now: Long = System.currentTimeMillis(), hide: Boolean = false): String {
        val t0 = Dates.startOfDay(now)
        fun money(v: Long) = if (hide) "$ ••••" else Money.fmt(v)
        fun span(): String {
            val last = if (a.until == Long.MAX_VALUE) 0 else a.until - Dates.DAY
            val fromTxt = if (a.from > t0) Dates.short(a.from) else ""
            return when {
                a.until == Long.MAX_VALUE && fromTxt.isEmpty() -> "hasta el próximo pago"
                a.until == Long.MAX_VALUE -> "desde el $fromTxt"
                fromTxt.isNotEmpty() && Dates.startOfDay(last) == a.from -> "el $fromTxt"
                fromTxt.isNotEmpty() -> "del $fromTxt al ${Dates.short(last)}"
                Dates.startOfDay(last) == t0 -> "hoy"
                else -> "hasta el ${Dates.short(last)}"
            }
        }
        fun meals(): String {
            val n = listOfNotNull("desayuno".takeIf { a.meal and 1 != 0 }, "almuerzo".takeIf { a.meal and 2 != 0 }, "cena".takeIf { a.meal and 4 != 0 })
            return if (n.size == 3) "Todas las comidas" else n.joinToString(" y ").replaceFirstChar { it.uppercase() }
        }
        return when (a.kind) {
            AdjKind.PAYDAY -> "Próximo pago: ${Dates.short(a.from)}" + if (a.amount > 0) " (${money(a.amount)})" else ""
            AdjKind.NO_TRANSPORT -> "Sin pasajes ${span()}"
            AdjKind.MEAL_HOME -> "${meals()} en casa ${span()}"
            AdjKind.MEAL_FREE -> "No pagas ${if (a.meal and 7 == 7) "ninguna comida" else meals().lowercase()} ${span()}"
            AdjKind.MEAL_OUT -> "${meals()} afuera ${span()}"
            AdjKind.SKIP -> (if (a.amount > 0) "Ya pagaste ${money(a.amount)} de " else "No cuenta: ") + a.label
            AdjKind.RESERVE -> "${money(a.amount)} para ${a.label}" + if (a.from > 0) " el ${Dates.short(a.from)}" else ""
        }
    }
}

/** Qué le dijiste a Plata que cambia hasta el próximo pago. */
enum class AdjKind { PAYDAY, NO_TRANSPORT, MEAL_HOME, MEAL_FREE, MEAL_OUT, SKIP, RESERVE }

/**
 * Un cambio: [from] inicio del día en que empieza (0 = sin fecha), [until] fin exclusivo (Long.MAX_VALUE = hasta el próximo pago).
 * PAYDAY y RESERVE usan [from] como su fecha. [meal]: 1 desayuno, 2 almuerzo, 4 comida.
 */
data class Adjust(
    val kind: AdjKind, val from: Long = 0, val until: Long = Long.MAX_VALUE, val amount: Long = 0, val meal: Int = 0, val label: String = "",
    /** El pago o corte que había cuando lo dijiste: lo dicho sin fecha vence ahí. */
    val anchor: Long = 0,
) {
    fun encode(): String = listOf(kind.name, from, until, amount, meal, anchor, label.replace(Regex("[|\\r\\n]"), " ").trim()).joinToString("|")

    companion object {
        fun decode(line: String): Adjust? {
            val p = line.split('|')
            if (p.size < 6) return null
            val k = AdjKind.entries.firstOrNull { it.name == p[0] } ?: return null
            // Formato viejo (6 campos, sin anchor): se conserva; lo que no tiene fecha dura mientras haya una fecha de pago por delante.
            if (p.size == 6) return Adjust(k, p[1].toLongOrNull() ?: return null, p[2].toLongOrNull() ?: return null, p[3].toLongOrNull() ?: 0, p[4].toIntOrNull() ?: 0, p[5], 0)
            return Adjust(k, p[1].toLongOrNull() ?: return null, p[2].toLongOrNull() ?: return null, p[3].toLongOrNull() ?: 0, p[4].toIntOrNull() ?: 0,
                p.drop(6).joinToString(" "), p[5].toLongOrNull() ?: 0)
        }
        fun encodeAll(l: List<Adjust>) = l.joinToString("\n") { it.encode() }
        fun decodeAll(s: String) = s.split('\n').filter { it.isNotBlank() }.mapNotNull { decode(it) }
    }
}

/** Un pago que viene antes del próximo pago: un fijo o un pendiente. */
data class Due(val ts: Long, val amount: Long, val name: String)
