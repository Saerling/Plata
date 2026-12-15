package com.saerling.plata.sys

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.saerling.plata.PlataApp
import com.saerling.plata.detect.BankParser
import java.util.concurrent.Executors

/**
 * Android despierta este servicio solo cuando llega una notificación: no hay sondeo ni trabajo en segundo plano.
 * Lo primero es un filtro barato (¿trae "$" y números?) y solo entonces se lee el texto completo en otro hilo.
 * No lee contraseñas, no toca la app del banco y no envía nada a internet.
 */
class BankListener : NotificationListenerService() {
    private val worker by lazy { Executors.newSingleThreadExecutor() }
    private val labels = HashMap<String, String?>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val body = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: return
        if (!BankParser.looksLikeMoney(body) && title?.let(BankParser::looksLikeMoney) != true) return
        val known = pkg in BankParser.bankPackages || pkg in BankParser.smsPackages
        val repo = PlataApp.instance.repo
        if (!known && !repo.settings().anyApp && !labelLooksBank(pkg)) return
        worker.execute {
            val d = BankParser.parse(pkg, label(pkg), title, body) ?: return@execute
            val t = repo.onDetected(d) ?: return@execute
            if (repo.settings().notifyDetections) Notifier.detected(this, t)
        }
    }

    private fun label(pkg: String): String? = labels.getOrPut(pkg) {
        try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { null }
    }

    private fun labelLooksBank(pkg: String): Boolean {
        val l = label(pkg)?.lowercase() ?: return false
        return listOf("banco", "bank", "nequi", "davi", "bancolombia", "nu ", "pay", "wallet", "billetera", "lulo", "movii", "dale").any { l.contains(it) } || l == "nu"
    }

    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
