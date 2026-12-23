package com.saerling.plata.sys

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.saerling.plata.MainActivity
import com.saerling.plata.PlataApp
import com.saerling.plata.R
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Tx

object Notifier {
    private const val CH = "detectados"

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(
            NotificationChannel(CH, "Movimientos detectados", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Cuando Plata lee un pago o ingreso en la notificación del banco"
                setShowBadge(true)
            })
    }

    fun detected(ctx: Context, t: Tx, hide: Boolean = false, cap: String? = null) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        channel(ctx)
        val verb = if (t.kind == Kind.INCOME) "Recibiste" else "Pagaste"
        val where = t.merchant.ifBlank { t.account }
        val amount = if (hide) "$ ••••" else Money.fmt(t.amount)
        val text = "$verb $amount${if (where.isNotBlank()) " · $where" else ""} · ${t.category}${if (cap != null) "\n$cap" else ""}"
        val open = PendingIntent.getActivity(ctx, t.id.toInt(), Intent(ctx, MainActivity::class.java).putExtra("tx", t.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (t.pending) "Movimiento detectado" else "Movimiento registrado")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setColor(0xFF1F4FD8.toInt())
            // En la pantalla de bloqueo no se ve el monto ni el comercio.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat).setContentTitle("Plata").setContentText("Nuevo movimiento detectado").build())
        if (t.pending) {
            b.addAction(0, if (t.kind == Kind.INCOME) "Agregar ingreso" else "Agregar gasto", action(ctx, t.id, ActionReceiver.ADD))
            b.addAction(0, "Ignorar", action(ctx, t.id, ActionReceiver.IGNORE))
        }
        NotificationManagerCompat.from(ctx).notify(t.id.toInt(), b.build())
    }

    private fun action(ctx: Context, id: Long, a: String) = PendingIntent.getBroadcast(ctx, (id * 10 + a.length).toInt(),
        Intent(ctx, ActionReceiver::class.java).setAction(a).putExtra("tx", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** Botones "Agregar" / "Ignorar" de la notificación, sin abrir la app. */
class ActionReceiver : BroadcastReceiver() {
    companion object { const val ADD = "com.saerling.plata.ADD"; const val IGNORE = "com.saerling.plata.IGNORE" }

    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("tx", 0)
        val repo = PlataApp.instance.repo
        val pr = goAsync()
        Thread {
            try {
                repo.load()
                repo.byId(id)?.let { t -> repo.blocking { if (intent.action == ADD) confirm(t) else if (t.pending) delete(t.id) else null } }
                NotificationManagerCompat.from(ctx).cancel(id.toInt())
            } finally { pr.finish() }
        }.start()
    }
}
