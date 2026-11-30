package com.wanqara.posnative.feature.pos.data

import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.bool
import com.wanqara.posnative.core.network.decimal
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.network.strOr
import com.wanqara.posnative.feature.pos.domain.AdditionalInfo
import com.wanqara.posnative.feature.pos.domain.CartLine
import com.wanqara.posnative.feature.pos.domain.ExtraEntry
import com.wanqara.posnative.feature.pos.domain.RestaurantPos
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import com.wanqara.posnative.feature.pos.domain.model.Product
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal

/** A pending order of `GET /pos/orders` as the "Ordenes de Restaurantes" card shows it. */
data class RestaurantOrderCard(
    val id: String,
    val sequential: String?,
    val status: String?,
    val tableName: String,
    val areaId: String?,
    val areaName: String?,
    val table: JsonObject?,
    val totals: RestaurantPos.OrderCardTotals,
    val raw: JsonObject,
)

/** Web: `DeliveryAddress` (models/Delivery.ts). */
data class DeliveryAddress(
    val id: String?,
    val name: String,
    val address: String,
    val observation: String,
    val isMain: Boolean,
)

/** Web: `Delivery` — a delivery customer (by phone) with addresses and the invoice person. */
data class Delivery(
    val id: String,
    val name: String,
    val phone: String,
    val observation: String,
    val invoicePersonId: String?,
    val invoicePerson: Customer?,
    val addresses: List<DeliveryAddress>,
)

/** Web: `ExtrasDisplayGroup` — a category of extras related to a product. */
data class ExtrasGroup(val id: String, val name: String, val description: String?, val products: List<Product>)

/**
 * Web: useProductExtrasGroups. [groups] are the related categories (empty when
 * the product has none, then [general] is the only list); [general] excludes
 * what the groups already show.
 */
data class ExtrasCatalog(val groups: List<ExtrasGroup>, val general: List<Product>) {
    val isGrouped: Boolean get() = groups.isNotEmpty()
}

/** JSON -> restaurant domain. Pure functions, unit-testable. */
object RestaurantMappers {

    /** An extras list row: always flagged as extra so the cart keeps it as an extra line. */
    fun extraProduct(o: JsonObject): Product = PosMappers.product(o).let { if (it.isExtra) it else it.copy(isExtra = true) }

    /** Web: `detail.additional_information` -> items with `{ id, item, product }` extras and `{ item }` observations. */
    fun additionalInfo(element: JsonElement?): List<AdditionalInfo> {
        val list = element as? JsonArray ?: return emptyList()
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val extras = o.arr("extras")?.mapNotNull { x ->
                val xo = x as? JsonObject ?: return@mapNotNull null
                val productJson = xo.obj("product") ?: return@mapNotNull null
                val product = extraProduct(productJson)
                ExtraEntry(xo.str("id") ?: product.id, xo.str("item") ?: product.name, product)
            }.orEmpty()
            val observations = o.arr("observations")?.mapNotNull { (it as? JsonObject)?.str("item") }.orEmpty()
            AdditionalInfo(extras, observations).takeUnless { it.isEmpty }
        }
    }

    fun orderCard(o: JsonObject): RestaurantOrderCard {
        val table = o.obj("table")
        val details = o.arr("details")?.mapNotNull { it as? JsonObject }.orEmpty().map { d ->
            val product = d.obj("product")
            val rate = product?.arr("taxes")?.firstOrNull()?.let { (it as? JsonObject)?.decimal("rate") } ?: BigDecimal.ZERO
            RestaurantPos.OrderDetailAmounts(
                amount = d.decimal("amount"),
                pending = d.decimal("pending_amount"),
                total = d.decimal("total"),
                price = d.decimal("price"),
                taxRate = rate,
            )
        }
        return RestaurantOrderCard(
            id = o.strOr("id"),
            sequential = o.str("sequential"),
            status = o.str("status"),
            tableName = table?.str("name") ?: "Mesa",
            areaId = table?.str("area_id") ?: table?.obj("area")?.str("id"),
            areaName = table?.obj("area")?.str("name"),
            table = table,
            totals = RestaurantPos.orderCardTotals(o.decimal("total"), details),
            raw = o,
        )
    }

    /**
     * Web: `addOrderToDetail(order)`. The details still pending become the sale
     * lines (amount = pending_amount) at the price they were ordered with
     * (source "document"), carrying their extras and observations. Each one is
     * put first, like the web's `unshift`.
     */
    fun orderLines(order: JsonObject, now: Long = System.currentTimeMillis()): List<CartLine> {
        val out = ArrayList<CartLine>()
        order.arr("details")?.mapNotNull { it as? JsonObject }.orEmpty().forEachIndexed { i, d ->
            val pending = d.decimal("pending_amount")
            if (pending.signum() <= 0) return@forEachIndexed
            val productJson = d.obj("product") ?: return@forEachIndexed
            val product = PosMappers.product(productJson)
            val price = d.str("price")?.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 } ?: product.price
            val rawInfo = d["additional_information"]?.takeIf { it !is JsonNull }
            out.add(
                0,
                CartLine(
                    product = product,
                    amount = pending,
                    amountText = pending.plain(),
                    price = price,
                    discount = d.decimal("discount"),
                    lastUpdated = now + i,
                    customPrice = price,
                    priceSource = PriceSource.DOCUMENT,
                    additionalInfo = additionalInfo(rawInfo),
                    orderAdditionalInfo = rawInfo,
                ),
            )
        }
        return out
    }

    fun deliveryAddress(o: JsonObject) = DeliveryAddress(
        id = o.str("id"),
        name = o.strOr("name"),
        address = o.strOr("address"),
        observation = o.strOr("observation"),
        isMain = o.bool("is_main"),
    )

    fun delivery(o: JsonObject): Delivery {
        val person = o.obj("invoice_person") ?: o.obj("invoicePerson")
        return Delivery(
            id = o.strOr("id"),
            name = o.strOr("name"),
            phone = o.strOr("phone"),
            observation = o.strOr("observation"),
            invoicePersonId = o.str("invoice_person_id") ?: person?.str("id"),
            invoicePerson = person?.let(PosMappers::customer),
            addresses = o.arr("addresses")?.mapNotNull { (it as? JsonObject)?.let(::deliveryAddress) }.orEmpty(),
        )
    }

    /** Web: `/inventory/related-extras` grouped by product: `categories` or `category` per group. */
    fun relatedCategories(groups: List<JsonObject>): List<Pair<String, JsonObject>> {
        val byId = LinkedHashMap<String, JsonObject>()
        groups.forEach { g ->
            val value = g["categories"]?.takeIf { it !is JsonNull } ?: g["category"]
            val list = when (value) {
                is JsonArray -> value.mapNotNull { it as? JsonObject }
                is JsonObject -> listOf(value)
                else -> emptyList()
            }
            list.forEach { c -> c.str("id")?.let { id -> byId[id] = c } }
        }
        return byId.entries.map { it.key to it.value }
    }

    /**
     * Web: `extrasGroups` + `generalExtras`. Each related category lists the
     * extras that belong to it (by `product.categories`); the general list drops
     * the ones already shown in a group.
     */
    fun extrasCatalog(categories: List<Pair<String, JsonObject>>, related: List<JsonObject>, general: List<JsonObject>): ExtrasCatalog {
        val relatedProducts = related.map { it to extraProduct(it) }
        val groups = categories.map { (id, c) ->
            ExtrasGroup(
                id = id,
                name = c.strOr("name"),
                description = c.str("description"),
                products = relatedProducts.filter { (json, _) ->
                    json.arr("categories")?.any { (it as? JsonObject)?.str("id") == id } == true
                }.map { it.second },
            )
        }.filter { it.products.isNotEmpty() }
        val shown = groups.flatMapTo(HashSet()) { g -> g.products.map { it.id } }
        return ExtrasCatalog(groups, general.map(::extraProduct).filter { it.id !in shown })
    }
}
