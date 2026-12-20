package com.saerling.plata.detect

import com.saerling.plata.data.AdjKind
import com.saerling.plata.data.Adjust
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Market
import java.util.Calendar

/**
 * Entiende lo que le cuentas a Plata sobre los días que vienen, todo local:
 * «me pagan el 30», «hasta el viernes no pago pasajes», «ya pagué el arriendo», «almuerzo en casa esta semana»,
 * «me dan el almuerzo», «el 24 voy a gastar 150k en regalos», «olvida lo de los pasajes».
 */
object PlanParser {
    data class Result(
        val adds: List<Adjust> = emptyList(),
        /** Qué quitar de lo que ya estaba (null = nada). */
        val remove: ((Adjust) -> Boolean)? = null,
        val clear: Boolean = false,
        /** Lo que no se pudo entender del todo, para decírselo. */
        val notes: List<String> = emptyList(),
        /** El "quita X" fue por nombre: si no hay nada con ese nombre, era otra cosa (p. ej. «borra el último gasto»). */
        val byLabel: Boolean = false,
    ) {
        val empty: Boolean get() = adds.isEmpty() && remove == null && !clear && notes.isEmpty()
    }

    private var original: Map<String, String> = emptyMap()
    private fun pretty(s: String) = s.split(' ').joinToString(" ") { original[it] ?: it }

    private val clauseSplit = Regex("(?<!\\d)\\.|\\.(?!\\d)|[;\\n]+|,\\s*(?=\\D)|\\s+y\\s+(?=(ya|no|me|el|la|hasta|voy|tengo|desde|esta|este|del|aparta|separa|guarda|necesito|almuerzo|desayuno|como|cocino)\\b)")
    private val weekdays = listOf("lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo") // lunes = 0
    private val monthNames = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val numWords = mapOf("un" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7,
        "ocho" to 8, "nueve" to 9, "diez" to 10, "quince" to 15, "veinte" to 20)

    private val transportW = Regex("\\b(pasajes?|transporte|transmilenio|transmi|sitp|bus|buses|busetas?|tullave|tarjeta del transmi|metro|moverme|desplazarme)\\b")
    private val negW = Regex("\\b(no|sin|ya no|nada de|ni)\\b")
    private val noGoW = Regex("\\b(no (voy|vuelvo|tengo que ir|salgo|ire|iré) (a |para )?(la u|la universidad|la nacho|la nacional|clase|clases|estudiar|trabajar|la oficina|el trabajo)|no salgo|no voy a salir|(estoy|entro|salgo|quedo) (de|en) vacaciones|vacaciones|me quedo en (la )?casa|no tengo clase)")
    private val paydayW = Regex("\\b(me (pagan|consignan|depositan|giran|transfieren|pagaran|van a pagar|cae (la plata|el pago|la quincena|el sueldo)|llegan? (la plata|el sueldo|el pago|la mesada|la beca|la quincena|el salario|plata))|(el )?(proximo|siguiente) (pago|sueldo|ingreso)|la (mesada|beca|quincena) (llega|cae|me llega)|pagan el|cobro el)\\b")
    // Apartar plata: un verbo de apartar, o un gasto futuro con fecha o con "para".
    private val setAsideW = Regex("\\b(destinar|destino|destinare|destina|apartar|aparta|aparto|separar|separa|separo|guardar|guarda|guardo|reservar|reserva|reservo|presupuesto (de|para))\\b")
    private val futureSpendW = Regex("\\b(tengo que (pagar|comprar|dar)|debo (pagar|comprar)|voy a (pagar|comprar|dar|gastar)|pagare|gastare|toca (pagar|comprar)|hay que pagar|me toca (pagar|comprar))\\b")
    private val wishW = Regex("\\b(quiero|quisiera|me gustaria|ahorrar|ahorro|so[nñ]ando|antojo)\\b")
    private val pastPaidW = Regex("\\b(ya (pague|cancele|pagamos|compre|esta pago|esta pagado|quedo pago|lo pague|la pague)|pague (el|la|los|las)|ya no (pago|tengo que pagar)|no (voy a pagar|pago|pagare|hay que pagar|tengo que pagar)|este mes no (pago|hay|se paga)|me lo (regalaron|pagaron)|lo cancele)\\b")
    private val removeW = Regex("^(olvida|olvidate de|borra|quita|elimina|ya no cuentes|no cuentes|deja de contar|descarta)\\b")
    private val clearW = Regex("\\b(todo|todos|todas|los cambios|lo que te dije|todo lo que te dije)\\b")

    private val freeMealW = Regex("\\b(me (dan|regalan|invitan|brindan|incluyen|pagan) (a |el |la |los )?(almuerzo|almorzar|desayuno|desayunar|cena|cenar|comida|comidas|refrigerio)|(almuerzo|desayuno|cena|comida|comidas) (gratis|incluid[oa]s?|me lo dan|me la dan|pago|pagos|cubiert[oa]s?)|refrigerio|subsidio de alimentacion|bono de alimentacion|(como|almuerzo|ceno|desayuno|estoy|me quedo|voy|me voy|paso) (en casa de|donde|a donde|a la casa de|en la casa de|con) (mi |mis )?(mama|papa|papas|familia|abuel[ao]s?|tia|tio|novi[ao]|suegr[ao]s?|herman[ao]s?))")
    private val homeMealW = Regex("\\b(en (la )?casa|cocino|cocinar|cocinare|preparo|preparar|me (lo|la) llevo|llevo (el |la |mi )?(almuerzo|comida|coca|portacomida|lonchera)|coca|portacomida|lonchera|no (voy a )?compr(o|ar|are) (el |la )?(almuerzo|desayuno|cena|comida)|no (como|almuerzo|ceno|desayuno) (afuera|en la calle))")
    /** Una comida que ya está resuelta o que no vas a pagar: «ya tengo cena», «hoy me gastaron el almuerzo», «ya almorcé», «no voy a cenar». */
    private val coveredMealW = Regex("\\b((?<!no )(?<!ya no )(ya )?tengo (la |el |mi |una? )?(cena|almuerzo|desayuno|comida|coca|lonchera)\\b(?! (afuera|en la calle|con|en (el |un )?restaurante|en la u))|(?<!no )tengo (el |la )?(almuerzo|comida|cena) (hech[oa]|preparad[oa]|list[oa]|empacad[oa])|me (gastaron|gasto|invitaron|invito|invitan|pagaron|pago|dieron|dio|trajeron|trajo|hicieron|hizo|regalaron|regalo|brindaron|compraron|compro|mandaron|mando|preparo|preparon|prepararon|dejaron|guardaron) (el |la |a |de )?(almuerzo|almorzar|cena|cenar|desayuno|desayunar|comida|comer|onces)|(almuerzo|cena|desayuno|comida)( de hoy| de esta noche)? me (lo |la )?(pago|pagaron|gasto|gastaron|regalo|regalaron|dio|dieron|invito|invitaron|brindaron|trajeron)|ya (almorce|cene|desayune|comi|me comi|pague (el |la )?(almuerzo|cena|desayuno|comida)|compre (el |la )?(almuerzo|cena|desayuno|comida))\\b|no (voy a |vamos a |pienso )?(almorzar|cenar|desayunar|almuerzo|ceno|desayuno)\\b(?! (afuera|en la calle|en casa|en la casa|en la u|en restaurante|corrientazo))|(cena|almuerzo|desayuno|comida) (gratis|pagad[oa]|invitad[oa])|no (voy a )?gast(o|ar|are) (nada )?en (comida|almuerzo|cena|desayuno))")
    /** Días que llegas sin pagar pasaje: bici, a pie, te llevan. */
    private val noFareW = Regex("\\b((voy|me voy|ir|llego|vuelvo|me muevo|ando) (en bici|en cicla|en bicicleta|a pie|caminando|en carro|en moto|en patineta)|camino (a|hasta|para|al|a la)|me (llevan|recogen|traen|acercan|lleva|recoge|trae|acerca)|no (necesito|uso|cojo|tomo|gasto|voy a coger|voy a tomar|voy a usar) (bus|buses|transmi|transmilenio|sitp|pasajes?))\\b")
    private val outMealW = Regex("\\b((almuerzo|desayuno|ceno|como|comer|almorzar|cenar|desayunar) (afuera|en la calle|en restaurante|en la u|corrientazo)|compr(o|ar|are) (el |la )?(almuerzo|desayuno|cena|comida))")

    /** Minúsculas sin tildes ni ñ, letra por letra (así cada palabra conserva su lugar). */
    fun norm(s: String): String = s.lowercase().map { ch ->
        when (ch) { 'á', 'à', 'ä' -> 'a'; 'é', 'è', 'ë' -> 'e'; 'í', 'ì', 'ï' -> 'i'; 'ó', 'ò', 'ö' -> 'o'; 'ú', 'ù', 'ü' -> 'u'; 'ñ' -> 'n'; '¿', '?', '¡', '!', '"' -> ' '; else -> ch }
    }.joinToString("").replace(Regex("\\s+"), " ").trim()

    /** null si el texto no habla de los días que vienen (entonces es una pregunta normal). */
    fun parse(text: String, now: Long = System.currentTimeMillis(), fixedNames: List<String> = emptyList()): Result? {
        // Con signo de pregunta es una pregunta («¿me pagan el 30?», «¿cuándo me pagan?»), no algo que guardar.
        // Se quitan solo las frases que son pregunta: «me pagan el 30. ¿cuánto puedo gastar?» guarda la fecha.
        val statements = text.split(Regex("(?<=[.!?\\n])\\s+|(?=¿)")).filter { !it.contains('?') && !it.contains('¿') }.joinToString(". ")
        val all = norm(statements)
        if (all.isEmpty()) return null
        // Para mostrar «cumpleaños de mi mamá» y no «cumpleanos de mi mama».
        original = text.lowercase().split(Regex("[\\s¿?¡!\",.;]+")).filter { it.isNotEmpty() }.associateBy { norm(it) }
        val adds = ArrayList<Adjust>()
        val notes = ArrayList<String>()
        val removes = ArrayList<(Adjust) -> Boolean>()
        var clear = false
        var byLabel = false
        for (raw in all.split(clauseSplit)) {
            val c = raw.trim().trim(',', ' ')
            if (c.isEmpty()) continue
            // Preguntas ("¿puedo…?", "cuánto…") no son órdenes.
            if (!removeW.containsMatchIn(c) && (Regex("^(cuanto|cuantos|cuando|que|cual|cuales|si|y si|en que|para que|por que|dime|muestrame|hazme|dame)\\b").containsMatchIn(c) ||
                    Regex("\\b(puedo|podria|alcanza|alcanzaria|deberia|vale la pena|conviene|cuanto|recomiendas)\\b").containsMatchIn(c))) continue
            if (removeW.containsMatchIn(c)) {
                val rest = c.replace(removeW, " ").trim()
                // Solo «borra todo», «olvida lo que te dije», «quita los cambios»; «borra todos mis gastos» es otra cosa.
                if (Regex("^(todo|todos|todo eso|todo lo que te dije|lo que te dije|los cambios|todos los cambios|lo de los proximos dias|lo del plan)$").matches(rest)) { clear = true; continue }
                val r = removeFor(rest) ?: continue
                if (r.second) byLabel = true
                removes += r.first
                continue
            }
            clause(c, now, fixedNames, adds, notes)
        }
        if (adds.isEmpty() && removes.isEmpty() && !clear && notes.isEmpty()) return null
        val rm: ((Adjust) -> Boolean)? = if (removes.isEmpty()) null else { a -> removes.any { it(a) } }
        return Result(adds, rm, clear, notes, byLabel && adds.isEmpty() && notes.isEmpty())
    }

    /** Qué quitar y si fue por nombre (true) o por tipo (false). */
    private fun removeFor(rest: String): Pair<(Adjust) -> Boolean, Boolean>? {
        val r = rest.replace(Regex("^(lo|la|los|las) (de|del) |^(de|del|el|la|lo) "), "").trim()
        return when {
            transportW.containsMatchIn(r) -> Pair({ a -> a.kind == AdjKind.NO_TRANSPORT }, false)
            paydayW.containsMatchIn(r) || Regex("\\b(pago|sueldo|mesada|quincena|fecha de pago)\\b").containsMatchIn(r) && !Regex("\\bya pague\\b").containsMatchIn(r) ->
                Pair({ a -> a.kind == AdjKind.PAYDAY }, false)
            Regex("\\b(almuerzo|desayuno|cena|comida|comidas)\\b").containsMatchIn(r) -> Pair({ a -> a.kind == AdjKind.MEAL_HOME || a.kind == AdjKind.MEAL_FREE || a.kind == AdjKind.MEAL_OUT }, false)
            r.isEmpty() || clearW.containsMatchIn(r) && r.split(' ').size <= 4 -> null
            else -> {
                val name = r.replace(Regex("^(la reserva|lo apartado|lo|la) (de|para|del) "), "")
                    .replace(Regex("\\b(ultimo|ultima|gasto|gastos|pago|pagos|compra|compras|movimiento|planeado|un|una|el|la|mi|mis)\\b"), " ").trim()
                if (name.isEmpty()) null else Pair({ a -> (a.kind == AdjKind.RESERVE || a.kind == AdjKind.SKIP) && Market.sameThing(name, a.label) }, true)
            }
        }
    }

    private fun clause(c: String, now: Long, fixedNames: List<String>, adds: MutableList<Adjust>, notes: MutableList<String>) {
        val t0 = Dates.startOfDay(now)
        val money = amountIn(c)
        val (from, until, point) = range(c, now)

        // 0) Lo que ya resolviste hoy (o el día que digas): sin fecha es solo para ese día, no hasta el próximo pago.
        val oneDay = until == Long.MAX_VALUE && point == null && !Regex("\\b(nunca|siempre|todos los dias|todas las noches|cada dia)\\b").containsMatchIn(c)
        val f0 = if (oneDay) t0 else from
        val u0 = if (oneDay) next(t0) else until
        // «Ya comí» sin decir cuál: la comida de esta hora (desayuno antes de las 11, almuerzo hasta las 4, si no la cena).
        val ateNow = Regex("\\bya (comi|me comi)\\b").containsMatchIn(c) && mealMask(c.replace(Regex("\\b(me )?comi\\b"), " ")) == 0
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        val coveredMask = if (ateNow) (if (hour < 11) 1 else if (hour < 16) 2 else 4) else mealMask(c)
        // «me pago el almuerzo yo» es lo contrario: lo pagas tú.
        if (coveredMask != 0 && (ateNow || coveredMealW.containsMatchIn(c)) && !Regex("\\byo\\b").containsMatchIn(c)) {
            adds += Adjust(AdjKind.MEAL_FREE, f0, u0, 0, coveredMask)
            if (noFareW.containsMatchIn(c) || transportW.containsMatchIn(c) && negW.containsMatchIn(c)) adds += Adjust(AdjKind.NO_TRANSPORT, f0, u0)
            return
        }
        if (noFareW.containsMatchIn(c)) { adds += Adjust(AdjKind.NO_TRANSPORT, f0, u0); return }

        // 1) Fecha de pago.
        val payTalk = c.replace(Regex("\\b(hasta|desde|para|antes de) (el |la )?(proximo|siguiente) (pago|sueldo|ingreso)\\b"), " ")
        if (paydayW.containsMatchIn(payTalk) && !pastPaidW.containsMatchIn(c)) {
            if (point != null && point > t0 && point <= t0 + 62 * Dates.DAY) adds += Adjust(AdjKind.PAYDAY, point, Long.MAX_VALUE, money ?: 0)
            else if (point != null) notes += "Esa fecha de pago ya pasó o está muy lejos; dime el día del próximo pago."
            else notes += "¿Qué día te pagan? Dime algo como «me pagan el 30»."
            return
        }
        // 2) Algo que ya pagaste o que no pagas este mes (antes que transporte, salvo que hable de pasajes).
        if (pastPaidW.containsMatchIn(c) && !transportW.containsMatchIn(c)) {
            val what = thing(c)
            val hit = fixedNames.firstOrNull { Market.sameThing(what, it) }
            if (hit != null) { adds += Adjust(AdjKind.SKIP, 0, if (until != Long.MAX_VALUE) until else Long.MAX_VALUE, money ?: 0, 0, hit); return }
            if (Regex("\\b(almuerzo|desayuno|cena|comida)\\b").containsMatchIn(c).not()) {
                notes += if (what.isBlank()) "¿Qué fue lo que ya pagaste? Dime algo como «ya pagué el arriendo»."
                else "No tengo «${pretty(what)}» entre tus pagos fijos. Si lo pagaste hoy, anótalo como gasto y ya queda descontado."
                return
            }
        }
        // 3) Plata apartada para algo.
        val dated = point != null && point >= t0
        if (money != null && !negW.containsMatchIn(c.take(3)) && !Regex("\\bahorr").containsMatchIn(c) &&
            (setAsideW.containsMatchIn(c) || !wishW.containsMatchIn(c) && futureSpendW.containsMatchIn(c) && (dated || Regex("\\bpara\\b").containsMatchIn(c)))) {
            val what = thing(c)
            // Si ya es un pago fijo, no se cuenta dos veces.
            fixedNames.firstOrNull { what.isNotBlank() && Market.sameThing(what, it) }?.let {
                notes += "«$it» ya está en tus pagos fijos, así que ya lo tengo en cuenta."
                return
            }
            val date = point?.takeIf { it >= t0 } ?: if (from > t0) from else 0L
            adds += Adjust(AdjKind.RESERVE, date, Long.MAX_VALUE, money, 0, pretty(what).ifBlank { "un gasto planeado" })
            return
        }
        // 4) Comidas.
        val mask = mealMask(c)
        val freeMeal = freeMealW.containsMatchIn(c)
        val notHome = Regex("\\bno (voy a )?(como|almuerzo|ceno|desayuno|comer|almorzar|cenar|desayunar|cocino|cocinar|preparo|llevo) (en (la )?casa|nada|almuerzo|comida)?").containsMatchIn(c) &&
            !Regex("\\bno (voy a )?(como|almuerzo|ceno|desayuno|comer|almorzar|cenar|desayunar) (afuera|en la calle)").containsMatchIn(c) &&
            !Regex("\\bno (voy a )?compr").containsMatchIn(c)
        if (freeMeal || mask != 0 && (homeMealW.containsMatchIn(c) || outMealW.containsMatchIn(c))) {
            val kind = when {
                freeMeal -> AdjKind.MEAL_FREE
                notHome -> AdjKind.MEAL_OUT
                outMealW.containsMatchIn(c) && !Regex("\\bno (voy a )?(compr|com|almuerz|almorz|cen|desayun)").containsMatchIn(c) -> AdjKind.MEAL_OUT
                else -> AdjKind.MEAL_HOME
            }
            val m = if (mask != 0) mask else if (kind == AdjKind.MEAL_FREE) 7 else 6
            adds += Adjust(kind, from, until, 0, m)
            // "me voy donde mis papás hasta el 6" también quita pasajes si lo dice.
            if (!(transportW.containsMatchIn(c) && negW.containsMatchIn(c))) return
        }
        // 5) Días sin pasaje.
        if (transportW.containsMatchIn(c) && negW.containsMatchIn(c) || noGoW.containsMatchIn(c)) {
            adds += Adjust(AdjKind.NO_TRANSPORT, from, until)
            return
        }
        // 6) Un monto con fecha que no encaja en lo anterior, p. ej. «el 24 150k para regalos».
        if (money != null && dated && !wishW.containsMatchIn(c) && Regex("\\b(para|en)\\b").containsMatchIn(c) && fixedNames.none { Market.sameThing(thing(c), it) }) {
            adds += Adjust(AdjKind.RESERVE, point, Long.MAX_VALUE, money, 0, pretty(thing(c)).ifBlank { "un gasto planeado" })
        }
    }

    private fun mealMask(c: String): Int {
        var m = 0
        if (Regex("\\bdesayun").containsMatchIn(c)) m = m or 1
        if (Regex("\\b(almuerz|almorz|almorc)").containsMatchIn(c)) m = m or 2
        if (Regex("\\b(cena|cenar|ceno|cene|comida de la noche|onces)\\b").containsMatchIn(c)) m = m or 4
        if (m == 0 && Regex("\\b(comidas|todas las comidas|comer|como|comida)\\b").containsMatchIn(c)) m = 7
        return m
    }

    /** Monto en pesos (ignora números chicos como días del mes). */
    fun amountIn(c: String): Long? {
        val stripped = c.replace(Regex("\\b(el|del|al|hasta el|desde el) \\d{1,2}( de [a-z]+)?\\b"), " ")
            .replace(Regex("\\b\\d{1,2}/\\d{1,2}(/\\d{2,4})?\\b"), " ")
            .replace(Regex("\\b\\d+ (dias|semanas|dia|semana)\\b"), " ")
        return QuickParser.parse(stripped, 0).maxOfOrNull { it.amount }?.takeIf { it >= 1_000 }
    }

    /** De qué se habla, sin verbos, fechas ni montos: «150k en regalos el 24» → «regalos». */
    fun thing(c: String): String {
        var s = c
            .replace(Regex("\\b(del|desde el|hasta el|el|al) \\d{1,2}( de [a-z]+)?\\b"), " ")
            .replace(Regex("\\b(hasta|desde|para|por) (el |la )?(proximo pago|que me paguen|fin de mes|siguiente pago)\\b"), " ")
            .replace(Regex("\\b(hoy|manana|pasado manana|esta semana|este mes|la proxima semana|este fin de semana|el (lunes|martes|miercoles|jueves|viernes|sabado|domingo))\\b"), " ")
            .replace(Regex("[+-]?\\$?\\s?\\d[\\d.,]*\\s?(k|mil|lucas|m|millones|millon|palos?|pesos)?\\b"), " ")
            .replace(Regex("\\b(ya|no|voy a|vamos a|tengo que|debo|necesito|toca|hay que|quiero|me toca|este mes|lo|la|los|las|pague|pagamos|cancele|compre|pago|pagar|pagare|pagado|esta|quedo|gastar|gasto|gastare|destinar|destino|apartar|aparta|aparto|separar|separa|guardar|guarda|reservar|reserva|comprar|compro|comprare|dar|doy|presupuesto|mil|pesos|unos|unas|como|mas o menos|aprox|aproximadamente|cuenta|cuentes)\\b"), " ")
            .replace(Regex("\\s+"), " ").trim()
        s = s.replace(Regex("^((para|en|de|del|el|la|los|las|un|una|a|al|que|y|mi|mis)\\s+)+"), "")
            .replace(Regex("(\\s+(para|en|de|del|el|la|los|las|un|una|a|al|que|y))+$"), "").trim()
        return s.split(' ').take(5).joinToString(" ").take(40)
    }

    /** (desde, hasta exclusivo, fecha puntual): desde = inicio del día; hasta = Long.MAX_VALUE si es hasta el próximo pago. */
    fun range(c: String, now: Long): Triple<Long, Long, Long?> {
        val t0 = Dates.startOfDay(now)
        Regex("\\b(?:del|desde el) (\\d{1,2})(?: de ([a-z]+))? (?:al|hasta el) (\\d{1,2})(?: de ([a-z]+))?\\b").find(c)?.let { m ->
            // "del 15 al 20" dicho el 17 es lo que queda de ese rango, no el del mes que viene.
            val d1 = m.groupValues[1].toInt(); val d2 = m.groupValues[3].toInt()
            val m2 = m.groupValues[4].ifBlank { m.groupValues[2] }
            // "del 2 al 10 de enero" es 2 de enero; "del 28 al 3 de enero" es 28 de diciembre.
            val m1 = m.groupValues[2].ifBlank {
                val i = monthNames.indexOf(m2)
                if (i < 0) "" else if (d1 > d2) monthNames[(i + 11) % 12] else m2
            }
            val aPast = dayOf(d1, m1, now, allowPast = true)
            val bPast = aPast?.let { dayOf(d2, m2, now, notBefore = it, allowPastFloor = true) }
            // Si hoy cae dentro del rango, cuenta desde hoy; si no, es un rango que viene.
            if (aPast != null && bPast != null && aPast <= t0 && bPast >= t0) return Triple(t0, next(bPast), t0)
            val a = dayOf(d1, m1, now)
            val b = a?.let { dayOf(d2, m2, now, notBefore = it) }
            if (a != null && b != null) return Triple(a, next(b), a)
        }
        var from = t0
        var since = false
        Regex("\\bdesde (el |este |esta )?([a-z0-9]+)(?: de ([a-z]+))?").find(c)?.let { m -> pointOf(m.value.removePrefix("desde "), now)?.let { from = it; since = true } }
        // "hasta el 30", "hasta el viernes", "hasta mañana", "hasta fin de mes", "hasta el próximo pago".
        Regex("\\bhasta (el |este |esta |la |que )?([a-z0-9]+(?: de [a-z]+| manana| pago| de mes| semana)?)").find(c)?.let { m ->
            val w = m.groupValues[2]
            if (Regex("^(proximo pago|siguiente pago|me paguen|nuevo aviso|pago)").containsMatchIn(w) || w.startsWith("proximo") || w.startsWith("que")) return Triple(from, Long.MAX_VALUE, null)
            if (w.startsWith("fin de mes")) {
                val e = Calendar.getInstance().apply { timeInMillis = t0; set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)) }.timeInMillis
                return Triple(from, next(e), null)
            }
            pointOf((m.groupValues[1] + w).trim(), now)?.let { return Triple(from, next(it), it) }
        }
        Regex("\\b(?:por|para|durante|los proximos|las proximas|estos|estas) ([0-9]+|un|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|quince|veinte) (dias?|semanas?)\\b").find(c)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: numWords[m.groupValues[1]] ?: 1
            val days = if (m.groupValues[2].startsWith("semana")) n * 7 else n
            return Triple(from, addDays(from, days), null)
        }
        if (Regex("\\b(esta semana|toda la semana|lo que queda de la semana|el resto de la semana)\\b").containsMatchIn(c)) {
            val mondayNext = addDays(t0, 7 - idx(t0))
            return Triple(from, mondayNext, null)
        }
        if (Regex("\\b(la proxima semana|la otra semana|la semana que viene)\\b").containsMatchIn(c)) {
            val mon = addDays(t0, 7 - idx(t0))
            return Triple(mon, addDays(mon, 7), mon)
        }
        if (Regex("\\beste fin de semana\\b").containsMatchIn(c)) {
            val sat = addDays(t0, (5 - idx(t0) + 7) % 7)
            return Triple(sat, addDays(sat, 2), sat)
        }
        if (since) return Triple(from, Long.MAX_VALUE, from)
        // Un día puntual: "el viernes no pago pasajes", "el 24 voy a gastar…", "mañana almuerzo en casa".
        val p = pointOf(c, now)
        if (p != null) return Triple(p, next(p), p)
        return Triple(from, Long.MAX_VALUE, null)
    }

    /** Una fecha que viene: "el 30", "el 5 de enero", "30/12", "el viernes", "mañana", "pasado mañana", "hoy". */
    fun pointOf(c: String, now: Long): Long? {
        val t0 = Dates.startOfDay(now)
        if (Regex("\\bpasado manana\\b").containsMatchIn(c)) return addDays(t0, 2)
        if (Regex("\\bmanana\\b").containsMatchIn(c) && !Regex("\\b(en|por|de) la manana\\b").containsMatchIn(c)) return addDays(t0, 1)
        if (Regex("\\b(hoy|esta noche|esta tarde)\\b").containsMatchIn(c)) return t0
        Regex("\\b(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?\\b").find(c)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
            if (d in 1..31 && mo in 1..12) return dayOf(d, monthNames[mo - 1], now)
        }
        Regex("\\b(?:el|del|al|para el|hasta el|desde el|antes del|dia) (\\d{1,2})(?: de ([a-z]+))?\\b").find(c)?.let { m ->
            return dayOf(m.groupValues[1].toInt(), m.groupValues[2], now)
        }
        Regex("^(\\d{1,2})(?: de ([a-z]+))?$").find(c)?.let { m -> return dayOf(m.groupValues[1].toInt(), m.groupValues[2], now) }
        Regex("\\b(?:el |este |el proximo |este proximo )?(lunes|martes|miercoles|jueves|viernes|sabado|domingo)\\b").find(c)?.let { m ->
            val w = weekdays.indexOf(m.groupValues[1])
            var ahead = (w - idx(t0) + 7) % 7
            if (ahead == 0) ahead = 7
            return addDays(t0, ahead)
        }
        return null
    }

    /** Día [d] del mes nombrado (o de este mes / el siguiente si ya pasó). */
    private fun dayOf(d: Int, month: String, now: Long, notBefore: Long? = null, allowPast: Boolean = false, allowPastFloor: Boolean = false): Long? {
        if (d !in 1..31) return null
        val t0 = Dates.startOfDay(now)
        val mi = monthNames.indexOf(month)
        val c = Calendar.getInstance().apply { timeInMillis = t0 }
        if (mi >= 0) c.set(Calendar.MONTH, mi)
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.set(Calendar.DAY_OF_MONTH, d.coerceAtMost(c.getActualMaximum(Calendar.DAY_OF_MONTH)))
        if (allowPast) return Dates.startOfDay(c.timeInMillis)
        // allowPastFloor: el piso es [notBefore] aunque sea anterior a hoy (fin de un rango que empezó antes).
        val floor = if (allowPastFloor) notBefore ?: t0 else maxOf(notBefore ?: t0, t0)
        var guard = 0
        while (c.timeInMillis < floor && guard++ < 24) {
            if (mi >= 0) c.add(Calendar.YEAR, 1) else {
                c.set(Calendar.DAY_OF_MONTH, 1); c.add(Calendar.MONTH, 1)
                c.set(Calendar.DAY_OF_MONTH, d.coerceAtMost(c.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
        }
        return Dates.startOfDay(c.timeInMillis)
    }

    private fun idx(ts: Long): Int = (Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_WEEK) + 5) % 7
    private fun addDays(ts: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = ts; add(Calendar.DAY_OF_YEAR, n) }.let { Dates.startOfDay(it.timeInMillis) }
    private fun next(day: Long): Long = addDays(day, 1)
}
