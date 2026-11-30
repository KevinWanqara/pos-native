package com.wanqara.posnative.core.session

import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.bool
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.network.strOr
import com.wanqara.posnative.core.network.with
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the web keeps in `userStore` + `settingsStore` (Pinia, persisted) after
 * `loginStore(response)` and `setLoginSettings(response.data.setting)`.
 */
data class Session(
    val tenant: String,
    val apiHost: String,
    val token: String,
    val user: JsonObject,
    /** Company settings: `response.data.setting` (settingsStore.settings). */
    val settings: JsonObject,
    val selectedSubsidiaryId: String?,
) {
    val userName: String get() = user.strOr("name")
    val userEmail: String get() = user.strOr("email")
    val userSettings: JsonObject? get() = user.obj("user_setting")

    /** Web: user.subsidiaries, with `image.base64` blanked like loginForm.vue does. */
    val subsidiaries: List<Subsidiary> by lazy {
        user.arr("subsidiaries")?.mapNotNull { (it as? JsonObject)?.let(Subsidiary::from) } ?: emptyList()
    }

    val selectedSubsidiary: Subsidiary?
        get() = subsidiaries.firstOrNull { it.id == selectedSubsidiaryId }

    // settingsStore getters used by the POS
    val movesInventory: Boolean get() = settings.bool("moves_inventory")
    val useEdocument: Boolean get() = settings.bool("use_edocument")
    val usesDetailedPayment: Boolean get() = settings.bool("uses_detailed_payment")
    val signatureExpire: String? get() = settings.str("signature_expire")

    // user.user_setting flags (User_Settings in auth/models/User.ts)
    val preferredDocumentType: String get() = userSettings?.str("document_type") ?: "03"
    val ticketPrint: Boolean get() = userSettings?.bool("ticket_print") ?: false
    val openCashDrawer: Boolean get() = userSettings?.bool("open_chash_register") ?: false
    /** Web: user_setting.search_type (UserSettingsSearchType: "standard" | "code"). */
    val searchTypeCode: Boolean get() = userSettings?.str("search_type") == "code"
    /** Web: user_setting.show_pdf ("Ver PDF" default). */
    val showPdf: Boolean get() = userSettings?.bool("show_pdf") ?: false
    val usesCashDefaultPayment: Boolean get() = userSettings?.bool("uses_cash_default_payment") ?: false
    /** Web: settingsStore.getValidatorValue(configKey, validatorKey) over settings.required_config_params. */
    fun validatorValue(configKey: String, validatorKey: String, default: Boolean = false): Boolean {
        val raw = settings["required_config_params"].let { (it as? JsonObject)?.get(configKey) } ?: return default
        val entries: List<JsonObject> = when (raw) {
            is kotlinx.serialization.json.JsonArray -> raw.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(raw)
            else -> emptyList()
        }
        for (entry in entries) {
            val v = entry[validatorKey] ?: continue
            val holder = (v as? JsonObject)?.let { if (it.containsKey("value")) it else null }
            return if (holder != null) holder.bool("value") else JsonObject(mapOf("v" to v)).bool("v")
        }
        return default
    }

    /** Web: ability.can(action, subject) from user.permissions [{ action, subject }]. */
    fun can(action: String, subject: String): Boolean =
        user.arr("permissions")?.any { p ->
            (p as? JsonObject)?.let {
                // CASL: "manage" matches any action, "all" any subject.
                val a = it.str("action"); val s = it.str("subject")
                (a == action || a == "manage") && (s == subject || s == "all")
            } == true
        } ?: false

    /** Web: settings.has_quotes (the "Cotizar" button needs it and can('create', 'quotes')). */
    val hasQuotes: Boolean get() = settings.bool("has_quotes")

    /** Web: settings.has_product_rates (price lists A/B/C are on for the company). */
    val hasProductRates: Boolean get() = settings.bool("has_product_rates")

    val usesCustomerQuota: Boolean get() = settings.bool("uses_customer_quota")
    val usesDebtExpiration: Boolean get() = settings.bool("uses_debt_expiration")
    /** Web: user_setting.quote_pdf_default ("simple" | "detailed" | "none"), default "detailed". */
    val quotePdfDefault: String get() = userSettings?.str("quote_pdf_default")?.takeIf { it in setOf("simple", "detailed", "none") } ?: "detailed"

    val isProductsPanelFirst: Boolean get() = userSettings?.let { if (it.containsKey("is_products_panel_first")) it.bool("is_products_panel_first") else true } ?: true
}

/** Web: `Subsidiary` (admin/pages/subsidiaries/models/Subsidiary.ts), fields the POS reads. */
data class Subsidiary(
    val id: String,
    val name: String,
    /** Web: `display_name` shown on the selection cards. */
    val displayName: String,
    /** Web: `image.thumbnail_full_path` (SubsidiarySelector.vue), else `full_image_path`. */
    val imagePath: String?,
    val address: String?,
    val phone: String?,
    val commercialName: String?,
    val businessType: String?,
    val useEdocument: Boolean,
    val hasOpenCashRegister: Boolean,
    val showFullPrice: Boolean,
    val applyTip: Boolean,
    val mainWarehouse: JsonObject?,
    val warehouses: List<JsonObject>,
    val raw: JsonObject,
) {
    companion object {
        fun from(o: JsonObject): Subsidiary {
            val image = o.obj("image")
            val cleaned = if (image != null) o.with("image" to image.with("base64" to JsonPrimitive(""))) else o
            return Subsidiary(
                id = o.strOr("id"),
                name = o.strOr("name"),
                displayName = o.str("display_name") ?: o.strOr("name"),
                imagePath = (image?.str("thumbnail_full_path") ?: o.str("full_image_path"))?.takeIf { it.isNotBlank() },
                address = o.str("address")?.takeIf { it.isNotBlank() },
                phone = o.str("phone")?.takeIf { it.isNotBlank() },
                commercialName = o.str("commercial_name"),
                businessType = o.str("bussiness_type"),
                useEdocument = o.bool("use_edocument"),
                hasOpenCashRegister = o.bool("has_open_cash_register"),
                showFullPrice = o.bool("show_full_price"),
                applyTip = o.bool("apply_tip"),
                mainWarehouse = o.obj("main_warehouse"),
                warehouses = o.arr("warehouses")?.mapNotNull { it as? JsonObject } ?: emptyList(),
                raw = cleaned,
            )
        }
    }
}
