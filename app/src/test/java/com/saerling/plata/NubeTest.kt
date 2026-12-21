package com.saerling.plata

import com.saerling.plata.data.Backup
import com.saerling.plata.data.Nube
import com.saerling.plata.data.Snapshot
import com.saerling.plata.data.Settings
import com.saerling.plata.data.Tx
import com.saerling.plata.data.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NubeTest {
    @Test fun noSubeAvisosNiClaves() {
        val s = Snapshot(txs = listOf(Tx(amount = 5, kind = Kind.EXPENSE, category = "Otros", raw = "TEXTO-DEL-BANCO")), settings = Settings(aiKey = "CLAVE-GEMINI"))
        val p = Nube.payload(s)
        assertFalse(p.contains("TEXTO-DEL-BANCO")); assertFalse(p.contains("CLAVE-GEMINI"))
        assertEquals(5L, Backup.fromJson(p).tx.single().amount)
    }
    /** El mismo cálculo que hace nube/index.mjs. */
    @Test fun codigoEsHuella() = assertEquals("ffe054fe7ae0cb6dc65c3af9b61d5209", Nube.codeOf("a".repeat(64)))
}
