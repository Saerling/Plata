package com.saerling.plata.detect

import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import java.util.Calendar
import java.util.Locale

data class Draft(val amount: Long, val kind: Kind, val text: String, val ts: Long, val category: String? = null)

/**
 * "almuerzo 18000, uber 12.500 ayer\nsalario 2,5M" → varios borradores. Todo local.
 * Entiende k / mil / M / millones, "ayer", "antier", "el lunes", "15/12", y +/- o palabras de ingreso.
 */
object QuickParser {
    private val split = Regex("\\n|;|,\\s+|\\s+y\\s+(?=\\D*\\d)")
    private val amount = Regex("([+-])?\\s?\\$?\\s?(\\d{1,3}(?:[.,]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d+)?)\\s?(k|mil|lucas|luquitas|m|millones|millón|millon|palos?)?\\b", RegexOption.IGNORE_CASE)
    private val incomeWords = Regex("\\b(salario|sueldo|n[oó]mina|me pagaron|recib[ií]|ingreso|venta|vend[ií]|gan[eé]|me consignaron|me enviaron|me transfirieron|reembolso|prima|bono)\\b", RegexOption.IGNORE_CASE)
    private val spaces = Regex("\\s+")
    private val weekdays = listOf("domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado")

    fun parse(input: String, now: Long = System.currentTimeMillis()): List<Draft> =
        input.split(split).map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { one(it, now) }

    fun one(piece: String, now: Long): Draft? {
        val m = amount.findAll(piece).maxByOrNull { valueOf(it) } ?: return null
        val v = valueOf(m)
        if (v <= 0) return null
        val sign = m.groupValues[1]
        val kind = when {
            sign == "+" -> Kind.INCOME
            sign == "-" -> Kind.EXPENSE
            incomeWords.containsMatchIn(piece) -> Kind.INCOME
            else -> Kind.EXPENSE
        }
        val ts = dateOf(piece, now)
        val text = piece.replaceRange(m.range, " ").replace(dateWords, " ").replace(spaces, " ").trim(' ', '-', ':', '.', '$', '+')
        return Draft(v, kind, text.replaceFirstChar { it.titlecase(Locale("es")) }, ts)
    }

    private val dateWords = Regex("\\b(hoy|ayer|antier|anteayer|el (lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)|\\d{1,2}/\\d{1,2}(/\\d{2,4})?)\\b", RegexOption.IGNORE_CASE)

    private fun valueOf(m: MatchResult): Long {
        val base = BankParser.parseAmount(m.groupValues[2]) ?: return 0
        val unit = m.groupValues[3].lowercase(Locale.ROOT)
        val raw = m.groupValues[2]
        val asDouble = raw.replace(',', '.').toDoubleOrNull()
        return when {
            unit in setOf("k", "mil", "lucas", "luquitas") -> Math.round((asDouble ?: base.toDouble()) * 1_000)
            unit.startsWith("m") || unit.startsWith("palo") -> Math.round((asDouble ?: base.toDouble()) * 1_000_000)
            else -> base
        }
    }

    fun dateOf(s: String, now: Long): Long {
        val l = s.lowercase(Locale.ROOT).replace('é', 'e').replace('á', 'a')
        val c = Calendar.getInstance().apply { timeInMillis = now }
        when {
            Regex("\\b(antier|anteayer)\\b").containsMatchIn(l) -> c.add(Calendar.DAY_OF_YEAR, -2)
            Regex("\\bayer\\b").containsMatchIn(l) -> c.add(Calendar.DAY_OF_YEAR, -1)
            else -> {
                Regex("\\b(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?\\b").find(l)?.let { d ->
                    val day = d.groupValues[1].toInt(); val mon = d.groupValues[2].toInt()
                    if (day in 1..31 && mon in 1..12) {
                        c.set(Calendar.MONTH, mon - 1); c.set(Calendar.DAY_OF_MONTH, day)
                        d.groupValues[3].toIntOrNull()?.let { y -> c.set(Calendar.YEAR, if (y < 100) 2000 + y else y) }
                        if (c.timeInMillis > now + Dates.DAY) c.add(Calendar.YEAR, -1)
                    }
                    return c.timeInMillis
                }
                val w = weekdays.indexOfFirst { Regex("\\bel $it\\b").containsMatchIn(l) }
                if (w >= 0) {
                    val today = c.get(Calendar.DAY_OF_WEEK) - 1
                    var back = (today - w + 7) % 7
                    if (back == 0) back = 7
                    c.add(Calendar.DAY_OF_YEAR, -back)
                }
            }
        }
        return c.timeInMillis
    }
}

/** Saca el total y el comercio del texto de un recibo leído con OCR. */
object ReceiptParser {
    private val num = Regex("\\$?\\s?(\\d{1,3}(?:[.,]\\d{3})+(?:[.,]\\d{2})?|\\d{4,9})")

    fun parse(text: String): Pair<Long, String>? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        fun amounts(l: String) = num.findAll(l).mapNotNull { BankParser.parseAmount(it.groupValues[1]) }.filter { it in 100..100_000_000 }
        var total = 0L
        for ((i, l) in lines.withIndex()) {
            val low = l.lowercase(Locale.ROOT)
            if ((low.contains("total") || low.contains("a pagar") || low.contains("valor pagado")) && !low.contains("subtotal") && !low.contains("items")) {
                val here = amounts(l).maxOrNull() ?: lines.getOrNull(i + 1)?.let { amounts(it).maxOrNull() }
                if (here != null && here > total) total = here
            }
        }
        if (total == 0L) total = lines.flatMap { amounts(it).toList() }.maxOrNull() ?: return null
        val merchant = lines.take(4).firstOrNull { l -> l.count { it.isLetter() } >= 3 && !l.contains("nit", true) && !l.contains("factura", true) } ?: ""
        return total to BankParser.niceName(merchant.take(32))
    }
}

/** Categoría por el comercio o el texto: primero lo aprendido del usuario, luego palabras clave. */
object Categorizer {
    fun guess(text: String, kind: Kind, learned: Map<String, String>, keywords: List<Pair<String, String>>, incomeCats: Set<String>): String {
        val l = " " + text.lowercase(Locale.ROOT) + " "
        learned[key(text)]?.let { return it }
        learned.entries.firstOrNull { it.key.length >= 4 && l.contains(it.key) }?.let { return it.value }
        for ((rx, cat) in compiled(keywords)) {
            if ((kind == Kind.INCOME) == (cat in incomeCats) && rx.containsMatchIn(l)) return cat
        }
        if (kind == Kind.INCOME) return if (Regex("(transfer|envi|recibiste)").containsMatchIn(l)) "Transferencias recibidas" else "Otros ingresos"
        return if (Regex("(transfer|enviaste|envio)").containsMatchIn(l)) "Transferencias" else "Otros"
    }

    /** Palabras que no dicen qué comercio es: solo cuentan si no aparece un nombre conocido. */
    private val GENERIC = setOf("tienda")

    @Volatile private var cache: Pair<List<Pair<String, String>>, List<Pair<Regex, String>>>? = null

    /** Cada palabra clave debe empezar palabra («ara» no casa con «Paramount»); las más largas primero y las genéricas al final («Tienda D1» es D1). */
    private fun compiled(k: List<Pair<String, String>>): List<Pair<Regex, String>> {
        cache?.let { if (it.first === k) return it.second }
        val c = k.sortedWith(compareBy<Pair<String, String>> { it.first in GENERIC }.thenByDescending { it.first.length }).map { Regex("(?<![\\p{L}0-9])" + Regex.escape(it.first.trim()) + if (it.first.length <= 4) "(?![\\p{L}])" else "") to it.second }
        cache = k to c
        return c
    }

    fun key(merchant: String): String = merchant.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9áéíóúñ ]"), "").trim()
}
