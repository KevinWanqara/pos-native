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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.CompactField
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.feature.pos.domain.ProductOptions
import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import java.math.BigDecimal
import java.math.RoundingMode

/** Web: `handleDecimalKeydown` — digits and one dot, never first. */
private fun decimalInput(text: String): String? {
    if (text.isEmpty()) return text
    if (text.startsWith(".")) return null
    if (text.any { !it.isDigit() && it != '.' }) return null
    if (text.count { it == '.' } > 1) return null
    return text
}

private fun BigDecimal.plainText(): String = if (signum() == 0) "0" else stripTrailingZeros().toPlainString()

/**
 * Web: `components/salePanel/selectedProductOptions.vue` ("Opciones del
 * Producto"): price type A/B/C, quantity, unit price without / with taxes,
 * the line discount (percentage or fixed, typed with taxes) and the totals.
 * A combo only shows its totals (taxed by its parts): its price and discount
 * cannot be edited. Full screen with Eliminar / Guardar at the bottom on
 * phones, a centered card with the buttons in the header on wide screens.
 * In a restaurant it has a second tab, "Información Adicional" (the extras
 * and observations per unit), which is the one it opens on, like the web.
 */
@Composable
internal fun ProductOptionsDialog(vm: PosViewModel, productId: String) {
    val line = vm.lines.firstOrNull { it.productId == productId }
    if (line == null) {
        LaunchedEffect(productId) { vm.closeLineOptions() }
        return
    }
    val product = line.product
    val isCombo = product.isComboType
    val rate = product.taxRates.firstOrNull() ?: BigDecimal.ZERO
    val combo = ProductOptions.comboTotals(line)

    // The dialog keeps its own draft; only "Cantidad" edits the line live (web v-model on the detail).
    val initialSource = remember(productId) {
        ProductOptions.exactPriceType(product, line.basePrice, line.priceSource) ?: PriceSource.BASE
    }
    var selectedType by remember(productId) { mutableStateOf(initialSource) }
    var explicitSelection by remember(productId) { mutableStateOf(false) }
    var priceText by remember(productId) { mutableStateOf((combo?.price ?: line.basePrice).plainText()) }
    var taxedText by remember(productId) {
        mutableStateOf(
            (combo?.taxedPrice?.setScale(2, RoundingMode.HALF_UP) ?: ProductOptions.taxedPrice(line.basePrice, rate)).plainText(),
        )
    }
    val initialDiscount = remember(productId) { ProductOptions.initialDiscount(line) }
    var isPercentage by remember(productId) { mutableStateOf(initialDiscount.isPercentage) }
    var discountText by remember(productId) { mutableStateOf(initialDiscount.value) }

    val price = ProductOptions.parse(priceText)
    fun syncTaxed(p: BigDecimal?) {
        taxedText = if (p == null) "0" else ProductOptions.taxedPrice(p, rate).plainText()
    }

    val general = vm.generalDiscount
    val discountLocked = general.isDiscount || isCombo || !vm.canIndividualDiscount
    val priceLocked = isCombo || !vm.canChangePrice
    val discountValue = ProductOptions.parse(discountText) ?: BigDecimal.ZERO
    val discountValid = ProductOptions.isDiscountValid(isPercentage, discountValue, product.price, line.amount, rate)
    val typeChanged = explicitSelection || selectedType != initialSource
    val nothingChanged = !typeChanged && (price ?: BigDecimal.ZERO).compareTo(product.price) == 0 &&
        discountValue.compareTo(line.discount) == 0
    // Web restaurant variant: tabs "Opciones del Producto" | "Información Adicional" (opens on the second).
    val restaurant = vm.isRestaurant
    var tab by remember(productId) { mutableIntStateOf(if (restaurant) 1 else 0) }
    val infoDraft = rememberAdditionalInfoDraft(line)
    // Web validateButton(): the second tab can always be saved.
    val canSave = if (restaurant && tab == 1) isCombo || discountValid else !isCombo && !nothingChanged && discountValid

    val totals = combo?.let { ProductOptions.Totals(it.discount, it.subtotal, it.total) }
        ?: ProductOptions.preview(line.amount, price ?: BigDecimal.ZERO, discountValue, isPercentage, rate)

    val save = {
        if (restaurant) {
            // Web saveChanges(): the extras and observations, then the price and discount.
            vm.saveAdditionalInfo(productId, infoDraft.result())
            if (isCombo) vm.closeLineOptions()
            else vm.saveLineOptions(productId, price, selectedType, typeChanged, isPercentage, discountText)
        } else {
            vm.saveLineOptions(productId, price, selectedType, typeChanged, isPercentage, discountText)
        }
    }
    val wide = LocalConfiguration.current.screenWidthDp >= 960

    Dialog(
        onDismissRequest = vm::closeLineOptions,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                (if (wide) Modifier.widthIn(max = 900.dp).fillMaxWidth(0.92f).fillMaxHeight(0.9f).clip(RoundedCornerShape(12.dp)) else Modifier.fillMaxSize())
                    .background(WqColors.White),
            ) {
                // Header (bg-primary): icon, title, Eliminar / Guardar on wide screens, close.
                Row(
                    Modifier.fillMaxWidth().background(WqColors.Primary).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Settings, null, tint = WqColors.White, modifier = Modifier.size(20.dp))
                    Text(
                        "Opciones del Producto",
                        color = WqColors.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    if (wide) {
                        HeaderButton("Eliminar", filled = false, enabled = true) { vm.deleteLine(productId) }
                        Spacer(Modifier.size(8.dp))
                        HeaderButton("Guardar", filled = true, enabled = canSave, onClick = save)
                        Spacer(Modifier.size(8.dp))
                    }
                    Icon(
                        Icons.Filled.Close,
                        "Cerrar",
                        tint = WqColors.White,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(WqColors.White.copy(alpha = 0.2f))
                            .clickable(onClick = vm::closeLineOptions)
                            .padding(6.dp),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(WqIcons.Archive, null, tint = WqColors.Primary, modifier = Modifier.size(22.dp))
                    Text(
                        buildString { append("Producto: "); append(product.name) },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WqColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                if (restaurant) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(WqColors.Grey100)
                            .padding(4.dp),
                    ) {
                        OptionsTab("Opciones del Producto", tab == 0, Modifier.weight(1f)) { tab = 0 }
                        OptionsTab("Información Adicional", tab == 1, Modifier.weight(1f)) { tab = 1 }
                    }
                }

                if (restaurant && tab == 1) {
                    AdditionalInfoTab(vm, line, infoDraft, Modifier.weight(1f))
                } else Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // ── Tipo de Precio ────────────────────────────────────
                    if (vm.canChangePriceType && product.allowsPriceType) {
                        OptionsCard {
                            SectionLabel("Tipo de Precio:", WqIcons.Tag)
                            val highlighted = ProductOptions.exactPriceType(product, price, selectedType)
                            val options = PriceSource.LISTS
                            val perRow = if (wide) 4 else 2
                            options.chunked(perRow).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { source ->
                                        val value = product.listPrice(source)
                                        PriceTypeTile(
                                            label = PriceSource.label(source),
                                            value = value?.let { formatCurrency(it) } ?: "Sin asignar",
                                            selected = highlighted == source,
                                            enabled = value != null,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            // Web: handlePriceSelection — the applied list clicked again goes back to base.
                                            explicitSelection = true
                                            val applied = line.priceSource == source
                                            if (selectedType == source && applied && price != null && value != null && price.compareTo(value) == 0) {
                                                selectedType = PriceSource.BASE
                                                priceText = product.price.plainText()
                                            } else {
                                                selectedType = source
                                                priceText = value!!.plainText()
                                            }
                                            syncTaxed(ProductOptions.parse(priceText))
                                        }
                                    }
                                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }

                    // ── Cantidad y precios ────────────────────────────────
                    OptionsCard {
                        SectionLabel("Cantidad:", WqIcons.Tag)
                        OptionsField(
                            value = line.amountText,
                            onValueChange = { text -> decimalInput(text)?.let { vm.updateAmount(vm.indexOfProduct(productId), it) } },
                            enabled = !product.hasWeight,
                            error = if (line.amountText.isEmpty()) "La cantidad no puede estar vacía" else null,
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionLabel("Precio Unitario (Sin Impuestos):", WqIcons.Cash)
                        OptionsField(
                            value = priceText,
                            onValueChange = { text ->
                                decimalInput(text)?.let { priceText = it; syncTaxed(ProductOptions.parse(it)) }
                            },
                            enabled = !priceLocked,
                            suffix = "$",
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionLabel("Precio Unitario (Con Impuestos):", WqIcons.Cash)
                        OptionsField(
                            value = taxedText,
                            onValueChange = { text ->
                                decimalInput(text)?.let {
                                    taxedText = it
                                    val taxed = ProductOptions.parse(it)
                                    priceText = if (taxed == null) "0" else ProductOptions.basePrice(taxed, rate).plainText()
                                }
                            },
                            enabled = !priceLocked,
                            suffix = "$",
                        )
                        if (!vm.canChangePrice) Note("No tienes permisos para modificar el precio")
                    }

                    // ── Descuento ─────────────────────────────────────────
                    OptionsCard {
                        if (general.isDiscount) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(WqColors.LightWarning)
                                    .border(1.dp, WqColors.Warning.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Warning, null, tint = WqColors.Warning, modifier = Modifier.size(16.dp))
                                Text(
                                    "Descuento general del ${general.percentage.plain()}% aplicado. No se puede modificar el descuento por producto.",
                                    fontSize = 12.sp,
                                    color = WqColors.Warning,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        SectionLabel("Descuento:", WqIcons.Percent)
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val chipsEnabled = !(general.isDiscount || isCombo)
                            TypeChip("Porcentaje (%)", isPercentage, chipsEnabled, Modifier.weight(2f)) { isPercentage = true }
                            TypeChip("Fijo ($)", !isPercentage, chipsEnabled, Modifier.weight(1f)) { isPercentage = false }
                        }
                        OptionsField(
                            value = discountText,
                            onValueChange = { text -> decimalInput(text)?.let { discountText = it } },
                            enabled = !discountLocked,
                            suffix = if (isPercentage) "%" else "$",
                            error = if (!discountValid) {
                                if (isPercentage) "El descuento debe estar entre 0% y 100%"
                                else "El descuento fijo no puede ser mayor al total del producto con impuestos"
                            } else null,
                        )
                        if (!vm.canIndividualDiscount) Note("No tienes permisos para aplicar descuentos individuales")
                    }

                    // ── Totales ───────────────────────────────────────────
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(WqColors.Primary.copy(alpha = 0.05f))
                            .border(1.dp, WqColors.Primary, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                    ) {
                        if (totals.discount.signum() > 0) {
                            TotalLine("Descuento:", "-$" + totals.discount.setScale(2, RoundingMode.HALF_UP).toPlainString(), WqColors.Warning)
                            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(WqColors.PrimaryLighten4))
                        }
                        TotalLine("Total (sin impuestos):", "$" + totals.subtotal.setScale(2, RoundingMode.HALF_UP).toPlainString(), WqColors.TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Total (con impuestos):", color = WqColors.Primary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text("$" + totals.total.setScale(2, RoundingMode.HALF_UP).toPlainString(), color = WqColors.Primary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        }
                    }
                    if (isCombo) Note("No puedes aplicar descuento por detalle a un combo", center = true)
                    else if (!vm.canChangePrice) Note("No tienes permisos para editar el precio", center = true)
                    Spacer(Modifier.height(8.dp))
                }

                if (!wide) {
                    Row(
                        Modifier.fillMaxWidth().background(WqColors.White).border(1.dp, WqColors.BorderColor).padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PrimaryButton(
                            "Eliminar",
                            onClick = { vm.deleteLine(productId) },
                            modifier = Modifier.weight(1f),
                            container = WqColors.PrimaryLighten5,
                            content = WqColors.Primary,
                        )
                        PrimaryButton("Guardar", onClick = save, modifier = Modifier.weight(1f), enabled = canSave)
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionsTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) WqColors.White else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) WqColors.Primary else WqColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeaderButton(text: String, filled: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .widthIn(min = 100.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (filled) Modifier.background(if (enabled) WqColors.White else WqColors.White.copy(alpha = 0.6f)) else Modifier.border(2.dp, WqColors.White, RoundedCornerShape(12.dp)))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (filled) WqColors.Primary else WqColors.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Web: `rounded-xl border border-gray/50 bg-gray-50 p-3`. */
@Composable
private fun OptionsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF9FAFB))
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(12.dp))
            .padding(12.dp),
        content = content,
    )
}

@Composable
private fun SectionLabel(text: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = WqColors.Primary, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun OptionsField(value: String, onValueChange: (String) -> Unit, enabled: Boolean, suffix: String? = null, error: String? = null) {
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CompactField(
                value = value,
                onValueChange = onValueChange,
                readOnly = !enabled,
                modifier = Modifier.weight(1f).height(44.dp),
                borderColor = if (error != null) WqColors.ErrorStrong else WqColors.InputBorder,
            )
            if (suffix != null) {
                Text(suffix, color = WqColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (error != null) Text(error, color = WqColors.ErrorStrong, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun PriceTypeTile(label: String, value: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    when {
                        selected -> WqColors.Primary
                        !enabled -> WqColors.Grey100
                        else -> WqColors.Grey200
                    },
                )
                .clickable(enabled = enabled, onClick = onClick)
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val color = when {
                selected -> WqColors.White
                !enabled -> WqColors.TextSecondary.copy(alpha = 0.6f)
                else -> WqColors.TextPrimary
            }
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color, textAlign = TextAlign.Center)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.Center)
        }
        if (selected) {
            Icon(Icons.Filled.CheckCircle, null, tint = WqColors.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp))
        }
    }
}

/** Web: v-chip "Porcentaje (%)" / "Fijo ($)" (flat when chosen, outlined otherwise). */
@Composable
private fun TypeChip(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(if (selected) Modifier.background(if (enabled) WqColors.Primary else WqColors.Primary.copy(alpha = 0.4f)) else Modifier.border(1.dp, WqColors.Primary.copy(alpha = if (enabled) 1f else 0.4f), RoundedCornerShape(16.dp)))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, color = if (selected) WqColors.White else WqColors.Black, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Note(text: String, center: Boolean = false) {
    Text(
        text,
        fontSize = 12.sp,
        color = WqColors.TextSecondary,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

@Composable
private fun TotalLine(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = color, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

// ════════════════════════════════════════════════════════════════════════
// "Aplicar tipo de precio" (web: salePanel/priceTypeModal.vue)
// ════════════════════════════════════════════════════════════════════════

@Composable
internal fun PriceTypeDialog(vm: PosViewModel) {
    var selected by remember { mutableStateOf(PriceSource.BASE) }
    val lines = vm.lines
    WideDialog(onDismiss = vm::closeDialog, maxWidth = 720) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.Primary).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(WqIcons.Tag, null, tint = WqColors.White, modifier = Modifier.size(22.dp))
            Text("Tipo de precio a toda la venta", color = WqColors.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
        Column(
            Modifier
                .padding(vertical = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(WqColors.LightInfo)
                .padding(12.dp),
        ) {
            Text("Solo tipos de precio con al menos un producto disponible.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
            Text("Productos sin valor usarán Precio Base.", fontSize = 13.sp, color = WqColors.TextSecondary)
        }
        val wide = LocalConfiguration.current.screenWidthDp >= 600
        PriceSource.LISTS.chunked(if (wide) 4 else 2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { source ->
                    val count = ProductOptions.countWithList(lines, source)
                    val enabled = source == PriceSource.BASE || count > 0
                    PriceTypeTile(
                        label = PriceSource.label(source),
                        value = if (enabled) "" else "Sin productos",
                        selected = selected == source,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                    ) { selected = source }
                }
            }
        }
        val count = ProductOptions.countWithList(lines, selected)
        Text(
            "Se aplicará el ${PriceSource.label(selected)} a $count producto${if (count == 1) "" else "s"}.",
            fontSize = 14.sp,
            color = WqColors.TextPrimary,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Cancelar", onClick = vm::closeDialog, modifier = Modifier.weight(1f), container = WqColors.PrimaryLighten5, content = WqColors.Primary)
            PrimaryButton("Aplicar", onClick = { vm.applyPriceTypeToSale(selected) }, modifier = Modifier.weight(1f))
        }
    }
}
