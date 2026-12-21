package com.saerling.plata

import com.saerling.plata.data.Defaults
import com.saerling.plata.data.Kind
import com.saerling.plata.detect.Categorizer
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoriaTest {
    private fun cat(t: String) = Categorizer.guess(t, Kind.EXPENSE, emptyMap(), Defaults.keywords, setOf("Salario"))
    @Test fun elNombreGanaALoGenerico() {
        assertEquals("Mercado", cat("Tienda D1 Mortino"))
        assertEquals("Mercado", cat("Tienda Ara Calle 72"))
        assertEquals("Mercado", cat("Bold Sa*mercados"))
        assertEquals("Gasto hormiga", cat("Tienda La Esquina"))
    }
}
