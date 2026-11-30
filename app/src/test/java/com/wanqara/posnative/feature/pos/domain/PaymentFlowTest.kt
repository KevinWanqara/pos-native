package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Payment
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PaymentFlowTest {
    private val cash = PaymentMethod("cash", "EFECTIVO", "01", "SIN UTILIZACION", true, "cash", null)
    private val transfer = PaymentMethod("tr", "TRANSFERENCIA", "20", "OTROS", false, "normal", null)
    private val card = PaymentMethod("card", "TARJETA", "19", "TARJETA", false, "card", null)
    private val methods = listOf(cash, transfer, card)

    @Test
    fun `cash is added with the pending amount`() {
        val plan = PaymentFlow.planAdd(cash, emptyList(), methods, BigDecimal("60.72"), false, null)
        plan as PaymentFlow.AddPlan.Append
        assertEquals("60.72", plan.payment.amountText)
        assertTrue(plan.openCashOptions)
    }

    @Test
    fun `the same method twice is a duplicate`() {
        val p = Payment("tr", "normal", "10")
        assertEquals(PaymentFlow.AddPlan.Duplicate, PaymentFlow.planAdd(transfer, listOf(p), methods, BigDecimal("60"), false, null))
    }

    @Test
    fun `non cash covering the total blocks more payments`() {
        val p = Payment("tr", "normal", "60")
        val plan = PaymentFlow.planAdd(cash, listOf(p), methods, BigDecimal("60"), false, null)
        assertEquals(PaymentFlow.MSG_NON_CASH_EXCEEDS, (plan as PaymentFlow.AddPlan.Error).message)
    }

    @Test
    fun `detailed card payments need the dialog`() {
        val plan = PaymentFlow.planAdd(card, emptyList(), methods, BigDecimal("60"), true, null)
        assertTrue(plan is PaymentFlow.AddPlan.Info)
    }

    @Test
    fun `change and money match`() {
        val v = PaymentFlow.validate(listOf(Payment("cash", "cash", "100")), methods, BigDecimal("60.72"))
        assertEquals(0, BigDecimal("39.28").compareTo(v.change))
        assertTrue(v.moneyMatch)
    }

    @Test
    fun `cash sent to the backend never exceeds the total`() {
        val adjusted = PaymentFlow.adjustForMutation(
            listOf(Payment("tr", "normal", "10"), Payment("cash", "cash", "100")), methods, BigDecimal("60.72"),
        )
        val cashAmount = adjusted.methods.first { it.paymentMethodId == "cash" }.amount
        assertEquals(0, BigDecimal("50.72").compareTo(cashAmount))
    }

    @Test
    fun `cash suggestions match the web examples`() {
        assertEquals(
            listOf("21.22", "21.25", "21.30", "21.50", "22.00", "25.00", "30.00", "40.00", "50.00"),
            PaymentFlow.cashSuggestions(BigDecimal("21.22")).map { it.toPlainString() },
        )
        assertEquals(
            listOf("116.21", "116.25", "116.30", "116.50", "117.00", "118.00", "120.00", "150.00"),
            PaymentFlow.cashSuggestions(BigDecimal("116.21")).map { it.toPlainString() },
        )
    }
}
