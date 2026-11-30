package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Discount
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Port of `wanqara-10-front/src/modules/pos/components/Calculations.ts`
 * (automatic product / category / customer discounts).
 */
object Discounts {
    private val HUNDRED = BigDecimal(100)
    private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss")

    data class Best(val value: BigDecimal, val discount: Discount?)

    /** Web: `calculateDiscountByMultiple` ("every_to" + "porcentaje"). */
    fun byMultiple(unitPrice: BigDecimal, quantity: BigDecimal, promoQuantity: BigDecimal, percentage: BigDecimal): BigDecimal {
        if (promoQuantity.signum() == 0) return BigDecimal.ZERO
        val batches = quantity.divide(promoQuantity, 0, RoundingMode.FLOOR)
        val perBatch = promoQuantity * unitPrice * percentage.divide(HUNDRED)
        return perBatch * batches
    }

    /** Web: `calculatePercentageDiscount` ("from_to" + "porcentaje"). */
    fun percentageAboveMinimum(unitPrice: BigDecimal, quantity: BigDecimal, promoQuantity: BigDecimal, percentage: BigDecimal): BigDecimal =
        if (quantity >= promoQuantity) unitPrice * quantity * percentage.divide(HUNDRED) else BigDecimal.ZERO

    /** Web: `calculateFixedDiscountPerBatch` ("every_to" + "fijo"). */
    fun fixedPerBatch(quantity: BigDecimal, promoQuantity: BigDecimal, fixed: BigDecimal): BigDecimal {
        if (promoQuantity.signum() == 0) return BigDecimal.ZERO
        return quantity.divide(promoQuantity, 0, RoundingMode.FLOOR) * fixed
    }

    /** Web: `calculateFixedDiscountAboveMinimum` ("from_to" + "fijo"). */
    fun fixedAboveMinimum(quantity: BigDecimal, promoQuantity: BigDecimal, fixed: BigDecimal): BigDecimal =
        if (quantity >= promoQuantity) fixed else BigDecimal.ZERO

    /**
     * Web: `filterValidDiscounts` inside `applyBestDiscount`.
     * Like the web, the date is compared in UTC (`toISOString`) and the time and
     * weekday in local time.
     */
    fun isValidNow(discount: Discount, clock: Clock = Clock.systemDefaultZone()): Boolean {
        val currentDate = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString()
        val currentTime = LocalTime.now(clock).format(TIME)
        // dayjs().day(): 0 = Sunday ... 6 = Saturday
        val currentWeekday = (LocalDate.now(clock).dayOfWeek.value % 7).toString()

        val start = discount.startingDate
        val end = discount.endingDate
        val isValidDate = start.isNullOrEmpty() || end.isNullOrEmpty() ||
            (currentDate >= start && currentDate <= end)

        val startTime = discount.startingTime ?: ""
        val endTime = discount.endingTime ?: ""
        val isValidTime = if (start == end) {
            currentTime >= startTime && currentTime <= endTime
        } else if (startTime <= endTime) {
            currentTime >= startTime && currentTime <= endTime
        } else {
            // Spanning midnight
            currentTime >= startTime || currentTime <= endTime
        }

        val isValidWeekday = discount.weekdays.isEmpty() || discount.weekdays.contains(currentWeekday)
        return isValidDate && isValidTime && isValidWeekday
    }

    /** Web: `applyBestDiscount(unitPrice, quantity, allDiscounts)`. */
    fun best(
        unitPrice: BigDecimal,
        quantity: BigDecimal,
        discounts: List<Discount>,
        clock: Clock = Clock.systemDefaultZone(),
    ): Best {
        var best = Best(BigDecimal.ZERO, null)
        for (discount in discounts) {
            if (!isValidNow(discount, clock)) continue
            val promo = discount.quantity
            val value = discount.discount
            val calculated = when (discount.applicationMethod) {
                "every_to" -> when (discount.type) {
                    "fijo" -> fixedPerBatch(quantity, promo, value)
                    "porcentaje" -> byMultiple(unitPrice, quantity, promo, value)
                    else -> BigDecimal.ZERO
                }
                "from_to" -> when (discount.type) {
                    "fijo" -> fixedAboveMinimum(quantity, promo, value)
                    "porcentaje" -> percentageAboveMinimum(unitPrice, quantity, promo, value)
                    else -> BigDecimal.ZERO
                }
                "always" -> when (discount.type) {
                    "fijo" -> value
                    "porcentaje" -> unitPrice * value.divide(HUNDRED) * quantity
                    else -> BigDecimal.ZERO
                }
                else -> BigDecimal.ZERO
            }
            if (calculated > best.value) best = Best(calculated, discount)
        }
        return best
    }
}
