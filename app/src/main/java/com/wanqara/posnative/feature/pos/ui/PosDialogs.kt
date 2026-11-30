package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.InputLabel
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.core.ui.WqTextField
import com.wanqara.posnative.feature.pos.data.DraftSale
import com.wanqara.posnative.feature.pos.data.PosExtrasRepository
import com.wanqara.posnative.feature.pos.data.StockRow
import com.wanqara.posnative.feature.pos.domain.model.DocumentType
import com.wanqara.posnative.feature.pos.domain.model.Product
import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ════════════════════════════════════════════════════════════════════════
// Shared dialog chrome
// ════════════════════════════════════════════════════════════════════════

/** A dialog wider than the platform default (most POS dialogs are 500–800 px on the web). */
@Composable
internal fun WideDialog(
    onDismiss: () -> Unit,
    fillHeight: Boolean = false,
    maxWidth: Int = 640,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = maxWidth.dp)
                .then(if (fillHeight) Modifier.fillMaxHeight(0.9f) else Modifier)
                .clip(RoundedCornerShape(12.dp))
                .background(WqColors.White)
                .padding(16.dp),
            content = content,
        )
    }
}

/** Web: `components/shared/DialogHeader.vue` (title, optional subtitle, close). */
@Composable
internal fun DialogHeader(title: String, subtitle: String? = null, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = WqColors.TextSecondary)
        }
        Icon(
            Icons.Filled.Close,
            "Cerrar",
            tint = WqColors.TextSecondary,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClose).padding(6.dp),
        )
    }
}

/** Vuetify `v-btn variant="outlined" color="primary"`. */
@Composable
internal fun OutlinedAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, if (enabled) WqColors.Primary else WqColors.InputBorder, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) WqColors.Primary else WqColors.TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

// ════════════════════════════════════════════════════════════════════════
// ⋮ options menu (web: saleOptionsSidebar.vue + productsPanel/optionsSidebar.vue)
// ════════════════════════════════════════════════════════════════════════

/**
 * One menu for the sale options the web spreads over two sidebars and the
 * products top bar: saved sales, save this sale, quote mode, discount and
 * surcharge, last sale PDF / reprint, subsidiary and session.
 */
@Composable
internal fun PosOptionsButton(vm: PosViewModel, modifier: Modifier = Modifier, size: Int = 40) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        SquareIconButton(Icons.Filled.MoreVert, { open = true }, WqColors.Primary, WqColors.PrimaryLighten5, size = size.dp, contentDescription = "Más opciones")
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun pick(action: () -> Unit) { open = false; action() }
            if (vm.isRestaurant) {
                // Web restaurant productsPanel: "Cobrar pedidos" and "Delivery".
                MenuRow("Cobrar pedidos", WqIcons.SilverwareForkKnife, enabled = vm.canCollectOrders) {
                    pick { vm.openRestaurantDialog(PosViewModel.RestaurantDialog.ORDERS) }
                }
                MenuRow("Delivery", WqIcons.Truck, enabled = vm.canChooseDelivery) {
                    pick { vm.openRestaurantDialog(PosViewModel.RestaurantDialog.DELIVERY) }
                }
                HorizontalDivider(color = WqColors.BorderColor)
            }
            MenuRow("Ventas Guardadas", WqIcons.Archive) { pick { vm.openDialog(PosViewModel.Dialog.SAVED_SALES) } }
            MenuRow("Guardar esta Venta", WqIcons.ContentSave, enabled = vm.lines.isNotEmpty() && !vm.quoteMode && vm.canSaveDraft) {
                pick { vm.openDialog(PosViewModel.Dialog.SAVE_SALE) }
            }
            MenuRow(
                if (vm.quoteMode) "Desactivar Cotización" else "Activar Cotización",
                WqIcons.Quote,
                enabled = vm.canQuote,
                selected = vm.quoteMode,
            ) { pick(vm::toggleQuoteMode) }
            HorizontalDivider(color = WqColors.BorderColor)
            MenuRow("Aplicar Descuento", WqIcons.Percent) { pick { vm.openDialog(PosViewModel.Dialog.GENERAL_DISCOUNT) } }
            MenuRow("Aplicar Recargo", WqIcons.ArrowUpThick) { pick { vm.openDialog(PosViewModel.Dialog.SURCHARGE) } }
            MenuRow("Aplicar tipo de precio", WqIcons.Tag, enabled = vm.hasAlternativePrices && !vm.fromOrder) {
                pick { vm.openDialog(PosViewModel.Dialog.PRICE_TYPE) }
            }
            if (vm.isRestaurant) {
                MenuRow(
                    if (vm.additionalTipAmount.signum() > 0) "Modificar Propina Adicional" else "Agregar Propina Adicional",
                    WqIcons.CashPlus,
                    selected = vm.additionalTipAmount.signum() > 0,
                ) { pick { vm.openRestaurantDialog(PosViewModel.RestaurantDialog.TIP) } }
            }
            MenuRow("Agregar Observación", WqIcons.CommentPlus, selected = vm.saleObservation.isNotEmpty()) {
                pick { vm.openRestaurantDialog(PosViewModel.RestaurantDialog.OBSERVATION) }
            }
            HorizontalDivider(color = WqColors.BorderColor)
            MenuRow("Reimprimir Última Venta", WqIcons.Print, enabled = vm.hasLastSale) { pick(vm::reprintLastSale) }
            MenuRow("Pdf Última Venta", WqIcons.Pdf, enabled = vm.hasLastSale) { pick(vm::showLastSalePdf) }
            HorizontalDivider(color = WqColors.BorderColor)
            MenuRow("Impresoras", WqIcons.Print) { pick(vm::openPrinters) }
            HorizontalDivider(color = WqColors.BorderColor)
            MenuRow("Cambiar sucursal", WqIcons.Store) { pick(vm::changeSubsidiary) }
            MenuRow("Cerrar sesión", WqIcons.Logout, color = WqColors.ErrorStrong) { pick(vm::logout) }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    selected: Boolean = false,
    color: Color = WqColors.Primary,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (enabled) WqColors.TextPrimary else WqColors.TextSecondary,
            )
        },
        leadingIcon = { Icon(icon, null, tint = if (enabled) color else WqColors.TextSecondary, modifier = Modifier.size(20.dp)) },
        enabled = enabled,
        onClick = onClick,
        modifier = if (selected) Modifier.background(WqColors.PrimaryLighten5) else Modifier,
    )
}

/** Renders whichever POS dialog is open. Called once from [PosRoot]. */
@Composable
internal fun PosDialogsHost(vm: PosViewModel) {
    when (vm.dialog) {
        PosViewModel.Dialog.PEOPLE -> PersonSelectorDialog(vm, onDismiss = vm::closeDialog, onAddClient = { vm.openQuickClient("") })
        PosViewModel.Dialog.QUICK_CLIENT -> QuickClientDialog(vm, vm.quickClientIdentity, onDismiss = vm::closeDialog)
        PosViewModel.Dialog.SAVED_SALES -> SavedSalesDialog(vm)
        PosViewModel.Dialog.SAVE_SALE -> SaveSaleDialog(vm)
        PosViewModel.Dialog.QUOTE -> QuoteDialog(vm)
        PosViewModel.Dialog.SURCHARGE -> SurchargeDialog(vm)
        PosViewModel.Dialog.GENERAL_DISCOUNT -> GeneralDiscountDialog(
            current = if (vm.generalDiscount.isDiscount) vm.generalDiscount.percentage.plain() else "0",
            onDismiss = vm::closeDialog,
            onApply = { vm.setGeneralDiscount(it); vm.closeDialog() },
        )
        PosViewModel.Dialog.PRICE_TYPE -> PriceTypeDialog(vm)
        null -> Unit
    }
    vm.optionsProductId?.let { ProductOptionsDialog(vm, it) }
    vm.infoProduct?.let { ProductInfoDialog(it, vm.infoStock, vm::closeProductInfo) }
}

// ════════════════════════════════════════════════════════════════════════
// Saved sales (web: "Guardar esta Venta" dialog + views/savedSales.vue)
// ════════════════════════════════════════════════════════════════════════

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp))
            .padding(10.dp),
    ) {
        Text(label, fontSize = 11.sp, color = WqColors.TextSecondary)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, maxLines = 1)
    }
}

private fun itemsCount(vm: PosViewModel): String =
    vm.lines.fold(BigDecimal.ZERO) { acc, l -> acc + l.amount }.plain()

@Composable
private fun SaveSaleDialog(vm: PosViewModel) {
    var label by remember { mutableStateOf("") }
    WideDialog(vm::closeDialog, maxWidth = 600) {
        DialogHeader("Guardar Venta", "Guarda esta venta para recuperarla después", onClose = vm::closeDialog)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryTile("Productos", vm.lines.size.toString(), Modifier.weight(1f))
                SummaryTile("Items", itemsCount(vm), Modifier.weight(1f))
                SummaryTile("Total Venta", formatCurrency(vm.summary.totalDecimal), Modifier.weight(1.3f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryTile("Cliente", vm.customer?.name ?: "N/A", Modifier.weight(1.4f))
                SummaryTile("Tipo Doc", DocumentType.label(vm.documentType), Modifier.weight(1f))
                SummaryTile("Fecha", SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()), Modifier.weight(1f))
            }
            Notice("Al guardar esta venta podrás recuperarla después con toda su información.", WqColors.Primary, Icons.Filled.Info)
            Spacer(Modifier.height(12.dp))
            InputLabel("Alias para la venta")
            WqTextField(label, { label = it }, placeholder = "Ej: Venta mesa 5, Cliente Juan...", leadingIcon = WqIcons.Tag, onDone = {
                vm.saveDraft(label, vm::closeDialog)
            })
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction("Cancelar", vm::closeDialog, Modifier.weight(1f))
            PrimaryButton(
                "Guardar Venta",
                onClick = { vm.saveDraft(label, vm::closeDialog) },
                modifier = Modifier.weight(1f),
                loading = vm.draftSaving,
                enabled = vm.lines.isNotEmpty(),
                height = 44.dp,
            )
        }
    }
}

private fun savedDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "Sin fecha"
    // "2026-11-28T09:31:11.000000Z" or "2026-11-28 09:31:11" -> "2026-11-28 09:31"
    return raw.replace('T', ' ').take(16)
}

@Composable
private fun SavedSalesDialog(vm: PosViewModel) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<DraftSale?>(null) }
    val q = query.trim().lowercase()
    val visible = remember(vm.draftSales, q) {
        if (q.isEmpty()) vm.draftSales else vm.draftSales.filter { d ->
            d.label.lowercase().contains(q) ||
                (d.customerName ?: "").lowercase().contains(q) ||
                d.raw.arr("details").orEmpty().any { ((it as? JsonObject)?.obj("product")?.str("name") ?: "").lowercase().contains(q) }
        }
    }
    WideDialog(vm::closeDialog, fillHeight = true, maxWidth = 800) {
        DialogHeader("Ventas Guardadas", "${vm.draftSales.size} guardadas", onClose = vm::closeDialog)
        Spacer(Modifier.height(8.dp))
        WqTextField(query, { query = it }, placeholder = "Buscar por alias, cliente o producto", leadingIcon = Icons.Filled.Search)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.draftsLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = WqColors.Primary)
                visible.isEmpty() -> Text("No hay ventas guardadas", fontSize = 13.sp, color = WqColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    items(visible, key = { it.id }) { d ->
                        SavedSaleRow(
                            d,
                            expanded = expanded == d.id,
                            onToggle = { expanded = if (expanded == d.id) null else d.id },
                            onRecover = { vm.recoverDraft(d); vm.closeDialog() },
                            onDelete = { toDelete = d },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedAction("Volver al punto de venta", vm::closeDialog, Modifier.fillMaxWidth())
    }
    toDelete?.let { d ->
        WideDialog({ toDelete = null }, maxWidth = 500) {
            DialogHeader("Eliminar venta guardada", onClose = { toDelete = null })
            Spacer(Modifier.height(8.dp))
            Text("Se eliminará «${d.label.ifBlank { "Sin alias" }}». No podrás recuperarla después.", fontSize = 14.sp, color = WqColors.TextPrimary)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedAction("Cancelar", { toDelete = null }, Modifier.weight(1f))
                PrimaryButton("Eliminar", onClick = { vm.deleteDraft(d); toDelete = null }, modifier = Modifier.weight(1f), container = WqColors.ErrorStrong, height = 44.dp)
            }
        }
    }
}

@Composable
private fun SavedSaleRow(d: DraftSale, expanded: Boolean, onToggle: () -> Unit, onRecover: () -> Unit, onDelete: () -> Unit) {
    val details = d.raw.arr("details").orEmpty().mapNotNull { it as? JsonObject }
    Column(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, if (expanded) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp)),
    ) {
        Row(Modifier.clickable(onClick = onToggle).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = WqColors.TextSecondary)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(d.label.ifBlank { "Sin alias" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(d.customerName ?: "Cliente desconocido", fontSize = 12.sp, color = WqColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${details.size} ${if (details.size == 1) "producto" else "productos"} · ${savedDate(d.createdAt)}",
                    fontSize = 11.sp,
                    color = WqColors.TextSecondary,
                )
            }
            Text(formatCurrency(dec(d.total)), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WqColors.Primary)
            Spacer(Modifier.width(8.dp))
            SquareIconButton(Icons.Filled.Delete, onDelete, WqColors.ErrorStrong, WqColors.LightError, size = 36.dp, contentDescription = "Eliminar la venta guardada")
        }
        if (expanded) {
            HorizontalDivider(color = WqColors.BorderColor)
            Column(Modifier.padding(10.dp)) {
                Row {
                    Text("Producto", fontSize = 11.sp, color = WqColors.TextSecondary, modifier = Modifier.weight(1f))
                    Text("Cant.", fontSize = 11.sp, color = WqColors.TextSecondary, modifier = Modifier.width(48.dp))
                    Text("Subtotal", fontSize = 11.sp, color = WqColors.TextSecondary)
                }
                details.forEach { det ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text(det.obj("product")?.str("name") ?: "Producto", fontSize = 13.sp, color = WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(dec(det.str("amount")).setScale(3, RoundingMode.HALF_UP).plain(), fontSize = 13.sp, color = WqColors.TextPrimary, modifier = Modifier.width(48.dp))
                        Text(formatCurrency(dec(det.str("total"))), fontSize = 13.sp, color = WqColors.TextPrimary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Recuperar venta", onClick = onRecover, modifier = Modifier.fillMaxWidth(), height = 40.dp)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// Quote (web: salePanel "Guardar Cotización" dialog)
// ════════════════════════════════════════════════════════════════════════

@Composable
private fun QuoteDialog(vm: PosViewModel) {
    var observation by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf("") }
    var pdf by remember { mutableStateOf(vm.quotePdfDefault) }
    val close = { if (!vm.quoteSaving) vm.closeDialog() }
    WideDialog(close, maxWidth = 500) {
        DialogHeader("Guardar Cotización", onClose = close)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(10.dp))
            Text("Resumen de la cotización actual", fontSize = 13.sp, color = WqColors.TextPrimary, fontWeight = FontWeight.Medium)
            Text("Productos distintos: ${vm.lines.size}", fontSize = 13.sp, color = WqColors.TextSecondary)
            Text("Total de Items : ${itemsCount(vm)}", fontSize = 13.sp, color = WqColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            InputLabel("Observación", isRequired = true)
            WqTextField(observation, { observation = it }, placeholder = "Ingresa una Observación", error = if (observation.isBlank()) "Este campo es requerido" else null)
            InputLabel("Términos de pago", isRequired = true)
            WqTextField(terms, { terms = it }, placeholder = "Ingresa los términos de pago", error = if (terms.isBlank()) "Este campo es requerido" else null)
            Spacer(Modifier.height(6.dp))
            Text("PDF al guardar", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary)
            Text("Elige cómo quieres ver el PDF cuando termine de crearse la cotización.", fontSize = 12.sp, color = WqColors.TextSecondary)
            listOf("simple" to "PDF Resumido", "detailed" to "PDF Detallado", "none" to "No mostrar PDF").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth().clickable { pdf = value }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = pdf == value, onClick = { pdf = value }, colors = RadioButtonDefaults.colors(selectedColor = WqColors.Primary))
                    Text(label, fontSize = 14.sp, color = WqColors.TextPrimary)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        PrimaryButton(
            "Guardar esta Cotización",
            onClick = { vm.saveQuote(observation, terms, pdf, vm::closeDialog) },
            modifier = Modifier.fillMaxWidth(),
            enabled = observation.isNotBlank() && terms.isNotBlank(),
            loading = vm.quoteSaving,
            height = 44.dp,
        )
    }
}

// ════════════════════════════════════════════════════════════════════════
// Surcharge (web: fragments/generalPercentageButton.vue "Aplicar Recargo")
// ════════════════════════════════════════════════════════════════════════

@Composable
private fun SurchargeDialog(vm: PosViewModel) {
    val current = vm.generalDiscount
    var value by remember { mutableStateOf(if (current.isRechargeActive && vm.selectedSurchargeId == null) current.percentage.plain() else "") }
    WideDialog(vm::closeDialog, maxWidth = 500) {
        DialogHeader("Asignar Recargo a la Venta", onClose = vm::closeDialog)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(10.dp))
            Text("Recargos preconfigurados", fontSize = 12.sp, color = WqColors.TextSecondary, fontWeight = FontWeight.Medium)
            if (vm.surcharges.isEmpty()) {
                Text("No hay recargos preconfigurados", fontSize = 13.sp, color = WqColors.TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
            }
            vm.surcharges.forEach { s ->
                val active = current.isRechargeActive && vm.selectedSurchargeId == s.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) WqColors.PrimaryLighten5 else WqColors.White)
                        .border(1.dp, if (active) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(6.dp))
                        .clickable { vm.setGeneralRecharge(s.value.plain(), s.id); vm.closeDialog() }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(WqIcons.ArrowUpThick, null, tint = WqColors.Primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontSize = 14.sp, color = WqColors.TextPrimary)
                        Text("Porcentaje", fontSize = 11.sp, color = WqColors.TextSecondary)
                    }
                    Text("${s.value.plain()}%", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.Primary)
                }
            }
            Spacer(Modifier.height(12.dp))
            InputLabel("Recargo")
            WqTextField(value, { value = it }, placeholder = "Ingresa un Recargo", keyboardType = KeyboardType.Decimal, trailing = { Text("%", color = WqColors.TextSecondary) })
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction(if (current.isRechargeActive) "Quitar" else "Cancelar", {
                if (current.isRechargeActive) vm.setGeneralRecharge("0")
                vm.closeDialog()
            }, Modifier.weight(1f))
            PrimaryButton("Aplicar", onClick = {
                if (dec(value).signum() <= 0) vm.showNotice("El recargo debe ser mayor a 0", isError = true)
                else { vm.setGeneralRecharge(value); vm.closeDialog() }
            }, modifier = Modifier.weight(1f), height = 44.dp)
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// Product info (web: productsPanel/selectedProductOptions.vue)
// ════════════════════════════════════════════════════════════════════════

/** Long press on a card / row: gallery, name, SKUs, description and stock per warehouse. */
@Composable
private fun ProductInfoDialog(product: Product, stock: List<StockRow>?, onDismiss: () -> Unit) {
    val images = remember(product.id) { PosExtrasRepository.productImages(product.raw).ifEmpty { listOfNotNull(product.imageUrl) } }
    var index by remember(product.id) { mutableIntStateOf(0) }
    val context = LocalContext.current
    WideDialog(onDismiss, maxWidth = 720) {
        DialogHeader(product.name, onClose = onDismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(8.dp))
            Text("Galería", fontSize = 12.sp, color = WqColors.TextSecondary, fontWeight = FontWeight.Medium)
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .aspectRatio(1.4f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(WqColors.Grey100),
                contentAlignment = Alignment.Center,
            ) {
                if (images.isEmpty()) {
                    Text("No hay imagenes disponibles", color = WqColors.TextSecondary, fontSize = 13.sp)
                } else {
                    val url = images[index.coerceIn(0, images.lastIndex)]
                    val request = remember(url) { ImageRequest.Builder(context).data(url).size(900).build() }
                    AsyncImage(model = request, contentDescription = product.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().fillMaxHeight())
                    if (images.size > 1) {
                        SquareIconButton(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            { index = if (index == 0) images.lastIndex else index - 1 },
                            WqColors.TextPrimary,
                            WqColors.White.copy(alpha = 0.85f),
                            modifier = Modifier.align(Alignment.CenterStart).padding(6.dp),
                            size = 36.dp,
                        )
                        SquareIconButton(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            { index = if (index == images.lastIndex) 0 else index + 1 },
                            WqColors.TextPrimary,
                            WqColors.White.copy(alpha = 0.85f),
                            modifier = Modifier.align(Alignment.CenterEnd).padding(6.dp),
                            size = 36.dp,
                        )
                        Text(
                            "${index + 1} / ${images.size}",
                            fontSize = 12.sp,
                            color = WqColors.White,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(WqColors.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (images.size > 1) {
                LazyRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(images) { i, u ->
                        val thumb = remember(u) { ImageRequest.Builder(context).data(u).size(128).build() }
                        AsyncImage(
                            model = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(2.dp, if (i == index) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(6.dp))
                                .clickable { index = i },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            InfoSection("Producto") { Text(product.name, fontSize = 14.sp, color = WqColors.TextPrimary) }
            InfoSection("SKUS") {
                if (product.skus.isEmpty()) Text("Sin SKU", fontSize = 13.sp, color = WqColors.TextSecondary)
                else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    product.skus.take(6).forEach { sku ->
                        Text(
                            sku,
                            fontSize = 12.sp,
                            color = WqColors.Primary,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(WqColors.PrimaryLighten5).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            product.raw.str("description")?.takeIf { it.isNotBlank() }?.let { desc ->
                InfoSection("Descripcion") { Text(desc, fontSize = 13.sp, color = WqColors.TextPrimary) }
            }
            InfoSection("Inventario") {
                when {
                    stock == null -> CircularProgressIndicator(Modifier.size(20.dp), color = WqColors.Primary, strokeWidth = 2.dp)
                    stock.isEmpty() -> Text("Este Producto no tiene inventario", fontSize = 13.sp, color = WqColors.TextSecondary)
                    else -> Column {
                        Row {
                            Text("Sucursal / Bodega", fontSize = 11.sp, color = WqColors.TextSecondary, modifier = Modifier.weight(1f))
                            Text("STOCK", fontSize = 11.sp, color = WqColors.TextSecondary)
                        }
                        stock.forEach { row ->
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(row.subsidiary.ifBlank { "Sucursal" }, fontSize = 13.sp, color = WqColors.TextPrimary)
                                    Text(row.warehouse, fontSize = 11.sp, color = WqColors.TextSecondary)
                                }
                                Text(
                                    row.stock.setScale(2, RoundingMode.HALF_UP).plain(),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (row.stock.signum() > 0) WqColors.StockGreen else WqColors.StockRed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoSection(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp))
            .padding(10.dp),
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextSecondary)
        Spacer(Modifier.height(4.dp))
        content()
    }
}
