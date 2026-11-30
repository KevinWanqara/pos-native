package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.feature.pos.domain.model.Checkout
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.Payment
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.math.BigDecimal

/**
 * Builds the body of POST v2 /pos/sales (and, with [Input.restaurant], of
 * POST v2 /pos/sales/restaurant).
 *
 * Web: `posStore.SaleData` as assembled by `initializeSale`, the cart actions and
 * paymentMethodsView.vue, then `prepareSaleCopyForMutation()` and
 * `serializeSaleForMutation()` (utils/saleMath.ts). Field names and number
 * formatting match the web payload so the backend sees the same request.
 */
object SalePayload {

    data class Input(
        val date: String,
        val documentType: String,
        val observation: String,
        val checkout: Checkout,
        val cashRegisterId: String,
        val subsidiary: JsonObject,
        val applyTip: Boolean,
        val warehouse: JsonObject,
        val customer: Customer,
        val settings: JsonObject,
        val lines: List<CartLine>,
        val summary: SaleMath.Summary,
        val payments: List<Payment>,
        val paymentMethods: List<PaymentMethod>,
        val received: BigDecimal,
        val change: BigDecimal,
        val restaurant: Restaurant? = null,
    )

    /**
     * Web (paymentMethodsView.vue, restaurant variant): `order` with the enum
     * type of the sale mode, `order_details` (the quick sale lines, empty while
     * collecting an order), `order_turn` and `additional_tip`.
     */
    data class Restaurant(
        val order: JsonObject,
        val orderDetails: List<CartLine>,
        val orderTurn: String?,
        val additionalTip: BigDecimal?,
    )

    private fun d(value: BigDecimal) = JsonPrimitive(SaleMath.decimalString(value))

    private val JS = java.math.MathContext(20, java.math.RoundingMode.HALF_UP)

    /**
     * Web: detailPricing.ts `priceDetailRelations` for a recharged combo: each
     * part's base, unit price, showPrice and total_amount (and its partner's
     * price) are raised by the recharge, as the admin sale form sends them.
     * Any other line sends the product exactly as it came.
     */
    fun productForPayload(line: CartLine): JsonObject {
        val product = line.product
        val m = line.multiplier
        if (!product.isComboWithParts || m.compareTo(BigDecimal.ONE) == 0) return product.raw
        val rawRelations = product.raw["product_relations"] as? kotlinx.serialization.json.JsonArray ?: return product.raw
        val relations = buildJsonArray {
            rawRelations.forEachIndexed { i, element ->
                val o = element as? JsonObject
                val rel = product.relations.getOrNull(i)
                if (o == null || rel == null) { add(element); return@forEachIndexed }
                val base = rel.baseValue.multiply(m, JS)
                val unit = if (rel.amount.signum() > 0) base.divide(rel.amount, JS) else BigDecimal.ZERO
                val rate = rel.partnerTaxRates.firstOrNull() ?: BigDecimal.ZERO
                val multiplierTax = rate.divide(BigDecimal(100)) + BigDecimal.ONE
                add(
                    buildJsonObject {
                        o.forEach { (k, v) -> if (k != "partner") put(k, v) }
                        put("base", base.toPlain())
                        put("price", unit.toPlain())
                        put("showPrice", unit.toPlain())
                        put("total_amount", base.multiply(multiplierTax, JS).toPlain())
                        val partner = o["partner"]
                        if (partner is JsonObject && rel.partnerPrice != null) {
                            put("partner", buildJsonObject {
                                partner.forEach { (k, v) -> if (k != "price") put(k, v) }
                                put("price", rel.partnerPrice.multiply(m, JS).toPlain())
                            })
                        } else if (partner != null) {
                            put("partner", partner)
                        }
                    },
                )
            }
        }
        return JsonObject(product.raw + ("product_relations" to relations))
    }

    private fun BigDecimal.toPlain(): String = if (signum() == 0) "0" else stripTrailingZeros().toPlainString()

    /** Web: `serializeSaleDetailForMutation(detail)` for one cart line. */
    fun detail(line: CartLine): JsonObject = buildJsonObject {
        val a = line.amounts
        put("product", productForPayload(line))
        put("product_id", line.product.id)
        put("amount", d(line.amount))
        put("price", d(line.price))
        // posStore: taxedPrice is stored with toDecimalPlaces(2)
        put("taxedPrice", d(a.taxedPrice.setScale(2, java.math.RoundingMode.HALF_UP)))
        put("discount", d(a.discount))
        put("taxedDiscount", d(a.taxedDiscount))
        put("total", d(a.total))
        put("taxedTotal", d(a.taxedTotal))
        put("taxValue", d(a.taxValue))
        put("isEdited", line.isEdited)
        if (line.isEdited && line.manualDiscountQuantity != null) {
            put("manualDiscountQuantity", line.manualDiscountQuantity.toPlainString())
        }
        put("lastUpdated", line.lastUpdated.toString())
        // Web: serializeSaleDetailForMutation keeps every detail field but `pricing`.
        if (line.orderAdditionalInfo != null) {
            put("additional_information", line.orderAdditionalInfo)
            put("order_additional_information", line.orderAdditionalInfo)
        } else if (line.additionalInfo.isNotEmpty()) {
            put("additional_information", RestaurantPos.additionalInfoJson(line.additionalInfo))
        }
    }

    /** Web: `serializeSaleSummaryForMutation(summary)`. */
    fun summary(s: SaleMath.Summary): JsonObject = buildJsonObject {
        put("discount", d(dec(s.discount)))
        putJsonArray("iva_rate") {
            s.ivaRate.forEach { r ->
                addJsonObject {
                    put("iva", d(dec(r.iva)))
                    put("rate", d(dec(r.rate)))
                }
            }
        }
        put("subtotal", d(dec(s.subtotal)))
        putJsonArray("subtotal_rate") {
            s.subtotalRate.forEach { r ->
                addJsonObject {
                    put("rate", d(dec(r.rate)))
                    put("subtotal", d(dec(r.subtotal)))
                }
            }
        }
        s.tip?.let { put("tip", d(dec(it))) }
        put("total", SaleMath.totalDecimalString(dec(s.total)))
    }

    fun build(input: Input): JsonObject {
        val total = input.summary.totalDecimal
        val cashAdjusted = PaymentFlow.adjustForMutation(input.payments, input.paymentMethods, total)
        val tip = input.restaurant?.additionalTip?.takeIf { it.signum() > 0 }
        val adjusted = if (tip != null) PaymentFlow.applyTipAdjustment(cashAdjusted, input.paymentMethods, total) else cashAdjusted
        val summaryJson = summary(input.summary)
        return buildJsonObject {
            put("date", input.date)
            // Web: payment_methods = mapPaymentsToSelectedMethods(payments)
            putJsonArray("payment_methods") {
                adjusted.methods.forEach { m ->
                    addJsonObject {
                        put("id", m.paymentMethodId)
                        put("name", m.method?.name)
                        put("code_sri", m.method?.codeSri)
                        put("amount", d(m.amount))
                        put("name_sri", m.method?.nameSri)
                        put("unit", "0")
                        put("deadline", 0)
                        put("is_cash", m.method?.isCash ?: false)
                        put("type", m.method?.type)
                        put("active", true)
                        put("finantial_institution_id", m.method?.finantialInstitutionId)
                        put("payment_method_id", m.paymentMethodId)
                    }
                }
            }
            put("observation", input.observation)
            put("document_type", input.documentType)
            putJsonObject("checkout") {
                put("id", input.checkout.id)
                put("code", input.checkout.code)
            }
            put("subsidiary", input.subsidiary)
            put("warehouse", input.warehouse)
            input.warehouse["id"]?.let { put("warehouse_id", it) }
            put("customer", input.customer.raw)
            put("customer_id", input.customer.id)
            putJsonArray("payments") {
                adjusted.payments.forEach { (p, amount) ->
                    addJsonObject {
                        put("payment_method_id", p.paymentMethodId)
                        put("amount", d(amount))
                        put("payment_method_type", p.paymentMethodType)
                        put("expiration_date", JsonNull)
                        put("observation", JsonNull)
                    }
                }
            }
            put("details", buildJsonArray { input.lines.forEach { add(detail(it)) } })
            put("received_payment", SaleMath.displayDecimalString(input.received))
            put("change_amount", SaleMath.displayDecimalString(input.change))
            put("settings", input.settings)
            put("access_key", JsonNull)
            put("number", JsonNull)
            put("summary", summaryJson)
            putJsonObject("cash_register") { put("id", input.cashRegisterId) }
            put("is_debt", false)
            if (input.applyTip && input.summary.tip != null) {
                put("tip", summaryJson["tip"] as JsonElement)
            }
            input.restaurant?.let { r ->
                put("order_details", buildJsonArray { r.orderDetails.forEach { add(detail(it)) } })
                put("order", r.order)
                r.orderTurn?.takeIf { it.isNotBlank() }?.let { put("order_turn", it) }
                tip?.let { put("additional_tip", it.stripTrailingZeros().toPlainString()) }
            }
        }
    }
}
