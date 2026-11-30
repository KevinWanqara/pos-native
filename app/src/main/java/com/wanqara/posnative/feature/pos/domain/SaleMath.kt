package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.core.money.backendFloat
import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.max0
import com.wanqara.posnative.core.money.plain
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Port of `wanqara-10-front/src/modules/pos/utils/saleMath.ts`.
 *
 * Same precision policy as the web (see saleMath.md):
 * - internal business values: 15 decimals, HALF_DOWN
 * - bcmath-style products/sums: truncated (DOWN) to 15 decimals
 * - tax amounts: PHP float arithmetic, normalized to 14 significant digits
 * - final document total: bcadd at 13 decimals, then HALF_UP to 2
 *
 * Combos (`comboSummaryMath.ts`) are taxed by their parts in the summary:
 * see [comboParts]. Their arithmetic follows decimal.js (20 significant digits).
 */
object SaleMath {
    const val POS_INTERNAL_DECIMALS = 15
    const val POS_TAX_DECIMALS = 14
    const val SALE_MATH_DISPLAY_DECIMALS = 2
    private const val BACKEND_TAX_SERVICE_SIGNIFICANT_DIGITS = 14
    private const val BACKEND_TAX_SERVICE_TOTAL_BC_DECIMALS = 13
    private val TAX_SIGNIFICANT = MathContext(BACKEND_TAX_SERVICE_SIGNIFICANT_DIGITS, RoundingMode.HALF_UP)
    private val HUNDRED = BigDecimal(100)
    private val TIP_RATE = BigDecimal("0.1")

    enum class DiscountOverflow { CAP, ZERO }

    /** Web: `SaleMathOptions` (only the knobs the POS uses). */
    data class Options(
        val applyTip: Boolean = false,
        val clampDiscountToGross: Boolean = false,
        val discountOverflow: DiscountOverflow = DiscountOverflow.CAP,
        val internalDecimals: Int = POS_INTERNAL_DECIMALS,
        val internalRounding: RoundingMode = RoundingMode.HALF_DOWN,
        val roundInternalValues: Boolean = true,
        val displayDecimals: Int = SALE_MATH_DISPLAY_DECIMALS,
        val displayRounding: RoundingMode = RoundingMode.HALF_UP,
        val totalDecimals: Int = SALE_MATH_DISPLAY_DECIMALS,
        val totalRounding: RoundingMode = RoundingMode.HALF_UP,
    )

    val DEFAULT = Options()

    /** Web: `SaleMathLineLike` — what a line needs for the math. */
    data class Line(
        val amount: BigDecimal,
        val price: BigDecimal,
        val discount: BigDecimal,
        val taxRates: List<BigDecimal>,
        /** A combo's parts (web `product.product_relations`); null for any other line. */
        val comboParts: List<ComboPart>? = null,
    )

    /** One part of a combo: its base for one combo, its quantity per combo and its partner's tax rates. */
    data class ComboPart(val base: BigDecimal, val amount: BigDecimal, val taxRates: List<BigDecimal>)

    /** Web: `ComboSummaryPart` (comboSummaryMath.ts) — one part as the summary charges it. */
    data class ComboPartAmounts(
        val quantity: BigDecimal,
        val gross: BigDecimal,
        val discount: BigDecimal,
        val subtotal: BigDecimal,
        val primaryRate: BigDecimal,
        val taxes: List<Pair<BigDecimal, BigDecimal>>,
        val tax: BigDecimal,
        val total: BigDecimal,
    )

    /** Web: `PosDetailAmounts`. */
    data class LineAmounts(
        val combinedTaxRate: BigDecimal,
        val discount: BigDecimal,
        val taxValue: BigDecimal,
        val taxedDiscount: BigDecimal,
        val taxedPrice: BigDecimal,
        val taxedTotal: BigDecimal,
        val total: BigDecimal,
    ) {
        companion object {
            val ZERO = LineAmounts(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            )
        }
    }

    data class RateSubtotal(val rate: String, val subtotal: String)
    data class RateIva(val rate: String, val iva: String)

    /** Web: `Summary` (decimal strings, ready for the payload). */
    data class Summary(
        val discount: String,
        val subtotal: String,
        val subtotalRate: List<RateSubtotal>,
        val ivaRate: List<RateIva>,
        val tip: String?,
        val total: String,
    ) {
        val totalDecimal: BigDecimal get() = dec(total)
        val subtotalDecimal: BigDecimal get() = dec(subtotal)
        val taxDecimal: BigDecimal get() = ivaRate.fold(BigDecimal.ZERO) { s, r -> s + dec(r.iva) }

        companion object {
            val EMPTY = Summary("0", "0", emptyList(), emptyList(), null, "0")
        }
    }

    // ── rounding primitives ────────────────────────────────────────────────

    /** Web: `roundSaleMathDecimal`. */
    fun roundInternal(value: BigDecimal, o: Options = DEFAULT): BigDecimal =
        if (!o.roundInternalValues) value else value.setScale(o.internalDecimals, o.internalRounding)

    /** Web: `roundSaleMathDisplayDecimal`. */
    fun roundDisplay(value: BigDecimal, o: Options = DEFAULT): BigDecimal =
        value.setScale(o.displayDecimals, o.displayRounding)

    /** Web: `roundSaleMathTotalDecimal`. */
    fun roundTotal(value: BigDecimal, o: Options = DEFAULT): BigDecimal =
        value.setScale(o.totalDecimals, o.totalRounding)

    /** Web: `bcmulSaleMathDecimal` (bcmath truncates). */
    private fun bcmul(a: BigDecimal, b: BigDecimal, o: Options): BigDecimal {
        val product = a.multiply(b)
        return if (!o.roundInternalValues) product else product.setScale(o.internalDecimals, RoundingMode.DOWN)
    }

    /** Web: `bcaddSaleMathDecimal`. */
    private fun bcadd(a: BigDecimal, b: BigDecimal, o: Options): BigDecimal {
        val sum = a.add(b)
        return if (!o.roundInternalValues) sum else sum.setScale(o.internalDecimals, RoundingMode.DOWN)
    }

    /** Web: `bcaddScaleDecimal`. */
    private fun bcaddScale(a: BigDecimal, b: BigDecimal, scale: Int): BigDecimal =
        a.add(b).setScale(scale, RoundingMode.DOWN)

    /** Web: `calculateBackendTaxDetailAmount` — PHP `(floatval(rate) * floatval(base)) / 100`. */
    private fun backendTaxDetail(base: BigDecimal, rate: BigDecimal): BigDecimal =
        backendFloat((rate.toDouble() * base.toDouble()) / 100.0)

    /** Web: `addBackendFloatDecimals`. */
    private fun addBackendFloat(a: BigDecimal, b: BigDecimal): BigDecimal =
        backendFloat(a.toDouble() + b.toDouble())

    /** Web: `normalizeBackendTaxServiceAmount`. */
    private fun normalizeTaxAmount(value: BigDecimal): BigDecimal =
        if (value.signum() == 0) BigDecimal.ZERO else value.round(TAX_SIGNIFICANT)

    /** Web: `addBackendTaxServiceAmount`. */
    private fun addTaxServiceAmount(left: BigDecimal, right: BigDecimal, o: Options): BigDecimal =
        bcadd(left, normalizeTaxAmount(right), o)

    /** Web: `sumBackendTaxServiceAmounts`. */
    private fun sumTaxServiceAmounts(rates: List<BigDecimal>, base: BigDecimal, o: Options): BigDecimal =
        rates.fold(BigDecimal.ZERO) { sum, rate -> addTaxServiceAmount(sum, backendTaxDetail(base, rate), o) }

    /** Web: `calcBackendTaxServiceTotal` (TaxService::calcTotalModelBc). */
    private fun backendTotal(subtotal: BigDecimal, taxAmount: BigDecimal, tip: BigDecimal): BigDecimal =
        bcaddScale(
            bcaddScale(subtotal, tip, BACKEND_TAX_SERVICE_TOTAL_BC_DECIMALS),
            taxAmount,
            BACKEND_TAX_SERVICE_TOTAL_BC_DECIMALS,
        )

    /** Web: `getCombinedTaxRateDecimal`. */
    fun combinedTaxRate(rates: List<BigDecimal>): BigDecimal =
        rates.fold(BigDecimal.ZERO) { s, r -> s + r }

    /** Web: `getPrimaryTaxRateDecimal`. */
    fun primaryTaxRate(rates: List<BigDecimal>): BigDecimal = rates.firstOrNull() ?: BigDecimal.ZERO

    // ── line math ──────────────────────────────────────────────────────────

    /** Web: `clampSaleLineDiscount`. */
    fun clampLineDiscount(line: Line, o: Options = DEFAULT): BigDecimal {
        val normalizedDiscount = roundInternal(line.discount, o).max0()
        val grossTotal = bcmul(line.price, line.amount, o).max0()
        if (normalizedDiscount > grossTotal) {
            return if (o.discountOverflow == DiscountOverflow.ZERO) BigDecimal.ZERO else grossTotal
        }
        return normalizedDiscount
    }

    /** Web: `calculateSalePercentageDiscount`. */
    fun percentageDiscount(price: BigDecimal, amount: BigDecimal, percentage: BigDecimal, o: Options = DEFAULT): BigDecimal =
        roundInternal(price * amount * percentage.divide(HUNDRED), o)

    /** Web: `calculateSaleLineAmounts` / `calculateNormalizedDetailAmounts`. */
    fun lineAmounts(line: Line, o: Options = DEFAULT): LineAmounts {
        val normalizedDiscount =
            if (o.clampDiscountToGross) clampLineDiscount(line, o) else roundInternal(line.discount, o)
        val normalizedTotal = roundInternal(bcmul(line.price, line.amount, o) - normalizedDiscount, o)
        val combined = combinedTaxRate(line.taxRates)
        val taxFactor = combined.divide(HUNDRED) + BigDecimal.ONE

        // Backend TaxService::getTaxDetail uses PHP float arithmetic.
        val rawTaxValue = line.taxRates.fold(BigDecimal.ZERO) { sum, rate ->
            addBackendFloat(sum, backendTaxDetail(normalizedTotal, rate))
        }
        val taxedTotalTaxValue = sumTaxServiceAmounts(line.taxRates, normalizedTotal, o)

        return LineAmounts(
            combinedTaxRate = combined,
            discount = normalizedDiscount,
            taxValue = rawTaxValue,
            taxedDiscount = roundInternal(normalizedDiscount * taxFactor, o),
            taxedPrice = roundInternal(line.price * taxFactor, o),
            taxedTotal = bcadd(normalizedTotal, taxedTotalTaxValue, o),
            total = normalizedTotal,
        )
    }

    /** Web: `calculateSaleRowTaxedPrice` — unit price with taxes, for display. */
    fun taxedUnitPrice(price: BigDecimal, taxRates: List<BigDecimal>, o: Options = DEFAULT): BigDecimal =
        roundDisplay(lineAmounts(Line(BigDecimal.ONE, price, BigDecimal.ZERO, taxRates), o).taxedPrice, o)

    // ── summary ────────────────────────────────────────────────────────────

    /** Web: `normalizeSummaryLineDiscount`. */
    private fun summaryLineDiscount(line: Line, o: Options): BigDecimal =
        if (o.clampDiscountToGross) clampLineDiscount(line, o) else roundInternal(line.discount, o)

    private fun rateKey(rate: BigDecimal): String =
        // decimal.js: toDecimalPlaces(2).toString() -> "15", "0", "12.5"
        rate.setScale(2, RoundingMode.HALF_UP).plain()

    /** Web: `buildSaleSummary` / `buildPosSummary(details, applyTip)`. */
    fun summary(lines: List<Line>, o: Options = DEFAULT): Summary {
        val subtotalRate = LinkedHashMap<String, BigDecimal>()
        val ivaRate = LinkedHashMap<String, BigDecimal>()
        var discountSum = BigDecimal.ZERO
        var subtotalSum = BigDecimal.ZERO
        var totalTax = BigDecimal.ZERO

        for (line in lines) {
            val normalizedDiscount = summaryLineDiscount(line, o)
            val normalizedTotal = lineAmounts(line, o).total
            discountSum += normalizedDiscount
            subtotalSum += normalizedTotal

            // Web: appendComboSummaryBuckets — a combo is taxed by its parts.
            val combo = line.comboParts?.takeIf { it.isNotEmpty() }
            if (combo != null) {
                var comboTax = BigDecimal.ZERO
                for (part in splitCombo(line, combo, normalizedDiscount, o)) {
                    val key = rateKey(part.primaryRate)
                    subtotalRate[key] = roundInternal((subtotalRate[key] ?: BigDecimal.ZERO) + part.subtotal, o)
                    for ((rate, tax) in part.taxes) {
                        val k = rateKey(rate)
                        ivaRate[k] = roundComboTax((ivaRate[k] ?: BigDecimal.ZERO) + tax, o)
                        comboTax = roundComboTax(comboTax + tax, o)
                    }
                }
                totalTax += comboTax
                continue
            }

            val primaryKey = rateKey(primaryTaxRate(line.taxRates))
            subtotalRate[primaryKey] = roundInternal(
                (subtotalRate[primaryKey] ?: BigDecimal.ZERO) + normalizedTotal, o,
            )

            for (rate in line.taxRates) {
                val lineTax = backendTaxDetail(normalizedTotal, rate)
                val key = rateKey(rate)
                ivaRate[key] = addTaxServiceAmount(ivaRate[key] ?: BigDecimal.ZERO, lineTax, o)
                totalTax = addTaxServiceAmount(totalTax, lineTax, o)
            }
        }

        discountSum = roundInternal(discountSum, o)
        subtotalSum = roundInternal(subtotalSum, o)
        val tip = if (o.applyTip) roundInternal(subtotalSum * TIP_RATE, o) else BigDecimal.ZERO
        val total = backendTotal(subtotalSum, totalTax, normalizeTaxAmount(tip))

        return Summary(
            discount = discountSum.plain(),
            subtotal = subtotalSum.plain(),
            subtotalRate = subtotalRate.map { (rate, sub) -> RateSubtotal(rate, roundInternal(sub, o).plain()) },
            ivaRate = ivaRate.map { (rate, iva) -> RateIva(rate, iva.plain()) },
            tip = if (o.applyTip) tip.plain() else null,
            total = roundTotal(total, o).plain(),
        )
    }

    // ── combos (web: utils/comboSummaryMath.ts) ────────────────────────────

    /** decimal.js default arithmetic: 20 significant digits, ROUND_HALF_UP. */
    private val JS = MathContext(20, RoundingMode.HALF_UP)

    /** Web: `roundComboSummaryTaxDecimal` (14 decimals, internal rounding). */
    private fun roundComboTax(value: BigDecimal, o: Options): BigDecimal =
        if (!o.roundInternalValues) value else value.setScale(POS_TAX_DECIMALS, o.internalRounding)

    /**
     * Web: `buildPosComboParts` / `splitComboSummaryParts`. Each part's base
     * times the line quantity, less its share of the line discount (in
     * proportion to its gross), taxed at each of its partner's rates.
     * Null for a line that is not a combo.
     */
    fun comboParts(line: Line, o: Options = DEFAULT): List<ComboPartAmounts>? {
        val parts = line.comboParts?.takeIf { it.isNotEmpty() } ?: return null
        return splitCombo(line, parts, summaryLineDiscount(line, o), o)
    }

    private fun splitCombo(line: Line, parts: List<ComboPart>, normalizedDiscount: BigDecimal, o: Options): List<ComboPartAmounts> {
        val lineAmount = line.amount
        val lineGross = roundInternal(line.price.multiply(lineAmount, JS), o)
        val grossTotals = parts.map { roundInternal(it.base.multiply(lineAmount, JS), o) }
        val grossSum = roundInternal(grossTotals.fold(BigDecimal.ZERO, BigDecimal::add), o)
        val discountBase = if (lineGross.signum() > 0) lineGross else grossSum
        return parts.mapIndexed { i, part ->
            val gross = grossTotals[i]
            val discount = if (discountBase.signum() > 0) {
                roundInternal(normalizedDiscount.multiply(gross.divide(discountBase, JS), JS), o)
            } else BigDecimal.ZERO
            val subtotal = roundInternal(gross - discount, o)
            val taxes = part.taxRates.map { rate -> rate to roundComboTax(subtotal.multiply(rate, JS).divide(HUNDRED, JS), o) }
            val tax = taxes.fold(BigDecimal.ZERO) { s, t -> s + t.second }
            ComboPartAmounts(
                quantity = part.amount * lineAmount,
                gross = gross,
                discount = discount,
                subtotal = subtotal,
                primaryRate = part.taxRates.firstOrNull() ?: BigDecimal.ZERO,
                taxes = taxes,
                tax = tax,
                total = subtotal + tax,
            )
        }
    }

    // ── payload serialization ──────────────────────────────────────────────

    /** Web: `saleMathDecimalString` — internal precision, plain notation. */
    fun decimalString(value: BigDecimal, o: Options = DEFAULT): String = roundInternal(value, o).plain()

    /** Web: `saleMathDisplayDecimalString`. */
    fun displayDecimalString(value: BigDecimal, o: Options = DEFAULT): String = roundDisplay(value, o).plain()

    /** Web: `saleMathTotalDecimalString`. */
    fun totalDecimalString(value: BigDecimal, o: Options = DEFAULT): String = roundTotal(value, o).plain()
}
