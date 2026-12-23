package com.saerling.plata.data

import org.json.JSONArray
import org.json.JSONObject

/** Copia de seguridad en JSON (todo) y CSV (movimientos, para Excel o Google Sheets). */
object Backup {
    /** [full] añade los ajustes y lo aprendido, para tu copia en archivo. Nunca incluye claves. La copia de la nube no los lleva. */
    fun toJson(s: Snapshot, full: Boolean = false): String = JSONObject().apply {
        put("app", "Plata"); put("version", 1)
        put("tx", JSONArray().apply { s.txs.forEach { t ->
            put(JSONObject().put("amount", t.amount).put("kind", t.kind.name).put("category", t.category).put("merchant", t.merchant)
                .put("note", t.note).put("ts", t.ts).put("source", t.source.name).put("account", t.account).put("method", t.method).put("pending", t.pending))
        } })
        put("cats", JSONArray().apply { s.cats.forEach { c -> put(JSONObject().put("name", c.name).put("emoji", c.emoji).put("color", c.color).put("kind", c.kind.name).put("budget", c.budget)) } })
        put("rec", JSONArray().apply { s.recurring.forEach { r -> put(JSONObject().put("name", r.name).put("amount", r.amount).put("kind", r.kind.name).put("category", r.category).put("period", r.period.name).put("next", r.next).put("active", r.active).put("auto", r.autoAdd)) } })
        put("fund", JSONArray().apply { s.fund.forEach { f -> put(JSONObject().put("amount", f.amount).put("ts", f.ts).put("note", f.note)) } })
        put("goals", JSONArray().apply { s.goals.forEach { g -> put(JSONObject().put("name", g.name).put("emoji", g.emoji).put("target", g.target).put("saved", g.saved).put("deadline", g.deadline)) } })
        if (full) {
            put("rules", JSONObject().apply { s.rules.forEach { (k, v) -> put(k, v) } })
            val c = s.settings
            put("settings", JSONObject().put("name", c.name).put("cycleDay", c.cycleDay).put("budget", c.budget).put("autoConfirm", c.autoConfirm).put("notify", c.notifyDetections)
                .put("theme", c.theme.name).put("anyApp", c.anyApp).put("antLimit", c.antLimit).put("fundTarget", c.fundTarget).put("fundPct", c.fundPct).put("fare", c.fare).put("trips", c.trips)
                .put("transportDays", c.transportDays).put("bufferPct", c.bufferPct).put("prices", JSONObject().apply { c.prices.forEach { (k, v) -> put(k, v) } })
                .put("breakfastOut", c.breakfastOut).put("lunchOut", c.lunchOut).put("dinnerOut", c.dinnerOut).put("breakfastPrice", c.breakfastPrice).put("lunchPrice", c.lunchPrice)
                .put("dinnerPrice", c.dinnerPrice).put("snack", c.snack).put("adjusts", Adjust.encodeAll(c.adjusts)).put("swipeRight", c.swipeRight.name).put("swipeLeft", c.swipeLeft.name))
        }
    }.toString()

    data class Restored(val tx: List<Tx>, val cats: List<Category>, val rec: List<Recurring>, val goals: List<Goal>, val fund: List<FundMove> = emptyList(),
        val rules: Map<String, String> = emptyMap(), val settings: ((Settings) -> Settings)? = null)

    fun fromJson(text: String): Restored {
        val o = JSONObject(text)
        fun arr(k: String) = o.optJSONArray(k) ?: JSONArray()
        val tx = arr("tx").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i) }.map { j ->
            Tx(amount = j.getLong("amount"), kind = Kind.valueOf(j.getString("kind")), category = j.getString("category"), merchant = j.optString("merchant"),
                note = j.optString("note"), ts = j.getLong("ts"), source = runCatching { Source.valueOf(j.optString("source")) }.getOrDefault(Source.IMPORT),
                account = j.optString("account"), method = j.optString("method"), pending = j.optBoolean("pending"))
        } }
        val cats = arr("cats").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i) }.map { j ->
            Category(j.getString("name"), j.getString("emoji"), j.getLong("color"), Kind.valueOf(j.getString("kind")), j.optLong("budget"))
        } }
        val rec = arr("rec").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i) }.map { j ->
            Recurring(name = j.getString("name"), amount = j.getLong("amount"), kind = Kind.valueOf(j.getString("kind")), category = j.getString("category"),
                period = Period.valueOf(j.getString("period")), next = j.getLong("next"), active = j.optBoolean("active", true), autoAdd = j.optBoolean("auto"))
        } }
        val goals = arr("goals").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i) }.map { j ->
            Goal(name = j.getString("name"), emoji = j.optString("emoji", "🎯"), target = j.getLong("target"), saved = j.optLong("saved"), deadline = j.optLong("deadline"))
        } }
        val fund = arr("fund").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i) }.map { j -> FundMove(amount = j.getLong("amount"), ts = j.getLong("ts"), note = j.optString("note")) } }
        fun map(j: JSONObject?) = j?.keys()?.asSequence()?.associateWith { j.get(it).toString() }.orEmpty()
        val c = o.optJSONObject("settings")
        return Restored(tx, cats, rec, goals, fund, map(o.optJSONObject("rules")), c?.let { { x: Settings -> x.copy(
            name = c.optString("name", x.name), cycleDay = c.optInt("cycleDay", x.cycleDay).coerceIn(1, 28), budget = c.optLong("budget", x.budget).coerceAtLeast(0),
            autoConfirm = c.optBoolean("autoConfirm", x.autoConfirm), notifyDetections = c.optBoolean("notify", x.notifyDetections),
            theme = ThemeMode.entries.firstOrNull { it.name == c.optString("theme") } ?: x.theme, anyApp = c.optBoolean("anyApp", x.anyApp), antLimit = c.optLong("antLimit", x.antLimit),
            fundTarget = c.optLong("fundTarget", x.fundTarget), fundPct = c.optInt("fundPct", x.fundPct).coerceIn(0, 100), fare = c.optLong("fare", x.fare), trips = c.optInt("trips", x.trips).coerceIn(0, 8),
            transportDays = c.optInt("transportDays", x.transportDays).coerceIn(0, 7), bufferPct = c.optInt("bufferPct", x.bufferPct).coerceIn(0, 30),
            prices = map(c.optJSONObject("prices")).mapNotNull { (k, v) -> v.toLongOrNull()?.let { k to it } }.toMap(),
            breakfastOut = c.optBoolean("breakfastOut", x.breakfastOut), lunchOut = c.optBoolean("lunchOut", x.lunchOut), dinnerOut = c.optBoolean("dinnerOut", x.dinnerOut),
            breakfastPrice = c.optLong("breakfastPrice", x.breakfastPrice), lunchPrice = c.optLong("lunchPrice", x.lunchPrice), dinnerPrice = c.optLong("dinnerPrice", x.dinnerPrice), snack = c.optLong("snack", x.snack),
            adjusts = Adjust.decodeAll(c.optString("adjusts")),
            swipeRight = SwipeAct.entries.firstOrNull { it.name == c.optString("swipeRight") } ?: x.swipeRight, swipeLeft = SwipeAct.entries.firstOrNull { it.name == c.optString("swipeLeft") } ?: x.swipeLeft,
        ) } })
    }

    fun toCsv(txs: List<Tx>): String = buildString {
        append("fecha,tipo,monto,categoria,comercio,nota,cuenta,medio,origen\n")
        val c = java.util.Calendar.getInstance()
        for (t in txs) {
            c.timeInMillis = t.ts
            val date = "%04d-%02d-%02d %02d:%02d".format(c.get(1), c.get(2) + 1, c.get(5), c.get(11), c.get(12))
            append(listOf(date, if (t.kind == Kind.INCOME) "ingreso" else "gasto", t.amount.toString(), t.category, t.merchant, t.note, t.account, t.method, t.source.label)
                .joinToString(",") { q(it) }).append('\n')
        }
    }

    private fun q(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** Importa un CSV de otra app o de Excel: busca columnas de fecha, monto, descripción y categoría por su nombre. */
    fun fromCsv(text: String, guess: (String, Kind) -> String): List<Tx> {
        val rows = text.lines().filter { it.isNotBlank() }.map(::split)
        if (rows.size < 2) return emptyList()
        val h = rows[0].map { it.lowercase().trim() }
        fun col(vararg names: String) = h.indexOfFirst { c -> names.any { c.contains(it) } }
        val iDate = col("fecha", "date"); val iAmt = col("monto", "valor", "amount", "importe"); val iDesc = col("comercio", "descrip", "concepto", "nota", "note", "title", "payee")
        val iCat = col("categor"); val iKind = col("tipo", "type")
        if (iAmt < 0) return emptyList()
        return rows.drop(1).mapNotNull { r ->
            val raw = r.getOrNull(iAmt)?.trim() ?: return@mapNotNull null
            val neg = raw.startsWith("-")
            val v = com.saerling.plata.detect.BankParser.parseAmount(raw.trimStart('-', '+', '$', ' ')) ?: return@mapNotNull null
            val kindTxt = r.getOrNull(iKind)?.lowercase().orEmpty()
            val kind = if (kindTxt.contains("ingreso") || kindTxt.contains("income") || (!neg && kindTxt.isEmpty() && raw.startsWith("+"))) Kind.INCOME else Kind.EXPENSE
            val desc = r.getOrNull(iDesc).orEmpty()
            Tx(amount = v, kind = kind, category = r.getOrNull(iCat)?.takeIf { it.isNotBlank() } ?: guess(desc, kind), merchant = desc,
                ts = parseDate(r.getOrNull(iDate).orEmpty()), source = Source.IMPORT)
        }
    }

    private fun split(line: String): List<String> {
        val out = mutableListOf<String>(); val sb = StringBuilder(); var q = false
        val sep = if (line.count { it == ';' } > line.count { it == ',' }) ';' else ','
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && q && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> q = !q
                c == sep && !q -> { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString()
        return out
    }

    private fun parseDate(s: String): Long {
        val iso = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(s)
        val (d, mo, y) = iso?.destructured?.let { (y, m, d) -> Triple(d, m, y) }
            ?: Regex("(\\d{1,2})/(\\d{1,2})/(\\d{2,4})").find(s)?.destructured?.let { (d, m, y) -> Triple(d, m, y) } ?: return System.currentTimeMillis()
        // Con la hora si viene; si no, a mediodía. Sin segundos, para que el mismo archivo dé siempre la misma fecha.
        val (h, mi) = Regex("(?<!\\d)(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*([ap])?", RegexOption.IGNORE_CASE).find(s)?.destructured?.let { (h, m, ap) ->
            val n = h.toInt(); (if (ap.lowercase() == "p" && n < 12) n + 12 else if (ap.lowercase() == "a" && n == 12) 0 else n) to m.toInt()
        } ?: (12 to 0)
        return java.util.Calendar.getInstance().apply { clear(); set(if (y.length == 2) 2000 + y.toInt() else y.toInt(), mo.toInt() - 1, d.toInt(), h, mi) }.timeInMillis
    }
}
