package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.InputLabel
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.TonalButton
import com.wanqara.posnative.core.ui.WqTextField

/** Web: `modules/pos/views/cashRegisterInitialization.vue (components/cashRegister/opening/)` ("Apertura de Caja"). */
@Composable
fun OpenCashRegisterScreen(vm: PosViewModel) {
    Box(Modifier.fillMaxSize().background(WqColors.PanelGrey), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(WqColors.ContainerBg)
                .border(1.dp, WqColors.BorderColor, RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Text("Apertura de Caja", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
            Text(vm.subsidiary.name, fontSize = 13.sp, color = WqColors.TextSecondary)
            Spacer(Modifier.height(16.dp))

            InputLabel("Caja", isRequired = true)
            if (vm.checkouts.isEmpty()) {
                Text("No hay cajas habilitadas para esta sucursal.", color = WqColors.ErrorStrong, fontSize = 13.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.checkouts.forEach { checkout ->
                    val selected = checkout.id == vm.selectedCheckoutId
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) WqColors.PrimaryLighten5 else WqColors.White)
                            .border(1.dp, if (selected) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp))
                            .clickable { vm.onCheckout(checkout.id) }
                            .padding(12.dp),
                    ) {
                        Text(checkout.name, color = if (selected) WqColors.Primary else WqColors.TextPrimary, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            InputLabel("Monto de apertura", isRequired = true)
            WqTextField(
                value = vm.openingAmount,
                onValueChange = vm::onOpeningAmount,
                placeholder = "0.00",
                keyboardType = KeyboardType.Decimal,
                onDone = vm::openCashRegister,
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                "Abrir Caja",
                onClick = vm::openCashRegister,
                loading = vm.openingInProgress,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalButton("Cambiar sucursal", onClick = vm::changeSubsidiary)
                TonalButton("Cerrar sesión", onClick = vm::logout, color = WqColors.TextPrimary, background = WqColors.Grey200)
            }
        }
    }
}
