package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.feature.pos.domain.CartLine
import com.wanqara.posnative.feature.pos.domain.RestaurantPos
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Web: restaurant salePanel.vue — modeCard.vue ("Venta: Rápida", the table's
 * "Área / Estación", or the delivery mode) next to the items count.
 */
@Composable
internal fun RestaurantModeRow(vm: PosViewModel) {
    val mode = vm.restaurantMode
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(6.dp))
                .background(WqColors.Primary.copy(alpha = 0.05f))
                .border(1.dp, WqColors.PrimaryLighten4, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = when (mode) {
                RestaurantPos.MODE_TABLE -> WqIcons.Clipboard
                RestaurantPos.MODE_DELIVERY -> WqIcons.Truck
                RestaurantPos.MODE_PICKUP -> WqIcons.Store
                else -> WqIcons.Cash
            }
            Icon(icon, null, tint = WqColors.Primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            when (mode) {
                RestaurantPos.MODE_TABLE -> {
                    ModeText("Área: ", vm.order?.areaName ?: "Area")
                    Text(" | ", fontSize = 13.sp, color = WqColors.TextSecondary)
                    ModeText("Estación: ", vm.order?.tableName ?: "Mesa")
                }
                RestaurantPos.MODE_DELIVERY -> ModeText("Delivery: ", "Domicilio")
                RestaurantPos.MODE_PICKUP -> ModeText("Delivery: ", "Retiro en local")
                else -> ModeText("Venta: ", "Rápida")
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Items (${vm.visibleLines.size})",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = WqColors.TextPrimary,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun ModeText(label: String, value: String) {
    Text(
        buildAnnotatedString {
            append(label)
            withStyle(SpanStyle(color = WqColors.Primary, fontWeight = FontWeight.Medium)) { append(value) }
        },
        fontSize = 13.sp,
        color = WqColors.TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Web: the "Delivery a domicilio" / "Retiro en local" card under the lines:
 * expandable with the address and its note (or the pickup note), edit
 * (reopens "Método de Entrega") and ✕ (removes the delivery choice).
 */
@Composable
internal fun DeliverySummaryCard(vm: PosViewModel) {
    val type = vm.order?.type ?: return
    var expanded by remember { mutableStateOf(false) }
    val isDelivery = type == RestaurantPos.TYPE_DELIVERY
    Column(
        Modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(WqColors.Grey100),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (isDelivery) WqIcons.Truck else WqIcons.Store, null, tint = WqColors.Primary, modifier = Modifier.size(20.dp))
            Text(
                if (isDelivery) "Delivery a domicilio" else "Retiro en local",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = WqColors.TextPrimary,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                if (expanded) "Ocultar" else "Ver detalle",
                tint = WqColors.Primary,
                modifier = Modifier.size(24.dp),
            )
        }
        if (expanded) {
            Row(
                Modifier.fillMaxWidth().background(WqColors.White).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isDelivery) {
                        val address = vm.deliveryAddress
                        Text("Dirección :", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
                        Text(address?.address.orEmpty(), fontSize = 13.sp, color = WqColors.TextSecondary)
                        if (!address?.observation.isNullOrBlank()) {
                            Text("Observación", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
                            Text(address?.observation.orEmpty(), fontSize = 12.sp, color = WqColors.TextSecondary)
                        }
                    } else {
                        Text(
                            buildAnnotatedString {
                                append("Preparar el pedido para ser entregado en este establecimiento. La comanda se marcará para ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("retiro en local.") }
                            },
                            fontSize = 13.sp,
                            color = WqColors.TextSecondary,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                SquareIconButton(
                    Icons.Filled.Edit,
                    { vm.openRestaurantDialog(PosViewModel.RestaurantDialog.DELIVERY) },
                    WqColors.Primary,
                    WqColors.PrimaryLighten5,
                    size = 34.dp,
                    contentDescription = "Editar entrega",
                )
                Spacer(Modifier.width(6.dp))
                SquareIconButton(Icons.Filled.Close, vm::removeDelivery, WqColors.ErrorStrong, WqColors.LightError, size = 34.dp, contentDescription = "Quitar entrega")
            }
        }
    }
}

/**
 * Web: orderProductRow.vue — the units without extras ("Producto: n") and
 * one block per unit with its observations (•) and extras (+ name price).
 */
@Composable
internal fun AdditionalInfoLines(line: CartLine) {
    val infos = line.additionalInfo
    if (infos.isEmpty()) return
    val name = line.product.name
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Spacer(Modifier.width(3.dp).fillMaxHeight().background(WqColors.Primary))
            Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val rest = line.amount - BigDecimal(infos.size)
                if (rest.signum() > 0) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("$name: ") }
                            withStyle(SpanStyle(color = WqColors.Primary, fontWeight = FontWeight.SemiBold)) { append(rest.plain()) }
                        },
                        fontSize = 12.sp,
                        color = WqColors.TextPrimary,
                    )
                }
                infos.forEach { info ->
                    Text(
                        "$name ( Extras: ${info.extras.size}, Observaciones: ${info.observations.size} )",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WqColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    info.observations.forEach { obs ->
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = WqColors.Primary)) { append("• ") }
                                append(obs)
                            },
                            fontSize = 12.sp,
                            color = WqColors.TextPrimary,
                        )
                    }
                    info.extras.forEach { extra ->
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = WqColors.Primary)) { append("+ ") }
                                append(extra.item)
                                withStyle(SpanStyle(color = WqColors.Primary)) {
                                    append("   ")
                                    append(RestaurantPos.taxedPrice(extra.product).setScale(2, RoundingMode.HALF_UP).toPlainString())
                                    append("$")
                                }
                            },
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            color = WqColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}
