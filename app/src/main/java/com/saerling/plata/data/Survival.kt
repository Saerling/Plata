package com.saerling.plata.data

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Un producto de mercado con su presentación y precio de referencia (editable por el usuario). */
data class Item(val id: String, val name: String, val pack: String, val price: Long)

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
    val items = listOf(
        Item("arroz", "Arroz", "1 kg", 4_300), Item("lentejas", "Lentejas", "500 g", 3_900), Item("frijol", "Fríjol", "500 g", 5_900),
        Item("garbanzo", "Garbanzo", "500 g", 4_900), Item("pasta", "Pasta", "500 g", 2_900), Item("avena", "Avena en hojuelas", "500 g", 3_500),
        Item("huevos", "Huevos", "30 unidades", 16_500), Item("aceite", "Aceite", "1 litro", 9_500), Item("papa", "Papa", "2,5 kg", 6_500),
        Item("platano", "Plátano", "1 unidad", 1_300), Item("cebolla", "Cebolla cabezona", "1 kg", 3_500), Item("tomate", "Tomate", "1 kg", 3_900),
        Item("pollo", "Pollo (muslos)", "1 kg", 13_900), Item("atun", "Atún en lata", "160 g", 5_500), Item("leche", "Leche", "1,1 litros", 4_300),
        Item("arepas", "Arepas", "5 unidades", 3_900), Item("banano", "Banano", "1 kg", 3_200), Item("zanahoria", "Zanahoria", "1 kg", 2_800),
        Item("pan", "Pan tajado", "1 paquete", 5_900), Item("cafe", "Café", "250 g", 9_900), Item("azucar", "Azúcar", "1 kg", 4_200),
    )

    val recipes = listOf(
        Recipe("Lentejas con arroz y huevo", "🍲", Meal.MAIN, 4, 3, listOf("lentejas" to 0.5, "arroz" to 0.4, "huevos" to 4 / 30.0, "cebolla" to 0.15, "tomate" to 0.2, "aceite" to 0.05),
            "Haz la olla el domingo: dura 3 días en la nevera y se congela bien."),
        Recipe("Fríjoles con arroz y plátano", "🫘", Meal.MAIN, 6, 4, listOf("frijol" to 1.0, "arroz" to 0.5, "platano" to 3.0, "cebolla" to 0.15, "tomate" to 0.2, "aceite" to 0.05),
            "Remoja el fríjol la noche anterior: se cocina en la mitad del tiempo y gastas menos gas."),
        Recipe("Arroz con pollo y verduras", "🍗", Meal.MAIN, 5, 3, listOf("arroz" to 0.5, "pollo" to 0.6, "zanahoria" to 0.25, "cebolla" to 0.15, "aceite" to 0.05),
            "El muslo rinde más que la pechuga y es más barato; el hueso da sabor al arroz."),
        Recipe("Pasta con atún y tomate", "🍝", Meal.MAIN, 4, 2, listOf("pasta" to 1.0, "atun" to 2.0, "tomate" to 0.3, "cebolla" to 0.1, "aceite" to 0.03),
            "Lista en 15 minutos: buena para los días sin tiempo."),
        Recipe("Garbanzos guisados con papa y arroz", "🥘", Meal.MAIN, 6, 4, listOf("garbanzo" to 1.0, "papa" to 0.2, "arroz" to 0.4, "tomate" to 0.2, "cebolla" to 0.15, "aceite" to 0.05),
            "Mucha proteína por poco: llena y aguanta hasta 4 días."),
        Recipe("Tortilla de papa y huevo", "🥔", Meal.MAIN, 4, 2, listOf("papa" to 0.4, "huevos" to 6 / 30.0, "cebolla" to 0.15, "aceite" to 0.06),
            "Sirve de almuerzo o cena y se come fría al otro día."),
        Recipe("Avena con banano", "🥣", Meal.BREAKFAST, 1, 1, listOf("avena" to 0.16, "leche" to 0.23, "banano" to 0.12),
            "La avena en hojuelas rinde unas 6 porciones por paquete."),
        Recipe("Huevos pericos con arepa", "🍳", Meal.BREAKFAST, 1, 1, listOf("huevos" to 2 / 30.0, "arepas" to 0.2, "tomate" to 0.05, "cebolla" to 0.04, "aceite" to 0.01),
            "Desayuno completo por poco más de lo que cuesta un tinto afuera."),
    )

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

    /** Comida mínima por día cocinando en casa: el desayuno más barato y dos platos fuertes baratos. */
    fun minFoodDay(over: Map<String, Long>): Long {
        val c = costs(over)
        val b = c.filter { it.r.meal == Meal.BREAKFAST }.minOfOrNull { it.perPortion } ?: 0
        val mains = c.filter { it.r.meal == Meal.MAIN }.take(3).map { it.perPortion }
        val m = if (mains.isEmpty()) 0 else mains.average().toLong()
        // + 15 % de sal, café, azúcar y lo que se acaba sin darse cuenta.
        return ((b + 2 * m) * 1.15).toLong()
    }

    /** Lista de mercado para [days] días con las recetas más baratas en rotación, sin pasarse de [budget] si se puede. */
    fun shopping(days: Int, budget: Long, over: Map<String, Long>): Shopping {
        val items = priced(over).associateBy { it.id }
        val c = costs(over)
        val breakfast = c.firstOrNull { it.r.meal == Meal.BREAKFAST }
        var mains = c.filter { it.r.meal == Meal.MAIN }.take(4)
        fun build(menu: List<RecipeCost>): Shopping {
            val need = HashMap<String, Double>()
            val portionsNeeded = days * 2
            var made = 0
            var i = 0
            val used = mutableListOf<RecipeCost>()
            while (made < portionsNeeded && menu.isNotEmpty()) {
                val rc = menu[i % menu.size]; i++
                used += rc
                rc.r.use.forEach { (id, f) -> need[id] = (need[id] ?: 0.0) + f }
                made += rc.r.portions
            }
            if (breakfast != null) breakfast.r.use.forEach { (id, f) -> need[id] = (need[id] ?: 0.0) + f * days }
            val lines = need.mapNotNull { (id, q) ->
                val it = items[id] ?: return@mapNotNull null
                val packs = max(1, ceil(q - 0.05).toInt())
                ShopLine(it, packs, it.price * packs, q)
            }.sortedByDescending { it.cost }
            val usedValue = need.entries.sumOf { (id, q) -> ((items[id]?.price ?: 0) * q).toLong() }
            return Shopping(days, lines, lines.sumOf { it.cost }, used.distinctBy { it.r.name }, breakfast, usedValue)
        }
        var s = build(mains)
        // Si se pasa del presupuesto, quita la receta más cara y vuelve a armar.
        while (budget > 0 && s.used > budget && mains.size > 2) { mains = mains.dropLast(1); s = build(mains) }
        return s
    }

    /** El plan del mes con lo que queda: primero lo necesario. */
    fun plan(money: Long, daysLeft: Int, fixed: Long, fare: Long, trips: Int, transportDaysPerWeek: Int, bufferPct: Int, over: Map<String, Long>, spentToday: Long = 0, known: Boolean = true): Survival {
        val d = max(1, daysLeft)
        val transportDays = ceil(d * transportDaysPerWeek / 7.0).toLong()
        val transport = transportDays * trips * fare
        val food = minFoodDay(over) * d
        val afterNeeds = money - fixed - transport - food
        val buffer = max(0, min(afterNeeds, money * bufferPct / 100))
        val free = afterNeeds - buffer
        val verdict = when {
            afterNeeds < 0 -> Verdict.SHORT
            free < money / 20 -> Verdict.TIGHT
            else -> Verdict.OK
        }
        return Survival(money, d, fixed, transport, food, buffer, free, verdict, spentToday, known)
    }
}
