package com.wanqara.posnative.feature.pos.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wanqara.posnative.AppContainer
import com.wanqara.posnative.core.session.Session
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.PdfDialog
import com.wanqara.posnative.core.ui.CenteredLoader
import com.wanqara.posnative.core.ui.LocalNotifier
import com.wanqara.posnative.core.ui.NoticeType
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.TonalButton

/**
 * Web: the POS module router (`modules/pos/router`) with the
 * `isCashRegisterOpen` guard: open-cash-register -> home -> payment-methods.
 */
@Composable
fun PosRoot(container: AppContainer, session: Session) {
    val vm: PosViewModel = viewModel(key = "pos-${session.selectedSubsidiaryId}") { PosViewModel(container, session) }
    val notifier = LocalNotifier.current

    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            notifier.show(it.text, if (it.isError) NoticeType.ERROR else NoticeType.SUCCESS)
            vm.consumeNotice()
        }
    }

    // "Impresoras" (the printers app built in) covers the POS until it is closed.
    if (vm.printersOpen) {
        com.wanqara.posnative.printers.ui.PrintersSection(onExit = vm::closePrinters)
        return
    }

    when (vm.stage) {
        PosViewModel.Stage.LOADING -> CenteredLoader(Modifier.fillMaxSize())
        PosViewModel.Stage.ERROR -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(vm.loadError ?: "", color = WqColors.TextPrimary)
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Reintentar", onClick = vm::load)
            Spacer(Modifier.height(8.dp))
            TonalButton("Cerrar sesión", onClick = vm::logout)
        }
        PosViewModel.Stage.OPEN_CASH_REGISTER -> OpenCashRegisterScreen(vm)
        PosViewModel.Stage.HOME -> PosHomeScreen(vm)
        PosViewModel.Stage.PAYMENT -> {
            BackHandler(onBack = vm::backToHome)
            PaymentScreen(vm)
        }
    }
    if (vm.stage == PosViewModel.Stage.HOME) PosDialogsHost(vm)
    // Restaurant dialogs and the sale observation (the turn one also opens from the payment screen).
    if (vm.stage == PosViewModel.Stage.HOME || vm.stage == PosViewModel.Stage.PAYMENT) RestaurantDialogsHost(vm)
    if (vm.salePdf != null || vm.salePdfLoading) {
        PdfDialog(vm.salePdf, vm.salePdfLoading, title = vm.pdfTitle, onDismiss = vm::closeSalePdf)
    }
}
