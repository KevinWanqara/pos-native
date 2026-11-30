package com.wanqara.posnative.feature.pos.domain.model

import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal

/**
 * Lean domain models for the POS. Each one keeps the server object it came
 * from in `raw`, because the web sends those objects back inside the sale
 * payload (product, customer, subsidiary, warehouse, settings) and the backend
 * reads fields from them. Parsing only what the UI needs keeps memory low on
 * 4 GB devices.
 *
 * Web counterparts: modules/pos/models/Product.ts, createSale.ts, Clients.ts,
 * Category.ts, PaymenthMethods.ts.
 */

/** Web: `all_discounts` (models/Product.ts, components/Calculations.ts). */
data class Discount(
    val id: String,
    val type: String,
    val quantity: BigDecimal,
    val discount: BigDecimal,
    val applicationMethod: String,
    val startingDate: String?,
    val endingDate: String?,
    val startingTime: String?,
    val endingTime: String?,
    val weekdays: List<String>,
)

/** Web: `Product` (only the fields the POS reads). */
data class Product(
    val id: String,
    val name: String,
    val price: BigDecimal,
    val taxRates: List<BigDecimal>,
    /** -1 = stock not controlled (service / virtual), like the web. */
    val stockWarehouse: BigDecimal,
    val productTypeId: String,
    val imageUrl: String?,
    val skus: List<String>,
    val discounts: List<Discount>,
    val categoryDiscounts: List<Discount>,
    val isExtra: Boolean,
    val raw: JsonObject,
    /** Web: `price_a` / `price_b` / `price_c` (null = "Sin asignar"). */
    val priceA: BigDecimal? = null,
    val priceB: BigDecimal? = null,
    val priceC: BigDecimal? = null,
    /** Web: `has_weight` (the quantity comes from the scale). */
    val hasWeight: Boolean = false,
    /** Web: `product_relations` (the parts of a combo). Empty for most products. */
    val relations: List<ComboRelation> = emptyList(),
) {
    val isServiceOrVirtual: Boolean get() = stockWarehouse.compareTo(MINUS_ONE) == 0

    /** Web: `isProductType(product_type_id, productTypeName.combo)`. */
    val isComboType: Boolean get() = ProductTypes.isType(productTypeId, ProductTypes.COMBO)

    /** Web: `isComboSummaryProduct`: a combo with parts, taxed by its parts. */
    val isComboWithParts: Boolean get() = relations.isNotEmpty() && isComboType

    /** Web: usePriceTypeApplication `allowsPriceType` (not combo, elaborado, pre-elaborado). */
    val allowsPriceType: Boolean
        get() = !isComboType &&
            !ProductTypes.isType(productTypeId, ProductTypes.MANUFACTURED) &&
            !ProductTypes.isType(productTypeId, ProductTypes.PRE_MANUFACTURED)

    /** Web: the price of one list ("price", "price_a", ...); null when that list has none. */
    fun listPrice(source: String): BigDecimal? = when (source) {
        PriceSource.A -> priceA
        PriceSource.B -> priceB
        PriceSource.C -> priceC
        else -> price
    }

    /** Web: createCatalogPricing — a combo is priced as the sum of its parts' bases. */
    val comboBasePrice: BigDecimal
        get() = relations.fold(BigDecimal.ZERO) { s, r -> s + r.baseValue }

    /** Web: utils/calculations.ts `calculateComboTaxedPrice` (relation price × amount, taxed). */
    val comboTaxedPrice: BigDecimal
        get() = relations.fold(BigDecimal.ZERO) { s, r ->
            val sub = (r.price ?: BigDecimal.ZERO) * r.amount
            val rate = r.partnerTaxRates.firstOrNull() ?: BigDecimal.ZERO
            s + sub + sub * rate.divide(BigDecimal(100))
        }

    companion object {
        val MINUS_ONE: BigDecimal = BigDecimal(-1)
    }
}

/** Web: the price a line is charged at (`DetailPricing.source`). */
object PriceSource {
    const val BASE = "price"
    const val A = "price_a"
    const val B = "price_b"
    const val C = "price_c"
    const val CUSTOM = "custom"
    /** A line restored from a saved sale keeps the price it was saved with. */
    const val DOCUMENT = "document"

    val LISTS = listOf(BASE, A, B, C)

    fun label(source: String): String = when (source) {
        A -> "Precio A"
        B -> "Precio B"
        C -> "Precio C"
        else -> "Precio Base"
    }
}

/** Web: `ComboProductChild` (models/ComboProduct.ts), one part of a combo. */
data class ComboRelation(
    val amount: BigDecimal,
    val base: BigDecimal?,
    val price: BigDecimal?,
    val totalAmount: BigDecimal?,
    val partnerId: String?,
    val partnerName: String,
    val partnerTaxRates: List<BigDecimal>,
    /** The partner's own price, raised by a recharge in the payload. */
    val partnerPrice: BigDecimal?,
) {
    /** Web: `relation.base ?? relation.price × relation.amount`. */
    val baseValue: BigDecimal get() = base ?: ((price ?: BigDecimal.ZERO) * amount)
}

/** Web: `Category`. */
data class Category(
    val id: String,
    val name: String,
    /** Hex color from the backend, e.g. "#0b8a6f"; null uses primary. */
    val color: String?,
)

/** Web: `Customer` / `Clients`. */
data class Customer(
    val id: String,
    val name: String,
    val identity: String,
    val email: String?,
    val phone: String?,
    val discounts: List<Discount>,
    val raw: JsonObject,
) {
    val isFinalConsumer: Boolean get() = identity == FINAL_CONSUMER_IDENTITY

    companion object {
        /** Web: `FinalCustomer.Identity` / DEFAULT_CUSTOMER_IDENTITY. */
        const val FINAL_CONSUMER_IDENTITY = "9999999999999"
    }
}

/** Web: `PaymentMethod` (models/createSale.ts). */
data class PaymentMethod(
    val id: String,
    val name: String,
    val codeSri: String?,
    val nameSri: String?,
    val isCash: Boolean,
    val type: String?,
    val finantialInstitutionId: String?,
)

/** Web: `Payment` (models/createSale.ts). */
data class Payment(
    val paymentMethodId: String,
    val paymentMethodType: String,
    /** What the cashier typed, kept as text so "1." or "" survive editing. */
    val amountText: String,
)

/** Web: `Checkout` (models/Sales.ts). */
data class Checkout(val id: String, val code: String, val name: String, val raw: JsonObject)

/** Web: `CashRegister` (admin/models/CashRegister.ts). */
data class CashRegister(
    val id: String,
    val checkoutId: String,
    val warehouseId: String?,
    val raw: JsonObject,
)

/** Web: `ProductResponse.meta`. */
data class PageMeta(val currentPage: Int, val lastPage: Int, val total: Int)

data class ProductPage(val products: List<Product>, val meta: PageMeta)

/** Web: document types "01" (factura electrónica) and "03" (recibo). */
object DocumentType {
    const val ELECTRONIC_INVOICE = "01"
    const val RECEIPT = "03"

    fun label(code: String): String = when (code) {
        ELECTRONIC_INVOICE -> "Factura electrónica"
        RECEIPT -> "Recibo"
        else -> code
    }
}
