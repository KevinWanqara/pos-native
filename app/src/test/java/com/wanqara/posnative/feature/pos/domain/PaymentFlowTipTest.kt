package com.wanqara.posnative.feature.pos.domain

import com.wanqara.posnative.feature.pos.domain.model.Payment
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** Restaurant "Propina Adicional" payment rules (web paymentFlow.ts / applyAdditionalTipAdjustment). */
class PaymentFlowTipTest {
    private val cash = PaymentMethod("cash", "EFECTIVO", "01", "SIN UTILIZACION", true, "cash", null)
    private val transfer = PaymentMethod("tr", "TRANSFERENCIA", "20", "OTROS", false, "normal", null)
    private val card = PaymentMethod("card", "TARJETA", "19", "TARJETA", false, "card", null)
    private val methods = listOf(cash, transfer, card)
    private val tip = BigDecimal("5")

    @Test
    fun `the first payment covers the total plus the tip`() {
        val plan = PaymentFlow.planAdd(transfer, emptyList(), methods, BigDecimal("20"), false, null, tip)
        assertEquals("25", (plan as PaymentFlow.AddPlan.Append).payment.amountText)
        assertFalse(plan.clearExisting)
    }

    @Test
    fun `only one non cash method with a tip`() {
        val plan = PaymentFlow.planAdd(card, listOf(Payment("tr", "normal", "10")), methods, BigDecimal("20"), false, null, tip)
        assertEquals(PaymentFlow.MSG_ONE_NON_CASH_WITH_TIP, (plan as PaymentFlow.AddPlan.Error).message)
    }

    @Test
    fun `cash with a tip replaces the previous payments`() {
        val plan = PaymentFlow.planAdd(cash, listOf(Payment("tr", "normal", "10")), methods, BigDecimal("20"), false, null, tip)
        plan as PaymentFlow.AddPlan.Append
        assertTrue(plan.clearExisting)
        assertEquals("25", plan.payment.amountText)
    }

    @Test
    fun `validation counts the tip`() {
        val v = PaymentFlow.validate(listOf(Payment("cash", "cash", "30")), methods, BigDecimal("20"), tip)
        assertEquals(0, BigDecimal("5").compareTo(v.change))
        assertTrue(v.moneyMatch)
    }

    @Test
    fun `the single non cash payment goes as the sale total`() {
        val adjusted = PaymentFlow.adjustForMutation(listOf(Payment("tr", "normal", "25")), methods, BigDecimal("25"))
        val tipped = PaymentFlow.applyTipAdjustment(adjusted, methods, BigDecimal("20"))
        assertEquals(0, BigDecimal("20").compareTo(tipped.methods.single().amount))
    }
}
