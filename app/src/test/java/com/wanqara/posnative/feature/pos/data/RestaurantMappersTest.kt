package com.wanqara.posnative.feature.pos.data

import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class RestaurantMappersTest {

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private val order = json(
        """
        {"id":"o1","sequential":"12","status":"P","total":"34.50",
         "table":{"id":"t1","name":"Mesa 4","area_id":"a1","area":{"id":"a1","name":"Terraza"}},
         "details":[
           {"amount":"2","pending_amount":"1","price":"10","discount":"0","total":"11.50",
            "product":{"id":"p1","name":"Lomo","price":"12","taxes":[{"rate":"15"}]},
            "additional_information":[{"extras":[{"id":"x1","item":"Queso","product":{"id":"x1","name":"Queso","price":"1","taxes":[{"rate":"15"}]}}],"observations":[{"item":"Sin sal"}]}]},
           {"amount":"1","pending_amount":"0","price":"8","discount":"0","total":"9.20",
            "product":{"id":"p2","name":"Jugo","price":"8","taxes":[{"rate":"15"}]}},
           {"amount":"1","pending_amount":"1","price":"10","discount":"0","total":"11.50",
            "product":{"id":"p3","name":"Sopa","price":"10","taxes":[{"rate":"15"}]}}
         ]}
        """,
    )

    @Test
    fun `order card reads the table, area and partial totals`() {
        val card = RestaurantMappers.orderCard(order)
        assertEquals("Mesa 4", card.tableName)
        assertEquals("a1", card.areaId)
        assertEquals("Terraza", card.areaName)
        assertEquals("12", card.sequential)
        assertTrue(!card.totals.isFull)
        assertEquals(0, BigDecimal("23.00").compareTo(card.totals.amount))
        assertEquals(0, BigDecimal(2).compareTo(card.totals.pendingItems))
        assertEquals(0, BigDecimal(4).compareTo(card.totals.items))
    }

    @Test
    fun `collecting an order takes the pending units at the order price`() {
        val lines = RestaurantMappers.orderLines(order, now = 0)
        // Each pending detail goes first (web unshift), paid ones are skipped.
        assertEquals(listOf("p3", "p1"), lines.map { it.productId })
        val lomo = lines[1]
        assertEquals(0, BigDecimal(1).compareTo(lomo.amount))
        assertEquals(0, BigDecimal(10).compareTo(lomo.price))
        assertEquals(PriceSource.DOCUMENT, lomo.priceSource)
        assertEquals("Queso", lomo.additionalInfo.single().extras.single().item)
        assertTrue(lomo.additionalInfo.single().extras.single().product.isExtra)
        assertEquals(listOf("Sin sal"), lomo.additionalInfo.single().observations)
        assertTrue(lomo.orderAdditionalInfo != null)
    }

    @Test
    fun `delivery with addresses and invoice person`() {
        val d = RestaurantMappers.delivery(
            json(
                """
                {"id":"d1","name":"Ana","phone":"0991234567","observation":"Timbre",
                 "invoice_person":{"id":"c1","name":"Ana Pérez","identity":"0102030405"},
                 "addresses":[{"id":"ad1","name":"Casa","address":"Av. 1","observation":"","is_main":true}]}
                """,
            ),
        )
        assertEquals("c1", d.invoicePersonId)
        assertEquals("Ana Pérez", d.invoicePerson?.name)
        assertEquals("ad1", d.addresses.single().id)
        assertTrue(d.addresses.single().isMain)
    }

    @Test
    fun `extras are grouped by related category and the general list drops them`() {
        val categories = RestaurantMappers.relatedCategories(
            listOf(json("""{"product_id":"p1","categories":[{"id":"c1","name":"Salsas"},{"id":"c2","name":"Quesos"}]}""")),
        )
        assertEquals(listOf("c1", "c2"), categories.map { it.first })
        val related = Json.parseToJsonElement(
            """[{"id":"x1","name":"BBQ","price":"0.5","categories":[{"id":"c1"}]},{"id":"x2","name":"Cheddar","price":"1","categories":[{"id":"c2"}]}]""",
        ).jsonArray.map { it.jsonObject }
        val general = Json.parseToJsonElement("""[{"id":"x1","name":"BBQ","price":"0.5"},{"id":"x3","name":"Huevo","price":"0.8"}]""")
            .jsonArray.map { it.jsonObject }
        val catalog = RestaurantMappers.extrasCatalog(categories, related, general)
        assertTrue(catalog.isGrouped)
        assertEquals(listOf("Salsas" to listOf("x1"), "Quesos" to listOf("x2")), catalog.groups.map { g -> g.name to g.products.map { it.id } })
        assertEquals(listOf("x3"), catalog.general.map { it.id })
        assertTrue(catalog.general.all { it.isExtra })
    }
}
