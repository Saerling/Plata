package com.saerling.plata

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.saerling.plata.data.Kind
import com.saerling.plata.sys.BankListener
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** El camino completo: llega la notificación del banco al servicio y queda el movimiento guardado. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = PlataApp::class)
class LectorTest {
    @Test fun unPagoYUnaTransferenciaQuedanAnotados() {
        val ctx = ApplicationProvider.getApplicationContext<PlataApp>()
        val service = Robolectric.buildService(BankListener::class.java).create().get()
        fun llega(id: Int, pkg: String, title: String, text: String, big: String? = null) {
            val n = Notification.Builder(ctx, "x").setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
                .apply { if (big != null) style = Notification.BigTextStyle().bigText(big) }.build()
            @Suppress("DEPRECATION")
            service.onNotificationPosted(StatusBarNotification(pkg, pkg, id, null, 1, 0, 0, n, Process.myUserHandle(), System.currentTimeMillis()))
        }
        llega(1, "com.nequi.MobileApp", "Nequi", "Pagaste $12.500 en D1 CALLE 10.")
        llega(2, "com.google.android.apps.messaging", "85540", "Bancolombia: Recibiste una transferencia por $250.000 de CARLOS RUIZ en tu cuenta *9876")
        // Varios SMS sin leer juntos en el texto largo: cuenta el nuevo, no el primero.
        val viejo = "Bancolombia: Compraste \$12.000,00 en TIENDA UNO"
        val nuevo = "Bancolombia: Compraste \$34.000,00 en TIENDA DOS"
        llega(3, "com.samsung.android.messaging", "85540", nuevo, "$viejo\n$nuevo")
        val repo = ctx.repo
        val limit = System.currentTimeMillis() + 20_000
        while (repo.state.value.txs.size < 3 && System.currentTimeMillis() < limit) Thread.sleep(50)
        val txs = repo.state.value.txs.associateBy { it.amount }
        assertEquals(Kind.EXPENSE, txs.getValue(12_500L).kind)
        assertEquals(Kind.INCOME, txs.getValue(250_000L).kind)
        assertEquals(Kind.EXPENSE, txs.getValue(34_000L).kind)
    }
}
