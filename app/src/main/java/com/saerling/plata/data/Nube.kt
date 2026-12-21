package com.saerling.plata.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Copia privada opcional para consultarla con Claude. Va en un solo sentido: sube, nunca baja.
 * Sin alarmas ni servicios: se envía unos segundos después del último cambio y, si falló, al abrir la app.
 */
object Nube {
    private const val URL_SYNC = "https://br-gentle-fire-bmzw30ll-sync.compute.c-18.us-east-1.aws.neon.tech/"
    private const val WAIT = 5L
    private val one = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "plata-nube").apply { priority = Thread.MIN_PRIORITY; isDaemon = true } }
    private var job: ScheduledFuture<*>? = null
    val status = MutableStateFlow("Todavía no se ha enviado")

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("plata", Context.MODE_PRIVATE)
    private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    @Synchronized private fun key(ctx: Context): String = prefs(ctx).getString("cloudKey", null)
        ?: ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }.also { prefs(ctx).edit().putString("cloudKey", it).apply() }

    fun codeOf(key: String) = sha(key).take(32)
    /** Huella de la clave: sirve para autorizar este teléfono y se puede compartir; la clave no. */
    fun code(ctx: Context) = codeOf(key(ctx))

    fun payload(s: Snapshot): String = JSONObject(Backup.toJson(s))
        .put("fundBalance", s.fundBalance).put("cycleDay", s.settings.cycleDay).put("budget", s.settings.budget).toString()

    @Synchronized fun push(ctx: Context, s: Snapshot, force: Boolean = false) {
        if (!s.settings.cloudOn || !s.loaded) return
        val app = ctx.applicationContext
        job?.cancel(false)
        if (force) status.value = "Enviando…"
        job = one.schedule({
            if (prefs(app).getBoolean("cloudOn", false)) {
                val body = payload(s)
                val hash = sha(body)
                if (force || hash != prefs(app).getString("cloudSent", null)) {
                    status.value = when (runCatching { send("POST", key(app), body) }.getOrDefault(-1)) {
                        200 -> { prefs(app).edit().putString("cloudSent", hash).apply(); "Al día · ${java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale("es", "CO")).format(java.util.Date())}" }
                        403 -> "Falta autorizar: copia el código y pégalo en Claude"
                        -1 -> "Sin conexión. Toca para reintentar"
                        else -> "No se pudo enviar. Toca para reintentar"
                    }
                } else status.value = "Al día"
            }
        }, if (force) 0 else WAIT, TimeUnit.SECONDS)
    }

    /** Borra la copia. Un teléfono sin autorizar (403) no tiene copia que borrar. */
    @Synchronized fun forget(ctx: Context, done: (Boolean) -> Unit) {
        val app = ctx.applicationContext
        job?.cancel(false)
        one.execute { prefs(app).edit().remove("cloudSent").apply(); done(runCatching { send("DELETE", key(app), null) }.getOrDefault(-1) in setOf(200, 403)) }
    }

    private fun send(method: String, key: String, body: String?): Int {
        val c = (URL(URL_SYNC).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 10_000; readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $key")
        }
        try {
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            return c.responseCode
        } finally { c.disconnect() }
    }
}
