package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.max0
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.Payment
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Port of `wanqara-10-front/src/modules/pos/utils/paymentFlow.ts`. The
 * restaurant POS passes its additional tip (Propina Adicional); the commerce
 * POS leaves it at 0. Same messages as the web.
 */
object PaymentFlow {

    /** Web: `PaymentMethodsType` (const/paymentMethodsEnum.ts). */
    object Type {
        const val CASH = "cash"
        const val NORMAL = "normal"
        const val PETTY_CASH = "petty_cash"
        const val BANK = "bank"
        const val RECEIVED_CHECK = "received_check"
        const val CARD = "card"
        const val ACCOUNTS_RECEIVABLE = "accounts_receivable"
    }

    const val MSG_NON_CASH_EXCEEDS = "Los pagos que no son en efectivo no pueden exceder el total de la venta."
    const val MSG_CASH_NOT_NEEDED = "No se puede agregar efectivo. Los pagos que no son en efectivo ya cubren el total de la venta."
    const val MSG_FINAL_CONSUMER_RECEIVABLE = "El consumidor final no puede tener cuenta por cobrar."
    const val MSG_NOTHING_PENDING = "No hay montos pendientes."
    const val MSG_NEEDS_DETAIL =
        "Este método de pago necesita datos adicionales y aún no está disponible en el prototipo nativo."
    const val MSG_ONE_NON_CASH_WITH_TIP =
        "Solo se permite un método de pago que no sea en efectivo cuando hay propina adicional."
    const val MSG_TIP_CLEARED_PAYMENTS = "Se han eliminado los pagos anteriores debido a la propina adicional."

    /** Web: `isCashMethod`. */
    fun isCash(method: PaymentMethod?): Boolean = method != null && (method.isCash || method.type == Type.CASH)

    private fun methodOf(methods: List<PaymentMethod>, id: String) = methods.firstOrNull { it.id == id }

    fun amountOf(payment: Payment): BigDecimal = dec(payment.amountText)

    /** Web: `sumNonCashPayments`. */
    fun sumNonCash(payments: List<Payment>, methods: List<PaymentMethod>): BigDecimal =
        payments.filter { p -> methodOf(methods, p.paymentMethodId)?.let { !isCash(it) } == true }
            .fold(BigDecimal.ZERO) { acc, p -> acc + amountOf(p) }

    /** Web: `sumCashPayments`. */
    fun sumCash(payments: List<Payment>, methods: List<PaymentMethod>): BigDecimal =
        payments.filter { p -> isCash(methodOf(methods, p.paymentMethodId)) }
            .fold(BigDecimal.ZERO) { acc, p -> acc + amountOf(p) }

    /** Web: `computeSaleTarget` — the sale total plus the restaurant additional tip. */
    fun saleTarget(total: BigDecimal, additionalTip: BigDecimal = BigDecimal.ZERO): BigDecimal = total + additionalTip

    sealed interface AddPlan {
        /** [clearExisting]: with an additional tip, cash replaces the previous payments. */
        data class Append(val payment: Payment, val openCashOptions: Boolean, val clearExisting: Boolean = false) : AddPlan
        data class Error(val message: String) : AddPlan
        data class Info(val message: String) : AddPlan
        data object Duplicate : AddPlan
    }

    /**
     * Web: `planAddPaymentMethod`. Decides what tapping a payment method card does.
     * Detailed payment dialogs (bank, card, cheque, petty cash, receivable) are
     * not ported yet: those methods answer with [MSG_NEEDS_DETAIL].
     */
    fun planAdd(
        method: PaymentMethod,
        payments: List<Payment>,
        methods: List<PaymentMethod>,
        total: BigDecimal,
        usesDetailedPayment: Boolean,
        customer: Customer?,
        additionalTip: BigDecimal = BigDecimal.ZERO,
    ): AddPlan {
        val hasTip = additionalTip.signum() != 0
        // With an additional tip only one non-cash payment method is allowed.
        if (hasTip && !isCash(method) && payments.any { p -> methodOf(methods, p.paymentMethodId)?.let { !isCash(it) } == true }) {
            return AddPlan.Error(MSG_ONE_NON_CASH_WITH_TIP)
        }
        // With an additional tip, adding cash replaces every previous payment.
        val clearExisting = hasTip && isCash(method) && payments.isNotEmpty()
        @Suppress("NAME_SHADOWING")
        val payments = if (clearExisting) emptyList() else payments
        val totalNonCash = sumNonCash(payments, methods)
        val totalPaid = totalNonCash + sumCash(payments, methods)

        if (payments.isNotEmpty() && totalNonCash >= total.setScale(2, RoundingMode.HALF_UP)) {
            return AddPlan.Error(MSG_NON_CASH_EXCEEDS)
        }
        if (isCash(method)) {
            if (totalNonCash >= saleTarget(total, additionalTip) && payments.isNotEmpty()) {
                return AddPlan.Error(MSG_CASH_NOT_NEEDED)
            }
        }
        if (method.type == Type.ACCOUNTS_RECEIVABLE) {
            if (customer?.isFinalConsumer == true) return AddPlan.Error(MSG_FINAL_CONSUMER_RECEIVABLE)
            if (total.compareTo(totalPaid) == 0) return AddPlan.Info(MSG_NOTHING_PENDING)
            return AddPlan.Info(MSG_NEEDS_DETAIL)
        }
        if (usesDetailedPayment && method.type in setOf(Type.BANK, Type.RECEIVED_CHECK, Type.CARD, Type.PETTY_CASH)) {
            return AddPlan.Info(MSG_NEEDS_DETAIL)
        }
        if (payments.any { it.paymentMethodId == method.id }) return AddPlan.Duplicate

        val amount = (saleTarget(total, additionalTip) - totalPaid).max0()
        return AddPlan.Append(
            Payment(
                paymentMethodId = method.id,
                paymentMethodType = method.type ?: "",
                amountText = amount.plain(),
            ),
            openCashOptions = method.isCash,
            clearExisting = clearExisting,
        )
    }

    data class Validation(
        val received: BigDecimal,
        val change: BigDecimal,
        val nonCashExceedsTotal: Boolean,
        val moneyMatch: Boolean,
        val pending: BigDecimal,
    )

    /** Web: `computePaymentValidation` + the `pendingToPay` computed. */
    fun validate(payments: List<Payment>, methods: List<PaymentMethod>, total: BigDecimal, additionalTip: BigDecimal = BigDecimal.ZERO): Validation {
        val nonCash = sumNonCash(payments, methods)
        val cash = sumCash(payments, methods)
        val target = saleTarget(total, additionalTip).setScale(2, RoundingMode.HALF_UP)
        val received = nonCash + cash
        val change = (received - target).setScale(2, RoundingMode.HALF_UP).max0()
        val nonCashExceeds = nonCash > target
        val delivered = payments.fold(BigDecimal.ZERO) { acc, p -> acc + amountOf(p) }
        val pending = (target - delivered).setScale(2, RoundingMode.HALF_UP)
        return Validation(
            received = received,
            change = change,
            nonCashExceedsTotal = nonCashExceeds,
            moneyMatch = !nonCashExceeds && received >= target,
            pending = pending,
        )
    }

    /** What goes in the payload for one payment method. Web: `mapPaymentsToSelectedMethods`. */
    data class SelectedMethod(val method: PaymentMethod?, val paymentMethodId: String, val amount: BigDecimal)

    data class AdjustedPayments(
        val payments: List<Pair<Payment, BigDecimal>>,
        val methods: List<SelectedMethod>,
    )

    /**
     * Web: `adjustCashPaymentsForMutation`. The first cash method absorbs what the
     * non-cash methods do not cover; the excess becomes change and never reaches
     * the backend.
     */
    fun adjustForMutation(payments: List<Payment>, methods: List<PaymentMethod>, total: BigDecimal): AdjustedPayments {
        val unique = payments.associateBy { it.paymentMethodId }.values.toList() // dedupePaymentsByMethodId
        val selected = unique.map { p -> SelectedMethod(methodOf(methods, p.paymentMethodId), p.paymentMethodId, amountOf(p)) }
        val cashIds = selected.filter { it.method?.isCash == true }.map { it.paymentMethodId }
        if (cashIds.isEmpty()) {
            return AdjustedPayments(unique.map { it to amountOf(it) }, selected)
        }
        val nonCashAmount = selected.filter { it.method?.isCash != true }.fold(BigDecimal.ZERO) { s, m -> s + m.amount }
        val remainingForCash = (total - nonCashAmount).max0()

        val adjusted = HashMap<String, BigDecimal>()
        cashIds.forEachIndexed { index, id ->
            val original = selected.first { it.paymentMethodId == id }.amount
            adjusted[id] = if (remainingForCash.signum() > 0) {
                val forThis = if (index == 0) remainingForCash else BigDecimal.ZERO
                if (original > forThis) forThis.setScale(2, RoundingMode.HALF_UP) else original.setScale(2, RoundingMode.HALF_UP)
            } else BigDecimal.ZERO
        }
        return AdjustedPayments(
            payments = unique.map { p -> p to (adjusted[p.paymentMethodId] ?: amountOf(p)) },
            methods = selected.map { m -> adjusted[m.paymentMethodId]?.let { m.copy(amount = it) } ?: m },
        )
    }

    /**
     * Web: `applyAdditionalTipAdjustment` (restaurant). With an additional tip
     * and exactly one non-cash payment, that payment goes as the sale total:
     * the backend charges the tip on top.
     */
    fun applyTipAdjustment(adjusted: AdjustedPayments, methods: List<PaymentMethod>, total: BigDecimal): AdjustedPayments {
        val nonCashIds = adjusted.payments.map { it.first }
            .filter { p -> methodOf(methods, p.paymentMethodId)?.let { !isCash(it) } == true }
            .map { it.paymentMethodId }
        if (nonCashIds.size != 1) return adjusted
        val id = nonCashIds.single()
        return AdjustedPayments(
            payments = adjusted.payments.map { (p, amount) -> p to if (p.paymentMethodId == id) total else amount },
            methods = adjusted.methods.map { m -> if (m.paymentMethodId == id) m.copy(amount = total) else m },
        )
    }

    private val COIN_STEPS = longArrayOf(5, 10, 25, 50, 100)
    private val BILL_DENOMS = longArrayOf(100, 200, 500, 1000, 2000, 5000)
    private const val MAX_CHANGE = 5000L
    private const val MAX_COIN_CHANGE = 99L

    /**
     * Web: `sugerirPagos` (utils/cashOptions.ts), used by cashOptionsSelector.vue.
     * sugerirPagos(21.22) -> [21.22, 21.25, 21.30, 21.50, 22, 25, 30, 40, 50]
     */
    fun cashSuggestions(total: BigDecimal): List<BigDecimal> {
        if (total.signum() < 0) return emptyList()
        val cents = total.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        val suggestions = sortedSetOf(cents)
        for (step in COIN_STEPS) {
            val next = ceilTo(cents, step)
            if (next > cents && next - cents <= MAX_COIN_CHANGE) suggestions.add(next)
        }
        for (bill in BILL_DENOMS) {
            val next = ceilTo(cents, bill)
            if (next > cents && next - cents <= MAX_CHANGE) suggestions.add(next)
        }
        return suggestions.map { BigDecimal.valueOf(it, 2) }
    }

    private fun ceilTo(value: Long, step: Long): Long = ((value + step - 1) / step) * step
}
