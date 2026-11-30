package com.wanqara.posnative.core.print

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Same expectations as the web tests for utils/printing.ts. */
class PosPrintingTest {
    @Test
    fun `receipt and invoice urls`() {
        assertEquals(
            "wanqaraprintermobile:///IMPRESION_RECIBO,abc&openDrawer=false",
            PosPrinting.standardPrintUrl("03", "abc", null),
        )
        assertEquals(
            "wanqaraprintermobile:///IMPRESION_FACTURA_ELECTRONICA,abc&openDrawer=true",
            PosPrinting.standardPrintUrl("01", "abc", true),
        )
        assertNull(PosPrinting.standardPrintUrl("04", "abc", true))
    }

    @Test
    fun `restaurant url adds comandas unless kds`() {
        assertEquals(
            "wanqaraprintermobile:///IMPRESION_RECIBO,s1,IMPRESION_COMANDA:COCINA,o1,IMPRESION_COMANDA:BARRA,o1&openDrawer=false",
            PosPrinting.restaurantPrintUrl("03", "s1", "o1", listOf("A", "B", "Z"), "Para llevar", false, false),
        )
        assertEquals(
            "wanqaraprintermobile:///IMPRESION_RECIBO,s1&openDrawer=false",
            PosPrinting.restaurantPrintUrl("03", "s1", "o1", listOf("A"), "Para llevar", true, false),
        )
    }
}
