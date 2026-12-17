package com.saerling.plata

import com.saerling.plata.data.AdjKind
import com.saerling.plata.data.Adjust
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Defaults
import com.saerling.plata.data.FundMove
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Period
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Settings
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx

/** Datos de ejemplo para las capturas (inventados). */
object Muestra {
    fun snap(): Snapshot {
        val now = System.currentTimeMillis()
        val d = Dates.DAY
        var id = 1L
        fun t(amount: Long, kind: Kind, cat: String, m: String, ago: Long, src: Source = Source.MANUAL, acc: String = "", pending: Boolean = false) =
            Tx(id++, amount, kind, cat, m, ts = now - ago, source = src, account = acc, pending = pending, method = if (src == Source.NOTIF) "QR" else "")
        val txs = listOf(
            t(36165, Kind.EXPENSE, "Gasto hormiga", "Urbania Cafe", 600_000, Source.NOTIF, "Bancolombia", pending = true),
            t(18500, Kind.EXPENSE, "Restaurantes", "Crepes & Waffles", 3 * 3_600_000, Source.NOTIF, "Nequi"),
            t(12400, Kind.EXPENSE, "Transporte", "Uber", 5 * 3_600_000, Source.NOTIF, "Nu"),
            t(300000, Kind.EXPENSE, "Transporte", "Técnico mecánica", d + 2 * 3_600_000),
            t(5800, Kind.EXPENSE, "Gasto hormiga", "Tostao", d + 5 * 3_600_000, Source.NOTIF, "Nequi"),
            t(2_800_000, Kind.INCOME, "Salario", "Nómina", 6 * d, Source.NOTIF, "Bancolombia"),
            t(142_300, Kind.EXPENSE, "Mercado", "Éxito Laureles", 2 * d, Source.NOTIF, "Bancolombia"),
            t(26_900, Kind.EXPENSE, "Suscripciones", "Netflix", 4 * d, Source.RECURRING),
            t(89_900, Kind.EXPENSE, "Gym", "Smart Fit", 5 * d, Source.RECURRING),
            t(64_000, Kind.EXPENSE, "Ocio", "Cine Colombia", 3 * d),
            t(950_000, Kind.EXPENSE, "Casa", "Arriendo", 6 * d, Source.RECURRING),
            t(120_000, Kind.INCOME, "Ventas", "Venta audífonos", 3 * d),
            t(2_800_000, Kind.INCOME, "Salario", "Nómina", 36 * d),
            t(1_950_000, Kind.EXPENSE, "Casa", "Gastos del mes", 40 * d),
            t(2_400_000, Kind.INCOME, "Salario", "Nómina", 66 * d),
            t(2_150_000, Kind.EXPENSE, "Casa", "Gastos del mes", 70 * d),
        )
        val cats = Defaults.categories.map {
            when (it.name) { "Restaurantes" -> it.copy(budget = 300_000); "Gasto hormiga" -> it.copy(budget = 120_000); "Mercado" -> it.copy(budget = 600_000); "Transporte" -> it.copy(budget = 250_000); else -> it }
        }
        return Snapshot(
            txs = txs.sortedByDescending { it.ts }, cats = cats,
            recurring = listOf(
                Recurring(1, "Internet Claro", 89_000, Kind.EXPENSE, "Facturas", Period.MONTHLY, now + 4 * d),
                Recurring(2, "Spotify", 16_900, Kind.EXPENSE, "Suscripciones", Period.MONTHLY, now + 9 * d),
            ),
            fund = listOf(FundMove(1, 280_000, now - 6 * d, "10 % de Nómina"), FundMove(2, 1_500_000, now - 40 * d, "Aporte inicial"), FundMove(3, -200_000, now - 20 * d, "Odontólogo")),
            goals = listOf(Goal(1, "Viaje a Cartagena", "✈️", 2_000_000, 740_000, now + 120 * d)),
            settings = Settings(name = "Juan", budget = 2_400_000, onboarded = true, fundPct = 10), loaded = true,
        )
    }

    /** La misma muestra con cosas dichas para los próximos días. */
    fun conCambios(now: Long = System.currentTimeMillis()): Snapshot {
        val base = snap()
        val t0 = Dates.startOfDay(now); val d = Dates.DAY
        return base.copy(
            settings = base.settings.copy(adjusts = listOf(
                Adjust(AdjKind.PAYDAY, t0 + 12 * d, Long.MAX_VALUE, 1_200_000),
                Adjust(AdjKind.NO_TRANSPORT, t0, t0 + 5 * d),
                Adjust(AdjKind.SKIP, 0, Long.MAX_VALUE, 0, 0, "Internet Claro", t0 + 12 * d),
                Adjust(AdjKind.RESERVE, t0 + 6 * d, Long.MAX_VALUE, 150_000, 0, "regalos de navidad"),
            )),
        )
    }
}
