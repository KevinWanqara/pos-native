package com.wanqara.posnative.feature.pos.data

import com.wanqara.posnative.core.network.ApiClient
import com.wanqara.posnative.core.network.QueryParams
import com.wanqara.posnative.core.network.dataArray
import com.wanqara.posnative.core.network.dataObject
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.feature.pos.domain.model.CashRegister
import com.wanqara.posnative.feature.pos.domain.model.Category
import com.wanqara.posnative.feature.pos.domain.model.Checkout
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import com.wanqara.posnative.feature.pos.domain.model.ProductPage
import com.wanqara.posnative.feature.pos.domain.model.ProductTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * All POS endpoints in one place. Each function names the web composable it
 * replaces. Reference data (categories, payment methods, checkouts) is cached
 * in memory for the session, like the TanStack Query cache on the web.
 */
class PosRepository(private val api: ApiClient) {

    @Volatile private var categoriesCache: List<Category>? = null
    @Volatile private var paymentMethodsCache: List<PaymentMethod>? = null
    @Volatile private var finalConsumerCache: Customer? = null

    /**
     * Web: `usePosProductsFirstPageCache`. Page 1 of the catalog per
     * (warehouse, category) with no search, so switching categories back and
     * forth or coming back from payment shows products instantly. Refreshed in
     * the background by the caller.
     */
    private val firstPageCache = object : LinkedHashMap<String, ProductPage>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ProductPage>?) = size > 8
    }

    fun cachedFirstPage(warehouseId: String, categoryId: String?, restaurant: Boolean = false): ProductPage? =
        synchronized(firstPageCache) { firstPageCache["$warehouseId|$categoryId|$restaurant"] }

    fun clearCaches() {
        synchronized(firstPageCache) { firstPageCache.clear() }
        categoriesCache = null
        paymentMethodsCache = null
        finalConsumerCache = null
    }

    /**
     * Web: `useProductList` -> GET /inventory/products-list with the query built
     * in productsPanel/gridView.vue (`ProductlistQuery`):
     * filter[mode]=02 (Transacción), filter[id_warehouse], filter[show_on_sale]=true,
     * filter[search], filter[categories][], include[]=images, per_page=100.
     * The restaurant grid (restaurant_pos/productsPanel/gridView.vue) also sends
     * filter[is_extra]=false and exclude[product_types][] = Talla_Color, Serie.
     */
    suspend fun products(
        warehouseId: String,
        page: Int,
        search: String?,
        categoryId: String?,
        perPage: Int = PAGE_SIZE,
        barcodeMode: Boolean = false,
        weight: Int = 0,
        integerWeight: Int = 0,
        restaurant: Boolean = false,
    ): ProductPage {
        val params = QueryParams()
            .filter("mode", "02")
            .filter("id_warehouse", warehouseId)
            .filter("show_on_sale", true)
            .array("include", listOf("images"))
            .put("page", page)
            .put("per_page", perPage)
        if (!search.isNullOrBlank()) params.filter("search", search.trim())
        if (categoryId != null) params.array("filter[categories]", listOf(categoryId))
        if (restaurant) {
            params.filter("is_extra", false)
                .array("exclude[product_types]", listOfNotNull(ProductTypes.idOf(ProductTypes.SIZE_COLOR), ProductTypes.idOf(ProductTypes.SERIE)))
        }
        if (barcodeMode) {
            // productSearchHelpers.applyProductSearchMode (Código)
            params.put("mode", "barcode")
                .put("settings[integer_weight]", integerWeight)
                .put("settings[weight]", weight)
        }
        val response = api.get("inventory/products-list", params)
        // Mapping 100 products allocates a lot: keep it off the main thread.
        val result = withContext(Dispatchers.Default) {
            ProductPage(response.dataArray().map(PosMappers::product), PosMappers.meta(response))
        }
        if (page == 1 && search.isNullOrBlank() && !barcodeMode) {
            synchronized(firstPageCache) { firstPageCache["$warehouseId|$categoryId|$restaurant"] = result }
        }
        return result
    }

    @Volatile private var enumsCache: JsonObject? = null

    /**
     * Web: `useEnums()` -> GET /general/enums (also part of the login answer).
     * The POS reads the product type and business type ids from it.
     */
    suspend fun enums(): JsonObject? {
        enumsCache?.let { return it }
        val data = api.get("general/enums").obj("data")
        enumsCache = data
        return data
    }

    /** Web: `useCategories()` -> GET /pos/categories?sort=-order. */
    suspend fun categories(): List<Category> {
        categoriesCache?.let { return it }
        val list = api.get("pos/categories", QueryParams.of("sort" to "-order")).dataArray().map(PosMappers::category)
        categoriesCache = list
        return list
    }

    /** Web: `usePaymentMethods()` -> GET /pos/payment-methods?filter[active]=true&sort=order. */
    suspend fun paymentMethods(forceRefresh: Boolean = false): List<PaymentMethod> {
        if (!forceRefresh) paymentMethodsCache?.let { return it }
        val list = api.get("pos/payment-methods", QueryParams().filter("active", true).put("sort", "order"))
            .dataArray().map(PosMappers::paymentMethod)
        paymentMethodsCache = list
        return list
    }

    /** Web: `useClients(query)` -> GET /pos/people?filter[roles]=Cliente&filter[search]=..&include=addresses. */
    suspend fun searchCustomers(search: String): List<Customer> =
        api.get(
            "pos/people",
            QueryParams().filter("roles", "Cliente").filter("search", search.trim()).put("include", "addresses"),
        ).dataArray().map(PosMappers::customer)

    /** Web: Home.vue loads the "9999999999999" client as the default customer. */
    suspend fun finalConsumer(): Customer? {
        finalConsumerCache?.let { return it }
        val found = searchCustomers(Customer.FINAL_CONSUMER_IDENTITY)
            .firstOrNull { it.isFinalConsumer }
        finalConsumerCache = found
        return found
    }

    /** Web: `useCashRegister(subsidiaryId)` -> GET /pos/users/subsidiaries/{id}/get-cash-register. */
    suspend fun cashRegister(subsidiaryId: String): CashRegister? =
        PosMappers.cashRegister(api.get("pos/users/subsidiaries/$subsidiaryId/get-cash-register"))

    /** Web: `useCheckouts(subsidiaryId)` -> GET /pos/subsidiaries/{id}/get-allowed-checkouts?filter[active]=true. */
    suspend fun allowedCheckouts(subsidiaryId: String): List<Checkout> =
        api.get("pos/subsidiaries/$subsidiaryId/get-allowed-checkouts", QueryParams().filter("active", "true"))
            .dataArray().map(PosMappers::checkout)

    /** Web: `openCashRegisterMutation` -> POST /pos/cash-registers { opening, checkout: { id }, warehouse_id }. */
    suspend fun openCashRegister(opening: String, checkoutId: String, warehouseId: String?): CashRegister? {
        val body = buildJsonObject {
            put("opening", opening.toBigDecimalOrNull()?.toDouble() ?: 0.0)
            putJsonObject("checkout") { put("id", checkoutId) }
            if (warehouseId != null) put("warehouse_id", warehouseId)
        }
        return PosMappers.cashRegister(api.post("pos/cash-registers", body))
    }

    /** Web: `useSalesMutations().saveSaleMutation` -> apiV2.post("/pos/sales", serializeSaleForMutation(sale)). */
    suspend fun saveSale(payload: JsonObject): JsonObject =
        api.post("pos/sales", payload, version = "v2").dataObject() ?: JsonObject(emptyMap())

    /**
     * Web: `downloadPdf` (admin/.../sales/useSaleMutations.ts) ->
     * GET /billing/sales/{id}/custom-pdf-base64. Decoded to a cache file so
     * PdfRenderer can page through it without holding the whole PDF in memory.
     */
    suspend fun salePdf(saleId: String, cacheDir: java.io.File): java.io.File {
        val response = api.get("billing/sales/$saleId/custom-pdf-base64")
        val base64 = response.str("data") ?: response.obj("data")?.str("base64")
            ?: throw IllegalStateException("La respuesta no trae el PDF")
        return withContext(Dispatchers.IO) {
            val clean = base64.substringAfter("base64,")
            val bytes = android.util.Base64.decode(clean, android.util.Base64.DEFAULT)
            java.io.File(cacheDir, "sale_$saleId.pdf").also { file ->
                cacheDir.listFiles { f -> f.name.startsWith("sale_") && f.name.endsWith(".pdf") }?.forEach { it.delete() }
                file.writeBytes(bytes)
            }
        }
    }

    companion object {
        /**
         * Web: REQUEST_PAGE_SIZE = 100 in productsPanel/gridView.vue. Native asks
         * for 40: a screen shows ~15-25 cards, so 100 products (with images,
         * discounts and taxes) only cost download, JSON and memory on 4 GB
         * devices. The next page loads 12 cards before the end of the grid.
         */
        const val PAGE_SIZE = 40
    }
}
