package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.theme.WqColors

/**
 * Web: `modules/pos/views/Home.vue` — products panel + sale panel side by side
 * (order from user_setting.is_products_panel_first), F1 focuses the search and
 * F4 goes to payment. On phones the two panels are tabs with a bottom bar.
 */
@Composable
fun PosHomeScreen(vm: PosViewModel) {
    val searchFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    // Web: F1 toggles Nombre / Código and focuses the search.
                    Key.F1 -> { vm.toggleSearchMode(); runCatching { searchFocus.requestFocus() }; true }
                    Key.F4 -> { vm.goToPayment(); true }
                    else -> false
                }
            },
    ) {
        val wide = maxWidth >= 900.dp
        if (wide) {
            val saleWidth = (maxWidth * 0.36f).coerceIn(360.dp, 460.dp)
            Row(Modifier.fillMaxSize()) {
                val products: @Composable () -> Unit = {
                    ProductsPanel(vm, searchFocus, Modifier.weight(1f).fillMaxHeight())
                }
                val sale: @Composable () -> Unit = {
                    SalePanel(vm, Modifier.width(saleWidth).fillMaxHeight())
                }
                if (vm.session.isProductsPanelFirst) { products(); sale() } else { sale(); products() }
            }
        } else {
            PhoneLayout(vm, searchFocus)
        }
    }
}

@Composable
private fun PhoneLayout(vm: PosViewModel, searchFocus: FocusRequester) {
    var showSale by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            if (showSale) SalePanel(vm, Modifier.fillMaxSize())
            else ProductsPanel(vm, searchFocus, Modifier.fillMaxSize())
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (showSale) WqColors.Grey200 else WqColors.Primary)
                .clickable { showSale = !showSale }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = if (showSale) WqColors.TextPrimary else WqColors.White
            Icon(Icons.Filled.ShoppingCart, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (showSale) "Ver productos" else "Ver venta (${vm.visibleLines.size})",
                color = fg,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            Text(formatCurrency(vm.summary.totalDecimal), color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** Card border used by both panels (web: `border border-borderColor rounded-lg`). */
internal fun Modifier.panelCard(): Modifier = this
    .background(WqColors.ContainerBg)
    .border(1.dp, WqColors.BorderColor)
