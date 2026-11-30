package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.data.PosMappers
import com.wanqara.posnative.feature.pos.domain.model.Discount
import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import com.wanqara.posnative.feature.pos.domain.model.Product
import com.wanqara.posnative.feature.pos.domain.model.ProductTypes
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ProductOptionsTest {

    private fun d(v: String) = BigDecimal(v)
    private fun assertDec(expected: String, actual: BigDecimal) =
        assertEquals("expected $expected, got ${actual.toPlainString()}", 0, d(expected).compareTo(actual))

    private val noDiscount: (BigDecimal, BigDecimal, List<Discount>) -> BigDecimal = { _, _, _ -> BigDecimal.ZERO }

    private fun product(price: String, a: String? = null, b: String? = null, typeId: String = "") = Product(
        id = "p$price$a$b", name = "P", price = d(price), taxRates = listOf(d("15")),
        stockWarehouse = d("10"), productTypeId = typeId, imageUrl = null, skus = emptyList(),
        discounts = emptyList(), categoryDiscounts = emptyList(), isExtra = false, raw = JsonObject(emptyMap()),
        priceA = a?.let(::d), priceB = b?.let(::d),
    )

    /** A combo of a 15% part (base 3) and a 0% part (base 2), as GET products-list sends it. */
    private fun combo(): Product = PosMappers.product(
        Json.parseToJsonElement(
            """
            {"id":"combo","name":"Combo","price":"5","product_type_id":"${ProductTypes.idOf(ProductTypes.COMBO)}",
             "stock_warehouse":"-1","taxes":[],
             "product_relations":[
               {"amount":"1","base":"3","price":"3","total_amount":"3.45",
                "partner":{"id":"x","name":"Hamburguesa","price":"3","taxes":[{"rate":"15"}]}},
               {"amount":"2","base":"2","price":"1","total_amount":"2",
                "partner":{"id":"y","name":"Agua","price":"1","taxes":[{"rate":"0"}]}}
             ]}
            """.trimIndent(),
        ) as JsonObject,
    )

    private fun line(p: Product, amount: String = "1") =
        CartLine(product = p, amount = d(amount), amountText = amount, price = p.price, discount = BigDecimal.ZERO, lastUpdated = 0)

    // ── combos ────────────────────────────────────────────────────────────

    @Test
    fun `a combo is priced by its parts and taxed by them in the summary`() {
        val lines = PosCart.recalculate(listOf(line(combo(), "2")), null, GeneralDiscount(), noDiscount)
        assertDec("5", lines[0].price)
        val s = PosCart.summary(lines, applyTip = false)
        assertEquals(setOf("15", "0"), s.subtotalRate.map { it.rate }.toSet())
        assertDec("6", d(s.subtotalRate.first { it.rate == "15" }.subtotal))
        assertDec("4", d(s.subtotalRate.first { it.rate == "0" }.subtotal))
        assertDec("0.9", d(s.ivaRate.first { it.rate == "15" }.iva))
        assertDec("10.9", s.totalDecimal)
    }

    @Test
    fun `a combo discount is shared by its parts in proportion to their gross`() {
        val lines = PosCart.recalculate(listOf(line(combo(), "2").copy(discount = d("1"), isEdited = true, manualDiscountQuantity = d("2"))), null, GeneralDiscount(), noDiscount)
        val parts = SaleMath.comboParts(lines[0].toMathLine())!!
        assertDec("0.6", parts[0].discount)
        assertDec("0.4", parts[1].discount)
        val s = PosCart.summary(lines, applyTip = false)
        assertDec("0.81", d(s.ivaRate.first { it.rate == "15" }.iva))
        assertDec("9.81", s.totalDecimal)
    }

    @Test
    fun `a recharge raises each part and the payload rewrites the relations`() {
        val lines = PosCart.recalculate(listOf(line(combo())), null, GeneralDiscount(d("10"), isRecharge = true), noDiscount)
        assertDec("5.5", lines[0].price)
        val payload = SalePayload.productForPayload(lines[0])
        val first = (payload["product_relations"] as JsonArray)[0] as JsonObject
        assertEquals("3.3", (first["base"] as JsonPrimitive).content)
        assertEquals("3.3", (first["price"] as JsonPrimitive).content)
        assertEquals("3.795", (first["total_amount"] as JsonPrimitive).content)
        assertEquals("3.3", ((first["partner"] as JsonObject)["price"] as JsonPrimitive).content)
        val second = (payload["product_relations"] as JsonArray)[1] as JsonObject
        assertEquals("1.1", (second["price"] as JsonPrimitive).content)
        // Without a recharge the product goes back exactly as it came.
        val plain = PosCart.recalculate(lines, null, GeneralDiscount(), noDiscount)
        assertEquals(plain[0].product.raw, SalePayload.productForPayload(plain[0]))
    }

    @Test
    fun `the row shows a combo taxed by its parts`() {
        val l = PosCart.recalculate(listOf(line(combo())), null, GeneralDiscount(), noDiscount)[0]
        // 3 × 1.15 + 1 × 2 × 1.00
        assertDec("5.45", ProductOptions.comboTaxedUnitPrice(l))
    }

    @Test
    fun `a combo price cannot be changed`() {
        val lines = listOf(line(combo()))
        assertEquals(lines, PosCart.setLinePrice(lines, 0, d("9"), PriceSource.CUSTOM))
        assertFalse(combo().allowsPriceType)
    }

    // ── price types ───────────────────────────────────────────────────────

    @Test
    fun `a price list applies to the lines that have it and the rest keep the base`() {
        val withA = product("10", a = "12")
        val withoutA = product("20")
        val lines = PosCart.recalculate(
            PosCart.applyPriceTypeToAll(listOf(line(withA), line(withoutA)), PriceSource.A),
            null, GeneralDiscount(), noDiscount,
        )
        assertDec("12", lines[0].price)
        assertDec("20", lines[1].price)
        assertEquals(1, ProductOptions.countWithList(lines, PriceSource.A))
        assertEquals(2, ProductOptions.countWithList(lines, PriceSource.BASE))
        assertTrue(ProductOptions.hasAlternativePrices(lines))
        // Back to base removes the list price.
        val base = PosCart.recalculate(PosCart.applyPriceTypeToAll(lines, PriceSource.BASE), null, GeneralDiscount(), noDiscount)
        assertDec("10", base[0].price)
        assertNull(base[0].customPrice)
    }

    @Test
    fun `a recharge applies over the picked list price`() {
        val p = product("10", a = "12")
        val picked = PosCart.setLinePrice(listOf(line(p)), 0, d("12"), PriceSource.A)
        val lines = PosCart.recalculate(picked, null, GeneralDiscount(d("10"), isRecharge = true), noDiscount)
        assertDec("13.2", lines[0].price)
        assertDec("12", lines[0].basePrice)
    }

    @Test
    fun `the exact list match prefers the line's own source`() {
        val p = product("10", a = "12", b = "10")
        assertEquals(PriceSource.B, ProductOptions.exactPriceType(p, d("10"), PriceSource.B))
        assertEquals(PriceSource.BASE, ProductOptions.exactPriceType(p, d("10"), null))
        assertEquals(PriceSource.A, ProductOptions.exactPriceType(p, d("12.00"), PriceSource.BASE))
        assertNull(ProductOptions.exactPriceType(p, d("11"), PriceSource.BASE))
    }

    // ── price fields and discount ─────────────────────────────────────────

    @Test
    fun `the price fields convert with the first tax rate`() {
        assertDec("11.5", ProductOptions.taxedPrice(d("10"), d("15")))
        assertDec("10", ProductOptions.basePrice(d("11.50"), d("15")))
        assertEquals(13, ProductOptions.basePrice(d("1"), d("15")).scale())
    }

    @Test
    fun `discount limits follow the web messages`() {
        assertTrue(ProductOptions.isDiscountValid(true, d("100"), d("10"), d("2"), d("15")))
        assertFalse(ProductOptions.isDiscountValid(true, d("100.01"), d("10"), d("2"), d("15")))
        // Fixed is typed with taxes: at most 10 × 2 × 1.15 = 23.
        assertTrue(ProductOptions.isDiscountValid(false, d("23"), d("10"), d("2"), d("15")))
        assertFalse(ProductOptions.isDiscountValid(false, d("23.01"), d("10"), d("2"), d("15")))
    }

    @Test
    fun `saving a discount keeps it manual and shows what was typed when reopened`() {
        val p = product("10")
        var lines = PosCart.recalculate(listOf(line(p, "2")), null, GeneralDiscount(), noDiscount)
        val fixed = ProductOptions.fixedDiscount(d("11.5"), d("15"))
        assertDec("10", fixed)
        lines = PosCart.assignDiscount(lines, 0, fixed, ManualDiscountInput(false, "11.5", fixed))
        lines = PosCart.recalculate(lines, null, GeneralDiscount(), { _, _, _ -> d("5") })
        assertDec("10", lines[0].discount)
        assertTrue(lines[0].isEdited)
        val reopened = ProductOptions.initialDiscount(lines[0])
        assertFalse(reopened.isPercentage)
        assertEquals("11.5", reopened.value)
        // A quantity change takes the manual discount off; reopening shows a percentage again.
        val changed = PosCart.recalculate(PosCart.increase(lines, 0), null, GeneralDiscount(), noDiscount)
        assertFalse(changed[0].isEdited)
        assertTrue(ProductOptions.initialDiscount(changed[0]).isPercentage)
    }

    @Test
    fun `a percentage discount is worked out on the line price`() {
        assertDec("2", ProductOptions.percentageDiscount(d("10"), d("2"), d("10")))
        val l = line(product("10"), "2").copy(discount = d("2"))
        assertEquals("10", ProductOptions.initialDiscount(l).value)
    }

    @Test
    fun `the totals card previews the typed values`() {
        val pct = ProductOptions.preview(d("2"), d("10"), d("10"), true, d("15"))
        assertDec("2", pct.discount)
        assertDec("18", pct.subtotal)
        assertDec("20.7", pct.total)
        val fixed = ProductOptions.preview(d("2"), d("10"), d("11.5"), false, d("15"))
        assertDec("11.5", fixed.discount)
        assertDec("10", fixed.subtotal)
        assertDec("11.5", fixed.total)
    }
}
