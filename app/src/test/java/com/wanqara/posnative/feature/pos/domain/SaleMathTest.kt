package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.core.money.dec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Same backend fixtures as the web (`tests/fixtures/posCalculationCases.json`,
 * run there with `npm run test:pos-cases`). Both apps must produce the totals
 * the backend TaxService produced.
 */
class SaleMathTest {

    private val cases: JsonArray by lazy {
        val text = javaClass.classLoader!!.getResource("posCalculationCases.json")!!.readText()
        Json.parseToJsonElement(text).jsonArray
    }

    private fun linesOf(case: JsonObject): List<SaleMath.Line> =
        case["details"]!!.jsonArray.map { el ->
            val d = el.jsonObject
            val taxes = d["product"]!!.jsonObject["taxes"]?.jsonArray?.map { dec(it.jsonObject["rate"]!!.jsonPrimitive.content) }
                ?: emptyList()
            SaleMath.Line(
                amount = dec(d["amount"]!!.jsonPrimitive.content),
                price = dec(d["price"]!!.jsonPrimitive.content),
                discount = dec((d["discount"] as? JsonPrimitive)?.content ?: "0"),
                taxRates = taxes,
            )
        }

    private fun eq(expected: String, actual: String, msg: String) =
        assertEquals(msg, 0, BigDecimal(expected).compareTo(BigDecimal(actual)))

    @Test
    fun `every backend case matches the expected document total`() {
        for (el in cases) {
            val case = el.jsonObject
            val name = case["name"]!!.jsonPrimitive.content
            val applyTip = case["apply_tip"]?.jsonPrimitive?.boolean ?: false
            val summary = SaleMath.summary(linesOf(case), SaleMath.Options(applyTip = applyTip))
            eq(case["backend_expected_total"]!!.jsonPrimitive.content, summary.total, "$name total")
        }
    }

    @Test
    fun `subtotal and tax amount match the backend TaxService values`() {
        for (el in cases) {
            val case = el.jsonObject
            val tax = case["backend_tax_service"]?.jsonObject ?: continue
            if (tax.isEmpty()) continue
            val name = case["name"]!!.jsonPrimitive.content
            val summary = SaleMath.summary(linesOf(case))
            // Backend logs subtotals with 13 decimals and PHP floats print 14 significant digits; ours keeps 15 decimals.
            val subDiff = BigDecimal(tax["subtotal"]!!.jsonPrimitive.content).subtract(BigDecimal(summary.subtotal)).abs()
            assertTrue("$name subtotal ${summary.subtotal} vs ${tax["subtotal"]}", subDiff < BigDecimal("1E-10"))
            // The backend logs TaxAmount as a PHP float (13-14 significant digits),
            // so it is compared within 1e-10 instead of digit by digit.
            val diff = BigDecimal(tax["tax_amount"]!!.jsonPrimitive.content).subtract(summary.taxDecimal).abs()
            assertTrue("$name tax ${summary.taxDecimal} vs ${tax["tax_amount"]}", diff < BigDecimal("1E-10"))
        }
    }

    @Test
    fun `case a line keeps 15 decimal internal precision`() {
        // Current web code (POS_INTERNAL_DECIMALS = 15). saleMath.md still shows the older 13-decimal figures.
        val line = SaleMath.Line(BigDecimal("0.5"), BigDecimal("2.3913043478261"), BigDecimal.ZERO, listOf(BigDecimal("15.00")))
        val amounts = SaleMath.lineAmounts(line)
        eq("1.19565217391305", amounts.total.toPlainString(), "line total")
        eq("1.37500000000001", amounts.taxedTotal.toPlainString(), "taxed total")
    }

    @Test
    fun `payload decimals never use exponent notation`() {
        assertEquals("0.0000001", SaleMath.decimalString(BigDecimal("1E-7")))
        assertEquals("0", SaleMath.decimalString(BigDecimal("0E-15")))
        assertEquals("12.9", SaleMath.decimalString(BigDecimal("12.90")))
    }

    @Test
    fun `display and total rounding are half up to 2`() {
        assertEquals("1.38", SaleMath.totalDecimalString(BigDecimal("1.375")))
        assertEquals("60.72", SaleMath.displayDecimalString(BigDecimal("60.7199999")))
    }
}
