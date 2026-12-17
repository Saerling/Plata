package com.saerling.plata.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

/**
 * Asistente con Gemini usando la clave del propio usuario. Apagado por defecto.
 * Solo envía un resumen calculado (totales, plan del mes, perfil de comida, precios y los últimos movimientos
 * con comercio, categoría y monto). Nunca envía el texto de los avisos del banco ni números de cuenta.
 */
object Ia {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"

    fun context(s: Snapshot, now: Long = System.currentTimeMillis()): String {
        val sum = Stats.summary(s, now)
        val v = Stats.survival(s, now = now)
        val e = Stats.emergency(s, now)
        val st = s.settings
        val c = Calendar.getInstance()
        fun d(ts: Long): String { c.timeInMillis = ts; return "%04d-%02d-%02d".format(c.get(1), c.get(2) + 1, c.get(5)) }
        return buildString {
            appendLine("Fecha de hoy: ${d(now)}. Ciudad: Bogotá, Colombia. Moneda: pesos colombianos.")
            appendLine("Ciclo actual: ${d(sum.start)} a ${d(sum.end - 1)}; faltan ${sum.daysLeft} días para el corte.")
            appendLine("Ingresos del ciclo: ${sum.income}. Gastos del ciclo: ${sum.expense}. Apartado al fondo de emergencia en el ciclo: ${sum.fundNet}. Disponible: ${sum.available}.")
            appendLine("Presupuesto: ${sum.budget}. Pagos fijos o pendientes que faltan hasta el corte: ${sum.upcoming}.")
            if (v.payday > 0) appendLine("Próximo pago que dijo el usuario: ${d(v.payday)}${if (v.paydayAmount > 0) " por ${v.paydayAmount}" else ""}. El plan reparte hasta esa fecha (${v.daysLeft} días), no hasta el corte.")
            val told = v.adjusts.filter { it.kind != AdjKind.PAYDAY }
            if (told.isNotEmpty()) appendLine("Lo que el usuario dijo que cambia en estos días (ya está en el cálculo): " + told.joinToString("; ") { Market.describe(it, now) } + ". Apartado para gastos que anunció: ${v.reserved}. Pagos fijos que no cuentan porque ya los pagó o no los paga: ${v.skipped}.")
            appendLine("Plan calculado por la app (primero lo necesario): comida ${v.foodDay}/día, pasajes ${v.transportDay}/día, colchón de imprevistos ${v.buffer} en total, libre ${v.freeDay}/día, libre total ${v.free}, estado ${v.verdict}. Ya gastado hoy: ${v.spentToday}.")
            appendLine("Cómo come: desayuno ${if (st.breakfastOut) "afuera ${st.breakfastPrice}" else "en casa"}, almuerzo ${if (st.lunchOut) "afuera ${st.lunchPrice}" else "en casa"}, comida ${if (st.dinnerOut) "afuera ${st.dinnerPrice}" else "en casa"}, onces ${st.snack}/día. Plato hecho en casa ≈ ${Market.homeMain(st.prices)}, desayuno en casa ≈ ${Market.homeBreakfast(st.prices)}.")
            appendLine("Transporte: pasaje ${st.fare}, ${st.trips} viajes al día, ${st.transportDays} días por semana.")
            appendLine("Fondo de emergencia: ${e.balance} (meta ${e.target}, cubre ${"%.1f".format(e.months)} meses).")
            appendLine("Gasto por categoría en el ciclo: " + sum.byCat.joinToString { "${it.cat.name} ${it.total}" + if (it.budget > 0) " (tope ${it.budget})" else "" })
            Stats.realFoodDay(s, now)?.let { appendLine("Gasto real en comida del último mes: $it al día.") }
            appendLine("Pagos programados: " + s.recurring.filter { it.active }.joinToString { "${it.name} ${it.amount} ${it.period.label.lowercase()} próximo ${d(it.next)}" })
            appendLine("Precios de mercado (D1 ${Market.PRICES_DATE}; 'est' = estimado): " + Market.priced(st.prices).joinToString { "${it.name} ${it.pack} ${it.price}${if (it.verified) "" else " est"}" })
            appendLine("Almuerzo corriente en Bogotá 2026 según Acodres: de 14.000 a 18.000 (14.000-15.000 en zonas residenciales). Pasaje TransMilenio/SITP 2026: 3.550.")
            appendLine("Últimos movimientos (fecha, tipo, monto, categoría, comercio):")
            s.txs.filter { !it.pending }.take(40).forEach { appendLine("${d(it.ts)} ${if (it.kind == Kind.INCOME) "ingreso" else "gasto"} ${it.amount} ${it.category} ${clean(it.merchant)}") }
        }
    }

    private val digits = Regex("\\d{3,}")

    /** Comercio sin números largos (cuentas, referencias) por si vino de un texto pegado o una foto. */
    private fun clean(m: String) = m.replace(digits, "#").take(30)

    private const val SYSTEM = "Eres Plata, el asistente de finanzas personales del usuario, un estudiante universitario en Bogotá. " +
        "Hablas en español colombiano, claro y directo, como un amigo que sabe de plata. Respondes corto: 2 a 6 frases o una lista breve. " +
        "Usa SOLO las cifras del contexto y precios realistas de Bogotá; si algo no está en el contexto, dilo. " +
        "Prioriza siempre lo necesario para sobrevivir al mes (pagos fijos, comida, transporte) antes que gustos. " +
        "Cuando te pregunten si pueden comprar algo, di sí, justo o no, con el número de cuánto les quedaría al día. " +
        "Para que rinda la plata, sugiere comidas caseras de olla para varios días con su costo aproximado por plato y cantidades concretas a comprar. " +
        "No des consejos de inversión ni recomiendes productos financieros. Escribe montos como \$14.000."

    /** Pregunta a Gemini. Lanza si falla; el que llama usa la respuesta local como respaldo. */
    fun ask(key: String, model: String, s: Snapshot, history: List<Pair<Boolean, String>>, q: String): String {
        val contents = JSONArray()
        val ctx = context(s)
        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Contexto de mis finanzas:\n$ctx"))))
        contents.put(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", "Entendido, uso esos datos."))))
        history.takeLast(6).forEach { (mine, t) -> contents.put(JSONObject().put("role", if (mine) "user" else "model").put("parts", JSONArray().put(JSONObject().put("text", t)))) }
        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", q))))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 2048))
        val first = runCatching { call(key, model, body) }
        if (first.isSuccess) return first.getOrThrow()
        // Si el modelo guardado ya no existe, prueba con el Flash que ofrezca la cuenta.
        val alt = pickFlash(key) ?: throw first.exceptionOrNull()!!
        return call(key, alt, body)
    }

    private fun call(key: String, model: String, body: JSONObject): String {
        val c = (URL(BASE + model.trim() + ":generateContent").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 10_000; readTimeout = 40_000
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("x-goog-api-key", key.trim())
        }
        try {
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Gemini respondió $code")
            val parts = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: error("Gemini no devolvió texto")
            val out = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim().replace("**", "")
            if (out.isEmpty()) error("Gemini no devolvió texto")
            return out
        } finally { c.disconnect() }
    }

    private fun pickFlash(key: String): String? = runCatching {
        val c = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100").openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000; readTimeout = 8_000; setRequestProperty("x-goog-api-key", key.trim())
        }
        val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("models")
        (0 until j.length()).map { j.getJSONObject(it) }
            .filter { m -> m.getString("name").contains("flash") && !m.getString("name").contains("image") && !m.getString("name").contains("tts") &&
                (m.optJSONArray("supportedGenerationMethods")?.let { a -> (0 until a.length()).any { a.getString(it) == "generateContent" } } ?: false) }
            .map { it.getString("name").removePrefix("models/") }
            .let { l -> l.firstOrNull { it == "gemini-flash-latest" } ?: l.filter { !it.contains("lite") }.maxOrNull() ?: l.maxOrNull() }
    }.getOrNull()

    /** Prueba la clave con una pregunta mínima. */
    fun test(key: String, model: String): Result<String> = runCatching {
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Responde solo: listo")))))
        runCatching { call(key, model, body); model }.getOrElse { pickFlash(key)?.also { call(key, it, body) } ?: throw it }
    }
}
