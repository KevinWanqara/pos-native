package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.Discount
import com.wanqara.posnative.feature.pos.domain.model.Product
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PosCartTest {

    private fun product(id: String, price: String, stock: String = "10", discounts: List<Discount> = emptyList()) = Product(
        id = id, name = id, price = BigDecimal(price), taxRates = listOf(BigDecimal("15")),
        stockWarehouse = BigDecimal(stock), productTypeId = "", imageUrl = null, skus = emptyList(),
        discounts = discounts, categoryDiscounts = emptyList(), isExtra = false, raw = JsonObject(emptyMap()),
    )

    private fun noDiscount(): (BigDecimal, BigDecimal, List<Discount>) -> BigDecimal = { _, _, _ -> BigDecimal.ZERO }

    @Test
    fun `adding the same product increments and moves it to the top`() {
        var lines = emptyList<CartLine>()
        lines = PosCart.add(lines, product("a", "1"), canMoveInventory = true).first
        lines = PosCart.add(lines, product("b", "2"), canMoveInventory = true).first
        val (after, result) = PosCart.add(lines, product("a", "1"), canMoveInventory = true)
        assertEquals(AddResult.Added, result)
        assertEquals("a", after[0].productId)
        assertEquals(0, BigDecimal("2").compareTo(after[0].amount))
    }

    @Test
    fun `out of stock products are rejected only when inventory moves`() {
        val p = product("a", "1", stock = "0")
        assertEquals(AddResult.OutOfStock, PosCart.add(emptyList(), p, canMoveInventory = true).second)
        assertEquals(AddResult.Added, PosCart.add(emptyList(), p, canMoveInventory = false).second)
    }

    @Test
    fun `services with stock -1 are never limited`() {
        val p = product("svc", "5", stock = "-1")
        var lines = PosCart.add(emptyList(), p, canMoveInventory = true).first
        repeat(20) { lines = PosCart.add(lines, p, canMoveInventory = true).first }
        assertEquals(0, BigDecimal(21).compareTo(lines[0].amount))
    }

    @Test
    fun `stock limit stops increments`() {
        val p = product("a", "1", stock = "2")
        var lines = PosCart.add(emptyList(), p, true).first
        lines = PosCart.add(lines, p, true).first
        assertEquals(AddResult.StockLimitReached, PosCart.add(lines, p, true).second)
    }

    @Test
    fun `decrease at one removes the line`() {
        val lines = PosCart.add(emptyList(), product("a", "1"), true).first
        assertTrue(PosCart.decrease(lines, 0).isEmpty())
    }

    @Test
    fun `typing a decimal keeps the raw text`() {
        val lines = PosCart.add(emptyList(), product("a", "1"), true).first
        val typed = PosCart.updateAmount(lines, 0, "1.")!!
        assertEquals("1.", typed[0].amountText)
        assertNull(PosCart.updateAmount(lines, 0, "abc"))
    }

    @Test
    fun `manual discount is dropped when the quantity changes`() {
        var lines = PosCart.add(emptyList(), product("a", "10"), true).first
        lines = PosCart.setManualDiscount(lines, 0, BigDecimal("10"), isPercentage = true)
        lines = PosCart.recalculate(lines, null, GeneralDiscount(), noDiscount())
        assertEquals(0, BigDecimal("1").compareTo(lines[0].discount))
        lines = PosCart.increase(lines, 0)
        lines = PosCart.recalculate(lines, null, GeneralDiscount(), noDiscount())
        assertEquals(0, BigDecimal.ZERO.compareTo(lines[0].discount))
    }

    @Test
    fun `general discount wins over the automatic one`() {
        var lines = PosCart.add(emptyList(), product("a", "10"), true).first
        lines = PosCart.recalculate(lines, null, GeneralDiscount(BigDecimal("20"))) { _, _, _ -> BigDecimal("5") }
        assertEquals(0, BigDecimal("2").compareTo(lines[0].discount))
    }

    @Test
    fun `summary matches the web screenshot totals`() {
        var lines = emptyList<CartLine>()
        lines = PosCart.add(lines, product("a", "18.40"), true).first
        lines = PosCart.add(lines, product("b", "21.50"), true).first
        lines = PosCart.add(lines, product("c", "12.90"), true).first
        lines = PosCart.recalculate(lines, null, GeneralDiscount(), noDiscount())
        val s = PosCart.summary(lines, applyTip = false)
        assertEquals("52.8", s.subtotal)
        assertEquals("60.72", s.total)
    }

    @Test
    fun `customer discount is considered by the automatic discount`() {
        val customer = Customer("c", "C", "0102030405", null, null, listOf(
            Discount("d", "porcentaje", BigDecimal.ONE, BigDecimal("10"), "always", null, null, "00:00:00", "23:59:59", emptyList()),
        ), JsonObject(emptyMap()))
        var lines = PosCart.add(emptyList(), product("a", "10"), true).first
        lines = PosCart.recalculate(lines, customer, GeneralDiscount())
        assertEquals(0, BigDecimal("1").compareTo(lines[0].discount))
    }
}
