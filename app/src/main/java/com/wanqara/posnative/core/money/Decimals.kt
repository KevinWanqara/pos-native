package com.wanqara.posnative.core.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * BigDecimal helpers that reproduce the decimal.js behaviour the web POS relies on.
 *
 * Web: decimal.js `new Decimal(x)`, `.toFixed()`, `.toDecimalPlaces(dp, rm)`.
 * Native: [dec], [plain], [BigDecimal.dp].
 */

/** `new Decimal(value)` with the web's `normalizeDecimalValue` guard (null, "", NaN -> 0). */
fun dec(value: Any?): BigDecimal = when (value) {
    null -> BigDecimal.ZERO
    is BigDecimal -> value
    is Int -> BigDecimal(value)
    is Long -> BigDecimal(value)
    is Double -> if (value.isFinite()) BigDecimal(value.toString()) else BigDecimal.ZERO
    is Float -> if (value.isFinite()) BigDecimal(value.toString()) else BigDecimal.ZERO
    is Number -> BigDecimal(value.toString())
    is String -> value.trim().let { s ->
        if (s.isEmpty()) BigDecimal.ZERO else s.toBigDecimalOrNull() ?: BigDecimal.ZERO
    }
    else -> value.toString().toBigDecimalOrNull() ?: BigDecimal.ZERO
}

/** decimal.js `toDecimalPlaces(dp, rm)`. */
fun BigDecimal.dp(places: Int, mode: RoundingMode = RoundingMode.HALF_UP): BigDecimal =
    setScale(places, mode)

/**
 * decimal.js `toFixed()` without arguments: plain notation, no trailing zeros.
 * The backend's bcmath rejects exponent notation, so every decimal string that
 * goes into a payload goes through here.
 */
fun BigDecimal.plain(): String {
    if (signum() == 0) return "0"
    return stripTrailingZeros().toPlainString()
}

fun BigDecimal.max0(): BigDecimal = if (signum() < 0) BigDecimal.ZERO else this

/**
 * PHP float arithmetic, as used by the backend TaxService. The web reproduces it
 * with JS numbers; here Double gives the same IEEE-754 result.
 * `BigDecimal(Double.toString())` mirrors `new Decimal(number)` (shortest repr).
 */
fun backendFloat(value: Double): BigDecimal =
    if (value.isFinite()) BigDecimal(value.toString()) else BigDecimal.ZERO

// DecimalFormat is not thread-safe; one per thread avoids allocating on every recomposition.
private val currencyFormat = ThreadLocal.withInitial {
    DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
}

/** "$12.90" — same as the web `formatCurrency` (USD, 2 decimals). */
fun formatCurrency(value: BigDecimal): String {
    val format = currencyFormat.get()!!
    val rounded = value.setScale(2, RoundingMode.HALF_UP)
    return if (rounded.signum() < 0) "-$" + format.format(rounded.negate()) else "$" + format.format(rounded)
}

/** Quantity shown without useless zeros: 1, 0.5, 2.95. */
fun formatQuantity(value: BigDecimal): String = value.plain()
