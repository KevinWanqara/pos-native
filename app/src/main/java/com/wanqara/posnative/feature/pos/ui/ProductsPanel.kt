package com.wanqara.posnative.feature.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.Dot
import com.wanqara.posnative.core.ui.TonalButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.feature.pos.domain.model.Category
import com.wanqara.posnative.feature.pos.domain.model.Product
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Web: `components/productsPanel/productsPanel.vue`, `gridView.vue`,
 * `listView.vue`, `productCard.vue`, `categoriesBar.vue` and the bottom
 * legend/options bar.
 */
@Composable
fun ProductsPanel(vm: PosViewModel, searchFocus: FocusRequester, modifier: Modifier) {
    Column(modifier.background(WqColors.PanelGrey)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchBar(vm, searchFocus, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            PosOptionsButton(vm, size = 48)
        }
        CategoriesBar(vm.categories, vm.selectedCategoryId, vm::onCategory)
        Box(Modifier.weight(1f)) {
            ProductGrid(vm)
            if (vm.catalogLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = WqColors.Primary)
            }
        }
        BottomBar(vm)
    }
}

/**
 * Web: `searchProduct.vue` — outlined field with the tonal "Nombre / Código"
 * mode button inside (the web's F1 badge is left out: phones have no F keys), placeholder "Buscar por
 * nombre" / "Buscar por código", and a clear button.
 */
@Composable
private fun SearchBar(vm: PosViewModel, focus: FocusRequester, modifier: Modifier) {
    val code = vm.searchMode == PosViewModel.SearchMode.CODE
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(WqColors.White)
            .border(1.dp, WqColors.InputBorder, RoundedCornerShape(8.dp))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(WqColors.PrimaryLighten5)
                .clickable {
                    vm.toggleSearchMode()
                    runCatching { focus.requestFocus() }
                }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Search, null, tint = WqColors.Primary, modifier = Modifier.size(18.dp))
                Text(if (code) "Código" else "Nombre", color = WqColors.Primary, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 12.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (vm.search.isEmpty()) {
                Text(if (code) "Buscar por código" else "Buscar por nombre", color = WqColors.TextSecondary, fontSize = 15.sp)
            }
            BasicTextField(
                value = vm.search,
                onValueChange = vm::onSearch,
                singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = WqColors.TextPrimary),
                cursorBrush = SolidColor(WqColors.Primary),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search,
                    keyboardType = if (code) KeyboardType.Ascii else KeyboardType.Text,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onSearch = { vm.onSearchSubmit() }, onDone = { vm.onSearchSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    // Hardware scanners send Enter as a key event, not an IME action.
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                            vm.onSearchSubmit(); true
                        } else false
                    },
            )
        }
        if (vm.search.isNotEmpty()) {
            Icon(
                Icons.Filled.Clear,
                "Limpiar",
                tint = WqColors.TextSecondary,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable { vm.onSearch("") }.padding(6.dp),
            )
        }
    }
}

private fun parseHex(hex: String?): Color? = runCatching {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6) return null
    Color(0xFF000000 or clean.toLong(16))
}.getOrNull()

@Composable
private fun CategoriesBar(categories: List<Category>, selectedId: String?, onSelect: (String?) -> Unit) {
    if (categories.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        item(key = "all") { CategoryChip("Todos", WqColors.Primary, selectedId == null) { onSelect(null) } }
        items(categories, key = { it.id }) { cat ->
            CategoryChip(cat.name, parseHex(cat.color) ?: WqColors.Primary, cat.id == selectedId) { onSelect(cat.id) }
        }
    }
}

@Composable
private fun CategoryChip(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) color else WqColors.White)
            .border(1.dp, color, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(WqIcons.Folder, null, tint = if (selected) WqColors.White else color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (selected) WqColors.White else color, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * Price shown on the card: with taxes when the subsidiary shows the full price.
 * Web productCard.vue: a combo shows `calculateComboTaxedPrice` (its parts, taxed).
 */
internal fun displayPrice(product: Product, showFullPrice: Boolean): BigDecimal {
    if (!showFullPrice) return product.price
    if (product.isComboWithParts) return product.comboTaxedPrice
    val rate = product.taxRates.fold(BigDecimal.ZERO) { s, r -> s + r }
    return product.price.multiply(BigDecimal.ONE + rate.divide(BigDecimal(100), 15, RoundingMode.HALF_UP))
}

private fun stockColor(p: Product, controlsStock: Boolean): Color = when {
    p.isServiceOrVirtual || !controlsStock -> WqColors.Info
    p.stockWarehouse.signum() > 0 -> WqColors.StockGreen
    else -> WqColors.StockRed
}

@Composable
private fun ProductGrid(vm: PosViewModel) {
    val state = rememberLazyGridState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = state.layoutInfo.totalItemsCount
            total > 0 && last >= total - 12
        }
    }
    LaunchedEffect(shouldLoadMore) { if (shouldLoadMore) vm.loadMore() }

    val showFull = vm.subsidiary.showFullPrice
    val controls = vm.canMoveInventory
    if (vm.products.isEmpty() && !vm.catalogLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No se encontraron productos", color = WqColors.TextSecondary, fontSize = 14.sp)
        }
        return
    }
    LazyVerticalGrid(
        state = state,
        columns = if (vm.listView) GridCells.Fixed(1) else GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(vm.products, key = { it.id }, contentType = { if (vm.listView) 1 else 0 }) { product ->
            if (vm.listView) {
                ProductRow(
                    product,
                    showFull,
                    stockColor(product, controls),
                    onClick = { vm.addProduct(product) },
                    onLongClick = { vm.openProductInfo(product) },
                ) { ListAmount(vm, product) }
            } else {
                Box {
                    ProductCard(
                        product,
                        showFull,
                        stockColor(product, controls),
                        onClick = { vm.addProduct(product) },
                        onLongClick = { vm.openProductInfo(product) },
                    )
                    CardAmount(vm, product, Modifier.align(Alignment.TopEnd).padding(4.dp))
                }
            }
        }
        if (vm.catalogLoading && vm.products.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "loading") {
                Text("Cargando…", color = WqColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
            }
        }
    }
}

@Composable
private fun ProductImage(product: Product, modifier: Modifier) {
    val context = LocalContext.current
    val url = product.imageUrl
    if (url == null) {
        Box(modifier.background(WqColors.Grey100), contentAlignment = Alignment.Center) {
            Text(
                product.name.take(2).uppercase(),
                color = WqColors.TextSecondary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else {
        // Decoded at thumbnail size (192 px, RGB_565 ≈ 72 KB): a 1080p photo would use ~8 MB.
        val request = remember(url) {
            ImageRequest.Builder(context).data(url).size(192).build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.background(WqColors.Grey100),
        )
    }
}

@Composable
private fun ProductCard(product: Product, showFull: Boolean, stock: Color, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WqColors.White)
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp))
            // Long press: product info (web: the card's ⋮ -> selectedProductOptions).
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Ver información"),
    ) {
        ProductImage(product, Modifier.fillMaxWidth().aspectRatio(1.35f))
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                product.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = WqColors.TextPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatCurrency(displayPrice(product, showFull)),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = WqColors.Primary,
                    modifier = Modifier.weight(1f),
                )
                Dot(stock)
            }
        }
    }
}

@Composable
private fun ProductRow(
    product: Product,
    showFull: Boolean,
    stock: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    amount: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(WqColors.White)
            .border(1.dp, WqColors.BorderColor, RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Ver información")
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductImage(product, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                product.name,
                fontSize = 14.sp,
                color = WqColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatCurrency(displayPrice(product, showFull)), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WqColors.Primary)
                Spacer(Modifier.width(8.dp))
                Dot(stock)
            }
        }
        Spacer(Modifier.width(8.dp))
        amount()
    }
}

@Composable
private fun BottomBar(vm: PosViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(WqColors.White)
            .border(1.dp, WqColors.BorderColor)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Legend(WqColors.StockGreen, "En Stock")
        Legend(WqColors.StockRed, "Sin Stock")
        Legend(WqColors.Info, "Sin Control")
        Spacer(Modifier.weight(1f))
        TonalButton(
            if (vm.listView) "Vista Cuadrícula" else "Cambiar Vista",
            onClick = vm::toggleView,
            icon = if (vm.listView) WqIcons.GridView else WqIcons.ViewList,
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp, color = WqColors.TextSecondary)
    }
}

/**
 * Web: `components/fragments/cardAmountButton.vue`. Top-right of each card:
 * "+" when the product is not in the sale, the quantity when it is; tapping
 * the quantity expands [− / 🗑] qty [+] and it collapses again after 2 s.
 *
 * Performance: it reads only `vm.cartAmounts[product.id]` (a snapshot map),
 * in its own composable, so a cart change recomposes just this badge — the
 * card, its image and the grid are skipped.
 */
@Composable
private fun CardAmount(vm: PosViewModel, product: Product, modifier: Modifier) {
    val amount = vm.cartAmounts[product.id]
    var expanded by remember(product.id) { mutableStateOf(false) }
    var touch by remember { mutableIntStateOf(0) }
    LaunchedEffect(expanded, touch) {
        if (expanded) { kotlinx.coroutines.delay(2000); expanded = false }
    }
    val shape = RoundedCornerShape(6.dp)
    if (amount == null) {
        Box(
            modifier
                .size(34.dp)
                .clip(shape)
                .background(WqColors.White)
                .border(1.dp, WqColors.Primary, shape)
                .clickable { vm.addProduct(product) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Add, "Agregar", tint = WqColors.Primary, modifier = Modifier.size(20.dp)) }
        return
    }
    if (!expanded) {
        Box(
            modifier
                .height(34.dp)
                .widthIn(min = 34.dp)
                .clip(shape)
                .background(WqColors.Primary)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(amount, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = WqColors.White, maxLines = 1) }
        return
    }
    val isOne = (amount.toBigDecimalOrNull() ?: BigDecimal.ONE) <= BigDecimal.ONE
    AmountStepper(
        amount,
        isOne,
        onDecrease = { touch++; vm.decreaseProduct(product.id) },
        onIncrease = { touch++; vm.increaseProduct(product.id) },
        modifier = modifier,
    )
}

/** [🗑 / −] qty [+], shared by the card badge and the list row. */
@Composable
private fun AmountStepper(amount: String, isOne: Boolean, onDecrease: () -> Unit, onIncrease: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier.height(36.dp).clip(shape).background(WqColors.White).border(1.dp, WqColors.InputBorder, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clickable(onClick = onDecrease), contentAlignment = Alignment.Center) {
            if (isOne) Icon(Icons.Filled.Delete, "Eliminar", tint = WqColors.ErrorStrong, modifier = Modifier.size(20.dp))
            else Icon(WqIcons.Remove, "Restar", tint = WqColors.Primary, modifier = Modifier.size(20.dp))
        }
        Text(
            amount,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = WqColors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 24.dp).padding(horizontal = 4.dp),
            textAlign = TextAlign.Center,
        )
        Box(Modifier.size(36.dp).clickable(onClick = onIncrease), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, "Sumar", tint = WqColors.Primary, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * List mode: the − / 🗑, quantity and + controls stay visible (no 2 s
 * collapse as on the cards). Reads only this product's amount, so a cart
 * change recomposes just this control.
 */
@Composable
private fun ListAmount(vm: PosViewModel, product: Product) {
    val amount = vm.cartAmounts[product.id]
    if (amount == null) {
        val shape = RoundedCornerShape(6.dp)
        Box(
            Modifier
                .size(36.dp)
                .clip(shape)
                .background(WqColors.White)
                .border(1.dp, WqColors.Primary, shape)
                .clickable { vm.addProduct(product) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Add, "Agregar", tint = WqColors.Primary, modifier = Modifier.size(20.dp)) }
        return
    }
    val isOne = (amount.toBigDecimalOrNull() ?: BigDecimal.ONE) <= BigDecimal.ONE
    AmountStepper(amount, isOne, onDecrease = { vm.decreaseProduct(product.id) }, onIncrease = { vm.increaseProduct(product.id) })
}
