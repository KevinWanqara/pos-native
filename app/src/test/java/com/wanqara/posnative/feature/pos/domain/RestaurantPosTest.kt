package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Product
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class RestaurantPosTest {

    private fun product(id: String, price: String, isExtra: Boolean = false, rate: String = "15") = Product(
        id = id, name = id, price = BigDecimal(price), taxRates = listOf(BigDecimal(rate)),
        stockWarehouse = BigDecimal("-1"), productTypeId = "", imageUrl = null, skus = emptyList(),
        discounts = emptyList(), categoryDiscounts = emptyList(), isExtra = isExtra, raw = JsonObject(emptyMap()),
    )

    private fun line(p: Product, amount: Int, infos: List<AdditionalInfo> = emptyList()) = CartLine(
        product = p,
        amount = BigDecimal(amount),
        amountText = amount.toString(),
        price = p.price,
        discount = BigDecimal.ZERO,
        lastUpdated = 0,
        additionalInfo = infos,
    )

    private val cheese = product("cheese", "1.00", isExtra = true)
    private val bacon = product("bacon", "2.00", isExtra = true)
    private fun extra(p: Product) = ExtraEntry(p.id, p.name, p)

    @Test
    fun `extras become one line per extra product after the other lines`() {
        val burger = product("burger", "5")
        val infos = listOf(
            AdditionalInfo(extras = listOf(extra(cheese))),
            AdditionalInfo(extras = listOf(extra(cheese), extra(bacon)), observations = listOf("Sin cebolla")),
        )
        val synced = RestaurantPos.syncExtras(listOf(line(burger, 2, infos)), now = 1)
        assertEquals(listOf("burger", "cheese", "bacon"), synced.map { it.productId })
        assertEquals(0, BigDecimal(2).compareTo(synced[1].amount))
        assertEquals(0, BigDecimal(1).compareTo(synced[2].amount))
        assertEquals(0, BigDecimal("2.00").compareTo(synced[2].price))
        assertEquals(0, synced[2].discount.signum())
    }

    @Test
    fun `nothing to sync keeps the same list and unchanged extra lines keep their instance`() {
        val plain = listOf(line(product("a", "1"), 1))
        assertSame(plain, RestaurantPos.syncExtras(plain))

        val burger = product("burger", "5")
        val first = RestaurantPos.syncExtras(listOf(line(burger, 1, listOf(AdditionalInfo(extras = listOf(extra(cheese)))))))
        assertSame(first, RestaurantPos.syncExtras(first))
    }

    @Test
    fun `removing the extras of a line removes their lines`() {
        val burger = product("burger", "5")
        val withExtra = RestaurantPos.syncExtras(listOf(line(burger, 1, listOf(AdditionalInfo(extras = listOf(extra(cheese)))))))
        val cleared = RestaurantPos.setAdditionalInfo(withExtra, "burger", listOf(AdditionalInfo()))
        assertTrue(cleared.first().additionalInfo.isEmpty())
        assertEquals(listOf("burger"), RestaurantPos.syncExtras(cleared).map { it.productId })
    }

    @Test
    fun `copies expand to one item per unit and use slots`() {
        val a = AdditionalInfo(observations = listOf("Pedido para llevar"))
        val b = AdditionalInfo(extras = listOf(extra(cheese)))
        val expanded = RestaurantPos.expandCopies(listOf(a to 2, b to 1))
        assertEquals(listOf(a, a, b), expanded)
        assertEquals(1, RestaurantPos.availableSlots(BigDecimal(4), listOf(2, 1)))
        assertEquals(0, RestaurantPos.availableSlots(BigDecimal(3), listOf(2, 1)))
    }

    @Test
    fun `sale mode follows the web mode card`() {
        assertEquals(RestaurantPos.MODE_QUICK, RestaurantPos.mode(null, hasLines = true, fromOrder = false))
        assertEquals(RestaurantPos.MODE_QUICK, RestaurantPos.mode(null, hasLines = false, fromOrder = false))
        assertEquals(RestaurantPos.MODE_PICKUP, RestaurantPos.mode(RestaurantOrder(type = RestaurantPos.TYPE_PICKUP), hasLines = true, fromOrder = false))
        val delivery = RestaurantOrder(type = RestaurantPos.TYPE_DELIVERY, deliveryRecord = DeliveryRecord("a1", "d1", "p1", null))
        assertEquals(RestaurantPos.MODE_DELIVERY, RestaurantPos.mode(delivery, hasLines = true, fromOrder = false))
        assertEquals(RestaurantPos.MODE_TABLE, RestaurantPos.mode(RestaurantOrder(id = "o1"), hasLines = true, fromOrder = true))
    }

    @Test
    fun `order card shows the order total when all is pending and the pending part otherwise`() {
        val full = RestaurantPos.orderCardTotals(
            BigDecimal("23.00"),
            listOf(RestaurantPos.OrderDetailAmounts(BigDecimal(2), BigDecimal(2), BigDecimal("11.50"), BigDecimal("10"), BigDecimal("15"))),
        )
        assertTrue(full.isFull)
        assertEquals(0, BigDecimal("23.00").compareTo(full.amount))
        assertEquals(0, full.paidPercent)

        val partial = RestaurantPos.orderCardTotals(
            BigDecimal("23.00"),
            listOf(RestaurantPos.OrderDetailAmounts(BigDecimal(2), BigDecimal(1), BigDecimal("11.50"), BigDecimal("10"), BigDecimal("15"))),
        )
        assertFalse(partial.isFull)
        assertEquals(0, BigDecimal("11.50").compareTo(partial.amount))
        assertEquals(0, BigDecimal(1).compareTo(partial.pendingItems))
        assertEquals(50, partial.paidPercent)
    }

    @Test
    fun `phone rules`() {
        assertEquals("El teléfono es requerido", RestaurantPos.phoneError(""))
        assertEquals("El teléfono debe tener 10 dígitos", RestaurantPos.phoneError("09912"))
        assertNull(RestaurantPos.phoneError("0991234567"))
        assertFalse(RestaurantPos.isSearchablePhone("09912345a7"))
    }

    @Test
    fun `extras are priced with their first tax and grouped`() {
        assertEquals(0, BigDecimal("1.15").compareTo(RestaurantPos.taxedPrice(cheese)))
        val grouped = RestaurantPos.groupExtras(listOf(extra(cheese), extra(bacon), extra(cheese)))
        assertEquals(listOf("cheese" to 2, "bacon" to 1), grouped.map { it.id to it.quantity })
        assertEquals(0, BigDecimal("2.30").compareTo(grouped[0].total))
        assertEquals(0, BigDecimal("4.60").compareTo(RestaurantPos.extrasTotal(listOf(extra(cheese), extra(bacon), extra(cheese)))))
        assertNull(RestaurantPos.extrasTotal(emptyList()))
    }

    @Test
    fun `additional information and order json match the web payload`() {
        val json = RestaurantPos.additionalInfoJson(listOf(AdditionalInfo(listOf(extra(cheese)), listOf("Dividir plato")))) as JsonArray
        val item = json[0].jsonObject
        assertEquals("cheese", item["extras"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("Dividir plato", item["observations"]!!.jsonArray[0].jsonObject["item"]!!.jsonPrimitive.content)

        RestaurantPos.loadEnums(
            buildJsonObject {
                putJsonArray("order_type") {
                    addJsonObject { put("label", RestaurantPos.MODE_QUICK); put("value", "01") }
                    addJsonObject { put("label", RestaurantPos.MODE_DELIVERY); put("value", "03") }
                }
                putJsonArray("order_status") {
                    addJsonObject { put("label", "Pendiente"); put("value", "P") }
                    addJsonObject { put("label", "Esperando Pago"); put("value", "E") }
                    addJsonObject { put("label", "Pagado"); put("value", "X") }
                }
            },
        )
        assertEquals("P,E", RestaurantPos.pendingStatusFilter())
        val quick = RestaurantPos.orderJson(null, RestaurantPos.MODE_QUICK)
        assertEquals(JsonPrimitive("01"), quick["type"])
        assertNull(quick["id"])
        val delivery = RestaurantPos.orderJson(
            RestaurantOrder(type = RestaurantPos.TYPE_DELIVERY, deliveryRecord = DeliveryRecord("a1", "d1", "p1", "Timbre")),
            RestaurantPos.MODE_DELIVERY,
        )
        assertEquals("03", delivery["type"]!!.jsonPrimitive.content)
        assertEquals("a1", delivery["delivery_record"]!!.jsonObject["address_id"]!!.jsonPrimitive.content)
    }
}
