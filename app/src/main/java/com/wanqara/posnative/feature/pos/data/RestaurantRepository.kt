package com.wanqara.posnative.feature.pos.data

import com.wanqara.posnative.core.network.ApiClient
import com.wanqara.posnative.core.network.QueryParams
import com.wanqara.posnative.core.network.dataArray
import com.wanqara.posnative.core.network.dataObject
import com.wanqara.posnative.feature.pos.domain.RestaurantPos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Endpoints of the restaurant POS (web: components/restaurant_pos/,
 * composable/useRestaurantOrders.ts, useDeliveries.ts, useDeliveryMutations.ts,
 * restaurants/useProductExtrasGroups.ts and the restaurant save mutation).
 */
class RestaurantRepository(private val api: ApiClient) {

    /**
     * Web: useRestaurantOrders -> GET /pos/orders with the "Pendiente" and
     * "Esperando Pago" statuses of the subsidiary's areas, newest first.
     */
    suspend fun pendingOrders(subsidiaryId: String): List<RestaurantOrderCard> {
        val params = QueryParams()
            .put("include", "table,details,table.area,tickets.details,tickets.details.printers")
            .put("filter[status]", RestaurantPos.pendingStatusFilter())
            .put("filter[table.area.subsidiary_id]", subsidiaryId)
            .put("sort", "-date")
        val res = api.get("pos/orders", params)
        return withContext(Dispatchers.Default) { res.dataArray().map(RestaurantMappers::orderCard) }
    }

    /** Web: useDeliveries -> GET /restaurant/deliveries?filter[phone]=..&include=addresses,invoicePerson. */
    suspend fun deliveries(phone: String): List<Delivery> =
        api.get("restaurant/deliveries", QueryParams().filter("phone", phone).put("include", "addresses,invoicePerson"))
            .dataArray().map(RestaurantMappers::delivery)

    /** Web: `NewDelivery` body of useDeliveryMutations. */
    fun deliveryBody(
        name: String,
        phone: String,
        observation: String,
        invoicePersonId: String?,
        addresses: List<DeliveryAddress>,
    ): JsonObject = buildJsonObject {
        put("name", name.trim())
        put("phone", phone.trim())
        put("observation", observation)
        putJsonArray("addresses") {
            addresses.forEach { a ->
                addJsonObject {
                    put("name", a.name.trim())
                    put("address", a.address.trim())
                    put("observation", a.observation)
                    put("is_main", a.isMain)
                }
            }
        }
        put("invoice_person_id", invoicePersonId)
    }

    /** Web: saveDeliveryMutation -> POST /restaurant/deliveries. */
    suspend fun createDelivery(body: JsonObject): JsonObject? = api.post("restaurant/deliveries", body).dataObject()

    /** Web: updateDeliveryMutation -> PATCH /restaurant/deliveries/{id}. */
    suspend fun updateDelivery(id: String, body: JsonObject): JsonObject? = api.patch("restaurant/deliveries/$id", body).dataObject()

    private val relatedCache = HashMap<String, Pair<Long, List<Pair<String, JsonObject>>>>()

    /** Web: fetchRelatedExtraCategories -> GET /inventory/related-extras (5 min stale time). */
    private suspend fun relatedCategories(productId: String): List<Pair<String, JsonObject>> {
        val now = System.currentTimeMillis()
        synchronized(relatedCache) { relatedCache[productId]?.takeIf { now - it.first < 300_000 }?.let { return it.second } }
        val params = QueryParams()
            .put("include", "category")
            .put("group_by", "product")
            .filter("product_id", productId)
        val list = RestaurantMappers.relatedCategories(api.get("inventory/related-extras", params).dataArray())
        synchronized(relatedCache) { relatedCache[productId] = now to list }
        return list
    }

    private fun extrasQuery(warehouseId: String, categoryIds: List<String>?): QueryParams {
        val params = QueryParams()
            .filter("mode", "02")
            .filter("id_warehouse", warehouseId)
            .filter("is_extra", true)
            .array("appends", listOf("stock_warehouse"))
            .put("page", 1)
            .put("sort", "name")
        if (categoryIds != null) {
            params.array("filter[categories]", categoryIds)
                .array("include", listOf("images", "categories"))
                .put("per_page", -1)
        } else {
            params.array("include", listOf("images")).put("per_page", 50)
        }
        return params
    }

    /**
     * Web: useProductExtrasGroups(productId, warehouseId, includeGeneralExtras).
     * With related categories: their extras grouped by category, plus the
     * general list when [includeGeneral]. Without them (or on error): the
     * general list only.
     */
    suspend fun extras(productId: String, warehouseId: String, includeGeneral: Boolean): ExtrasCatalog = coroutineScope {
        val categories = runCatching { relatedCategories(productId) }.getOrDefault(emptyList())
        if (categories.isEmpty()) {
            val general = api.get("inventory/products-list", extrasQuery(warehouseId, null)).dataArray()
            return@coroutineScope withContext(Dispatchers.Default) { RestaurantMappers.extrasCatalog(emptyList(), emptyList(), general) }
        }
        val related = async { api.get("inventory/products-list", extrasQuery(warehouseId, categories.map { it.first })).dataArray() }
        val general = if (includeGeneral) async { api.get("inventory/products-list", extrasQuery(warehouseId, null)).dataArray() } else null
        val relatedRows = related.await()
        val generalRows = general?.await().orEmpty()
        withContext(Dispatchers.Default) { RestaurantMappers.extrasCatalog(categories, relatedRows, generalRows) }
    }

    /** Web: restaurant `saveMutation` -> apiV2.post("/pos/sales/restaurant", payload). */
    suspend fun saveSale(payload: JsonObject): JsonObject =
        api.post("pos/sales/restaurant", payload, version = "v2").dataObject() ?: JsonObject(emptyMap())
}
