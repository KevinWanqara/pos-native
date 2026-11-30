package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import com.wanqara.posnative.feature.pos.domain.model.Product
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * The math behind the "Opciones del Producto" dialog. Pure functions so the
 * rules can be unit tested without the UI.
 *
 * Web: salePanel/selectedProductOptions.vue, utils/productOptionsTotals.ts,
 * utils/detailPricing.ts `exactProductPriceType`, usePriceTypeApplication.ts.
 */
object ProductOptions {
    private val HUNDRED = BigDecimal(100)
    /** decimal.js default arithmetic: 20 significant digits, ROUND_HALF_UP. */
    private val JS = MathContext(20, RoundingMode.HALF_UP)
    /** Web: DISCOUNT_INPUT_DECIMALS / DISCOUNT_MATCH_DECIMALS. */
    private const val DISCOUNT_INPUT_DECIMALS = 4

    /** Web: `taxRate` = product.taxes[0].rate / 100. */
    private fun factor(ratePercent: BigDecimal): BigDecimal = ratePercent.divide(HUNDRED, JS) + BigDecimal.ONE

    fun parse(text: String): BigDecimal? = text.trim().takeIf { it.isNotEmpty() }?.toBigDecimalOrNull()

    /** Web: `calculateTaxedPrice()` — base × (1 + rate), 2 decimals. */
    fun taxedPrice(base: BigDecimal, ratePercent: BigDecimal): BigDecimal =
        base.multiply(factor(ratePercent), JS).setScale(2, RoundingMode.HALF_UP)

    /** Web: `calculateBasePrice()` — taxed / (1 + rate), 13 decimals. */
    fun basePrice(taxed: BigDecimal, ratePercent: BigDecimal): BigDecimal =
        taxed.divide(factor(ratePercent), JS).setScale(13, RoundingMode.HALF_UP)

    /** Web: `toBasePriceString` — the typed price kept with 13 decimals. */
    fun basePriceForSave(price: BigDecimal): BigDecimal = price.setScale(13, RoundingMode.HALF_UP)

    /**
     * Web: `isDiscountValid` — a percentage between 0 and 100; a fixed amount
     * (typed with taxes) up to the product's price × quantity, taxed, 2 decimals.
     */
    fun isDiscountValid(isPercentage: Boolean, value: BigDecimal, catalogPrice: BigDecimal, amount: BigDecimal, ratePercent: BigDecimal): Boolean {
        if (value.signum() < 0) return false
        if (isPercentage) return value <= HUNDRED
        val max = catalogPrice.multiply(amount, JS).multiply(factor(ratePercent), JS).setScale(2, RoundingMode.HALF_UP)
        return value <= max
    }

    /** Web: `validateDiscount()` (Porcentaje) — price × quantity × pct / 100, 13 decimals. */
    fun percentageDiscount(linePrice: BigDecimal, amount: BigDecimal, percent: BigDecimal): BigDecimal =
        linePrice.multiply(amount, JS).multiply(percent.divide(HUNDRED, JS), JS).setScale(13, RoundingMode.HALF_UP)

    /** Web: `validateDiscount()` (Fijo) — the typed amount has taxes; the line keeps the base. */
    fun fixedDiscount(typed: BigDecimal, ratePercent: BigDecimal): BigDecimal =
        if (ratePercent.signum() > 0) typed.divide(factor(ratePercent), JS).setScale(13, RoundingMode.HALF_UP) else typed

    /** Web: `isSameDiscountAmount` (4 decimals). */
    fun sameDiscount(a: BigDecimal, b: BigDecimal): Boolean =
        a.setScale(DISCOUNT_INPUT_DECIMALS, RoundingMode.HALF_UP).compareTo(b.setScale(DISCOUNT_INPUT_DECIMALS, RoundingMode.HALF_UP)) == 0

    /**
     * What "Descuento" opens with. Web: `getManualDiscountInputForDetail` (what
     * the cashier typed last time, while the line still carries that amount),
     * else the line's discount as a percentage of price × quantity, 4 decimals.
     */
    fun initialDiscount(line: CartLine): ManualDiscountInput {
        val saved = line.manualInput
        if (saved != null && line.discount.signum() != 0 && sameDiscount(saved.discount, line.discount)) return saved
        val base = line.price.multiply(line.amount, JS)
        val pct = if (base.signum() > 0) {
            line.discount.divide(base, JS).multiply(HUNDRED, JS).setScale(DISCOUNT_INPUT_DECIMALS, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO
        return ManualDiscountInput(isPercentage = true, value = pct.toPlainText(), discount = line.discount)
    }

    data class Totals(val discount: BigDecimal, val subtotal: BigDecimal, val total: BigDecimal)

    /**
     * Web: `previewProductOptionsTotals` — the line as it will be once saved:
     * a fixed discount is shown as typed (with taxes).
     */
    fun preview(amount: BigDecimal, price: BigDecimal, discount: BigDecimal, isPercentage: Boolean, ratePercent: BigDecimal): Totals {
        val subtotal = amount.multiply(price, JS)
        val taxMultiplier = factor(ratePercent)
        val discountAmount = if (isPercentage) discount.divide(HUNDRED, JS).multiply(subtotal, JS) else discount.divide(taxMultiplier, JS)
        val untaxed = subtotal - discountAmount
        return Totals(
            discount = if (isPercentage) discountAmount else discount,
            subtotal = untaxed.max(BigDecimal.ZERO),
            total = untaxed.multiply(taxMultiplier, JS).max(BigDecimal.ZERO),
        )
    }

    /** Web: `summarizeComboDetail` — a combo as the sale summary taxes it (by its parts). */
    data class ComboTotals(val price: BigDecimal, val taxedPrice: BigDecimal, val discount: BigDecimal, val subtotal: BigDecimal, val tax: BigDecimal, val total: BigDecimal)

    fun comboTotals(line: CartLine): ComboTotals? {
        val parts = line.comboParts() ?: return null
        val unit = SaleMath.summary(listOf(SaleMath.Line(BigDecimal.ONE, line.price, BigDecimal.ZERO, line.product.taxRates, parts)))
        val whole = SaleMath.summary(listOf(line.toMathLine()))
        return ComboTotals(
            price = line.price,
            taxedPrice = line.price + unit.taxDecimal,
            discount = BigDecimal(whole.discount),
            subtotal = whole.subtotalDecimal,
            tax = whole.taxDecimal,
            total = whole.totalDecimal,
        )
    }

    /**
     * Web: `exactProductPriceType(product, price, preferred)` — the list whose
     * price equals [price] exactly, the preferred one first; null for a typed price.
     */
    fun exactPriceType(product: Product, price: BigDecimal?, preferred: String?): String? {
        if (price == null) return null
        val matches = PriceSource.LISTS.filter { source -> product.listPrice(source)?.compareTo(price) == 0 }
        return matches.firstOrNull { it == preferred } ?: matches.firstOrNull()
    }

    /** Web: priceTypeModal.vue counters — how many lines carry each list (lines that allow price types). */
    fun countWithList(lines: List<CartLine>, source: String): Int = lines.count { l ->
        l.product.allowsPriceType && (source == PriceSource.BASE || l.product.listPrice(source) != null)
    }

    /** Web: usePriceTypeApplication `hasAlternativePrices`. */
    fun hasAlternativePrices(lines: List<CartLine>): Boolean =
        countWithList(lines, PriceSource.A) + countWithList(lines, PriceSource.B) + countWithList(lines, PriceSource.C) > 0

    /**
     * Web: calculations.ts `calculateComboTaxedPrice` over the line's combo, for
     * the row: each part's price × quantity, taxed at its partner's first rate.
     * Under a recharge the parts were raised (`priceDetailRelations`), so each
     * part's price × quantity is its base × multiplier.
     */
    fun comboTaxedUnitPrice(line: CartLine): BigDecimal {
        if (line.multiplier.compareTo(BigDecimal.ONE) == 0) return line.product.comboTaxedPrice
        return line.product.relations.fold(BigDecimal.ZERO) { s, r ->
            val sub = r.baseValue.multiply(line.multiplier, JS)
            val rate = r.partnerTaxRates.firstOrNull() ?: BigDecimal.ZERO
            s + sub + sub.multiply(rate, JS).divide(HUNDRED, JS)
        }
    }

    fun BigDecimal.toPlainText(): String = if (signum() == 0) "0" else stripTrailingZeros().toPlainString()
}
