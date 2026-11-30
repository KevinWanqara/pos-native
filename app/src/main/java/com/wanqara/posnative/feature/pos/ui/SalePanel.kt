package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.wanqara.posnative.R
import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.CompactField
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.TonalButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.core.ui.WqTextField
import com.wanqara.posnative.feature.pos.domain.CartLine
import com.wanqara.posnative.feature.pos.domain.ProductOptions
import com.wanqara.posnative.feature.pos.domain.SaleMath
import com.wanqara.posnative.feature.pos.domain.model.DocumentType
import com.wanqara.posnative.feature.pos.domain.model.ProductTypes
import java.math.BigDecimal

/**
 * Web: `components/salePanel/salePanel.vue` and children (header actions,
 * client box, document type select, detail rows, totals footer).
 */
@Composable
fun SalePanel(vm: PosViewModel, modifier: Modifier) {
    Column(modifier.background(WqColors.White).border(1.dp, WqColors.BorderColor)) {
        SaleHeader(vm)
        CustomerBox(vm)
        if (vm.isRestaurant) {
            RestaurantModeRow(vm)
        } else {
            Text(
                "Items (${vm.lines.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = WqColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(vm.visibleLines, key = { _, l -> l.productId }) { position, line ->
                // Restaurant extras lines are not listed: act on the line's real index.
                val index = if (vm.isRestaurant) vm.indexOfProduct(line.productId) else position
                CartRow(
                    line = line,
                    showFullPrice = vm.showFullPrice,
                    onDelete = { vm.delete(index) },
                    onDecrease = { vm.decrease(index) },
                    onIncrease = { vm.increase(index) },
                    onAmount = { vm.updateAmount(index, it) },
                    onMore = { vm.openLineOptions(line.productId) },
                    locked = vm.fromOrder,
                )
            }
            if (vm.lines.isEmpty()) {
                item {
                    Text(
                        "Agrega productos desde el panel de productos",
                        color = WqColors.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
        }
        if (vm.isRestaurant) DeliverySummaryCard(vm)
        TotalsFooter(vm)
    }
}

/**
 * Web: salePanel top bar — logo, the general discount / surcharge button
 * (generalPercentageButton.vue: "Descuento general: n%" with ✕ while one is
 * set), "Limpiar Venta" / "Limpiar Cotización" and the ⋮ options.
 */
@Composable
private fun SaleHeader(vm: PosViewModel) {
    // The sale panel is 360–460 dp wide (and the whole phone screen on phones):
    // logo + "Descuento General" + "Limpiar Venta" did not fit, so the ⋮ button
    // at the end was squeezed to nothing. Under 520 dp the actions become
    // 36 dp icon buttons with the same colors, and the ⋮ always keeps its size.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 520.dp
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Image(
                painterResource(R.drawable.logo_horizontal),
                "Wanqara",
                Modifier.height(if (compact) 22.dp else 26.dp).weight(1f, fill = false),
                alignment = Alignment.CenterStart,
            )
            Spacer(Modifier.weight(1f))
            val general = vm.generalDiscount
            if (general.isActive) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(WqColors.PrimaryLighten5)
                        .padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (compact) {
                            "${if (general.isRecharge) "+" else "-"}${general.percentage.plain()}%"
                        } else {
                            "${if (general.isRecharge) "Recargo" else "Descuento"} general: ${general.percentage.plain()}%"
                        },
                        color = WqColors.Primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Icon(
                        Icons.Filled.Close,
                        "Eliminar",
                        tint = WqColors.Primary,
                        modifier = Modifier
                            .size(30.dp)
                            .clickable { if (general.isRecharge) vm.setGeneralRecharge("0") else vm.setGeneralDiscount("0") }
                            .padding(7.dp),
                    )
                }
            } else if (compact) {
                SquareIconButton(
                    WqIcons.Percent,
                    { vm.openDialog(PosViewModel.Dialog.GENERAL_DISCOUNT) },
                    WqColors.Primary,
                    WqColors.PrimaryLighten5,
                    size = 36.dp,
                    contentDescription = "Descuento General",
                )
            } else {
                TonalButton("Descuento General", onClick = { vm.openDialog(PosViewModel.Dialog.GENERAL_DISCOUNT) }, icon = WqIcons.Percent)
            }
            if (compact) {
                SquareIconButton(
                    WqIcons.CleaningCart,
                    vm::clearSale,
                    WqColors.ErrorStrong,
                    WqColors.LightError,
                    size = 36.dp,
                    contentDescription = if (vm.quoteMode) "Limpiar Cotización" else "Limpiar Venta",
                )
            } else {
                TonalButton(
                    if (vm.quoteMode) "Limpiar Cotización" else "Limpiar Venta",
                    onClick = vm::clearSale,
                    icon = WqIcons.CleaningCart,
                    color = WqColors.ErrorStrong,
                    background = WqColors.LightError,
                )
            }
            PosOptionsButton(vm, size = 36)
        }
    }
}

/**
 * Web: `components/salePanel/searchClient.vue`. Client card (Cliente,
 * Teléfono, Identificación, Correo) with "Editar cliente" (not for the final
 * consumer) and "Buscar cliente" (the "Personas" list), the city line when
 * settings require a city, then "Ingresa Cédula o RUC": Enter or 🔍 opens the
 * quick client form, which looks the identity up (own records, then SRI).
 */
@Composable
private fun CustomerBox(vm: PosViewModel) {
    var docMenu by remember { mutableStateOf(false) }
    var identity by remember { mutableStateOf("") }
    val customer = vm.customer
    val searchIdentity = {
        val text = identity.trim()
        identity = ""
        vm.openQuickClient(text)
    }
    Column(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(WqColors.Grey100)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                InfoLine("Cliente", customer?.name ?: "Consumidor final")
                InfoLine("Telefono", customer?.phone ?: "Sin Teléfono")
                InfoLine("Identificación", customer?.identity ?: "")
                InfoLine("Correo", customer?.email ?: "Sin Correo")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val canEdit = customer != null && !customer.isFinalConsumer
                SquareIconButton(
                    Icons.Filled.Edit,
                    { customer?.takeIf { canEdit }?.let { vm.openQuickClient(it.identity) } },
                    WqColors.White,
                    if (canEdit) WqColors.Primary else WqColors.Grey200,
                    size = 36.dp,
                    contentDescription = "Editar cliente",
                )
                SquareIconButton(
                    WqIcons.PersonSearch,
                    { vm.openDialog(PosViewModel.Dialog.PEOPLE) },
                    WqColors.White,
                    WqColors.Primary,
                    size = 36.dp,
                    contentDescription = "Buscar cliente",
                )
            }
        }
        if (customer != null && !customer.isFinalConsumer && vm.requireCity) CustomerCityLine(customer)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(WqColors.White)
                    .border(1.dp, WqColors.InputBorder, RoundedCornerShape(6.dp))
                    .padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (identity.isEmpty()) Text("Ingresa Cédula o RUC", fontSize = 14.sp, color = WqColors.TextSecondary)
                    BasicTextField(
                        value = identity,
                        onValueChange = { identity = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = WqColors.TextPrimary),
                        cursorBrush = SolidColor(WqColors.Primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, keyboardType = KeyboardType.Number),
                        keyboardActions = KeyboardActions(onSearch = { searchIdentity() }, onDone = { searchIdentity() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (identity.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Close,
                        "Limpiar",
                        tint = WqColors.TextSecondary,
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).clickable { identity = "" }.padding(6.dp),
                    )
                }
                SquareIconButton(Icons.Filled.Search, { searchIdentity() }, WqColors.White, WqColors.Primary, size = 32.dp, contentDescription = "Buscar por cédula o RUC")
            }
            Spacer(Modifier.width(6.dp))
            Box {
                Row(
                    Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(WqColors.White)
                        .border(1.dp, WqColors.InputBorder, RoundedCornerShape(6.dp))
                        .clickable { docMenu = true }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(DocumentType.label(vm.documentType), fontSize = 13.sp, color = WqColors.TextPrimary)
                    Icon(Icons.Filled.ArrowDropDown, null, tint = WqColors.TextSecondary)
                }
                DropdownMenu(expanded = docMenu, onDismissRequest = { docMenu = false }) {
                    listOf(DocumentType.RECEIPT, DocumentType.ELECTRONIC_INVOICE).forEach { code ->
                        DropdownMenuItem(
                            text = { Text(DocumentType.label(code)) },
                            onClick = { docMenu = false; vm.onDocumentType(code) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Text(
        "$label: $value",
        fontSize = 12.sp,
        color = WqColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 16.sp,
    )
}

/**
 * Web: `components/salePanel/productRow.vue`. Prices follow
 * `show_full_price`: with taxes (a combo by its parts, calculateComboTaxedPrice)
 * or without. A discounted line shows the discounted total over the struck
 * original. Combos and subproducts expand to "Productos Relacionados".
 * [locked] (a collected restaurant order): the amount cannot be typed or
 * raised and the options are closed; minus and delete still work.
 */
@Composable
private fun CartRow(
    line: CartLine,
    showFullPrice: Boolean,
    onDelete: () -> Unit,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onAmount: (String) -> Unit,
    onMore: () -> Unit,
    locked: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    val product = line.product
    val hasRelations = product.relations.isNotEmpty() &&
        (product.isComboType || ProductTypes.isType(product.productTypeId, ProductTypes.SUBPRODUCT))
    val comboTaxed = product.isComboWithParts
    val rate = product.taxRates.firstOrNull() ?: BigDecimal.ZERO
    val unitShown = when {
        !showFullPrice -> line.price
        comboTaxed -> ProductOptions.comboTaxedUnitPrice(line)
        else -> line.price + line.price * rate.divide(BigDecimal(100))
    }
    val grossShown = unitShown * line.amount
    val hasDiscount = line.discount.signum() > 0
    val discountedShown = when {
        !showFullPrice -> line.amounts.total
        comboTaxed -> grossShown - line.amounts.taxedDiscount
        else -> line.amounts.taxedTotal
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    product.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WqColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(formatCurrency(unitShown), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
            }
            if (hasRelations) {
                SquareIconButton(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    { expanded = !expanded },
                    WqColors.Primary,
                    WqColors.PrimaryLighten5,
                    size = 30.dp,
                    contentDescription = "Productos relacionados",
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SquareIconButton(Icons.Filled.Delete, onDelete, WqColors.ErrorStrong, WqColors.LightError, contentDescription = "Eliminar")
            SquareIconButton(WqIcons.Remove, onDecrease, WqColors.Primary, WqColors.PrimaryLighten5, contentDescription = "Restar")
            CompactField(
                value = line.amountText,
                onValueChange = onAmount,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(64.dp),
                borderColor = if (line.amount.signum() <= 0) WqColors.ErrorStrong else WqColors.InputBorder,
                readOnly = locked,
            )
            SquareIconButton(
                Icons.Filled.Add,
                if (locked) ({}) else onIncrease,
                if (locked) WqColors.TextSecondary else WqColors.Primary,
                if (locked) WqColors.Grey100 else WqColors.PrimaryLighten5,
                contentDescription = "Sumar",
            )
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                if (hasDiscount) {
                    Text(formatCurrency(discountedShown), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WqColors.TextPrimary)
                    Text(
                        formatCurrency(grossShown),
                        fontSize = 11.sp,
                        color = WqColors.TextSecondary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                } else {
                    Text(formatCurrency(grossShown), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WqColors.TextPrimary)
                }
            }
            SquareIconButton(
                Icons.Filled.MoreVert,
                if (locked) ({}) else onMore,
                if (locked) WqColors.InputBorder else WqColors.TextPrimary,
                WqColors.Grey100,
                contentDescription = "Opciones del producto",
            )
        }
        if (expanded && hasRelations) RelationRows(line, showFullPrice)
        AdditionalInfoLines(line)
    }
}

/** Web: utils/comboRelationRows.ts `buildRelationRows` + the related product cards. */
@Composable
private fun RelationRows(line: CartLine, showFullPrice: Boolean) {
    val parts = SaleMath.comboParts(line.toMathLine())
    Column(Modifier.padding(start = 12.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Productos Relacionados", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary)
        line.product.relations.forEachIndexed { i, relation ->
            val part = parts?.getOrNull(i)
            val quantity = part?.quantity?.setScale(3, java.math.RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString()
                ?: relation.amount.stripTrailingZeros().toPlainString()
            val subtotal = part?.subtotal ?: (relation.base ?: BigDecimal.ZERO)
            val total = part?.total ?: (relation.totalAmount ?: BigDecimal.ZERO)
            val tax = part?.tax ?: (total - subtotal)
            val taxRate = part?.primaryRate ?: (relation.partnerTaxRates.firstOrNull() ?: BigDecimal.ZERO)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(relation.partnerName, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Cantidad: $quantity", fontSize = 12.sp, color = WqColors.TextSecondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatCurrency(if (showFullPrice) total else subtotal), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
                    Text("Base ${formatCurrency(subtotal)} · IVA (${taxRate.plain()}%) ${formatCurrency(tax)}", fontSize = 11.sp, color = WqColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun TotalsFooter(vm: PosViewModel) {
    val s = vm.summary
    Column(
        Modifier
            .fillMaxWidth()
            .background(WqColors.Grey100)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TotalRow("Subtotal sin Impuestos", formatCurrency(s.subtotalDecimal))
        if (dec(s.discount).signum() > 0) TotalRow("Descuento", formatCurrency(dec(s.discount)))
        TotalRow("Impuestos", formatCurrency(s.taxDecimal))
        s.tip?.let { if (dec(it).signum() > 0) TotalRow(if (vm.isRestaurant) "Propina(10%)" else "Propina", formatCurrency(dec(it))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Precio Total", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(formatCurrency(s.totalDecimal), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = WqColors.Primary)
        }
        // Web restaurant salePanel: "Propina Adicional" and "Total" (total + tip) once a tip is set.
        val additionalTip = vm.additionalTipAmount
        if (additionalTip.signum() > 0) {
            TotalRow("Propina Adicional", formatCurrency(additionalTip))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Total", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
                Text(formatCurrency(s.totalDecimal + additionalTip), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = WqColors.Primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(
                "Abrir Gaveta",
                onClick = vm::openDrawerOnly,
                modifier = Modifier.weight(1f),
                container = WqColors.PrimaryLighten5,
                content = WqColors.Primary,
            )
            PrimaryButton(
                if (vm.quoteMode) "Guardar Cotización" else "Terminar Venta",
                onClick = vm::goToPayment,
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

@Composable
private fun TotalRow(label: String, value: String) {
    Row {
        Text(label, fontSize = 13.sp, color = WqColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = WqColors.TextPrimary, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DialogCard(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(WqColors.White)
                .padding(20.dp),
        ) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** Web: `components/fragments/generalPercentageButton.vue`. */
@Composable
internal fun GeneralDiscountDialog(current: String, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var value by remember { mutableStateOf(if (current == "0") "" else current) }
    DialogCard("Descuento General", onDismiss) {
        Text("Porcentaje aplicado a todos los productos (reemplaza los demás descuentos).", fontSize = 13.sp, color = WqColors.TextSecondary)
        Spacer(Modifier.height(8.dp))
        WqTextField(value, { value = it }, placeholder = "0 %", keyboardType = KeyboardType.Decimal, onDone = { onApply(value) })
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Quitar", onClick = { onApply("0") }, modifier = Modifier.weight(1f), container = WqColors.Grey200, content = WqColors.TextPrimary)
            PrimaryButton("Aplicar", onClick = { onApply(value) }, modifier = Modifier.weight(1f))
        }
    }
}
