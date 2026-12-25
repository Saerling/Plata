package com.saerling.plata.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.saerling.plata.MainActivity
import com.saerling.plata.PlataApp
import com.saerling.plata.R

/** Widget con RemoteViews (sin Glance): se repinta cuando cambian los datos y cada 6 horas, para que la cifra de hoy no sea la de ayer. */
class SafeWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val repo = PlataApp.instance.repo
        repo.load()
        // Cada 6 horas, de paso: si el lector quedó suelto, se vuelve a conectar.
        runCatching { com.saerling.plata.sys.BankListener.heal(ctx) }
        Widgets.paint(ctx, mgr, ids, repo.state.value)
    }
}

object Widgets {
    fun refresh(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx) ?: return
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, SafeWidget::class.java))
        if (ids.isEmpty()) return
        paint(ctx, mgr, ids, PlataApp.instance.repo.state.value)
    }

    fun paint(ctx: Context, mgr: AppWidgetManager, ids: IntArray, s: Snapshot) {
        // La misma cuenta del Inicio: el widget y la app dicen el mismo número.
        val t = s.today()
        val hide = s.settings.hideAmounts
        val v = RemoteViews(ctx.packageName, R.layout.widget_safe)
        v.setTextViewText(R.id.w_value, if (!s.loaded || !t.plan.known) "—" else if (hide) "$ ••••" else Money.fmt(t.plan.today))
        v.setTextViewText(R.id.w_sub, if (t.plan.known || !s.loaded) "Hoy puedes gastar" else "Registra tu ingreso en Plata")
        v.setTextViewText(R.id.w_spent, if (hide || !t.plan.known) "" else "Te quedan ${Money.short(maxOf(0, t.plan.money - t.plan.spentToday))} para ${t.plan.daysLeft} ${if (t.plan.daysLeft == 1) "día" else "días"}")
        v.setProgressBar(R.id.w_bar, 100, (t.sum.usedPct * 100).toInt().coerceIn(0, 100), false)
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_ADD), PendingIntent.FLAG_IMMUTABLE))
        mgr.updateAppWidget(ids, v)
    }
}
