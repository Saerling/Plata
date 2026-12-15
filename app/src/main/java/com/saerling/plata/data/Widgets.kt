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

/** Widget con RemoteViews (sin Glance): se repinta solo cuando cambian los datos, nunca por reloj. */
class SafeWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val repo = PlataApp.instance.repo
        repo.load()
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
        val sum = Stats.summary(s)
        val hide = s.settings.hideAmounts
        val v = RemoteViews(ctx.packageName, R.layout.widget_safe)
        v.setTextViewText(R.id.w_value, if (hide) "$ ••••" else Money.fmt(sum.safeToday))
        v.setTextViewText(R.id.w_sub, if (sum.budget > 0) "Seguro para gastar hoy · ${sum.daysLeft} días al corte" else "Fija tu presupuesto en Plata")
        v.setTextViewText(R.id.w_spent, if (hide) "" else "Gastado ${Money.short(sum.expense)} de ${Money.short(sum.budget)}")
        v.setProgressBar(R.id.w_bar, 100, (sum.usedPct * 100).toInt().coerceIn(0, 100), false)
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_ADD), PendingIntent.FLAG_IMMUTABLE))
        mgr.updateAppWidget(ids, v)
    }
}
