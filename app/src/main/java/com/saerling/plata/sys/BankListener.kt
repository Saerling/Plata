package com.saerling.plata.sys

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.saerling.plata.PlataApp
import com.saerling.plata.detect.BankParser
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Android despierta este servicio solo cuando llega una notificación: no hay sondeo ni trabajo en segundo plano.
 * En el hilo principal solo corre un filtro de microsegundos (¿trae "$" y números?); lo demás va a otro hilo.
 * No lee contraseñas, no toca la app del banco y no envía nada a internet.
 */
class BankListener : NotificationListenerService() {
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "plata-lector").apply { priority = Thread.MIN_PRIORITY } } }
    private val labels = ConcurrentHashMap<String, String>()
    /** Avisos ya leídos (Android re-publica la misma notificación al actualizarla). */
    private val seen = object : LinkedHashMap<Int, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Long>?) = size > 60
    }

    companion object {
        /** Estado observable: la pantalla avisa si hay permiso pero Android no tiene el lector conectado. */
        var connected by mutableStateOf(false)
            private set

        fun granted(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        private var lastTry = -60_000L

        /**
         * Vuelve a conectar el lector si Android lo soltó (tras actualizar, o si el teléfono cerró Plata).
         * Primero se pide por las buenas; si a los 3 s sigue suelto, apagar y encender el componente obliga a Android a enlazarlo.
         */
        fun heal(ctx: Context) {
            val app = ctx.applicationContext
            val cn = ComponentName(app, BankListener::class.java)
            // Lo primero, siempre: si un intento anterior quedó a medias, el componente apagado ni sale en los ajustes.
            enable(app, cn)
            if (connected || !granted(app) || SystemClock.elapsedRealtime() - lastTry < 60_000) return
            lastTry = SystemClock.elapsedRealtime()
            runCatching { if (Build.VERSION.SDK_INT >= 34) requestUnbind(cn) }
            runCatching { requestRebind(cn) }
            Handler(Looper.getMainLooper()).postDelayed({
                if (connected || !granted(app)) return@postDelayed
                runCatching { app.packageManager.setComponentEnabledSetting(cn, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
                enable(app, cn)
                runCatching { requestRebind(cn) }
            }, 3_000)
        }

        private fun enable(app: Context, cn: ComponentName) {
            val pm = app.packageManager
            repeat(3) {
                val ok = runCatching {
                    if (pm.getComponentEnabledSetting(cn) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                        pm.setComponentEnabledSetting(cn, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
                }.isSuccess
                if (ok) return
            }
        }

        /** El último aviso con plata que llegó: qué app, a qué hora y qué pasó con él. Nunca se guarda su texto. */
        fun lastSeen(ctx: Context): Triple<Long, String, String>? {
            val p = ctx.getSharedPreferences("lector", Context.MODE_PRIVATE)
            val t = p.getLong("t", 0)
            return if (t == 0L) null else Triple(t, p.getString("app", "") ?: "", p.getString("r", "") ?: "")
        }
    }

    private fun note(app: String, result: String) =
        marks().edit().putLong("t", System.currentTimeMillis()).putString("app", app).putString("r", result).apply()

    override fun onListenerDisconnected() {
        connected = false
        // Si el permiso sigue puesto, pide que lo vuelvan a enlazar.
        runCatching { if (granted(this)) requestRebind(ComponentName(this, BankListener::class.java)) }
    }

    override fun onListenerConnected() {
        connected = true
        worker.execute { runCatching { PlataApp.instance.repo.refreshRecurring() } }
        // Lo que llegó mientras el lector estaba suelto y sigue en la barra también se anota.
        runCatching {
            val since = marks().getLong("hasta", 0)
            if (since == 0L) marks().edit().putLong("hasta", System.currentTimeMillis()).apply()
            else {
                val from = maxOf(since, System.currentTimeMillis() - 24 * 60 * 60_000L)
                activeNotifications?.filter { it.postTime > from }?.sortedBy { it.postTime }?.forEach(::onNotificationPosted)
            }
        }
    }

    private fun marks() = getSharedPreferences("lector", Context.MODE_PRIVATE)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)
        val body = lastMessage(ex) ?: newest(pkg in BankParser.smsPackages, ex.getCharSequence(Notification.EXTRA_TEXT), ex.getCharSequence(Notification.EXTRA_BIG_TEXT)) ?: return
        if (!BankParser.looksLikeMoney(body) && title?.let(BankParser::looksLikeMoney) != true) {
            // Para saber si el banco sí avisa pero sin cifra a la vista.
            BankParser.bankPackages[pkg]?.let { note(it, "llegó sin un monto que pueda leer") }
            return
        }
        val at = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()
        val info = appInfo(ex)
        worker.execute {
            // Solo se ignora la misma notificación re-publicada en los últimos 2 minutos.
            val key = (sbn.key + body).hashCode()
            val now = System.currentTimeMillis()
            synchronized(seen) { val prev = seen.put(key, now); if (prev != null && now - prev < 120_000) return@execute }
            val label = labels[pkg] ?: info?.let { runCatching { it.loadLabel(packageManager).toString() }.getOrNull() }?.also { labels[pkg] = it }
            val known = pkg in BankParser.bankPackages || pkg in BankParser.smsPackages
            val app = label ?: pkg
            // Un error al leer o guardar no puede tumbar el proceso: Android deja de enlazar un lector que se cae.
            runCatching {
                val repo = PlataApp.instance.repo
                if (!known && !repo.settings().anyApp && !looksBank(label)) {
                    if (BankParser.bankFor(pkg, label, "$title $body") != null) note(app, "de una app que no reconozco como banco")
                    return@runCatching
                }
                val d = BankParser.parse(pkg, label, title?.toString(), body.toString())
                if (d == null) {
                    // De una app de mensajes solo cuenta si habla de un banco.
                    if (pkg !in BankParser.smsPackages || BankParser.bankFor(pkg, label, "$title $body") != null) note(app, "no era un movimiento o no lo entendí")
                    return@runCatching
                }
                val t = repo.onDetected(d, at)
                if (at > marks().getLong("hasta", 0)) marks().edit().putLong("hasta", at).apply()
                note(app, if (t == null) "repetido, ya estaba" else "anotado")
                if (t != null && repo.settings().notifyDetections) Notifier.detected(this, t, repo.settings().hideAmounts, repo.capNotice(t))
            }.onFailure {
                synchronized(seen) { seen.remove(key) }
                note(app, "falló al leerlo (${it.javaClass.simpleName})")
            }
        }
    }

    /** En los SMS con estilo de conversación, el texto real está en el último mensaje, no en "2 mensajes nuevos". */
    private fun lastMessage(ex: Bundle): CharSequence? {
        val msgs: Array<Parcelable>? = if (Build.VERSION.SDK_INT >= 33) ex.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        else @Suppress("DEPRECATION") ex.getParcelableArray(Notification.EXTRA_MESSAGES)
        val last = msgs?.lastOrNull() as? Bundle ?: return null
        return last.getCharSequence("text")
    }

    /**
     * El texto largo suele ser el aviso completo, pero algunas apps de mensajes juntan ahí todos los SMS sin leer:
     * si el corto aparece después de otra cosa, el corto es el mensaje nuevo (si no, se leería el viejo una y otra vez).
     */
    private fun newest(sms: Boolean, text: CharSequence?, big: CharSequence?): CharSequence? =
        if (text != null && big != null && (sms || BankParser.looksLikeMoney(text)) && big.toString().indexOf(text.toString().trim()) > 0) text else big ?: text

    /** Android adjunta la ficha de la app a cada notificación: así no hace falta permiso para ver otras apps. */
    private fun appInfo(ex: Bundle): ApplicationInfo? =
        if (Build.VERSION.SDK_INT >= 33) ex.getParcelable("android.appInfo", ApplicationInfo::class.java)
        else @Suppress("DEPRECATION") ex.getParcelable("android.appInfo")

    private fun looksBank(label: String?): Boolean {
        val l = label?.lowercase() ?: return false
        return l == "nu" || listOf("banco", "bank", "nequi", "davi", "bancolombia", "pay", "wallet", "billetera", "lulo", "movii", "dale", "financ").any { l.contains(it) }
    }

    override fun onDestroy() { connected = false; worker.shutdown(); super.onDestroy() }
}

/** Al instalarse una versión nueva Android a veces no vuelve a enlazar el lector: se pide sin esperar a que abras la app. */
class Actualizada : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: android.content.Intent) {
        if (intent.action != android.content.Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pr = goAsync()
        val h = Handler(Looper.getMainLooper())
        // Primero se deja que Android lo enlace solo.
        h.postDelayed({ runCatching { BankListener.heal(ctx) } }, 2_000)
        h.postDelayed({ pr.finish() }, 7_000)
    }
}
