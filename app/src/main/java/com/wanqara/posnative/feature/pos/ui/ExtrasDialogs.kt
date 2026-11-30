package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.core.ui.WqTextField
import com.wanqara.posnative.feature.pos.domain.AdditionalInfo
import com.wanqara.posnative.feature.pos.domain.CartLine
import com.wanqara.posnative.feature.pos.domain.ExtraEntry
import com.wanqara.posnative.feature.pos.domain.RestaurantPos
import com.wanqara.posnative.feature.pos.domain.model.Product
import java.math.BigDecimal
import java.math.RoundingMode

private fun money(value: BigDecimal): String = "$" + value.setScale(2, RoundingMode.HALF_UP).toPlainString()

// ════════════════════════════════════════════════════════════════════════
// "Información Adicional" tab (web: restaurant salePanel/selectedProductOptions.vue tab 1)
// ════════════════════════════════════════════════════════════════════════

private var infoKeys = 0L

/** One item of the tab: the extras and observations shared by [copies] units of the line. */
internal class InfoDraft(extras: List<ExtraEntry> = emptyList(), observations: List<String> = emptyList()) {
    val key: Long = ++infoKeys
    var extras by mutableStateOf(extras)
    var observations by mutableStateOf(observations)
    var copies by mutableIntStateOf(1)
}

/**
 * The tab's draft. Web onMounted: the line's saved items with one copy each,
 * or a single empty item. Nothing reaches the line until "Guardar".
 */
internal class AdditionalInfoDraft(initial: List<AdditionalInfo>) {
    val items = mutableStateListOf<InfoDraft>().apply {
        if (initial.isEmpty()) add(InfoDraft()) else initial.forEach { add(InfoDraft(it.extras, it.observations)) }
    }

    fun availableSlots(amount: BigDecimal): Int = RestaurantPos.availableSlots(amount, items.map { it.copies })

    /** Web saveChanges(): each item with its copies (expanded by the view model). */
    fun result(): List<Pair<AdditionalInfo, Int>> = items.map { AdditionalInfo(it.extras, it.observations) to it.copies }
}

@Composable
internal fun rememberAdditionalInfoDraft(line: CartLine): AdditionalInfoDraft =
    remember(line.productId) { AdditionalInfoDraft(line.additionalInfo) }

@Composable
internal fun AdditionalInfoTab(vm: PosViewModel, line: CartLine, draft: AdditionalInfoDraft, modifier: Modifier = Modifier) {
    var extrasFor by remember { mutableStateOf<InfoDraft?>(null) }
    var observationsFor by remember { mutableStateOf<InfoDraft?>(null) }
    val available = draft.availableSlots(line.amount)

    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(
                "Agregar",
                onClick = { if (available > 0) draft.items.add(0, InfoDraft()) },
                enabled = available > 0,
                height = 38.dp,
            )
            Spacer(Modifier.weight(1f))
            Text("$available Disponible", fontSize = 13.sp, color = if (available > 0) WqColors.TextPrimary else WqColors.TextSecondary)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(draft.items.size, key = { draft.items[it].key }) { index ->
                val item = draft.items[index]
                InfoItemCard(
                    title = "Item ${draft.items.size - index}",
                    item = item,
                    canAddCopy = available > 0,
                    onDelete = { draft.items.removeAt(index) },
                    onAddExtras = { extrasFor = item },
                    onAddObservations = { observationsFor = item },
                )
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    extrasFor?.let { target ->
        ExtrasSelectionDialog(
            vm = vm,
            productId = line.productId,
            selected = target.extras,
            onDismiss = { extrasFor = null },
            onConfirm = { target.extras = it; extrasFor = null },
        )
    }
    observationsFor?.let { target ->
        ObservationsSelectionDialog(
            observations = target.observations,
            onDismiss = { observationsFor = null },
            onConfirm = { target.observations = it; observationsFor = null },
        )
    }
}

@Composable
private fun InfoItemCard(
    title: String,
    item: InfoDraft,
    canAddCopy: Boolean,
    onDelete: () -> Unit,
    onAddExtras: () -> Unit,
    onAddObservations: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(10.dp)),
    ) {
        Row(
            Modifier.fillMaxWidth().background(WqColors.PrimaryLighten5).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = WqColors.Primary)
                Text(
                    "Extras: ${item.extras.size} – Observaciones: ${item.observations.size}",
                    fontSize = 11.sp,
                    color = WqColors.TextSecondary,
                )
            }
            // Web: units that share this item (copies).
            StepButton(WqIcons.Remove, enabled = item.copies > 1) { if (item.copies > 1) item.copies -= 1 }
            Text("${item.copies}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
            StepButton(Icons.Filled.Add, enabled = canAddCopy) { if (canAddCopy) item.copies += 1 }
            Spacer(Modifier.width(8.dp))
            SquareIconButton(Icons.Filled.Delete, onDelete, WqColors.ErrorStrong, WqColors.LightError, size = 32.dp, contentDescription = "Eliminar Información Adicional")
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val extrasTotal = RestaurantPos.extrasTotal(item.extras)
            SectionHeader(
                title = "Extras" + (extrasTotal?.let { " (+${money(it)})" } ?: ""),
                onAdd = onAddExtras,
            )
            val grouped = remember(item.extras) { RestaurantPos.groupExtras(item.extras) }
            if (grouped.isEmpty()) {
                EmptyLine("Sin extras agregados.")
            } else {
                grouped.forEach { g ->
                    val product = item.extras.first { it.id == g.id }.product
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.Grey100).padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExtraThumb(product, 36)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(
                                g.name + if (g.quantity > 1) " × ${g.quantity}" else "",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = WqColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text("+ ${money(g.total)}", fontSize = 12.sp, color = WqColors.Primary)
                        }
                        // Web removeAllExtras(index, id).
                        SquareIconButton(
                            Icons.Filled.Delete,
                            { item.extras = item.extras.filter { it.id != g.id } },
                            WqColors.ErrorStrong,
                            WqColors.White,
                            size = 30.dp,
                            contentDescription = "Quitar extra",
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "Observaciones", onAdd = onAddObservations)
            if (item.observations.isEmpty()) {
                EmptyLine("Sin observaciones agregadas.")
            } else {
                item.observations.forEachIndexed { i, obs ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.Grey100).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(obs, fontSize = 13.sp, color = WqColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        SquareIconButton(
                            Icons.Filled.Delete,
                            { item.observations = item.observations.filterIndexed { j, _ -> j != i } },
                            WqColors.ErrorStrong,
                            WqColors.White,
                            size = 30.dp,
                            contentDescription = "Quitar observación",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.weight(1f))
        Row(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, WqColors.Primary, RoundedCornerShape(6.dp))
                .clickable(onClick = onAdd)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Add, null, tint = WqColors.Primary, modifier = Modifier.size(16.dp))
            Text("Agregar", fontSize = 13.sp, color = WqColors.Primary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp))
        }
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(text, fontSize = 12.sp, color = WqColors.TextSecondary, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun StepButton(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (enabled) WqColors.White else WqColors.Grey100)
            .border(1.dp, if (enabled) WqColors.Primary else WqColors.BorderColor, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) WqColors.Primary else WqColors.TextSecondary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun ExtraThumb(product: Product, sizeDp: Int) {
    val url = product.imageUrl
    val modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(6.dp)).background(WqColors.Grey200)
    if (url == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(product.name.take(2).uppercase(), fontSize = 11.sp, color = WqColors.TextSecondary, fontWeight = FontWeight.SemiBold)
        }
    } else {
        val context = LocalContext.current
        val request = remember(url) { ImageRequest.Builder(context).data(url).size(96).build() }
        AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    }
}

// ════════════════════════════════════════════════════════════════════════
// "Agregar extras" (web: salePanel/extrasSelectionDialog.vue)
// ════════════════════════════════════════════════════════════════════════

private data class ExtrasSection(val id: String, val name: String, val description: String?, val products: List<Product>)

/** Web: hasUnlimitedStock — services / virtual products (stock -1) are not counted. */
private fun unlimited(p: Product) = p.isServiceOrVirtual

private fun outOfStock(p: Product) = !unlimited(p) && p.stockWarehouse.signum() <= 0

/** Web: getStockLabel — "Sin stock", "Stock: n", or nothing when stock is not controlled. */
private fun stockLabel(p: Product): String? = when {
    unlimited(p) -> null
    outOfStock(p) -> "Sin stock"
    else -> "Stock: ${p.stockWarehouse.setScale(3, RoundingMode.HALF_UP).plain()}"
}

/** Web: setQuantity — whole units, capped by the stock when it is controlled. */
private fun cap(p: Product, requested: Int): Int {
    val n = requested.coerceAtLeast(0)
    return if (unlimited(p)) n else minOf(n, p.stockWarehouse.setScale(0, RoundingMode.DOWN).toInt())
}

/**
 * The extras related to the product, grouped by category (or the general
 * list when it has none), with a quantity per extra. "Listo" returns one
 * entry per unit. Extras already chosen are kept even when the lists no
 * longer show them (the web drops them silently).
 */
@Composable
private fun ExtrasSelectionDialog(
    vm: PosViewModel,
    productId: String,
    selected: List<ExtraEntry>,
    onDismiss: () -> Unit,
    onConfirm: (List<ExtraEntry>) -> Unit,
) {
    // Web: the "Incluir extras generales" switch is commented out, so related extras only.
    LaunchedEffect(productId) { vm.loadExtras(productId, includeGeneral = false) }
    val quantities = remember {
        mutableStateMapOf<String, Int>().apply { selected.forEach { e -> this[e.id] = (this[e.id] ?: 0) + 1 } }
    }
    val known = remember { LinkedHashMap<String, Product>().apply { selected.forEach { put(it.id, it.product) } } }
    var search by remember { mutableStateOf("") }
    val catalog = vm.extrasCatalog
    catalog?.groups?.forEach { g -> g.products.forEach { known[it.id] = it } }
    catalog?.general?.forEach { known[it.id] = it }

    val q = search.trim().lowercase()
    val sections: List<ExtrasSection> = when {
        catalog == null -> emptyList()
        !catalog.isGrouped -> catalog.general.filter { it.name.lowercase().contains(q) }
            .takeIf { it.isNotEmpty() }?.let { listOf(ExtrasSection("general-extras", "", null, it)) }.orEmpty()
        else -> catalog.groups.mapNotNull { g ->
            g.products.filter { it.name.lowercase().contains(q) }.takeIf { it.isNotEmpty() }?.let { ExtrasSection(g.id, g.name, g.description, it) }
        }
    }
    val count = quantities.values.sum()
    val total = quantities.entries.fold(BigDecimal.ZERO) { acc, (id, qty) ->
        known[id]?.let { acc + RestaurantPos.taxedPrice(it).setScale(2, RoundingMode.HALF_UP).multiply(BigDecimal(qty)) } ?: acc
    }

    WideDialog(onDismiss = onDismiss, fillHeight = true, maxWidth = 640) {
        DialogHeader("Agregar extras", if (catalog?.isGrouped == true) "Mostrando los extras de este producto" else null, onClose = onDismiss)
        Spacer(Modifier.height(8.dp))
        WqTextField(search, { search = it }, placeholder = "Buscar extras...", leadingIcon = Icons.Filled.Search)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.extrasLoading -> Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = WqColors.Primary)
                    Text("Cargando extras...", fontSize = 14.sp, color = WqColors.TextSecondary, modifier = Modifier.padding(start = 8.dp))
                }
                vm.extrasError -> Text(
                    "Ocurrió un error al cargar los extras. Por favor, inténtalo de nuevo.",
                    fontSize = 14.sp,
                    color = WqColors.ErrorStrong,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WqColors.LightError).padding(12.dp),
                )
                sections.isEmpty() -> Text(
                    "No se encontraron extras disponibles.",
                    fontSize = 14.sp,
                    color = WqColors.TextSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sections.forEach { (sectionId, name, description, products) ->
                        if (name.isNotEmpty()) {
                            item(key = "h:$sectionId") {
                                Column(Modifier.padding(top = 6.dp, bottom = 2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(width = 4.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(WqColors.Primary))
                                        Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.padding(start = 6.dp))
                                    }
                                    if (!description.isNullOrBlank()) Text(description, fontSize = 12.sp, color = WqColors.TextSecondary)
                                }
                            }
                        }
                        items(products, key = { "$sectionId:${it.id}" }) { p ->
                            val qty = quantities[p.id] ?: 0
                            ExtraRow(
                                product = p,
                                quantity = qty,
                                canIncrement = !outOfStock(p) && (unlimited(p) || BigDecimal(qty) < p.stockWarehouse),
                                onChange = { next ->
                                    val v = cap(p, next)
                                    if (v <= 0) { quantities.remove(p.id) } else { quantities[p.id] = v }
                                },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$count seleccionado" + if (count == 1) "" else "s", fontSize = 12.sp, color = WqColors.TextSecondary)
                Text("+ ${money(total)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WqColors.Primary)
            }
            OutlinedAction("Cancelar", onDismiss)
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                "Listo",
                onClick = {
                    val entries = ArrayList<ExtraEntry>()
                    known.values.forEach { p -> repeat(quantities[p.id] ?: 0) { entries.add(ExtraEntry(p.id, p.name, p)) } }
                    onConfirm(entries)
                },
                height = 44.dp,
            )
        }
    }
}

@Composable
private fun ExtraRow(product: Product, quantity: Int, canIncrement: Boolean, onChange: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, if (quantity > 0) WqColors.Primary else WqColors.BorderColor, RoundedCornerShape(8.dp))
            .background(if (quantity > 0) WqColors.PrimaryLighten5 else WqColors.White)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtraThumb(product, 40)
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(7.dp).clip(CircleShape).background(
                        when {
                            unlimited(product) -> WqColors.Secondary
                            outOfStock(product) -> WqColors.StockRed
                            else -> WqColors.StockGreen
                        },
                    ),
                )
                Text(product.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
            }
            stockLabel(product)?.let {
                Text(it, fontSize = 11.sp, color = if (outOfStock(product)) WqColors.ErrorStrong else WqColors.TextSecondary)
            }
            Text("+ ${money(RestaurantPos.taxedPrice(product))}", fontSize = 12.sp, color = WqColors.Primary, fontWeight = FontWeight.Medium)
        }
        StepButton(WqIcons.Remove, enabled = quantity > 0) { onChange(quantity - 1) }
        Text("$quantity", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
        StepButton(Icons.Filled.Add, enabled = canIncrement) { onChange(quantity + 1) }
    }
}

// ════════════════════════════════════════════════════════════════════════
// "Agregar observaciones" (web: salePanel/observationsSelectionDialog.vue)
// ════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObservationsSelectionDialog(
    observations: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val predefined = RestaurantPos.PREDEFINED_OBSERVATIONS
    val initial = remember { observations.map { it.trim() }.filter { it.isNotEmpty() } }
    val chosen = remember { mutableStateListOf<String>().apply { addAll(initial.filter { it in predefined }) } }
    val custom = remember { mutableStateListOf<String>().apply { addAll(initial.filter { it !in predefined }) } }
    var text by remember { mutableStateOf("") }
    var warning by remember { mutableStateOf<String?>(null) }

    fun addCustom() {
        val value = text.trim()
        if (value.isEmpty()) return
        if (value in custom || value in chosen) { warning = "Esa observación ya fue agregada"; return }
        custom.add(value)
        text = ""
        warning = null
    }

    WideDialog(onDismiss = onDismiss, maxWidth = 560) {
        DialogHeader("Agregar observaciones", onClose = onDismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (predefined.isNotEmpty()) {
                Text("Observaciones frecuentes", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    predefined.forEach { obs ->
                        val on = obs in chosen
                        Text(
                            obs,
                            fontSize = 13.sp,
                            color = if (on) WqColors.White else WqColors.Primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (on) WqColors.Primary else WqColors.White)
                                .border(1.dp, WqColors.Primary, RoundedCornerShape(16.dp))
                                .clickable { if (on) chosen.remove(obs) else chosen.add(obs) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            Text("Observación personalizada", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                WqTextField(
                    text,
                    { text = it; warning = null },
                    modifier = Modifier.weight(1f),
                    placeholder = "Agregar observación personalizada...",
                    error = warning,
                    onDone = ::addCustom,
                )
                Spacer(Modifier.width(6.dp))
                SquareIconButton(Icons.Filled.Add, ::addCustom, WqColors.White, WqColors.Primary, size = 44.dp, contentDescription = "Agregar observación")
            }
            custom.forEachIndexed { index, value ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).background(WqColors.Grey100).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(value, fontSize = 13.sp, color = WqColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SquareIconButton(Icons.Filled.Delete, { custom.removeAt(index) }, WqColors.ErrorStrong, WqColors.White, size = 30.dp, contentDescription = "Quitar")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction("Cancelar", onDismiss, Modifier.weight(1f))
            PrimaryButton(
                "Listo",
                onClick = {
                    // Web: what is still typed is included even without "+".
                    val pending = text.trim()
                    val all = chosen + custom + listOfNotNull(pending.takeIf { it.isNotEmpty() && it !in custom && it !in chosen })
                    onConfirm(all)
                },
                modifier = Modifier.weight(1f),
                height = 44.dp,
            )
        }
    }
}
