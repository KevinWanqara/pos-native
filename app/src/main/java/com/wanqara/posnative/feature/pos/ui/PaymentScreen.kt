package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.R
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.CompactField
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.feature.pos.domain.PaymentFlow
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Web: `modules/pos/components/payments/paymentMethodsView.vue` with its top bar,
 * `paymentMethodsList` cards, the selected-methods card, cash suggestions
 * (`sugerirPagos`) and the Imprimir Ticket / Abrir Gaveta toggles.
 * F4 on the cash card adds cash; F4 again (or Enter) finishes the sale.
 */
@Composable
fun PaymentScreen(vm: PosViewModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // Phones: web paymentMethodsView "MÉTODOS (n)" / "RESUMEN" switch.
    var showSummary by remember { mutableStateOf(vm.payments.isNotEmpty()) }
    Column(
        Modifier
            .fillMaxSize()
            .background(WqColors.PanelGrey)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.F4 -> {
                        val cash = vm.paymentMethods.firstOrNull { PaymentFlow.isCash(it) }
                        if (vm.payments.isEmpty() && cash != null) { vm.addPayment(cash); showSummary = true } else vm.saveSale()
                        true
                    }
                    Key.Escape -> { vm.backToHome(); true }
                    else -> false
                }
            },
    ) {
        TopBar(vm)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 840.dp) {
                Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MethodsList(vm, Modifier.weight(1f).fillMaxHeight()) { vm.addPayment(it) }
                    SelectedCard(vm, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchTab("MÉTODOS (${vm.paymentMethods.size})", !showSummary, Modifier.weight(1f)) { showSummary = false }
                        SwitchTab("RESUMEN (${vm.payments.size})", showSummary, Modifier.weight(1f)) { showSummary = true }
                    }
                    if (showSummary) {
                        SelectedCard(vm, Modifier.weight(1f).fillMaxWidth(), onAddMethod = { showSummary = false })
                    } else {
                        MethodsList(vm, Modifier.weight(1f).fillMaxWidth()) { vm.addPayment(it); showSummary = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchTab(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) WqColors.Primary else WqColors.White)
            .border(1.dp, if (active) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (active) WqColors.White else WqColors.TextPrimary)
    }
}

/**
 * Compact top bar: one 44 dp row (back, subsidiary, asesor · cliente, total,
 * time) instead of the stacked label/value columns, so the payment cards get
 * the height. The logo is only shown on wide screens.
 */
@Composable
private fun TopBar(vm: PosViewModel) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = Date() } }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(WqColors.White)
            .border(1.dp, WqColors.BorderColor),
    ) {
        val wide = maxWidth >= 840.dp
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SquareIconButton(Icons.AutoMirrored.Filled.ArrowBack, vm::backToHome, WqColors.TextPrimary, WqColors.Grey100, size = 32.dp, contentDescription = "Volver")
            if (wide) Image(painterResource(R.drawable.logo_horizontal), "Wanqara", Modifier.height(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    vm.subsidiary.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WqColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp,
                )
                Text(
                    "Asesor: ${vm.session.userName}  ·  Cliente: ${vm.customer?.name ?: ""}",
                    fontSize = 11.sp,
                    color = WqColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 13.sp,
                )
            }
            Text(formatCurrency(vm.summary.totalDecimal + vm.additionalTipAmount), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WqColors.Primary)
            Text(
                SimpleDateFormat(if (wide) "HH:mm  dd/MM/yyyy" else "HH:mm", Locale.US).format(now),
                fontSize = 12.sp,
                color = WqColors.TextSecondary,
            )
        }
    }
}

private fun Modifier.whiteCard() = this
    .clip(RoundedCornerShape(12.dp))
    .background(WqColors.ContainerBg)
    .border(1.dp, WqColors.BorderColor, RoundedCornerShape(12.dp))

/**
 * Web: `paymentMethodsList` on phones: one 50 dp row per method (icon, name,
 * check when already assigned, chevron otherwise). Choosing a method only adds
 * it; the amount is set in [SelectedCard].
 */
@Composable
private fun MethodsList(vm: PosViewModel, modifier: Modifier, onPick: (PaymentMethod) -> Unit) {
    val selectedIds = vm.payments.mapTo(HashSet()) { it.paymentMethodId }
    Column(modifier.whiteCard()) {
        Text(
            "Seleccione los métodos de pago",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = WqColors.TextPrimary,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
        )
        if (vm.paymentMethods.isEmpty()) {
            Text("Cargando métodos de pago…", fontSize = 13.sp, color = WqColors.TextSecondary, modifier = Modifier.padding(12.dp))
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(vm.paymentMethods, key = { it.id }) { method ->
                MethodRow(method, method.id in selectedIds) { onPick(method) }
            }
        }
    }
}

@Composable
private fun MethodRow(method: PaymentMethod, selected: Boolean, onClick: () -> Unit) {
    val cash = PaymentFlow.isCash(method)
    Row(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) WqColors.PrimaryLighten5 else WqColors.White)
            .border(1.dp, if (selected) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(if (cash) WqIcons.Cash else WqIcons.SwapHoriz, null, tint = WqColors.Primary, modifier = Modifier.size(22.dp))
        Text(method.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) Icon(Icons.Filled.Check, "Asignado", tint = WqColors.Primary, modifier = Modifier.size(20.dp))
        else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = WqColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SelectedCard(vm: PosViewModel, modifier: Modifier, onAddMethod: (() -> Unit)? = null) {
    val v = vm.validation
    val saleTotal = vm.summary.totalDecimal
    // Web restaurant paymentMethodsView: the additional tip is charged on top of the sale total.
    val tip = vm.additionalTipAmount
    val total = saleTotal + tip
    Column(modifier.whiteCard()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Métodos de Pago", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
                if (onAddMethod != null) {
                    Text(
                        "+ Agregar",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WqColors.Primary,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAddMethod).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            vm.paymentAlert?.let { Alert(it) }
            if (v.nonCashExceedsTotal) Alert("Monto Excede el Total de la Venta")
            if (vm.payments.isEmpty()) {
                Text("Debe agregar al menos un método de pago.", fontSize = 13.sp, color = WqColors.TextSecondary, modifier = Modifier.padding(vertical = 12.dp))
            }
            vm.payments.forEachIndexed { index, payment ->
                val method = vm.methodOf(payment)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SquareIconButton(Icons.Filled.Delete, { vm.removePayment(index) }, WqColors.ErrorStrong, WqColors.LightError, size = 36.dp, contentDescription = "Quitar")
                    Icon(if (PaymentFlow.isCash(method)) WqIcons.Cash else WqIcons.SwapHoriz, null, tint = WqColors.Primary, modifier = Modifier.size(20.dp))
                    Text(method?.name ?: "", fontSize = 14.sp, color = WqColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    CompactField(
                        value = payment.amountText,
                        onValueChange = { vm.updatePaymentAmount(index, it) },
                        placeholder = "0.00",
                        modifier = Modifier.width(110.dp),
                        onDone = vm::saveSale,
                    )
                    if (PaymentFlow.isCash(method)) CashSuggestions(total) { vm.setPaymentAmount(index, it) }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().background(WqColors.Grey100).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val turn = vm.orderTurn
            if (vm.isRestaurant && vm.usesTurn && turn != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(WqColors.PrimaryLighten5).padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Turno Asignado : $turn", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.Primary, modifier = Modifier.weight(1f))
                    SquareIconButton(Icons.Filled.Close, vm::removeTurn, WqColors.ErrorStrong, WqColors.LightError, size = 34.dp, contentDescription = "Quitar turno")
                }
                Spacer(Modifier.height(4.dp))
            }
            Toggle("Imprimir Ticket", vm.printTicket, vm::togglePrintTicket)
            Toggle("Abrir Gaveta", vm.openDrawer, vm::toggleOpenDrawer, enabled = vm.printTicket)
            Toggle("Ver PDF", vm.showPdf, vm::toggleShowPdf)
            Spacer(Modifier.height(4.dp))
            if (tip.signum() > 0) {
                SumRow("Venta Total", formatCurrency(saleTotal))
                SumRow("Propina Adicional", formatCurrency(tip))
            }
            SumRow("Total", formatCurrency(total), bold = true)
            SumRow("Recibido", formatCurrency(v.received))
            if (v.pending.signum() > 0) SumRow("Pendiente", formatCurrency(v.pending), color = WqColors.ErrorStrong)
            SumRow("Cambio", formatCurrency(v.change), color = WqColors.Success)
            Spacer(Modifier.height(6.dp))
            PrimaryButton(
                "Terminar Venta",
                onClick = vm::saveSale,
                loading = vm.saving,
                enabled = vm.payments.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Web: the cash amount field's suggestion menu (`sugerirPagos`). */
@Composable
private fun CashSuggestions(total: java.math.BigDecimal, onPick: (java.math.BigDecimal) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SquareIconButton(Icons.Filled.ArrowDropDown, { open = true }, WqColors.Primary, WqColors.PrimaryLighten5, size = 36.dp, contentDescription = "Sugerencias")
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PaymentFlow.cashSuggestions(total).forEach { amount ->
                DropdownMenuItem(text = { Text(formatCurrency(amount)) }, onClick = { open = false; onPick(amount) })
            }
        }
    }
}

@Composable
private fun Alert(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        color = WqColors.ErrorStrong,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(WqColors.LightError)
            .padding(10.dp),
    )
}

@Composable
private fun Toggle(label: String, checked: Boolean, onToggle: () -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onToggle)) {
        val icon = when {
            label.startsWith("Imprimir") -> WqIcons.Print
            label.startsWith("Ver") -> WqIcons.Pdf
            else -> WqIcons.Drawer
        }
        Icon(icon, null, tint = WqColors.TextSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 14.sp, color = if (enabled) WqColors.TextPrimary else WqColors.TextSecondary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked && enabled,
            onCheckedChange = { onToggle() },
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = WqColors.Primary),
        )
    }
}

@Composable
private fun SumRow(label: String, value: String, bold: Boolean = false, color: androidx.compose.ui.graphics.Color = WqColors.TextPrimary) {
    Row {
        Text(label, fontSize = if (bold) 16.sp else 14.sp, color = WqColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, fontSize = if (bold) 18.sp else 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, color = color)
    }
}
