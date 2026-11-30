package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Product
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.math.BigDecimal
import java.math.RoundingMode

/** One unit of an extra on one unit of a product. Web: `Extra` { id, item, product }. */
data class ExtraEntry(val id: String, val item: String, val product: Product)

/**
 * Web: one `additional_information` item: the extras and observations of one
 * unit of the line (a line of 3 can carry up to 3 items).
 */
data class AdditionalInfo(
    val extras: List<ExtraEntry> = emptyList(),
    val observations: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = extras.isEmpty() && observations.isEmpty()
}

/** Web: `DeliveryRecord` (models/createSale.ts). */
data class DeliveryRecord(
    val addressId: String,
    val deliveryId: String,
    val invoicePersonId: String,
    val observation: String?,
)

/**
 * Web: `SaleData.order`. A collected table order has [id] / [status] /
 * [table]; "Delivery" sets [type] = "Delivery" and a [deliveryRecord];
 * "Retiro" sets [type] = "Retiro" only.
 */
data class RestaurantOrder(
    val id: String? = null,
    val status: String? = null,
    val table: JsonObject? = null,
    val type: String? = null,
    val deliveryRecord: DeliveryRecord? = null,
) {
    val tableName: String? get() = (table?.get("name") as? JsonPrimitive)?.contentOrNull
    val areaName: String? get() = ((table?.get("area") as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
}

/**
 * Pure rules of the restaurant POS (web: components/restaurant_pos/ and the
 * restaurant actions of stores/posStore.ts).
 */
object RestaurantPos {
    const val MODE_QUICK = "Venta rápida"
    const val MODE_TABLE = "Pedido en mesa"
    const val MODE_DELIVERY = "Entrega a domicilio"
    const val MODE_PICKUP = "Retiro en local"

    /** Web: deliverySelector.vue DELIVERY_MODES types. */
    const val TYPE_DELIVERY = "Delivery"
    const val TYPE_PICKUP = "Retiro"

    /** Web: selectedProductOptions.vue `predefinedObservations`. */
    val PREDEFINED_OBSERVATIONS = listOf("Pedido para llevar", "Dividir plato")

    /** Web: useRestaurantOrders `requiredStatusLabels`. */
    val PENDING_STATUS_LABELS = listOf("Pendiente", "Esperando Pago")

    const val PHONE_LENGTH = 10

    @Volatile private var orderTypes: Map<String, String> = emptyMap()
    @Volatile private var orderStatuses: Map<String, String> = emptyMap()

    private fun labelMap(enums: JsonObject?, key: String): Map<String, String> {
        val list = enums?.get(key) as? JsonArray ?: return emptyMap()
        val map = HashMap<String, String>()
        list.forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val label = (o["label"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val value = (o["value"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            map[label] = value
        }
        return map
    }

    /** Web: enumsStore `order_type` and `order_status` from GET /general/enums. */
    fun loadEnums(enums: JsonObject?) {
        labelMap(enums, "order_type").takeIf { it.isNotEmpty() }?.let { orderTypes = it }
        labelMap(enums, "order_status").takeIf { it.isNotEmpty() }?.let { orderStatuses = it }
    }

    /** Web: `enums.order_type.find(type => type.label === RestaurantOrderType)?.value ?? ""`. */
    fun orderTypeValue(modeLabel: String): String = orderTypes[modeLabel] ?: ""

    /** Web: the `filter[status]` of GET /pos/orders ("Pendiente,Esperando Pago" values). */
    fun pendingStatusFilter(): String = PENDING_STATUS_LABELS.mapNotNull { orderStatuses[it] }.joinToString(",")

    /**
     * Web: `posStore.updateSaleMode()` / modeCard.vue `saleMode`. A quick sale
     * keeps its lines in `order_details` too, so "has quick sale lines" is
     * [hasLines] while the lines do not come from a collected order.
     */
    fun mode(order: RestaurantOrder?, hasLines: Boolean, fromOrder: Boolean): String {
        val deliveryId = order?.deliveryRecord?.deliveryId.orEmpty()
        return when {
            order != null && order.id == null && deliveryId.isEmpty() -> MODE_PICKUP
            order != null && !order.type.isNullOrEmpty() && deliveryId.isNotEmpty() -> MODE_DELIVERY
            !fromOrder && hasLines -> MODE_QUICK
            order?.id != null && hasLines -> MODE_TABLE
            else -> MODE_QUICK
        }
    }

    /**
     * Web: `syncExtraDetails()`. The extras chosen per unit become one line per
     * extra product (amount = how many units carry it, catalog price, no
     * discount) after the other lines. Lines that did not change keep their
     * instance, so the cart only recalculates what moved.
     */
    fun syncExtras(lines: List<CartLine>, now: Long = System.currentTimeMillis()): List<CartLine> {
        val base = ArrayList<CartLine>(lines.size)
        val existing = HashMap<String, CartLine>()
        val counts = LinkedHashMap<String, Int>()
        val products = HashMap<String, Product>()
        var hadExtras = false
        for (line in lines) {
            if (line.product.isExtra) {
                hadExtras = true
                existing[line.productId] = line
                continue
            }
            base.add(line)
            for (info in line.additionalInfo) for (extra in info.extras) {
                counts[extra.product.id] = (counts[extra.product.id] ?: 0) + 1
                products.putIfAbsent(extra.product.id, extra.product)
            }
        }
        if (!hadExtras && counts.isEmpty()) return lines
        val extraLines = counts.map { (id, count) ->
            val amount = BigDecimal(count)
            val current = existing[id]
            if (current != null && current.amount.compareTo(amount) == 0) {
                current
            } else {
                val product = products.getValue(id)
                CartLine(
                    product = product,
                    amount = amount,
                    amountText = count.toString(),
                    price = product.price,
                    discount = BigDecimal.ZERO,
                    lastUpdated = now,
                )
            }
        }
        val updated = base + extraLines
        if (updated.size == lines.size && updated.indices.all { updated[it] === lines[it] }) return lines
        return updated
    }

    /**
     * Web: `setAdditionalInformation(productId, info)`: the items of one line
     * (empty items dropped; nothing left removes it). The caller syncs extras.
     */
    fun setAdditionalInfo(lines: List<CartLine>, productId: String, infos: List<AdditionalInfo>, now: Long = System.currentTimeMillis()): List<CartLine> {
        val index = lines.indexOfFirst { it.productId == productId }
        if (index < 0) return lines
        val kept = if (infos.all { it.isEmpty }) emptyList() else infos
        val copy = ArrayList(lines)
        copy[index] = lines[index].copy(additionalInfo = kept, lastUpdated = now)
        return copy
    }

    /**
     * Web: saveChanges() in selectedProductOptions.vue — an item with N copies
     * is saved as N identical items (one per unit).
     */
    fun expandCopies(items: List<Pair<AdditionalInfo, Int>>): List<AdditionalInfo> =
        items.flatMap { (info, copies) -> List(copies.coerceAtLeast(1)) { info } }

    /** Web: `availableSlots` = amount - copies used. */
    fun availableSlots(amount: BigDecimal, copies: List<Int>): Int =
        amount.setScale(0, RoundingMode.DOWN).toInt() - copies.sum()

    /** Web: `getTaxedExtraPrice` — the extra's price with its first tax. */
    fun taxedPrice(product: Product): BigDecimal {
        val rate = product.taxRates.firstOrNull() ?: BigDecimal.ZERO
        return product.price.multiply(BigDecimal.ONE + rate.divide(BigDecimal(100)))
    }

    /** Web: `getGroupedExtras(index)` — one row per extra product with its quantity. */
    data class GroupedExtra(val id: String, val name: String, val quantity: Int, val total: BigDecimal)

    fun groupExtras(extras: List<ExtraEntry>): List<GroupedExtra> {
        val grouped = LinkedHashMap<String, Pair<ExtraEntry, Int>>()
        extras.forEach { e -> grouped[e.id] = (grouped[e.id]?.let { it.first to it.second + 1 } ?: (e to 1)) }
        return grouped.values.map { (e, qty) ->
            GroupedExtra(e.id, e.item, qty, taxedPrice(e.product).multiply(BigDecimal(qty)).setScale(2, RoundingMode.HALF_UP))
        }
    }

    /** Web: `getEntryExtrasTotal(index)` (null when there are no paid extras). */
    fun extrasTotal(extras: List<ExtraEntry>): BigDecimal? {
        val total = extras.fold(BigDecimal.ZERO) { acc, e -> acc + taxedPrice(e.product) }
        return if (total.signum() > 0) total.setScale(2, RoundingMode.HALF_UP) else null
    }

    /** Web: `isSearchablePhone` (deliverySelector.vue). */
    fun isSearchablePhone(phone: String): Boolean = phone.length == PHONE_LENGTH && phone.all(Char::isDigit)

    /** Web: `validatePhone` messages. Null when valid. */
    fun phoneError(phone: String): String? = when {
        phone.isEmpty() -> "El teléfono es requerido"
        !isSearchablePhone(phone) -> "El teléfono debe tener $PHONE_LENGTH dígitos"
        else -> null
    }

    /** Web: `additional_information` as the sale payload sends it. */
    fun additionalInfoJson(infos: List<AdditionalInfo>): JsonElement = buildJsonArray {
        infos.forEach { info ->
            addJsonObject {
                putJsonArray("extras") {
                    info.extras.forEach { e ->
                        addJsonObject {
                            put("id", e.id)
                            put("item", e.item)
                            put("product", e.product.raw)
                        }
                    }
                }
                putJsonArray("observations") { info.observations.forEach { o -> addJsonObject { put("item", o) } } }
            }
        }
    }

    /** Web: `SaleData.order` with `type` = the enum value of the sale mode (buildRestaurantMutationPayload). */
    fun orderJson(order: RestaurantOrder?, modeLabel: String): JsonObject = buildJsonObject {
        order?.id?.let { put("id", it) }
        order?.status?.let { put("status", it) }
        order?.table?.let { put("table", it) }
        order?.deliveryRecord?.let { r ->
            put("delivery_record", buildJsonObject {
                put("address_id", r.addressId)
                put("delivery_id", r.deliveryId)
                put("invoice_person_id", r.invoicePersonId)
                put("observation", r.observation)
            })
        }
        put("type", orderTypeValue(modeLabel))
    }

    /** Totals of one collected order card (orderSelector.vue). */
    data class OrderCardTotals(val isFull: Boolean, val amount: BigDecimal, val pendingItems: BigDecimal, val items: BigDecimal, val paidPercent: Int)

    data class OrderDetailAmounts(val amount: BigDecimal, val pending: BigDecimal, val total: BigDecimal, val price: BigDecimal, val taxRate: BigDecimal)

    /**
     * Web: the card shows "Por pagar"/TOTAL and the order total while every
     * unit is pending, otherwise "Pago parcial"/PARCIAL and the pending part
     * (pending × price × (1 + tax)).
     */
    fun orderCardTotals(orderTotal: BigDecimal, details: List<OrderDetailAmounts>): OrderCardTotals {
        val pendingValue = details.fold(BigDecimal.ZERO) { acc, d -> acc + d.pending * d.total }
        val fullValue = details.fold(BigDecimal.ZERO) { acc, d -> acc + d.amount * d.total }
        val isFull = pendingValue >= fullValue
        val amount = if (isFull) orderTotal else details.fold(BigDecimal.ZERO) { acc, d ->
            acc + d.pending * d.price * (BigDecimal.ONE + d.taxRate.divide(BigDecimal(100)))
        }
        val pendingItems = details.fold(BigDecimal.ZERO) { acc, d -> acc + d.pending }
        val items = details.fold(BigDecimal.ZERO) { acc, d -> acc + d.amount }
        val percent = if (items.signum() > 0) {
            (BigDecimal(100) - pendingItems.divide(items, 6, RoundingMode.HALF_UP) * BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP).toInt().coerceIn(0, 100)
        } else 0
        return OrderCardTotals(isFull, amount.setScale(2, RoundingMode.HALF_UP), pendingItems, items, percent)
    }
}
