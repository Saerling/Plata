package com.saerling.plata.data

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
) {
    val needs: Long get() = fixed + transport + food
    val foodDay: Long get() = food / max(1, daysLeft)
    val transportDay: Long get() = transport / max(1, daysLeft)
    /** Si vas justo, no hay plata para gustos aunque sobre algo: eso queda como colchón. */
    val freeDay: Long get() = if (verdict == Verdict.OK) max(0, free) / max(1, daysLeft) else 0
    /** Lo que puede salir hoy sin poner en riesgo lo necesario, menos lo que ya gastaste hoy. */
    val today: Long get() = max(0, (if (verdict == Verdict.SHORT) max(0, money) / max(1, daysLeft) else foodDay + transportDay + freeDay) - spentToday)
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
        "Un tinto en la calle" to 3_000L, "Una cerveza" to 5_000L, "Un almuerzo corriente afuera" to 16_000L,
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
}
