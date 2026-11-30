package com.wanqara.posnative.core.print

import org.junit.Assert.assertEquals
import org.junit.Test

class PosPrintingRestaurantTest {
    @Test
    fun `restaurant reprint sends every comanda and no drawer option`() {
        assertEquals(
            "wanqaraprintermobile:///IMPRESION_RECIBO,s1,IMPRESION_COMANDA:COCINA,o1,IMPRESION_COMANDA:BARRA,o1",
            PosPrinting.restaurantReprintUrl("03", "s1", "o1", listOf("A", "B", "Z"), usesKds = false),
        )
        assertEquals(
            "wanqaraprintermobile:///IMPRESION_RECIBO,s1",
            PosPrinting.restaurantReprintUrl("03", "s1", "o1", listOf("A"), usesKds = true),
        )
    }
}
