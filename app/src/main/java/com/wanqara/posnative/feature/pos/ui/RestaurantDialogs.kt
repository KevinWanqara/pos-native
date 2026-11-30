package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.InputLabel
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.core.ui.WqTextField
import com.wanqara.posnative.feature.pos.data.Delivery
import com.wanqara.posnative.feature.pos.data.DeliveryAddress
import com.wanqara.posnative.feature.pos.data.RestaurantOrderCard
import com.wanqara.posnative.feature.pos.domain.RestaurantPos
import com.wanqara.posnative.feature.pos.domain.model.Customer

/** Renders the restaurant dialog that is open (orders, delivery, turn, tip, observation). */
@Composable
internal fun RestaurantDialogsHost(vm: PosViewModel) {
    when (vm.restaurantDialog) {
        PosViewModel.RestaurantDialog.ORDERS -> OrdersDialog(vm)
        PosViewModel.RestaurantDialog.DELIVERY -> DeliveryDialog(vm)
        PosViewModel.RestaurantDialog.TURN -> TurnDialog(vm)
        PosViewModel.RestaurantDialog.TIP -> AdditionalTipDialog(vm)
        PosViewModel.RestaurantDialog.OBSERVATION -> SaleObservationDialog(vm)
        null -> Unit
    }
}

// ════════════════════════════════════════════════════════════════════════
// Orders (web: restaurants/orderSelector.vue + areaFilter.vue)
// ════════════════════════════════════════════════════════════════════════

/**
 * "Ordenes de Restaurantes": the pending orders of the subsidiary's tables
 * with the area filter. "Cobrar" loads the order's pending units into the
 * sale. Partial payment, add / remove products, join tables and close order
 * are separate flows on the web and are not ported yet.
 */
@Composable
private fun OrdersDialog(vm: PosViewModel) {
    WideDialog(onDismiss = vm::closeRestaurantDialog, fillHeight = true, maxWidth = 960) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                DialogHeader("Ordenes de Restaurantes", "Selecciona una orden para cobrarla", onClose = vm::closeRestaurantDialog)
            }
        }
        Spacer(Modifier.height(8.dp))
        val areas = remember(vm.orders) {
            vm.orders.mapNotNull { o -> o.areaId?.let { it to (o.areaName ?: "Área") } }.distinctBy { it.first }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip("Todas", vm.ordersAreaId == null) { vm.filterOrdersByArea(null) } }
                items(areas, key = { it.first }) { (id, name) -> FilterChip(name, vm.ordersAreaId == id) { vm.filterOrdersByArea(id) } }
            }
            SquareIconButton(Icons.Filled.Refresh, vm::loadOrders, WqColors.Primary, WqColors.PrimaryLighten5, size = 36.dp, contentDescription = "Actualizar")
        }
        Spacer(Modifier.height(10.dp))
        val shown = vm.orders.filter { vm.ordersAreaId == null || it.areaId == vm.ordersAreaId }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.ordersLoading && vm.orders.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = WqColors.Primary)
                shown.isEmpty() -> Text(
                    "No hay órdenes pendientes",
                    color = WqColors.TextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(240.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shown, key = { it.id }) { order -> OrderCard(order) { vm.collectOrder(order) } }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) WqColors.White else WqColors.Primary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) WqColors.Primary else WqColors.PrimaryLighten5)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun OrderCard(order: RestaurantOrderCard, onCollect: () -> Unit) {
    val t = order.totals
    val accent = if (t.isFull) WqColors.Primary else WqColors.Warning
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(WqColors.White)
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(WqIcons.SilverwareForkKnife, null, tint = WqColors.Primary, modifier = Modifier.size(18.dp))
            Text(
                order.tableName,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = WqColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f),
            )
            order.sequential?.let { Text("#$it", fontSize = 12.sp, color = WqColors.TextSecondary) }
        }
        order.areaName?.let { Text(it, fontSize = 12.sp, color = WqColors.TextSecondary, maxLines = 1) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (t.isFull) "Por pagar" else "Pago parcial", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                if (t.isFull) "TOTAL" else "PARCIAL",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.1f))
                    .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatCurrency(t.amount), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.weight(1f))
            Text("${t.pendingItems.plain()} de ${t.items.plain()} items", fontSize = 12.sp, color = WqColors.TextSecondary)
        }
        PrimaryButton("Cobrar", onClick = onCollect, modifier = Modifier.fillMaxWidth(), height = 40.dp)
    }
}

// ════════════════════════════════════════════════════════════════════════
// Delivery (web: orderProductsPanel/deliverySelector.vue + fragments/deliveriesList.vue)
// ════════════════════════════════════════════════════════════════════════

/**
 * "Método de Entrega": Delivery (phone lookup, the delivery customer and
 * the address) or Retiro en Local. "Guardar" needs a mode and, for Delivery,
 * a 10-digit phone and a chosen address.
 */
@Composable
private fun DeliveryDialog(vm: PosViewModel) {
    var mode by remember { mutableStateOf(vm.order?.type) }
    var phone by remember { mutableStateOf(vm.deliveryData?.phone.orEmpty()) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    // The address choice is only valid for the phone it was made with (useDeliverySelectionDraft).
    var selected by remember { mutableStateOf<Pair<Delivery, DeliveryAddress>?>(null) }
    var selectedPhone by remember { mutableStateOf<String?>(null) }
    var form by remember { mutableStateOf<DeliveryFormState?>(null) }
    val storedAddressId = vm.order?.deliveryRecord?.addressId

    LaunchedEffect(Unit) { if (phone.isNotEmpty()) vm.searchDeliveries(phone, debounceMs = 0) }
    // Web: re-select the address already stored on the order when the list loads.
    LaunchedEffect(vm.deliveries) {
        if (selected == null && storedAddressId != null) {
            vm.deliveries.firstNotNullOfOrNull { d -> d.addresses.firstOrNull { it.id == storedAddressId }?.let { d to it } }
                ?.let { selected = it; selectedPhone = phone }
        }
    }
    val isDelivery = mode == RestaurantPos.TYPE_DELIVERY
    val draft = selected?.takeIf { selectedPhone == phone }
    val listReady = isDelivery && RestaurantPos.isSearchablePhone(phone) && vm.deliveriesPhone == phone
    val canSave = mode != null && (!isDelivery || (RestaurantPos.isSearchablePhone(phone) && draft != null))

    WideDialog(onDismiss = vm::closeRestaurantDialog, fillHeight = isDelivery, maxWidth = 760) {
        DialogHeader("Método de Entrega", onClose = vm::closeRestaurantDialog)
        Column(Modifier.weight(1f, fill = isDelivery).verticalScroll(rememberScrollState())) {
            Text(
                "Seleccione el método de entrega para este pedido:",
                fontSize = 14.sp,
                color = WqColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeTile("Delivery", "Envío a domicilio", WqIcons.Truck, isDelivery, Modifier.weight(1f)) {
                    if (mode != RestaurantPos.TYPE_DELIVERY) { mode = RestaurantPos.TYPE_DELIVERY; selected = null }
                }
                ModeTile("Retiro en Local", "El cliente retira", WqIcons.Store, mode == RestaurantPos.TYPE_PICKUP, Modifier.weight(1f)) {
                    if (mode != RestaurantPos.TYPE_PICKUP) { mode = RestaurantPos.TYPE_PICKUP; selected = null }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (isDelivery) {
                InputLabel("Teléfono", isRequired = true)
                WqTextField(
                    value = phone,
                    onValueChange = { text ->
                        val digits = text.filter(Char::isDigit).take(RestaurantPos.PHONE_LENGTH)
                        if (digits != phone) { phone = digits; selected = null }
                        if (digits.isEmpty() || RestaurantPos.isSearchablePhone(digits)) phoneError = null
                        vm.searchDeliveries(digits)
                    },
                    placeholder = "Ingrese número de teléfono",
                    leadingIcon = Icons.Filled.Phone,
                    keyboardType = KeyboardType.Phone,
                    error = phoneError,
                    trailing = {
                        when {
                            vm.deliveriesLoading -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = WqColors.Primary)
                            listReady -> Icon(Icons.Filled.CheckCircle, null, tint = WqColors.Success, modifier = Modifier.size(20.dp))
                        }
                    },
                )
                Text(
                    "Ingrese un número de ${RestaurantPos.PHONE_LENGTH} dígitos sin espacios ni guiones",
                    fontSize = 11.sp,
                    color = WqColors.TextSecondary,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
                if (listReady) {
                    if (vm.deliveries.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.LightWarning).padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("No se encontraron direcciones para este teléfono.", fontSize = 13.sp, color = WqColors.TextPrimary)
                            Spacer(Modifier.height(8.dp))
                            PrimaryButton("Registrar entrega", onClick = { form = DeliveryFormState.new(phone) }, height = 40.dp)
                        }
                    }
                    vm.deliveries.forEach { d ->
                        DeliveryCard(
                            delivery = d,
                            selectedAddressId = draft?.takeIf { it.first.id == d.id }?.second?.id,
                            onSelect = { a ->
                                if (draft?.second?.id == a.id) { selected = null } else { selected = d to a; selectedPhone = phone }
                            },
                            onEdit = { form = DeliveryFormState.edit(d) },
                            onAddAddress = { form = DeliveryFormState.edit(d).also { it.addresses.add(AddressDraft()) } },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            } else if (mode == RestaurantPos.TYPE_PICKUP) {
                Text(
                    "Para retiro en local, se atenderá la venta y se entregará al cliente.",
                    fontSize = 14.sp,
                    color = WqColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.Grey100).padding(16.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction("Cancelar", vm::closeRestaurantDialog, Modifier.weight(1f))
            PrimaryButton(
                "Guardar",
                onClick = {
                    val m = mode ?: return@PrimaryButton
                    if (m == RestaurantPos.TYPE_DELIVERY) {
                        phoneError = RestaurantPos.phoneError(phone)
                        if (phoneError != null || draft == null) return@PrimaryButton
                    }
                    vm.saveDeliverySelection(m, draft?.first, draft?.second)
                },
                enabled = canSave,
                modifier = Modifier.weight(1f),
                height = 44.dp,
            )
        }
    }
    form?.let { f -> DeliveryFormDialog(vm, f, onDismiss = { form = null }) }
}

@Composable
private fun ModeTile(label: String, description: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) WqColors.PrimaryLighten5 else WqColors.White)
            .border(2.dp, if (selected) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (selected) WqColors.Primary else WqColors.Grey100),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (selected) WqColors.White else WqColors.TextSecondary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (selected) WqColors.Primary else WqColors.TextPrimary)
            Text(description, fontSize = 12.sp, color = WqColors.TextSecondary)
        }
    }
}

/** Web: one delivery of deliveriesList.vue — "Entregar a", "Facturar a", note and the address picker. */
@Composable
private fun DeliveryCard(
    delivery: Delivery,
    selectedAddressId: String?,
    onSelect: (DeliveryAddress) -> Unit,
    onEdit: () -> Unit,
    onAddAddress: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                LabeledLine("Entregar a", delivery.name)
                LabeledLine(
                    "Facturar a",
                    delivery.invoicePerson?.let { p -> listOf(p.name, p.identity).filter { it.isNotBlank() }.joinToString(" · ") } ?: "Sin asignar",
                )
            }
            OutlinedAction("Editar", onEdit)
        }
        if (delivery.observation.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = WqColors.TextSecondary, modifier = Modifier.size(14.dp))
                Text(delivery.observation, fontSize = 12.sp, color = WqColors.TextSecondary, modifier = Modifier.padding(start = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("¿A dónde se enviará el pedido?", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
            val ready = selectedAddressId != null
            Text(
                if (ready) "Dirección lista" else "Selecciona una dirección",
                fontSize = 11.sp,
                color = if (ready) WqColors.Success else WqColors.Warning,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (ready) WqColors.LightSuccess else WqColors.LightWarning)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ordered = delivery.addresses.sortedByDescending { it.isMain }
            items(ordered) { a ->
                val isSelected = a.id != null && a.id == selectedAddressId
                Column(
                    Modifier
                        .width(190.dp)
                        .heightIn(min = 72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) WqColors.PrimaryLighten5 else WqColors.White)
                        .border(if (isSelected) 2.dp else 1.dp, if (isSelected) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp))
                        .clickable { onSelect(a) }
                        .padding(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (isSelected) WqColors.Primary else WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (a.isMain) Icon(Icons.Filled.Star, "Principal", tint = WqColors.Warning, modifier = Modifier.size(14.dp))
                        if (isSelected) Icon(Icons.Filled.CheckCircle, null, tint = WqColors.Primary, modifier = Modifier.size(16.dp))
                    }
                    Text(a.address, fontSize = 12.sp, color = WqColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (a.observation.isNotBlank()) Text(a.observation, fontSize = 11.sp, color = WqColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item {
                Column(
                    Modifier
                        .width(130.dp)
                        .heightIn(min = 72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, WqColors.Primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onAddAddress)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.Add, null, tint = WqColors.Primary, modifier = Modifier.size(20.dp))
                    Text("Nueva dirección", fontSize = 12.sp, color = WqColors.Primary)
                }
            }
        }
    }
}

@Composable
private fun LabeledLine(label: String, value: String) {
    Row {
        Text(label, fontSize = 12.sp, color = WqColors.TextSecondary, modifier = Modifier.width(78.dp))
        Text(value, fontSize = 13.sp, color = WqColors.TextPrimary, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One address row of the delivery form. */
private class AddressDraft(name: String = "", address: String = "", observation: String = "", isMain: Boolean = false) {
    var name by mutableStateOf(name)
    var address by mutableStateOf(address)
    var observation by mutableStateOf(observation)
    var isMain by mutableStateOf(isMain)
}

/** Web: deliveriesList `deliveryForm` (NewDelivery) + `invoicePerson`. */
private class DeliveryFormState(val editing: Delivery?, name: String, phone: String, observation: String, invoicePerson: Customer?) {
    var name by mutableStateOf(name)
    var phone by mutableStateOf(phone)
    var observation by mutableStateOf(observation)
    var invoicePerson by mutableStateOf(invoicePerson)
    val addresses = mutableStateListOf<AddressDraft>()

    companion object {
        fun new(phone: String) = DeliveryFormState(null, "", phone, "", null).also { it.addresses.add(AddressDraft()) }

        /** Web: fillFormWithDelivery — main address first, only the fields the form owns. */
        fun edit(d: Delivery) = DeliveryFormState(d, d.name, d.phone, d.observation, d.invoicePerson).also { f ->
            val list = d.addresses.sortedByDescending { it.isMain }
            if (list.isEmpty()) f.addresses.add(AddressDraft())
            else list.forEach { a -> f.addresses.add(AddressDraft(a.name, a.address, a.observation, a.isMain)) }
        }
    }
}

/** Web: deliveriesList.vue "Nueva entrega" / "Editar entrega". */
@Composable
private fun DeliveryFormDialog(vm: PosViewModel, f: DeliveryFormState, onDismiss: () -> Unit) {
    var formError by remember { mutableStateOf<String?>(null) }
    var personQuery by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.openPeople() }

    /** Web: validateForm(). */
    fun validate(): String? = when {
        f.name.isBlank() -> "El nombre es requerido"
        f.phone.isBlank() -> "El teléfono es requerido"
        f.addresses.isEmpty() -> "Debe agregar al menos una dirección"
        f.addresses.any { it.name.isBlank() } -> "El nombre de la dirección es requerido"
        f.addresses.any { it.address.isBlank() } -> "La dirección es requerida"
        else -> null
    }

    WideDialog(onDismiss = onDismiss, fillHeight = true, maxWidth = 640) {
        DialogHeader(if (f.editing != null) "Editar entrega" else "Nueva entrega", onClose = onDismiss)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            formError?.let {
                Text(it, fontSize = 13.sp, color = WqColors.ErrorStrong, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.LightError).padding(10.dp))
            }
            SectionTitle("Información de entrega")
            InputLabel("Nombre", isRequired = true)
            WqTextField(f.name, { f.name = it }, placeholder = "Nombre del cliente")
            InputLabel("Teléfono", isRequired = true)
            WqTextField(f.phone, { f.phone = it.filter(Char::isDigit) }, placeholder = "Número de teléfono", keyboardType = KeyboardType.Phone)
            InputLabel("Observación de entrega")
            WqTextField(f.observation, { f.observation = it }, placeholder = "Indicaciones adicionales para la entrega")

            SectionTitle("Cliente para facturación")
            val person = f.invoicePerson
            if (person != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.Grey100).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(person.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary)
                        Text(person.identity, fontSize = 12.sp, color = WqColors.TextSecondary)
                    }
                    SquareIconButton(Icons.Filled.Close, { f.invoicePerson = null }, WqColors.ErrorStrong, WqColors.LightError, size = 32.dp, contentDescription = "Quitar cliente")
                }
            } else {
                Text("Se asignará automáticamente a las ventas de esta entrega.", fontSize = 12.sp, color = WqColors.TextSecondary)
                WqTextField(
                    personQuery,
                    { personQuery = it; vm.onPeopleQuery(it) },
                    placeholder = "Buscar cliente por nombre o identificación",
                )
                if (vm.peopleLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = WqColors.Primary)
                vm.people.take(5).forEach { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(6.dp))
                            .clickable { f.invoicePerson = p }
                            .padding(8.dp),
                    ) {
                        Text(p.name, fontSize = 13.sp, color = WqColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.identity, fontSize = 12.sp, color = WqColors.TextSecondary)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle("Direcciones") }
                OutlinedAction("Agregar", { f.addresses.add(AddressDraft()) })
            }
            f.addresses.forEachIndexed { index, a ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (a.isMain) WqColors.PrimaryLighten5 else WqColors.White)
                        .border(1.dp, if (a.isMain) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Dirección ${index + 1}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
                        // Web toggleMainAddress: one main address at most.
                        SquareIconButton(
                            Icons.Filled.Star,
                            {
                                val makeMain = !a.isMain
                                f.addresses.forEach { it.isMain = false }
                                a.isMain = makeMain
                            },
                            if (a.isMain) WqColors.Warning else WqColors.TextSecondary,
                            WqColors.Grey100,
                            size = 30.dp,
                            contentDescription = if (a.isMain) "Quitar como principal" else "Marcar como principal",
                        )
                        if (f.addresses.size > 1) {
                            Spacer(Modifier.width(6.dp))
                            SquareIconButton(Icons.Filled.Delete, { f.addresses.removeAt(index) }, WqColors.ErrorStrong, WqColors.LightError, size = 30.dp, contentDescription = "Eliminar dirección")
                        }
                    }
                    WqTextField(a.name, { a.name = it }, placeholder = "Nombre (Casa, Oficina...)")
                    WqTextField(a.address, { a.address = it }, placeholder = "Dirección")
                    WqTextField(a.observation, { a.observation = it }, placeholder = "Observación / referencia")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction("Cancelar", onDismiss, Modifier.weight(1f))
            PrimaryButton(
                if (f.editing != null) "Actualizar" else "Guardar",
                onClick = {
                    formError = validate()
                    if (formError != null) return@PrimaryButton
                    vm.saveDelivery(
                        editing = f.editing,
                        name = f.name,
                        phone = f.phone,
                        observation = f.observation,
                        invoicePersonId = f.invoicePerson?.id,
                        addresses = f.addresses.map { DeliveryAddress(null, it.name, it.address, it.observation, it.isMain) },
                        onDone = onDismiss,
                        onError = { formError = it },
                    )
                },
                loading = vm.deliverySaving,
                modifier = Modifier.weight(1f),
                height = 44.dp,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.Primary, modifier = Modifier.padding(top = 6.dp))
}

// ════════════════════════════════════════════════════════════════════════
// Turn, additional tip, sale observation
// ════════════════════════════════════════════════════════════════════════

/** Web: salePanel/turnAssign.vue. */
@Composable
private fun TurnDialog(vm: PosViewModel) {
    var turn by remember { mutableStateOf("") }
    WideDialog(onDismiss = vm::closeRestaurantDialog, maxWidth = 480) {
        DialogHeader("Asignar un Turno", "Asigne un número de turno para la orden actual.", onClose = vm::closeRestaurantDialog)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.PrimaryLighten5).padding(10.dp)) {
            Text("¿Cómo funciona?", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.Primary)
            Text(
                "El número de turno se asigna a la orden actual y se puede usar para identificarla en el sistema.",
                fontSize = 12.sp,
                color = WqColors.TextPrimary,
            )
        }
        Spacer(Modifier.height(10.dp))
        InputLabel("Turno")
        WqTextField(
            turn,
            { turn = it.filter(Char::isDigit) },
            placeholder = "Ingrese el número de turno",
            keyboardType = KeyboardType.Number,
            onDone = { vm.assignTurn(turn) },
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Asignar", onClick = { vm.assignTurn(turn) }, enabled = turn.isNotBlank(), modifier = Modifier.fillMaxWidth(), height = 44.dp)
    }
}

/** Web: saleOptionsSidebar "Agregar / Modificar Propina Adicional" dialog. */
@Composable
private fun AdditionalTipDialog(vm: PosViewModel) {
    val current = vm.additionalTip
    var amount by remember { mutableStateOf(current?.plain().orEmpty()) }
    val value = dec(amount)
    val hasTip = (current?.signum() ?: 0) > 0
    WideDialog(onDismiss = vm::closeRestaurantDialog, maxWidth = 520) {
        DialogHeader(if (hasTip) "Modificar Propina Adicional" else "Agregar Propina Adicional", onClose = vm::closeRestaurantDialog)
        Spacer(Modifier.height(10.dp))
        if (hasTip) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.LightSuccess).padding(10.dp)) {
                Text("Propina Actual", fontSize = 13.sp, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
                Text(formatCurrency(current!!), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.Success)
            }
            Spacer(Modifier.height(8.dp))
        }
        InputLabel("Monto de Propina", isRequired = true)
        WqTextField(
            amount,
            { text -> if (text.isEmpty() || Regex("^\\d*\\.?\\d{0,2}$").matches(text)) amount = text },
            placeholder = "0.00",
            keyboardType = KeyboardType.Decimal,
            onDone = { vm.saveAdditionalTip(amount) },
        )
        Text(
            if (value.signum() > 0) "Propina válida: ${formatCurrency(value)}" else "Ingrese un monto mayor a 0",
            fontSize = 12.sp,
            color = if (value.signum() > 0) WqColors.Success else WqColors.ErrorStrong,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Propina Adicional: aparecerá en el detalle de venta y se suma al total a cobrar.",
            fontSize = 12.sp,
            color = WqColors.TextSecondary,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasTip) {
                PrimaryButton(
                    "Eliminar Propina",
                    onClick = vm::deleteAdditionalTip,
                    modifier = Modifier.weight(1f),
                    container = WqColors.LightError,
                    content = WqColors.ErrorStrong,
                    height = 44.dp,
                )
            }
            PrimaryButton(
                if (hasTip) "Actualizar Propina" else "Guardar Propina",
                onClick = { vm.saveAdditionalTip(amount) },
                enabled = value.signum() > 0,
                modifier = Modifier.weight(1f),
                height = 44.dp,
            )
        }
    }
}

/** Web: salePanel/addSaleObservation.vue. */
@Composable
private fun SaleObservationDialog(vm: PosViewModel) {
    var text by remember { mutableStateOf(vm.saleObservation) }
    WideDialog(onDismiss = vm::closeRestaurantDialog, maxWidth = 560) {
        DialogHeader("Agregar Observación a la Venta", onClose = vm::closeRestaurantDialog)
        Spacer(Modifier.height(10.dp))
        WqTextField(text, { text = it }, placeholder = "Escribe una observación para la venta", modifier = Modifier.heightIn(min = 96.dp))
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PrimaryButton(
                "Eliminar Observación",
                onClick = vm::deleteSaleObservation,
                enabled = vm.saleObservation.isNotEmpty(),
                container = WqColors.ErrorStrong,
                height = 40.dp,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction("Cancelar", vm::closeRestaurantDialog, Modifier.weight(1f))
            PrimaryButton("Guardar", onClick = { vm.saveSaleObservation(text) }, enabled = text.isNotEmpty(), modifier = Modifier.weight(1f), height = 44.dp)
        }
    }
}
