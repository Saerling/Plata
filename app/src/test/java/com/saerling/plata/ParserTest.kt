package com.saerling.plata

import com.saerling.plata.data.Kind
import com.saerling.plata.detect.BankParser
import com.saerling.plata.detect.QuickParser
import com.saerling.plata.detect.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParserTest {
    private fun p(pkg: String, text: String, title: String? = null) = BankParser.parse(pkg, null, title, text)

    @Test fun montos() {
        assertEquals(36165L, BankParser.parseAmount("36.165,00"))
        assertEquals(36165L, BankParser.parseAmount("36,165.00"))
        assertEquals(36165L, BankParser.parseAmount("36.165"))
        assertEquals(1250000L, BankParser.parseAmount("1.250.000"))
        assertEquals(12L, BankParser.parseAmount("12,40"))
        assertEquals(5000L, BankParser.parseAmount("5000"))
    }

    @Test fun bancolombiaQr() {
        val d = p("com.google.android.apps.messaging", "Bancolombia: pagaste $36.165,00 por codigo QR a URBANIA CAFE desde tu cuenta *1234 el 14/12/2026 18:19.", "85540")
        assertNotNull(d); d!!
        assertEquals(36165L, d.amount); assertEquals(Kind.EXPENSE, d.kind); assertEquals("Bancolombia", d.bank); assertEquals("QR", d.method)
        assertEquals("Urbania Cafe", d.merchant)
    }

    @Test fun bancolombiaCompra() {
        val d = p("com.todo1.mobile", "Bancolombia: Compraste $45.900,00 en EXITO LAURELES con tu T.Deb *4321, el 14/12/2026 a las 12:03.")!!
        assertEquals(45900L, d.amount); assertEquals("Exito Laureles", d.merchant); assertEquals("Tarjeta débito", d.method)
    }

    @Test fun nequi() {
        val r = p("com.nequi.MobileApp", "Te enviaron $50.000 de JUAN PEREZ.", "Nequi")!!
        assertEquals(Kind.INCOME, r.kind); assertEquals(50000L, r.amount)
        val e = p("com.nequi.MobileApp", "Pagaste $12.500 en D1 CALLE 10.", "Nequi")!!
        assertEquals(Kind.EXPENSE, e.kind); assertEquals("D1 Calle 10", e.merchant)
    }

    @Test fun transferenciasDeOtrasFormas() {
        fun k(t: String) = p("com.nequi.MobileApp", t, "Nequi")?.kind
        assertEquals(Kind.INCOME, k("Juan Perez te ha enviado $20.000"))
        assertEquals(Kind.INCOME, k("JUAN PEREZ envió $15.000 a tu llave"))
        assertEquals(Kind.INCOME, k("Te ha llegado plata: $8.000"))
        assertEquals(Kind.EXPENSE, k("Transferencia exitosa por $30.000 a MARIA GOMEZ"))
        assertEquals(Kind.EXPENSE, k("Envío exitoso de $12.000"))
        assertEquals(Kind.EXPENSE, k("Realizaste un envio de $50.000 a tu cuenta Nequi"))
        assertEquals(Kind.INCOME, k("Te hicieron una transferencia exitosa por $50.000"))
        assertEquals(Kind.INCOME, k("JUAN te transfirió $20.000"))
        assertEquals(Kind.INCOME, k("Recibiste $20.000 de ANA. Inscribe tu llave"))
        assertEquals(Kind.EXPENSE, k("Compraste $15.000 en PROMOTORA ANDINA"))
        assertEquals(null, k("Envío de dinero sin costo hasta $500.000"))
        assertEquals(null, k("Tu transferencia enviada por $50.000 fue devuelta"))
    }

    @Test fun ignoraCodigos() {
        assertNull(p("com.todo1.mobile", "Bancolombia: Tu clave dinamica es 123456. No la compartas. Compra por $10.000"))
        assertNull(p("com.whatsapp", "Te debo $20.000 del almuerzo", "Ana"))
        assertNull(p("com.todo1.mobile", "Bancolombia: Compra rechazada por $80.000 en AMAZON"))
    }

    @Test fun formatosVarios() {
        val a = p("com.nequi.MobileApp", "MARIA GOMEZ te envió $30.000", "Nequi")!!
        assertEquals(Kind.INCOME, a.kind)
        val b = p("com.davivienda.daviviendaapp", "Davivienda: Compra aprobada por $45.000 en UBER *TRIP 12:15. Codigo de autorizacion 778899")!!
        assertEquals(Kind.EXPENSE, b.kind); assertEquals(45000L, b.amount); assertEquals("Uber *trip", b.merchant)
        val c = p("com.todo1.mobile", "Bancolombia: Abono a tu tarjeta de credito *1234 por $500.000. Tu saldo disponible es $2.000.000.")!!
        assertEquals(Kind.EXPENSE, c.kind); assertEquals("Pago de tarjeta", c.method)
        assertEquals(false, c.raw.contains("1234")); assertEquals(false, c.raw.contains("2.000.000"))
        val d = p("com.google.android.apps.messaging", "Bancolombia: Recibiste una transferencia por $250.000 de CARLOS RUIZ en tu cuenta *9876", "85540")!!
        assertEquals(Kind.INCOME, d.kind); assertEquals("Carlos Ruiz", d.merchant)
    }

    @Test fun texto() {
        val l = QuickParser.parse("almuerzo 18000, uber 12.500 ayer\n+ salario 2,5M\ncafé 4k")
        assertEquals(4, l.size)
        assertEquals(18000L, l[0].amount)
        assertEquals(12500L, l[1].amount)
        assertEquals(Kind.INCOME, l[2].kind); assertEquals(2_500_000L, l[2].amount)
        assertEquals(4000L, l[3].amount)
        assertEquals("Almuerzo", l[0].text)
    }

    @Test fun recibo() {
        val r = ReceiptParser.parse("CREPES & WAFFLES\nNIT 800.123.456\nCrepe pollo 28.900\nLimonada 9.500\nSUBTOTAL 38.400\nIMPOCONSUMO 3.072\nTOTAL $41.472")!!
        assertEquals(41472L, r.first); assertEquals("Crepes & Waffles", r.second)
    }
}
