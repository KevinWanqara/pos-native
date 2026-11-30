package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.Discount
import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import com.wanqara.posnative.feature.pos.domain.model.Product
import java.math.BigDecimal

/**
 * Web: `ManualDiscountInput` — what the cashier typed in "Descuento" the last
 * time the line options were saved, shown again while the line still carries
 * that discount amount.
 */
data class ManualDiscountInput(val isPercentage: Boolean, val value: String, val discount: BigDecimal)

/**
 * One line of the current sale. Web: `Detail` (models/createSale.ts).
 *
 * Immutable: every change produces a new list, so Compose only redraws the
 * rows whose line actually changed (the web re-renders the whole panel).
 */
data class CartLine(
    val product: Product,
    val amount: BigDecimal,
    /** Text in the quantity field ("1.", "" while typing). Web keeps it in `amount`. */
    val amountText: String,
    val price: BigDecimal,
    val discount: BigDecimal,
    val isEdited: Boolean = false,
    /** Web: `manualDiscountQuantity`. */
    val manualDiscountQuantity: BigDecimal? = null,
    val amounts: SaleMath.LineAmounts = SaleMath.LineAmounts.ZERO,
    val lastUpdated: Long,
    /**
     * Price typed or picked (A/B/C) in the line options, before any recharge.
     * Web: `pricing.priceBeforeRecharge` set by `applyPriceTypeToProduct`; null = catalog price.
     */
    val customPrice: BigDecimal? = null,
    /** Web: `pricing.source` ("price", "price_a", "price_b", "price_c", "custom"). */
    val priceSource: String = PriceSource.BASE,
    /** Web: `manualDiscountInputs[productId]`. */
    val manualInput: ManualDiscountInput? = null,
    /** The general recharge multiplier the line was last priced with (1 = none). */
    val multiplier: BigDecimal = BigDecimal.ONE,
    /** Web: `additional_information` — extras and observations per unit (restaurant). */
    val additionalInfo: List<AdditionalInfo> = emptyList(),
    /** Web: `order_additional_information` — what a collected order carried, sent back as it came. */
    val orderAdditionalInfo: kotlinx.serialization.json.JsonElement? = null,
) {
    /**
     * Unit price before a general recharge (web `pricing.priceBeforeRecharge`).
     * A combo is priced as the sum of its parts' bases.
     */
    val basePrice: BigDecimal
        get() = customPrice ?: if (product.isComboWithParts) product.comboBasePrice else product.price

    val productId: String get() = product.id

    /** A combo's parts with the bases the summary charges (raised by a recharge). */
    fun comboParts(): List<SaleMath.ComboPart>? =
        if (!product.isComboWithParts) null
        else product.relations.map { SaleMath.ComboPart(it.baseValue * multiplier, it.amount, it.partnerTaxRates) }

    fun toMathLine(): SaleMath.Line = SaleMath.Line(amount, price, discount, product.taxRates, comboParts())
}

/**
 * Web: `posStore.generalPercentage` { type: "discount" | "recharge", percentage }.
 * A discount replaces the other discounts; a recharge (Recargo) multiplies each
 * unit price by (1 + percentage / 100).
 */
data class GeneralDiscount(val percentage: BigDecimal = BigDecimal.ZERO, val isRecharge: Boolean = false) {
    val isActive: Boolean get() = percentage.signum() > 0
    val isDiscount: Boolean get() = isActive && !isRecharge
    val isRechargeActive: Boolean get() = isActive && isRecharge
}

sealed interface AddResult {
    data object Added : AddResult
    data object OutOfStock : AddResult
    data object StockLimitReached : AddResult
}

/**
 * Port of the cart actions of `wanqara-10-front/src/stores/posStore.ts`:
 * addProductToDetail, increaseDetailAmount, decreaseDetailAmount,
 * updateDetailAmount, deleteProduct and updateDetailsWithDiscount.
 * Pure functions over immutable lists.
 */
object PosCart {
    private val HUNDRED = BigDecimal(100)

    /** Web: `COMPOSING_DECIMAL_AMOUNT` — "1.", ".5" , "1.0" are kept as typed. */
    private val COMPOSING_DECIMAL_AMOUNT = Regex("^\\d*\\.(\\d*0)?$")

    /**
     * Web: `addProductToDetail(product)`.
     * Existing lines move to the top with +1 (or the requested amount),
     * clamped to the warehouse stock when inventory moves.
     */
    fun add(
        lines: List<CartLine>,
        product: Product,
        canMoveInventory: Boolean,
        requested: BigDecimal = BigDecimal.ONE,
        now: Long = System.currentTimeMillis(),
    ): Pair<List<CartLine>, AddResult> {
        val isServiceOrVirtual = product.isServiceOrVirtual
        val stock = product.stockWarehouse
        if (canMoveInventory && stock.signum() <= 0 && !isServiceOrVirtual) {
            return lines to AddResult.OutOfStock
        }
        val availableStock = stock.max(BigDecimal.ZERO)
        val shouldClampToStock = canMoveInventory && !isServiceOrVirtual
        val requestedAmount = if (requested.signum() > 0) requested else BigDecimal.ONE

        val existingIndex = lines.indexOfFirst { it.productId == product.id }
        if (existingIndex != -1) {
            val existing = lines[existingIndex]
            val current = existing.amount
            if (shouldClampToStock && current >= availableStock) {
                return lines to AddResult.StockLimitReached
            }
            var newAmount = current + requestedAmount
            if (shouldClampToStock) {
                newAmount = newAmount.min(availableStock)
                if (newAmount <= current) return lines to AddResult.StockLimitReached
            }
            val updated = existing.copy(amount = newAmount, amountText = newAmount.toPlainAmount(), lastUpdated = now)
            val result = ArrayList<CartLine>(lines.size)
            result.add(updated)
            lines.forEachIndexed { i, l -> if (i != existingIndex) result.add(l) }
            return result to AddResult.Added
        }

        if (canMoveInventory && availableStock.signum() <= 0 && !isServiceOrVirtual) {
            return lines to AddResult.OutOfStock
        }
        val amount = if (shouldClampToStock) requestedAmount.min(availableStock) else requestedAmount
        val line = CartLine(
            product = product,
            amount = amount,
            amountText = amount.toPlainAmount(),
            price = product.price,
            discount = BigDecimal.ZERO,
            lastUpdated = now,
        )
        return (listOf(line) + lines) to AddResult.Added
    }

    /** Web: `increaseDetailAmount(index)` (no stock check, same as the web). */
    fun increase(lines: List<CartLine>, index: Int, now: Long = System.currentTimeMillis()): List<CartLine> =
        lines.updateAt(index) { it.copy(amount = it.amount + BigDecimal.ONE, amountText = (it.amount + BigDecimal.ONE).toPlainAmount(), lastUpdated = now) }

    /** Web: `decreaseDetailAmount(index)` — removes the line at 1. */
    fun decrease(lines: List<CartLine>, index: Int, now: Long = System.currentTimeMillis()): List<CartLine> {
        val line = lines.getOrNull(index) ?: return lines
        return if (line.amount > BigDecimal.ONE) {
            val next = line.amount - BigDecimal.ONE
            lines.updateAt(index) { it.copy(amount = next, amountText = next.toPlainAmount(), lastUpdated = now) }
        } else {
            delete(lines, index)
        }
    }

    /** Web: `deleteProduct(index)`. */
    fun delete(lines: List<CartLine>, index: Int): List<CartLine> =
        if (index !in lines.indices) lines else lines.filterIndexed { i, _ -> i != index }

    /**
     * Web: `updateDetailAmount(index, amount)`.
     * Returns null when the text is not a number (the web leaves the line untouched).
     */
    fun updateAmount(lines: List<CartLine>, index: Int, text: String, now: Long = System.currentTimeMillis()): List<CartLine>? {
        val line = lines.getOrNull(index) ?: return null
        if (text.isEmpty() || text == ".") {
            return lines.updateAt(index) { it.copy(amountText = text) }
        }
        val parsed = text.toBigDecimalOrNull() ?: return null
        if (parsed.signum() < 0) return null
        val keepRawText = COMPOSING_DECIMAL_AMOUNT.matches(text)
        return lines.updateAt(index) {
            line.copy(amount = parsed, amountText = if (keepRawText) text else parsed.toPlainAmount(), lastUpdated = now)
        }
    }

    /**
     * Assign a manual discount to a line. Web: selectedProductOptions.vue sets
     * `discount`, `isEdited = true` and `manualDiscountQuantity`.
     * [isPercentage] mirrors the "Porcentaje" / "Fijo" input type.
     */
    fun setManualDiscount(lines: List<CartLine>, index: Int, value: BigDecimal, isPercentage: Boolean): List<CartLine> =
        lines.updateAt(index) { line ->
            val gross = line.price * line.amount
            val amount = if (isPercentage) {
                SaleMath.percentageDiscount(line.price, line.amount, value)
            } else value
            if (amount.signum() <= 0 || amount > gross) {
                line.copy(isEdited = false, manualDiscountQuantity = null, discount = BigDecimal.ZERO)
            } else {
                line.copy(isEdited = true, manualDiscountQuantity = line.amount, discount = amount)
            }
        }

    /**
     * Web: `updateDetailsWithDiscount()`.
     * Discount hierarchy (only one applies, never stacked):
     * general > manual (isEdited) > automatic best discount.
     * A general recharge raises the unit price instead. Combos and extras are not ported yet.
     */
    fun recalculate(
        lines: List<CartLine>,
        customer: Customer?,
        general: GeneralDiscount,
        bestDiscount: (BigDecimal, BigDecimal, List<Discount>) -> BigDecimal =
            { price, qty, list -> Discounts.best(price, qty, list).value },
    ): List<CartLine> = lines.map { line ->
        val amount = line.amount
        val manualRemoved = line.isEdited && line.manualDiscountQuantity != null &&
            line.manualDiscountQuantity.compareTo(amount) != 0
        val wasEdited = line.isEdited && !manualRemoved
        // Web updateDetailsWithDiscount: generalRechargeMultiplier on the unit price
        // (and, for a combo, on each part: priceDetailRelations).
        val multiplier = if (general.isRechargeActive) {
            BigDecimal.ONE + general.percentage.divide(HUNDRED, 15, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
        } else BigDecimal.ONE
        val price = if (general.isRechargeActive) line.basePrice.multiply(multiplier) else line.basePrice

        val automatic = if (line.product.isExtra) BigDecimal.ZERO else bestDiscount(
            price,
            amount,
            line.product.categoryDiscounts + line.product.discounts + (customer?.discounts ?: emptyList()),
        )
        val generalDiscount = if (general.isDiscount) price * amount * general.percentage.divide(HUNDRED) else BigDecimal.ZERO

        val chosen = when {
            generalDiscount.signum() > 0 -> generalDiscount
            wasEdited -> line.discount
            else -> automatic
        }
        val gross = price * amount
        val finalDiscount = if (chosen > gross) BigDecimal.ZERO else chosen

        val amounts = SaleMath.lineAmounts(SaleMath.Line(amount, price, finalDiscount, line.product.taxRates))
        line.copy(
            price = price,
            discount = amounts.discount,
            isEdited = wasEdited,
            manualDiscountQuantity = if (wasEdited) line.manualDiscountQuantity else null,
            manualInput = if (wasEdited) line.manualInput else null,
            amounts = amounts,
            multiplier = multiplier,
        )
    }

    /**
     * Web: `setProductDetailPrice(productId, price, source)` — the line's price
     * before recharge, from a list ("price", "price_a"...) or typed ("custom").
     * A combo's price cannot be changed. The manual discount stays, as on the web.
     */
    fun setLinePrice(lines: List<CartLine>, index: Int, price: BigDecimal, source: String, now: Long = System.currentTimeMillis()): List<CartLine> =
        lines.updateAt(index) { line ->
            if (line.product.isComboType || price.signum() < 0) return@updateAt line
            val custom = if (source == PriceSource.BASE && price.compareTo(line.product.price) == 0) null else price
            line.copy(customPrice = custom, priceSource = source, lastUpdated = now)
        }

    /**
     * Web: usePriceTypeApplication `applyPriceTypeToSale(priceType)` ("Aplicar
     * tipo de precio"): every line that allows price types takes that list's
     * price, or the base price when the product has none in that list.
     */
    fun applyPriceTypeToAll(lines: List<CartLine>, source: String, now: Long = System.currentTimeMillis()): List<CartLine> =
        lines.map { line ->
            if (!line.product.allowsPriceType) return@map line
            val price = line.product.listPrice(source) ?: line.product.price
            val custom = if (source == PriceSource.BASE) null else price
            line.copy(customPrice = custom, priceSource = source, lastUpdated = now)
        }

    /**
     * Web: `assignDiscountDetail(index, discount)` — the discount (base, without
     * taxes) is kept as manual for the current quantity, even 0 (saving 0 is how
     * the cashier takes the automatic discount off the line).
     */
    fun assignDiscount(lines: List<CartLine>, index: Int, discount: BigDecimal, input: ManualDiscountInput?, now: Long = System.currentTimeMillis()): List<CartLine> =
        lines.updateAt(index) { line ->
            line.copy(
                discount = discount.max(BigDecimal.ZERO),
                isEdited = true,
                manualDiscountQuantity = line.amount,
                manualInput = input,
                lastUpdated = now,
            )
        }

    /** Lines that can go to the payment screen (no empty quantities). */
    fun hasInvalidAmounts(lines: List<CartLine>): Boolean = lines.any { it.amount.signum() <= 0 || it.amountText.isEmpty() || it.amountText == "." }

    fun summary(lines: List<CartLine>, applyTip: Boolean): SaleMath.Summary =
        SaleMath.summary(lines.map { it.toMathLine() }, SaleMath.Options(applyTip = applyTip))

    private fun BigDecimal.toPlainAmount(): String =
        if (signum() == 0) "0" else stripTrailingZeros().toPlainString()

    private inline fun List<CartLine>.updateAt(index: Int, transform: (CartLine) -> CartLine): List<CartLine> {
        if (index !in indices) return this
        val copy = ArrayList(this)
        copy[index] = transform(this[index])
        return copy
    }
}
