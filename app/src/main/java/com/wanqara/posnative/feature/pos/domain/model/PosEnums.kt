package com.wanqara.posnative.feature.pos.domain.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Web: `useProductTypes` (composables/useProductTypes.ts) over
 * `enumsStore.enums.product_type_id` ({ label: "Combo", value: uuid }).
 *
 * Product type uuids change per environment, so the ids come from
 * GET /general/enums; the hardcoded ids are only the web's last-resort
 * fallback (`FALLBACK_PRODUCT_TYPE_IDS`).
 */
object ProductTypes {
    const val STANDARD = "Estándar"
    const val COMBO = "Combo"
    const val SUBPRODUCT = "Subproducto"
    const val MANUFACTURED = "Elaborado"
    const val PRE_MANUFACTURED = "Pre_Elaborado"
    const val SERIE = "Serie"
    const val SIZE_COLOR = "Talla_Color"

    private val FALLBACK = mapOf(
        STANDARD to "9de1d16e-b847-4540-acde-660dbc3661a8",
        SUBPRODUCT to "9de1d16e-bc13-4b6b-9d7a-3cc01a616628",
        COMBO to "9de1d16e-bf7e-4885-b902-8fb4f3b30427",
        MANUFACTURED to "9de1d16e-c6d0-4070-9339-b848dc289dac",
        PRE_MANUFACTURED to "9e5621f6-3365-423e-8178-e60dec1c71e2",
        SERIE to "9eba6f0f-1c10-4877-8ae7-68d365af253a",
        SIZE_COLOR to "9de1d16e-c35d-44f3-8735-a72e68c82254",
    )

    @Volatile private var byName: Map<String, String> = emptyMap()

    /** Loads `enums.product_type_id` from GET /general/enums. */
    fun load(enums: JsonObject?) {
        val list = enums?.get("product_type_id") as? JsonArray ?: return
        val map = HashMap<String, String>()
        list.forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val label = (o["label"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val value = (o["value"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            map[label] = value.trim()
        }
        if (map.isNotEmpty()) byName = map
    }

    fun idOf(name: String): String? = byName[name] ?: FALLBACK[name]

    /** Web: `isProductType(productTypeId, name)`. */
    fun isType(productTypeId: String?, name: String): Boolean {
        val id = productTypeId?.trim().orEmpty()
        return id.isNotEmpty() && id == idOf(name)
    }
}

/**
 * Web: `enums.subsidiary_bussiness_type` + const/SubsidiaryEnum.ts. A
 * subsidiary's `bussiness_type` is the enum uuid (some views compare the label).
 */
object BusinessTypes {
    const val RESTAURANT = "Restaurante"
    const val COMMERCE = "Comercios"

    @Volatile private var byName: Map<String, String> = emptyMap()

    fun load(enums: JsonObject?) {
        val list = enums?.get("subsidiary_bussiness_type") as? JsonArray ?: return
        val map = HashMap<String, String>()
        list.forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val label = (o["label"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val value = (o["value"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            map[label] = value.trim()
        }
        if (map.isNotEmpty()) byName = map
    }

    fun isRestaurant(businessType: String?): Boolean {
        val v = businessType?.trim().orEmpty()
        return v.isNotEmpty() && (v == RESTAURANT || v == byName[RESTAURANT])
    }
}
