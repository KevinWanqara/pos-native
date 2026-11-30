package com.wanqara.posnative.feature.pos.data

import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.bool
import com.wanqara.posnative.core.network.decimal
import com.wanqara.posnative.core.network.int
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.network.strOr
import com.wanqara.posnative.feature.pos.domain.model.CashRegister
import com.wanqara.posnative.feature.pos.domain.model.Category
import com.wanqara.posnative.feature.pos.domain.model.Checkout
import com.wanqara.posnative.feature.pos.domain.model.ComboRelation
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.Discount
import com.wanqara.posnative.feature.pos.domain.model.PageMeta
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import com.wanqara.posnative.feature.pos.domain.model.Product
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.math.BigDecimal

/**
 * JSON -> domain mapping. Pure functions, unit-testable.
 * Web equivalents are the inline transforms in composables (useProducts.ts,
 * useClients.ts, usePaymentMethods.ts) and utils/warehouse.ts.
 */
object PosMappers {

    fun discount(o: JsonObject): Discount = Discount(
        id = o.strOr("id"),
        type = o.strOr("type"),
        quantity = o.decimal("quantity"),
        discount = o.decimal("discount"),
        applicationMethod = o.strOr("application_method"),
        startingDate = o.str("starting_date"),
        endingDate = o.str("ending_date"),
        startingTime = o.str("starting_time"),
        endingTime = o.str("ending_time"),
        weekdays = o.arr("weekdays")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
    )

    private fun discounts(o: JsonObject?, key: String): List<Discount> =
        o?.arr(key)?.mapNotNull { (it as? JsonObject)?.let(::discount) } ?: emptyList()

    /**
     * Web: `resolveProductImageSource` + the `images` transform in useProducts.ts —
     * the default image's thumbnail first (small, cheap to decode on low-end devices).
     */
    fun imageUrl(o: JsonObject): String? {
        val images = o.arr("images")?.mapNotNull { it as? JsonObject }.orEmpty()
        val chosen = images.firstOrNull { it.bool("default") } ?: images.firstOrNull() ?: o.obj("default_image")
        return chosen?.let { it.str("thumbnail_full_path") ?: it.str("full_path") }?.takeIf { it.isNotBlank() }
            ?: o.str("images")?.takeIf { it.startsWith("http") }
    }

    fun product(o: JsonObject): Product = Product(
        id = o.strOr("id"),
        name = o.strOr("name"),
        price = o.decimal("price"),
        taxRates = o.arr("taxes")?.mapNotNull { (it as? JsonObject)?.let { t -> dec(t.str("rate")) } } ?: emptyList(),
        // Missing stock behaves like the web (`undefined` ends up blocked when inventory moves).
        stockWarehouse = o.str("stock_warehouse")?.let(::dec) ?: BigDecimal.ZERO,
        productTypeId = o.strOr("product_type_id"),
        imageUrl = imageUrl(o),
        skus = o.arr("skus")?.mapNotNull { (it as? JsonObject)?.str("code") ?: (it as? JsonPrimitive)?.contentOrNull }
            ?: emptyList(),
        discounts = discounts(o, "discounts"),
        categoryDiscounts = o.arr("categories")?.flatMap { c -> discounts(c as? JsonObject, "discounts") } ?: emptyList(),
        isExtra = o.bool("is_extra"),
        raw = o,
        priceA = optionalDecimal(o, "price_a"),
        priceB = optionalDecimal(o, "price_b"),
        priceC = optionalDecimal(o, "price_c"),
        hasWeight = o.bool("has_weight"),
        relations = o.arr("product_relations")?.mapNotNull { (it as? JsonObject)?.let(::comboRelation) } ?: emptyList(),
    )

    /** A price list value: null when missing or blank (web `value == null || value.trim() === ""`). */
    private fun optionalDecimal(o: JsonObject, key: String): BigDecimal? =
        o.str(key)?.trim()?.takeIf { it.isNotEmpty() }?.toBigDecimalOrNull()

    fun comboRelation(o: JsonObject): ComboRelation {
        val partner = o.obj("partner")
        return ComboRelation(
            amount = o.decimal("amount"),
            base = optionalDecimal(o, "base"),
            price = optionalDecimal(o, "price"),
            totalAmount = optionalDecimal(o, "total_amount"),
            partnerId = partner?.str("id"),
            partnerName = partner?.str("name") ?: "",
            partnerTaxRates = partner?.arr("taxes")?.mapNotNull { (it as? JsonObject)?.let { t -> dec(t.str("rate")) } } ?: emptyList(),
            partnerPrice = partner?.let { optionalDecimal(it, "price") },
        )
    }

    fun category(o: JsonObject): Category = Category(
        id = o.strOr("id"),
        name = o.strOr("name"),
        color = o.str("color")?.takeIf { it.isNotBlank() },
    )

    fun customer(o: JsonObject): Customer = Customer(
        id = o.strOr("id"),
        name = o.str("name") ?: o.strOr("commercial_name"),
        identity = o.strOr("identity"),
        email = o.arr("emails")?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull },
        phone = o.arr("phones")?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull },
        discounts = discounts(o, "discounts"),
        raw = o,
    )

    /** Web: usePaymentMethods + the watcher that forces `is_cash` on "EFECTIVO". */
    fun paymentMethod(o: JsonObject): PaymentMethod {
        val name = o.str("name") ?: o.strOr("name_sri")
        return PaymentMethod(
            id = o.strOr("id"),
            name = name,
            codeSri = o.str("code_sri"),
            nameSri = o.str("name_sri"),
            isCash = o.bool("is_cash") || name == "EFECTIVO",
            type = o.str("type"),
            finantialInstitutionId = o.str("finantial_institution_id"),
        )
    }

    fun checkout(o: JsonObject): Checkout = Checkout(
        id = o.strOr("id"),
        code = o.strOr("code"),
        name = o.str("show_name") ?: o.str("name") ?: o.strOr("code"),
        raw = o,
    )

    /** Web: `extractCashRegisterFromPayload` (utils/warehouse.ts). */
    fun cashRegister(payload: JsonObject): CashRegister? {
        val data = payload.obj("data") ?: payload
        val register = data.obj("cash_register") ?: data.obj("open_cash_register")
            ?: data.obj("active_cash_register") ?: data
        val id = register.str("id") ?: return null
        val checkoutId = register.str("checkout_id") ?: register.obj("checkout")?.str("id") ?: return null
        return CashRegister(
            id = id,
            checkoutId = checkoutId,
            warehouseId = register.str("warehouse_id") ?: register.obj("warehouse")?.str("id"),
            raw = register,
        )
    }

    fun meta(payload: JsonObject): PageMeta {
        val m = payload.obj("meta") ?: return PageMeta(1, 1, 0)
        return PageMeta(m.int("current_page", 1), m.int("last_page", 1), m.int("total", 0))
    }
}
