package com.saerling.plata.sys

import android.app.Notification
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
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

    companion object { @Volatile var connected = false; private set }

    override fun onListenerDisconnected() { connected = false }

    override fun onListenerConnected() {
        connected = true
        worker.execute { runCatching { PlataApp.instance.repo.refreshRecurring() } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)
        val body = lastMessage(ex) ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT) ?: return
        if (!BankParser.looksLikeMoney(body) && title?.let(BankParser::looksLikeMoney) != true) return
        val info = appInfo(ex)
        worker.execute {
            // Solo se ignora la misma notificación re-publicada en los últimos 2 minutos.
            val key = (sbn.key + body).hashCode()
            val now = System.currentTimeMillis()
            synchronized(seen) { val prev = seen.put(key, now); if (prev != null && now - prev < 120_000) return@execute }
            val label = labels[pkg] ?: info?.let { runCatching { it.loadLabel(packageManager).toString() }.getOrNull() }?.also { labels[pkg] = it }
            val repo = PlataApp.instance.repo
            val known = pkg in BankParser.bankPackages || pkg in BankParser.smsPackages
            if (!known && !repo.settings().anyApp && !looksBank(label)) return@execute
            val d = BankParser.parse(pkg, label, title?.toString(), body.toString()) ?: return@execute
            val t = repo.onDetected(d) ?: return@execute
            if (repo.settings().notifyDetections) Notifier.detected(this, t, repo.settings().hideAmounts, repo.capNotice(t))
        }
    }

    /** En los SMS con estilo de conversación, el texto real está en el último mensaje, no en "2 mensajes nuevos". */
    private fun lastMessage(ex: Bundle): CharSequence? {
        val msgs: Array<Parcelable>? = if (Build.VERSION.SDK_INT >= 33) ex.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        else @Suppress("DEPRECATION") ex.getParcelableArray(Notification.EXTRA_MESSAGES)
        val last = msgs?.lastOrNull() as? Bundle ?: return null
        return last.getCharSequence("text")
    }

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
