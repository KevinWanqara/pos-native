package com.wanqara.posnative.feature.pos.data

import com.wanqara.posnative.core.network.ApiClient
import com.wanqara.posnative.core.network.QueryParams
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.bool
import com.wanqara.posnative.core.network.dataArray
import com.wanqara.posnative.core.network.dataObject
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.network.strOr
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.PageMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.math.BigDecimal

/** Web: identity code row (`/general/identity-codes`): C = cédula, R = RUC, P = pasaporte. */
data class IdentityCode(val id: String, val code: String, val name: String)

data class City(val id: String, val name: String, val raw: JsonObject)
data class Province(val id: String, val name: String, val cities: List<City>)

/** Web: `Surcharge` (composable/useSurcharges.ts), only percentage ones. */
data class Surcharge(val id: String, val name: String, val value: BigDecimal)

/** Web: a row of `/pos/draft-sales/get-by-logged-user` (Ventas Guardadas). */
data class DraftSale(
    val id: String,
    val label: String,
    val customerName: String?,
    val createdAt: String?,
    val total: String?,
    val itemCount: Int,
    val raw: JsonObject,
)

/** Web: kardex row of `/inventory/products/{id}/get-kardex`. */
data class StockRow(val subsidiary: String, val warehouse: String, val stock: BigDecimal)

/**
 * Endpoints of the second POS round: client list / SRI lookup / quick client
 * creation, surcharges, saved sales, quotes and product stock. Kept apart from
 * [PosRepository] so the sale path stays small.
 */
class PosExtrasRepository(private val api: ApiClient) {

    @Volatile private var identityCodesCache: List<IdentityCode>? = null
    @Volatile private var provincesCache: List<Province>? = null

    /** Web: POSPersonSelector.vue -> GET /pos/people (role Cliente, newest first, 10 per page there). */
    suspend fun people(search: String, page: Int, perPage: Int = 20): Pair<List<Customer>, PageMeta> {
        val params = QueryParams()
            .filter("roles", "Cliente")
            .put("include", "discounts,addresses")
            .put("sort", "-created_at")
            .put("per_page", perPage)
            .put("page", page)
        if (search.isNotBlank()) params.filter("search", search.trim())
        val res = api.get("pos/people", params)
        return withContext(Dispatchers.Default) { res.dataArray().map(PosMappers::customer) to PosMappers.meta(res) }
    }

    /**
     * Web: useCadastresMutations -> POST /general/cadastres/identity. The
     * backend answers from its own people first and otherwise from the SRI
     * registry. Null when nothing was found (the web then opens an empty form).
     */
    suspend fun cadastre(identity: String): JsonObject? =
        api.post("general/cadastres/identity", buildJsonObject { put("identity", identity.trim()) }).dataObject()

    suspend fun identityCodes(): List<IdentityCode> {
        identityCodesCache?.let { return it }
        val list = api.get("general/identity-codes", QueryParams().filter("show", true)).dataArray().map {
            IdentityCode(it.strOr("id"), it.strOr("code"), it.str("name") ?: it.strOr("code"))
        }
        identityCodesCache = list
        return list
    }

    suspend fun provinces(): List<Province> {
        provincesCache?.let { return it }
        val list = api.get("general/provinces", QueryParams.of("include" to "cities")).dataArray().map { p ->
            Province(
                id = p.strOr("id"),
                name = p.strOr("name"),
                cities = p.arr("cities")?.mapNotNull { it as? JsonObject }?.map { City(it.strOr("id"), it.strOr("name"), it) }.orEmpty(),
            )
        }
        provincesCache = list
        return list
    }

    /** Web: savePosPersonMutations -> POST /pos/people. */
    suspend fun savePosPerson(body: JsonObject): Customer? = api.post("pos/people", body).dataObject()?.let(PosMappers::customer)

    /** Web: useSurcharges -> GET /pos/surcharges?filter[is_active]=true, percentage ones only. */
    suspend fun surcharges(): List<Surcharge> =
        api.get("pos/surcharges", QueryParams().filter("is_active", true)).dataArray()
            .filter { it.strOr("type").trim().equals("percentage", ignoreCase = true) }
            .mapNotNull { s ->
                val value = s.str("value")?.toBigDecimalOrNull() ?: return@mapNotNull null
                if (value.signum() <= 0 || value > BigDecimal(100)) null else Surcharge(s.strOr("id"), s.strOr("name"), value)
            }

    /** Web: saveDraftSaleMutation -> POST /pos/draft-sales. */
    suspend fun saveDraftSale(body: JsonObject): JsonObject = api.post("pos/draft-sales", body)

    /** Web: useDraftSales -> GET /pos/draft-sales/get-by-logged-user. */
    suspend fun draftSales(subsidiaryId: String): List<DraftSale> {
        val res = api.get(
            "pos/draft-sales/get-by-logged-user",
            QueryParams().filter("subsidiary_id", subsidiaryId).put("include", "customer").put("per_page", 50).put("page", 1),
        )
        return res.dataArray().map { o ->
            DraftSale(
                id = o.strOr("id"),
                label = o.str("label_identity") ?: "",
                customerName = o.obj("customer")?.str("name"),
                createdAt = o.str("created_at") ?: o.str("date"),
                total = o.str("total") ?: o.obj("summary")?.str("total"),
                itemCount = o.arr("details")?.size ?: 0,
                raw = o,
            )
        }.sortedByDescending { it.createdAt ?: "" }
    }

    /** Web: deleteDraftSaleMutation -> DELETE /pos/draft-sales/{id}/delete-owned. */
    suspend fun deleteDraftSale(id: String) { api.delete("pos/draft-sales/$id/delete-owned") }

    /** Web: saveQuoteMutation -> POST /billing/quotes. Returns the quote (`data`). */
    suspend fun saveQuote(body: JsonObject): JsonObject? = api.post("billing/quotes", body).dataObject()

    /** Web: customPdfTemplateMutation -> GET /billing/quotes/{id}/custom-pdf-base64 (mode=simple for "PDF Resumido"). */
    suspend fun quotePdf(id: String, simple: Boolean, cacheDir: File): File {
        val res = api.get("billing/quotes/$id/custom-pdf-base64", if (simple) QueryParams.of("mode" to "simple") else null)
        val base64 = res.str("data") ?: throw IllegalStateException("La respuesta no trae el PDF")
        return writePdf(base64, File(cacheDir, "quote_$id.pdf"), cacheDir)
    }

    /** Web: useProductStock -> GET /inventory/products/{id}/get-kardex. */
    suspend fun productStock(productId: String): List<StockRow> =
        api.get("inventory/products/$productId/get-kardex").dataArray().map { k ->
            val wh = k.obj("warehouse")
            val sub = wh?.obj("subsidiary")
            StockRow(
                subsidiary = listOfNotNull(sub?.str("code"), sub?.str("commercial_name")).joinToString(" - "),
                warehouse = wh?.str("name") ?: "",
                stock = k.str("stock_warehouse_value")?.toBigDecimalOrNull() ?: BigDecimal.ZERO,
            )
        }

    companion object {
        /** Images of a product for the info dialog (web: full_path, else thumbnail). */
        fun productImages(raw: JsonObject): List<String> =
            raw.arr("images")?.mapNotNull { it as? JsonObject }
                ?.mapNotNull { (it.str("full_path") ?: it.str("thumbnail_full_path"))?.takeIf(String::isNotBlank) }
                .orEmpty()

        fun isActive(o: JsonObject, key: String) = o.bool(key)

        suspend fun writePdf(base64: String, file: File, cacheDir: File): File = withContext(Dispatchers.IO) {
            val bytes = android.util.Base64.decode(base64.substringAfter("base64,"), android.util.Base64.DEFAULT)
            cacheDir.listFiles { f -> f.name.endsWith(".pdf") && (f.name.startsWith("sale_") || f.name.startsWith("quote_")) }
                ?.forEach { it.delete() }
            file.writeBytes(bytes)
            file
        }
    }
}
