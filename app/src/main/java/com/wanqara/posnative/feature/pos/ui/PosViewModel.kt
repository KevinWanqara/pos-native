package com.wanqara.posnative.feature.pos.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanqara.posnative.AppContainer
import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.plain
import com.wanqara.posnative.core.network.ApiException
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.bool
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.print.PrinterAppLauncher
import com.wanqara.posnative.core.session.Session
import com.wanqara.posnative.feature.pos.data.DraftSale
import com.wanqara.posnative.feature.pos.data.IdentityCode
import com.wanqara.posnative.feature.pos.data.PosExtrasRepository
import com.wanqara.posnative.feature.pos.data.PosMappers
import com.wanqara.posnative.feature.pos.data.Delivery
import com.wanqara.posnative.feature.pos.data.DeliveryAddress
import com.wanqara.posnative.feature.pos.data.ExtrasCatalog
import com.wanqara.posnative.feature.pos.data.RestaurantMappers
import com.wanqara.posnative.feature.pos.data.RestaurantOrderCard
import com.wanqara.posnative.feature.pos.data.RestaurantRepository
import com.wanqara.posnative.feature.pos.data.Province
import com.wanqara.posnative.feature.pos.data.StockRow
import com.wanqara.posnative.feature.pos.data.Surcharge
import com.wanqara.posnative.feature.pos.domain.model.PageMeta
import com.wanqara.posnative.feature.pos.domain.AddResult
import com.wanqara.posnative.feature.pos.domain.AdditionalInfo
import com.wanqara.posnative.feature.pos.domain.DeliveryRecord
import com.wanqara.posnative.feature.pos.domain.RestaurantOrder
import com.wanqara.posnative.feature.pos.domain.RestaurantPos
import com.wanqara.posnative.core.print.PosPrinting
import com.wanqara.posnative.feature.pos.domain.CartLine
import com.wanqara.posnative.feature.pos.domain.GeneralDiscount
import com.wanqara.posnative.feature.pos.domain.ManualDiscountInput
import com.wanqara.posnative.feature.pos.domain.ProductOptions
import com.wanqara.posnative.feature.pos.domain.PaymentFlow
import com.wanqara.posnative.feature.pos.domain.PosCart
import com.wanqara.posnative.feature.pos.domain.SaleMath
import com.wanqara.posnative.feature.pos.domain.SalePayload
import com.wanqara.posnative.feature.pos.domain.model.CashRegister
import com.wanqara.posnative.feature.pos.domain.model.Category
import com.wanqara.posnative.feature.pos.domain.model.Checkout
import com.wanqara.posnative.feature.pos.domain.model.Customer
import com.wanqara.posnative.feature.pos.domain.model.DocumentType
import com.wanqara.posnative.feature.pos.domain.model.Payment
import com.wanqara.posnative.feature.pos.domain.model.PaymentMethod
import com.wanqara.posnative.feature.pos.domain.model.PriceSource
import com.wanqara.posnative.feature.pos.domain.model.Product
import com.wanqara.posnative.feature.pos.domain.model.BusinessTypes
import com.wanqara.posnative.feature.pos.domain.model.ProductTypes
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One-shot UI messages (web: `showSnackbar(text, type)`). */
data class UiNotice(val text: String, val isError: Boolean, val id: Long = System.nanoTime())

/**
 * The whole POS flow for one subsidiary.
 *
 * Web equivalents, merged into one owner of state so recompositions stay
 * narrow and nothing is serialized to storage on every keystroke (the web
 * `posStore` persists the whole sale through pinia-plugin-persistedstate,
 * which is one of the reasons it throttles on low-end devices):
 *  - `views/Home.vue` (load register, default customer, document type)
 *  - `stores/posStore.ts` (cart, customer, discounts, payments)
 *  - `components/productsPanel/gridView.vue` (catalog paging/search/category)
 *  - `components/payments/paymentMethodsView.vue` (payments, save sale, print)
 *  - `views/cashRegisterInitialization.vue (components/cashRegister/opening/)` (open register)
 */
class PosViewModel(private val c: AppContainer, val session: Session) : ViewModel() {

    enum class Stage { LOADING, OPEN_CASH_REGISTER, HOME, PAYMENT, ERROR }

    val subsidiary = session.selectedSubsidiary!!

    var stage by mutableStateOf(Stage.LOADING); private set
    var loadError by mutableStateOf<String?>(null); private set
    var notice by mutableStateOf<UiNotice?>(null); private set

    // ── cash register ────────────────────────────────────────────────────
    var cashRegister by mutableStateOf<CashRegister?>(null); private set
    /** Web: posStore.setCheckoutID(id, code). The sale needs `checkout.code`. */
    var checkout by mutableStateOf<Checkout?>(null); private set
    var checkouts by mutableStateOf<List<Checkout>>(emptyList()); private set
    var openingAmount by mutableStateOf("0"); private set
    var selectedCheckoutId by mutableStateOf<String?>(null); private set
    var openingInProgress by mutableStateOf(false); private set

    // ── catalog ──────────────────────────────────────────────────────────
    val products = mutableStateListOf<Product>()
    var categories by mutableStateOf<List<Category>>(emptyList()); private set
    var selectedCategoryId by mutableStateOf<String?>(null); private set
    var search by mutableStateOf(""); private set
    var catalogLoading by mutableStateOf(false); private set
    var listView by mutableStateOf(false); private set
    private var page = 1
    private var lastPage = 1
    private var catalogJob: Job? = null

    // ── sale ─────────────────────────────────────────────────────────────
    var lines by mutableStateOf<List<CartLine>>(emptyList()); private set
    var summary by mutableStateOf(SaleMath.Summary.EMPTY); private set
    var customer by mutableStateOf<Customer?>(null); private set
    var documentType by mutableStateOf(DocumentType.RECEIPT); private set
    var generalDiscount by mutableStateOf(GeneralDiscount()); private set
    var customerQuery by mutableStateOf(""); private set
    var customerResults by mutableStateOf<List<Customer>>(emptyList()); private set
    var customerSearching by mutableStateOf(false); private set
    private var customerJob: Job? = null

    // ── payment ──────────────────────────────────────────────────────────
    var paymentMethods by mutableStateOf<List<PaymentMethod>>(emptyList()); private set
    var payments by mutableStateOf<List<Payment>>(emptyList()); private set
    var paymentAlert by mutableStateOf<String?>(null); private set
    var printTicket by mutableStateOf(session.ticketPrint); private set
    var openDrawer by mutableStateOf(session.openCashDrawer); private set
    var saving by mutableStateOf(false); private set
    /** Web: "Ver PDF" toggle, default user_setting.show_pdf. */
    var showPdf by mutableStateOf(session.showPdf); private set
    fun toggleShowPdf() { showPdf = !showPdf }
    /** Rendered PDF (sale or quote) shown in [PdfDialog]. */
    var salePdf by mutableStateOf<java.io.File?>(null); private set
    var pdfTitle by mutableStateOf("Comprobante"); private set
    /**
     * Web: posStore.lastSale (persisted) for "Pdf / Reimprimir Última Venta".
     * Kept per subsidiary in the app preferences so it survives a restart.
     */
    private val lastSalePrefs by lazy { c.app.getSharedPreferences("pos_last_sale", android.content.Context.MODE_PRIVATE) }
    private var lastSaleId by mutableStateOf<String?>(null)
    private var lastSaleDocumentType: String? = null

    private fun rememberLastSale(id: String?, documentType: String?) {
        if (id == null) return
        lastSaleId = id
        lastSaleDocumentType = documentType
        lastSalePrefs.edit().putString("id_${subsidiary.id}", id).putString("type_${subsidiary.id}", documentType).apply()
    }
    var salePdfLoading by mutableStateOf(false); private set
    private var salePdfJob: Job? = null
    fun closeSalePdf() { salePdfJob?.cancel(); salePdf = null; salePdfLoading = false }

    /** Web: downloadPdfMutation -> GET /billing/sales/{id}/custom-pdf-base64. */
    private fun loadSalePdf(saleId: String) {
        pdfTitle = "Comprobante"
        salePdfJob?.cancel()
        salePdfLoading = true
        salePdfJob = viewModelScope.launch {
            try {
                salePdf = c.pos.salePdf(saleId, c.app.cacheDir)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error(e.message ?: "No se pudo cargar el PDF de la venta")
            } finally { salePdfLoading = false }
        }
    }

    /** Quotes do not move stock (web: getQuoteMode().active skips the stock checks). */
    val canMoveInventory: Boolean get() = session.movesInventory && !quoteMode
    val electronicInvoiceAllowed: Boolean
        get() = session.useEdocument && subsidiary.useEdocument && !session.signatureExpire.isNullOrBlank()

    fun consumeNotice() { notice = null }
    private fun info(text: String) { notice = UiNotice(text, false) }
    private fun error(text: String) { notice = UiNotice(text, true) }
    /** Snackbar from the UI (form validations). */
    fun showNotice(text: String, isError: Boolean = false) { notice = UiNotice(text, isError) }

    // ════════════════════════════════════════════════════════════════════
    // Loading (web: Home.vue onMounted + isCashRegisterOpen guard)
    // ════════════════════════════════════════════════════════════════════

    fun load() {
        restoreLastSale()
        stage = Stage.LOADING
        loadError = null
        viewModelScope.launch {
            try {
                val register = c.pos.cashRegister(subsidiary.id)
                if (register == null) {
                    checkouts = c.pos.allowedCheckouts(subsidiary.id)
                    selectedCheckoutId = checkouts.singleOrNull()?.id
                    stage = Stage.OPEN_CASH_REGISTER
                    return@launch
                }
                enterHome(register)
            } catch (e: Exception) {
                loadError = e.message ?: ApiException.GENERIC
                stage = Stage.ERROR
            }
        }
    }

    private suspend fun enterHome(register: CashRegister) {
        cashRegister = register
        checkout = resolveCheckout(register)
        resetDocumentType()
        stage = Stage.HOME
        // Web: enumsStore (product types for combos / price lists, business types).
        viewModelScope.launch {
            runCatching { c.pos.enums() }.getOrNull()?.let { enums ->
                ProductTypes.load(enums)
                BusinessTypes.load(enums)
                RestaurantPos.loadEnums(enums)
                // bussiness_type is the enum uuid: only now can a restaurant be recognized.
                val restaurant = BusinessTypes.isRestaurant(subsidiary.businessType)
                if (restaurant != isRestaurant) { isRestaurant = restaurant; reloadCatalog() }
                if (lines.isNotEmpty()) commit(lines, full = true)
            }
        }
        viewModelScope.launch { runCatching { categories = c.pos.categories() } }
        viewModelScope.launch { runCatching { paymentMethods = c.pos.paymentMethods() } }
        viewModelScope.launch {
            runCatching { c.pos.finalConsumer() }.getOrNull()?.let { if (customer == null) selectCustomer(it) }
        }
        reloadCatalog()
    }

    /**
     * Web: posStore.initializeSale / useEnsureSaleDataAssigned — the checkout is
     * the row of GET /pos/subsidiaries/{id}/get-allowed-checkouts whose id is the
     * open register's `checkout_id`, and the sale sends its `{ id, code }`.
     * The allowed list is the source of truth, as on the web. The checkout
     * embedded in the register or the subsidiary is only a fallback when that
     * list cannot be loaded, and only with the same id and a code. (The old
     * order took the register's `checkout_code` first, which is not the
     * checkout's code and failed the backend's checkout.code validation.)
     */
    private suspend fun resolveCheckout(register: CashRegister): Checkout? {
        val wanted = register.checkoutId
        if (wanted.isBlank()) return null
        fun match(c: Checkout?) = c?.takeIf { it.id == wanted && it.code.isNotBlank() }
        match(checkouts.firstOrNull { it.id == wanted })?.let { return it }
        val allowed = runCatching { c.pos.allowedCheckouts(subsidiary.id) }.getOrNull().orEmpty()
        if (allowed.isNotEmpty()) {
            checkouts = allowed
            return match(allowed.firstOrNull { it.id == wanted })
        }
        match(register.raw.obj("checkout")?.let(PosMappers::checkout))?.let { return it }
        return match(subsidiary.raw.obj("open_cash_register")?.obj("checkout")?.let(PosMappers::checkout))
    }

    /** Web: `resetDocumentType()` in posStore. */
    private fun resetDocumentType() {
        documentType = if (electronicInvoiceAllowed && session.preferredDocumentType == DocumentType.ELECTRONIC_INVOICE) {
            DocumentType.ELECTRONIC_INVOICE
        } else {
            DocumentType.RECEIPT
        }
    }

    fun onDocumentType(code: String) {
        if (code == DocumentType.ELECTRONIC_INVOICE && !electronicInvoiceAllowed) {
            error("La sucursal no tiene habilitada la facturación electrónica.")
            return
        }
        documentType = code
    }

    // ════════════════════════════════════════════════════════════════════
    // Open cash register (web: views/cashRegisterInitialization.vue (components/cashRegister/opening/))
    // ════════════════════════════════════════════════════════════════════

    fun onOpeningAmount(v: String) {
        if (v.isEmpty() || Regex("^\\d*\\.?\\d{0,2}$").matches(v)) openingAmount = v
    }

    fun onCheckout(id: String) { selectedCheckoutId = id }

    fun openCashRegister() {
        val checkoutId = selectedCheckoutId
        if (checkoutId == null) { error("Selecciona una caja."); return }
        if (openingAmount.isBlank()) { error("El monto de apertura es obligatorio."); return }
        openingInProgress = true
        viewModelScope.launch {
            try {
                val warehouseId = subsidiary.mainWarehouse?.str("id")
                val register = c.pos.openCashRegister(openingAmount, checkoutId, warehouseId)
                    ?: c.pos.cashRegister(subsidiary.id)
                if (register == null) {
                    error(ApiException.GENERIC)
                } else {
                    info("Caja abierta")
                    enterHome(register)
                }
            } catch (e: Exception) {
                error(e.message ?: ApiException.GENERIC)
            } finally {
                openingInProgress = false
            }
        }
    }

    // ════════════════════════════════════════════════════════════════════
    // Catalog (web: productsPanel/gridView.vue + useProductList)
    // ════════════════════════════════════════════════════════════════════

    /** Web: the warehouse the register was opened in, else the subsidiary main warehouse. */
    val warehouse: JsonObject?
        get() {
            val id = cashRegister?.warehouseId
            return subsidiary.warehouses.firstOrNull { it.str("id") == id } ?: subsidiary.mainWarehouse
        }

    private val warehouseId: String? get() = cashRegister?.warehouseId ?: subsidiary.mainWarehouse?.str("id")

    /** Web: `SearchMode` (const/posEnums.ts) toggled by the "Nombre / Código" button or F1. */
    enum class SearchMode { STANDARD, CODE }

    // Web: initial mode from user_setting.search_type ("code" -> Código).
    var searchMode by mutableStateOf(if (session.searchTypeCode) SearchMode.CODE else SearchMode.STANDARD); private set

    /** Web: `changeSearchMode()` (button or F1). */
    fun toggleSearchMode() {
        searchMode = if (searchMode == SearchMode.STANDARD) SearchMode.CODE else SearchMode.STANDARD
        // Web: switching back to Nombre re-runs a pending name search.
        if (searchMode == SearchMode.STANDARD && search.trim().length >= 2) reloadCatalog(debounceMs = 300)
    }

    /**
     * Web: `watch(search)` in searchProduct.vue. Nombre searches after 300 ms
     * once there are 2+ characters (or the box is cleared); Código waits for
     * Enter (scanner). While the request is in flight the already loaded
     * products are filtered locally so the grid reacts on the first keystroke
     * (web: useProductLocalFirstSearch).
     */
    fun onSearch(text: String) {
        search = text
        val term = text.trim()
        if (searchMode == SearchMode.CODE && term.isNotEmpty()) return
        if (term.isEmpty() || term.length >= 2) {
            if (term.length >= 2) filterLoadedProducts(term)
            reloadCatalog(debounceMs = 300)
        }
    }

    private var unfiltered: List<Product>? = null

    private fun filterLoadedProducts(term: String) {
        val base = unfiltered ?: products.toList().also { unfiltered = it }
        val needle = term.lowercase()
        val matches = base.filter { p -> p.name.lowercase().contains(needle) || p.skus.any { it.lowercase().contains(needle) } }
        products.clear()
        products.addAll(matches)
    }

    fun onCategory(id: String?) {
        selectedCategoryId = if (selectedCategoryId == id) null else id
        reloadCatalog()
    }

    fun toggleView() { listView = !listView }

    private val weight: Int get() = session.settings.str("weight")?.toIntOrNull() ?: 0
    private val integerWeight: Int get() = session.settings.str("integer_weight")?.toIntOrNull() ?: 0

    /** Web: `getProductCodeSearchCandidates` (weight barcodes drop the weight digits). */
    private fun codeCandidates(term: String): Set<String> {
        val normalized = term.trim().lowercase()
        val out = linkedSetOf(normalized)
        if (normalized.all(Char::isDigit) && weight > 0 && (normalized.length == 13 || normalized.length == 18)) {
            out.add(normalized.dropLast(weight))
        }
        return out
    }

    /**
     * Web: Enter in searchProduct.vue -> gridView.vue. Nombre: search now.
     * Código: first look for an exact SKU in the cart and the loaded products
     * (no network round trip: a scanner gets an instant add, web:
     * addLocalExactCodeProductIfAvailable), then ask the backend in barcode
     * mode and add the product when exactly one comes back
     * (handleMatchedCodeSearchProduct).
     */
    fun onSearchSubmit() {
        val text = search.trim()
        if (searchMode == SearchMode.STANDARD) {
            reloadCatalog()
            return
        }
        if (text.isEmpty()) return
        val candidates = codeCandidates(text)
        val local = lines.firstOrNull { l -> l.product.skus.any { it.trim().lowercase() in candidates } }?.product
            ?: (unfiltered ?: products).firstOrNull { p -> p.skus.any { it.trim().lowercase() in candidates } }
        if (local != null) {
            addProduct(local)
            search = ""
            return
        }
        val wh = warehouseId ?: return
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch {
            catalogLoading = true
            try {
                val result = c.pos.products(wh, 1, text, selectedCategoryId, barcodeMode = true, weight = weight, integerWeight = integerWeight, restaurant = isRestaurant)
                if (result.products.size == 1) {
                    addProduct(result.products.first())
                    search = ""
                } else {
                    if (result.products.isEmpty()) error("No se encontró un producto con el código $text")
                    unfiltered = null
                    products.clear(); products.addAll(result.products)
                    page = result.meta.currentPage; lastPage = result.meta.lastPage
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally {
                catalogLoading = false
            }
        }
    }

    private fun reloadCatalog(debounceMs: Long = 0) {
        val wh = warehouseId ?: return
        catalogJob?.cancel()
        // Instant paint from the first-page cache when there is no search.
        if (search.isBlank()) {
            c.pos.cachedFirstPage(wh, selectedCategoryId, isRestaurant)?.let { cached ->
                unfiltered = null
                products.clear(); products.addAll(cached.products)
                page = cached.meta.currentPage; lastPage = cached.meta.lastPage
            }
        }
        catalogJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            catalogLoading = true
            try { reload(wh) } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally { catalogLoading = false }
        }
    }

    private suspend fun reload(wh: String) {
        val term = search.trim().takeIf { searchMode == SearchMode.STANDARD && it.length >= 2 }
        val result = c.pos.products(wh, 1, term, selectedCategoryId, restaurant = isRestaurant)
        unfiltered = null
        products.clear()
        products.addAll(result.products)
        page = result.meta.currentPage
        lastPage = result.meta.lastPage
    }

    /** Web: infinite scroll `loadMore` in gridView.vue. */
    fun loadMore() {
        if (catalogLoading || page >= lastPage) return
        val wh = warehouseId ?: return
        val term = search.trim().takeIf { searchMode == SearchMode.STANDARD && it.length >= 2 }
        catalogJob = viewModelScope.launch {
            catalogLoading = true
            try {
                val result = c.pos.products(wh, page + 1, term, selectedCategoryId, restaurant = isRestaurant)
                val known = products.mapTo(HashSet()) { it.id }
                products.addAll(result.products.filter { it.id !in known })
                page = result.meta.currentPage
                lastPage = result.meta.lastPage
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally { catalogLoading = false }
        }
    }

    // ════════════════════════════════════════════════════════════════════
    // Cart (web: posStore cart actions)
    // ════════════════════════════════════════════════════════════════════

    /**
     * Recalculates only the lines that changed. PosCart returns the same
     * instances for untouched lines, so one +1 on a 40-line sale costs one
     * line of 15-decimal math instead of 40 (the web recalculates every
     * detail on each change). [full] is for customer / general discount
     * changes, which affect every line.
     */
    private fun commit(incoming: List<CartLine>, full: Boolean = false) {
        // Web: syncExtraDetails() after each restaurant cart change (not while collecting an order).
        val next = if (isRestaurant && !fromOrder) RestaurantPos.syncExtras(incoming) else incoming
        val recalculated = if (full) {
            PosCart.recalculate(next, customer, generalDiscount)
        } else {
            val previous = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<CartLine, Boolean>())
            previous.addAll(lines)
            val changedIdx = next.indices.filter { next[it] !in previous }
            if (changedIdx.isEmpty()) next else {
                val fresh = PosCart.recalculate(changedIdx.map { next[it] }, customer, generalDiscount)
                val out = next.toMutableList()
                changedIdx.forEachIndexed { i, idx -> out[idx] = fresh[i] }
                out
            }
        }
        lines = recalculated
        summary = PosCart.summary(recalculated, subsidiary.applyTip)
        syncCartAmounts(recalculated)
    }

    /**
     * Quantity per product for the badges on the product cards. A snapshot
     * map: only the card whose quantity changed recomposes, not the grid.
     */
    val cartAmounts = mutableStateMapOf<String, String>()

    private fun syncCartAmounts(current: List<CartLine>) {
        val now = HashMap<String, String>(current.size * 2)
        current.forEach { now[it.productId] = it.amountText.ifEmpty { it.amount.toPlainString() } }
        cartAmounts.keys.filter { it !in now }.forEach { cartAmounts.remove(it) }
        now.forEach { (id, amount) -> if (cartAmounts[id] != amount) cartAmounts[id] = amount }
    }

    fun indexOfProduct(productId: String): Int = lines.indexOfFirst { it.productId == productId }

    fun increaseProduct(productId: String) {
        val i = indexOfProduct(productId)
        if (i >= 0) increase(i)
    }

    fun decreaseProduct(productId: String) {
        val i = indexOfProduct(productId)
        if (i < 0) return
        if (lines[i].amount <= BigDecimal.ONE) delete(i) else decrease(i)
    }

    fun addProduct(product: Product) {
        // Web restaurant productCard: a collected order takes no new products.
        if (isRestaurant && order?.id != null) { error("No se pueden agregar productos a ordenes existentes"); return }
        val (next, result) = PosCart.add(lines, product, canMoveInventory)
        when (result) {
            AddResult.OutOfStock -> error("Producto sin stock")
            AddResult.StockLimitReached -> error("No hay más stock disponible")
            AddResult.Added -> {}
        }
        if (result != AddResult.OutOfStock) commit(next)
    }

    fun increase(index: Int) {
        val line = lines.getOrNull(index) ?: return
        if (isRestaurant && fromOrder) return // web: "+" is disabled while collecting an order
        if (canMoveInventory && !line.product.isServiceOrVirtual && line.amount >= line.product.stockWarehouse) {
            error("No hay más stock disponible")
            return
        }
        commit(PosCart.increase(lines, index))
    }

    fun decrease(index: Int) = commit(PosCart.decrease(lines, index))
    fun delete(index: Int) = commit(PosCart.delete(lines, index))

    fun updateAmount(index: Int, text: String) {
        if (isRestaurant && fromOrder) return // web: the amount is read only while collecting an order
        val next = PosCart.updateAmount(lines, index, text) ?: return
        commit(next)
    }

    /** Web: `generalDiscountDialog` -> posStore.setGeneralDiscount. */
    fun setGeneralDiscount(percentage: String) {
        val p = dec(percentage)
        if (p < BigDecimal.ZERO || p > BigDecimal(100)) { error("El descuento debe estar entre 0 y 100."); return }
        generalDiscount = GeneralDiscount(p)
        selectedSurchargeId = null
        commit(lines, full = true)
    }

    /** Web: "Limpiar Venta" -> posStore.resetSale(). */
    fun clearSale() {
        lines = emptyList()
        cartAmounts.clear()
        summary = SaleMath.Summary.EMPTY
        payments = emptyList()
        paymentAlert = null
        generalDiscount = GeneralDiscount()
        selectedSurchargeId = null
        resetDocumentType()
        resetRestaurantSale()
        viewModelScope.launch { runCatching { c.pos.finalConsumer() }.getOrNull()?.let { selectCustomer(it) } }
    }

    // ════════════════════════════════════════════════════════════════════
    // Customer (web: components/salePanel/clientSearch + useClients)
    // ════════════════════════════════════════════════════════════════════

    fun onCustomerQuery(text: String) {
        customerQuery = text
        customerJob?.cancel()
        if (text.trim().length < 3) { customerResults = emptyList(); return }
        customerJob = viewModelScope.launch {
            delay(350)
            customerSearching = true
            try { customerResults = c.pos.searchCustomers(text) } catch (_: Exception) {
            } finally { customerSearching = false }
        }
    }

    /**
     * Enter in "Ingresa Cédula o RUC": search now and pick the client when the
     * identity matches exactly (web: searchClient.vue autocomplete).
     */
    fun onCustomerSubmit() {
        val text = customerQuery.trim()
        if (text.isEmpty()) return
        customerJob?.cancel()
        customerJob = viewModelScope.launch {
            customerSearching = true
            try {
                val found = c.pos.searchCustomers(text)
                val exact = found.firstOrNull { it.identity == text }
                when {
                    exact != null -> selectCustomer(exact)
                    found.isEmpty() -> { customerResults = emptyList(); error("No se encontró el cliente $text") }
                    else -> customerResults = found
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally { customerSearching = false }
        }
    }

    fun clearCustomerSearch() {
        customerJob?.cancel()
        customerQuery = ""
        customerResults = emptyList()
    }

    /** Web: back to "Consumidor final" (deleteCustomer + default client). */
    fun useFinalConsumer() {
        viewModelScope.launch { runCatching { c.pos.finalConsumer() }.getOrNull()?.let { selectCustomer(it) } }
    }

    fun selectCustomer(value: Customer) {
        customer = value
        // Web setCustomer: a delivery record bills the customer picked last.
        order?.deliveryRecord?.let { r -> order = order?.copy(deliveryRecord = r.copy(invoicePersonId = value.id)) }
        customerQuery = ""
        customerResults = emptyList()
        // Customer discounts take part in the automatic best discount.
        if (lines.isNotEmpty()) commit(lines, full = true)
    }

    // ════════════════════════════════════════════════════════════════════
    // Payment (web: paymentMethodsView.vue)
    // ════════════════════════════════════════════════════════════════════

    /** Web: F4 / "Terminar Venta" -> goToPaymentMethods(). */
    fun goToPayment() {
        // Web: in quote mode "Terminar Venta" opens "Guardar Cotización" instead.
        if (quoteMode) { openDialog(Dialog.QUOTE); return }
        if (lines.isEmpty()) { error("Debes agregar productos a la venta"); return }
        if (PosCart.hasInvalidAmounts(lines)) { error("Revisa las cantidades de la venta."); return }
        if (customer == null) { error("Selecciona un cliente."); return }
        paymentAlert = null
        stage = Stage.PAYMENT
        viewModelScope.launch {
            if (paymentMethods.isEmpty()) runCatching { paymentMethods = c.pos.paymentMethods(forceRefresh = true) }
            // Web: user_setting.uses_cash_default_payment adds cash automatically.
            if (payments.isEmpty() && session.usesCashDefaultPayment) {
                paymentMethods.firstOrNull { PaymentFlow.isCash(it) }?.let { addPayment(it) }
            }
        }
    }

    fun backToHome() { stage = Stage.HOME }

    fun addPayment(method: PaymentMethod) {
        paymentAlert = null
        when (val plan = PaymentFlow.planAdd(method, payments, paymentMethods, summary.totalDecimal, session.usesDetailedPayment, customer, additionalTipAmount)) {
            is PaymentFlow.AddPlan.Append -> {
                payments = if (plan.clearExisting) listOf(plan.payment) else payments + plan.payment
                if (plan.clearExisting) info(PaymentFlow.MSG_TIP_CLEARED_PAYMENTS)
            }
            is PaymentFlow.AddPlan.Error -> error(plan.message)
            is PaymentFlow.AddPlan.Info -> info(plan.message)
            PaymentFlow.AddPlan.Duplicate -> paymentAlert = "El método de pago ya ha sido agregado."
        }
    }

    fun removePayment(index: Int) {
        payments = payments.filterIndexed { i, _ -> i != index }
        paymentAlert = null
    }

    fun updatePaymentAmount(index: Int, text: String) {
        if (text.isNotEmpty() && !Regex("^\\d*\\.?\\d{0,2}$").matches(text)) return
        payments = payments.mapIndexed { i, p -> if (i == index) p.copy(amountText = text) else p }
    }

    fun setPaymentAmount(index: Int, amount: BigDecimal) =
        updatePaymentAmount(index, amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())

    fun togglePrintTicket() { printTicket = !printTicket }
    fun toggleOpenDrawer() { openDrawer = !openDrawer }

    val validation: PaymentFlow.Validation
        get() = PaymentFlow.validate(payments, paymentMethods, summary.totalDecimal, additionalTipAmount)

    fun methodOf(payment: Payment): PaymentMethod? = paymentMethods.firstOrNull { it.id == payment.paymentMethodId }

    /** Web: `saveSale()` in paymentMethodsView.vue. */
    fun saveSale() {
        if (saving) return
        if (payments.isEmpty()) { error("Debe agregar al menos un método de pago."); return }
        val v = validation
        if (v.nonCashExceedsTotal) { paymentAlert = "Monto Excede el Total de la Venta"; return }
        if (v.pending.signum() > 0) { error("El monto recibido es menor al total de la venta."); return }
        if (isRestaurant) {
            if (lines.isEmpty()) { error("No hay productos en la venta"); return }
            // Web: subsidiary.uses_turn asks for a turn on a sale that is not an order.
            if (usesTurn && orderTurn == null && order == null) { restaurantDialog = RestaurantDialog.TURN; return }
        }
        val restaurant = isRestaurant
        val mode = restaurantMode
        val register = cashRegister ?: return
        val cust = customer ?: return
        val wh = warehouse ?: JsonObject(mapOf("id" to JsonPrimitive(warehouseId ?: "")))
        saving = true
        viewModelScope.launch {
            try {
                val checkout = checkout ?: resolveCheckout(register)?.also { checkout = it }
                if (checkout == null) {
                    error("No se pudo cargar la caja (código de caja). Cierra y vuelve a abrir el punto de venta.")
                    return@launch
                }
                val payload = SalePayload.build(
                    SalePayload.Input(
                        date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
                        documentType = documentType,
                        observation = saleObservation,
                        checkout = checkout,
                        cashRegisterId = register.id,
                        subsidiary = subsidiary.raw,
                        applyTip = subsidiary.applyTip,
                        warehouse = wh,
                        customer = cust,
                        settings = session.settings,
                        lines = lines,
                        summary = summary,
                        payments = payments,
                        paymentMethods = paymentMethods,
                        received = v.received,
                        // Web (restaurant): the change against the sale total, the tip travels apart.
                        change = if (restaurant) (v.received - summary.totalDecimal).setScale(2, java.math.RoundingMode.HALF_UP).max(BigDecimal.ZERO) else v.change,
                        restaurant = if (restaurant) {
                            SalePayload.Restaurant(
                                order = RestaurantPos.orderJson(order, mode),
                                orderDetails = if (fromOrder) emptyList() else lines,
                                orderTurn = orderTurn,
                                additionalTip = additionalTip,
                            )
                        } else null,
                    ),
                )
                val sale = if (restaurant) restaurantRepo.saveSale(payload) else c.pos.saveSale(payload)
                info("Venta Realizada")
                val saleId = sale.str("id")
                rememberLastSale(saleId, documentType)
                if (restaurant) rememberOrderPrint(sale)
                // Web: router.push({ query: { show_pdf } }) -> salePanel showPdfLastSale().
                if (showPdf && saleId != null) loadSalePdf(saleId)
                if (printTicket && saleId != null) {
                    val printed = if (restaurant) {
                        c.printer.send(restaurantPrintUrl(sale, saleId, mode))
                    } else c.printer.printSale(documentType, saleId, openDrawer)
                    when (printed) {
                        PrinterAppLauncher.Result.Sent -> info("Comprobante Impreso")
                        PrinterAppLauncher.Result.AppMissing -> error("Instala la app Wanqara Impresoras para imprimir.")
                        PrinterAppLauncher.Result.NotPrintable -> error("Error al Imprimir Comprobante")
                    }
                }
                clearSale()
                stage = Stage.HOME
                reloadCatalog() // stock changed
            } catch (e: Exception) {
                error(e.message ?: ApiException.GENERIC)
            } finally {
                saving = false
            }
        }
    }

    /** Web: "Abrir Gaveta". The printers app has no drawer-only schema yet. */
    fun openDrawerOnly() {
        info("La apertura de gaveta se hace al imprimir el comprobante.")
    }

    fun logout() {
        c.auth.logout()
        c.pos.clearCaches()
    }

    fun changeSubsidiary() {
        c.pos.clearCaches()
        c.sessions.clearSubsidiary()
    }
    // ════════════════════════════════════════════════════════════════════
    // Second round: people list, SRI lookup, quick client, surcharge,
    // saved sales, quotes, price edit, product info, last sale actions.
    // ════════════════════════════════════════════════════════════════════

    val extras by lazy { PosExtrasRepository(c.api) }

    /** Which POS dialog is open; any button (header, ⋮ menu, phone tabs) can open one. */
    enum class Dialog { PEOPLE, QUICK_CLIENT, SAVED_SALES, SAVE_SALE, QUOTE, SURCHARGE, GENERAL_DISCOUNT, PRICE_TYPE }
    var dialog by mutableStateOf<Dialog?>(null); private set
    /** Identity the quick client form opens with (web: clientSearch prop). */
    var quickClientIdentity by mutableStateOf(""); private set

    fun openDialog(d: Dialog) {
        when (d) {
            Dialog.SAVE_SALE -> if (lines.isEmpty()) { error("No se puede guardar una venta vacía. Agrega productos antes de guardar."); return }
            Dialog.QUOTE -> if (lines.isEmpty()) { error("No hay productos para cotizar"); return }
            Dialog.SAVED_SALES -> loadDrafts()
            Dialog.SURCHARGE -> loadSurcharges()
            Dialog.PEOPLE -> openPeople()
            Dialog.QUICK_CLIENT -> loadClientCatalogs()
            Dialog.GENERAL_DISCOUNT -> Unit
            Dialog.PRICE_TYPE -> if (!hasAlternativePrices) return
        }
        dialog = d
    }

    /** Web: triggerClientSearch / openQuickEditClient -> quickClientCreation with clientSearch. */
    fun openQuickClient(identity: String) {
        quickClientIdentity = identity.trim()
        openDialog(Dialog.QUICK_CLIENT)
    }

    fun closeDialog() { dialog = null }

    /** "Impresoras" (the printers app built in): full screen over the POS. */
    var printersOpen by mutableStateOf(false); private set
    fun openPrinters() { printersOpen = true }
    fun closePrinters() { printersOpen = false }

    // ── people (web: POSPersonSelector.vue) ─────────────────────────────
    var peopleQuery by mutableStateOf(""); private set
    var people by mutableStateOf<List<Customer>>(emptyList()); private set
    var peopleLoading by mutableStateOf(false); private set
    private var peopleMeta = PageMeta(1, 1, 0)
    private var peopleJob: Job? = null

    fun openPeople() {
        peopleQuery = ""
        loadPeople(reset = true, debounceMs = 0)
    }

    /** Web: 700 ms debounce on the "Busca lo que necesites..." field. */
    fun onPeopleQuery(text: String) {
        peopleQuery = text
        loadPeople(reset = true, debounceMs = 700)
    }

    fun loadMorePeople() {
        if (peopleLoading || peopleMeta.currentPage >= peopleMeta.lastPage) return
        loadPeople(reset = false, debounceMs = 0)
    }

    private fun loadPeople(reset: Boolean, debounceMs: Long) {
        peopleJob?.cancel()
        val page = if (reset) 1 else peopleMeta.currentPage + 1
        peopleJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            peopleLoading = true
            try {
                val (list, meta) = extras.people(peopleQuery, page)
                people = if (reset) list else (people + list).distinctBy { it.id }
                peopleMeta = meta
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally { peopleLoading = false }
        }
    }

    /** Web: handleAssignPerson -> "Cliente asignado correctamente". */
    fun assignPerson(person: Customer) {
        selectCustomer(person)
        info("Cliente asignado correctamente")
    }

    // ── quick client creation (web: quickClientCreation.vue) ────────────
    var identityCodes by mutableStateOf<List<IdentityCode>>(emptyList()); private set
    var provinces by mutableStateOf<List<Province>>(emptyList()); private set
    var cadastreLoading by mutableStateOf(false); private set
    var clientSaving by mutableStateOf(false); private set

    val requireAddress: Boolean get() = session.validatorValue("person_client_forms", "require_address")
    val requirePhone: Boolean get() = session.validatorValue("person_client_forms", "require_phone")
    val requireCity: Boolean get() = session.validatorValue("person_client_forms", "require_city")

    fun loadClientCatalogs() {
        if (identityCodes.isEmpty()) viewModelScope.launch { runCatching { identityCodes = extras.identityCodes() } }
        if (requireCity && provinces.isEmpty()) viewModelScope.launch { runCatching { provinces = extras.provinces() } }
    }

    /**
     * Web: getPersonData() -> POST /general/cadastres/identity. [onResult]
     * gets the person found (own records or SRI), or null when nothing was
     * found / the lookup failed: the form is then filled by hand.
     */
    fun lookupIdentity(identity: String, onResult: (JsonObject?) -> Unit) {
        if (identity.isBlank() || cadastreLoading) return
        cadastreLoading = true
        viewModelScope.launch {
            try {
                onResult(extras.cadastre(identity))
            } catch (e: Exception) {
                val message = (e as? ApiException.Http)?.message
                if (message != null) error(message)
                onResult(null)
            } finally { cadastreLoading = false }
        }
    }

    /**
     * Web: submit(). An untouched looked-up client is assigned as found
     * (WS-1343); otherwise POST /pos/people and assign the saved client with
     * the tariff (discounts) of the lookup.
     */
    fun saveQuickClient(body: JsonObject, lookup: JsonObject?, changed: Boolean, onDone: () -> Unit) {
        if (!changed && lookup != null) {
            assignPerson(PosMappers.customer(lookup))
            onDone()
            return
        }
        clientSaving = true
        viewModelScope.launch {
            try {
                val saved = extras.savePosPerson(body)
                if (saved != null) {
                    // Web: withLookupTariff — the save answers without the tariff.
                    val found = lookup?.let { PosMappers.customer(it) }
                    val withTariff = if (found != null && found.id == saved.id && saved.discounts.isEmpty()) saved.copy(discounts = found.discounts) else saved
                    assignPerson(withTariff)
                    onDone()
                } else error("Error al guardar los datos")
            } catch (e: Exception) {
                error(e.message ?: "Error al guardar los datos")
            } finally { clientSaving = false }
        }
    }

    // ── surcharge / general recharge (web: generalPercentageButton.vue) ──
    var surcharges by mutableStateOf<List<Surcharge>>(emptyList()); private set
    var selectedSurchargeId by mutableStateOf<String?>(null); private set

    fun loadSurcharges() {
        viewModelScope.launch { runCatching { surcharges = extras.surcharges() } }
    }

    /** Web: applySaleRecharge(rate). 0 removes it. */
    fun setGeneralRecharge(percentage: String, surchargeId: String? = null) {
        val p = dec(percentage)
        if (p < BigDecimal.ZERO || p > BigDecimal(100)) { error("El recargo debe estar entre 0 y 100."); return }
        generalDiscount = if (p.signum() == 0) GeneralDiscount() else GeneralDiscount(p, isRecharge = true)
        selectedSurchargeId = if (p.signum() == 0) null else surchargeId
        commit(lines, full = true)
    }

    // ── product options (web: salePanel/selectedProductOptions.vue) ─────
    /** Web: can('change_price', 'pos') — the two unit price fields. */
    val canChangePrice: Boolean get() = session.can("change_price", "pos")
    /** Web: can('apply_individual_discount', 'pos') — the line discount. */
    val canIndividualDiscount: Boolean get() = session.can("apply_individual_discount", "pos")
    /** Web: "Tipo de Precio" needs settings.has_product_rates and can('change_price_type', 'pos'). */
    val canChangePriceType: Boolean get() = session.hasProductRates && session.can("change_price_type", "pos")
    /** Web: usePriceTypeApplication `hasAlternativePrices` ("Aplicar tipo de precio" menu item). */
    val hasAlternativePrices: Boolean get() = ProductOptions.hasAlternativePrices(lines)
    val showFullPrice: Boolean get() = subsidiary.showFullPrice

    /** The line whose "Opciones del Producto" dialog is open (by product, since lines move). */
    var optionsProductId by mutableStateOf<String?>(null); private set
    fun openLineOptions(productId: String) { optionsProductId = productId }
    fun closeLineOptions() { optionsProductId = null }

    /**
     * Web: `saveChanges()`. [price] is the "Sin Impuestos" field and [source]
     * the selected "Tipo de Precio" (base when none). A typed price that no
     * list equals is saved as a custom price; picking a list applies it. Then
     * the typed discount (or 0, which takes the discount off) is kept as manual.
     */
    fun saveLineOptions(productId: String, price: BigDecimal?, source: String, typeChanged: Boolean, discountIsPercentage: Boolean, discountText: String) {
        var index = indexOfProduct(productId)
        if (index < 0) return
        val line = lines[index]
        if (!line.product.isComboType && price != null && price.signum() >= 0) {
            val selectedValue = line.product.listPrice(source) ?: line.product.price
            val isManualEdit = price.compareTo(selectedValue) != 0
            val valueChanged = price.compareTo(line.basePrice) != 0
            if (isManualEdit) {
                if (valueChanged) commit(PosCart.setLinePrice(lines, index, ProductOptions.basePriceForSave(price), PriceSource.CUSTOM))
            } else if (typeChanged || valueChanged) {
                commit(PosCart.setLinePrice(lines, index, selectedValue, source))
            }
        }
        index = indexOfProduct(productId)
        if (index < 0) return
        val updated = lines[index]
        val value = ProductOptions.parse(discountText) ?: BigDecimal.ZERO
        if (value.signum() > 0) {
            val rate = updated.product.taxRates.firstOrNull() ?: BigDecimal.ZERO
            val discount = if (discountIsPercentage) {
                ProductOptions.percentageDiscount(updated.price, updated.amount, value)
            } else {
                ProductOptions.fixedDiscount(value, rate)
            }
            val input = ManualDiscountInput(discountIsPercentage, value.stripTrailingZeros().toPlainString(), discount)
            commit(PosCart.assignDiscount(lines, index, discount, input))
        } else {
            commit(PosCart.assignDiscount(lines, index, BigDecimal.ZERO, null))
        }
        optionsProductId = null
    }

    /** Web: "Eliminar" in the options dialog -> deleteProduct(index). */
    fun deleteLine(productId: String) {
        val index = indexOfProduct(productId)
        if (index >= 0) delete(index)
        optionsProductId = null
    }

    /** Web: priceTypeModal.vue "Aplicar" -> applyPriceTypeToSale(priceType). */
    fun applyPriceTypeToSale(source: String) {
        commit(PosCart.applyPriceTypeToAll(lines, source))
        dialog = null
    }

    // ── saved sales (web: "Guardar esta Venta" + views/savedSales.vue) ──
    var draftSales by mutableStateOf<List<DraftSale>>(emptyList()); private set
    var draftsLoading by mutableStateOf(false); private set
    var draftSaving by mutableStateOf(false); private set

    fun saveDraft(label: String, onDone: () -> Unit) {
        if (lines.isEmpty()) { error("Debes agregar productos a la venta"); return }
        draftSaving = true
        viewModelScope.launch {
            try {
                val body = buildJsonObject {
                    put("details", buildJsonArray { lines.forEach { add(SalePayload.detail(it)) } })
                    put("customer_id", customer?.id)
                    put("summary", SalePayload.summary(summary))
                    put("subsidiary", subsidiary.raw)
                    put("label_identity", label.trim())
                }
                extras.saveDraftSale(body)
                info("Tu venta ha sido guardada")
                clearSale()
                onDone()
            } catch (e: Exception) {
                error(e.message ?: ApiException.GENERIC)
            } finally { draftSaving = false }
        }
    }

    fun loadDrafts() {
        draftsLoading = true
        viewModelScope.launch {
            try { draftSales = extras.draftSales(subsidiary.id) } catch (e: Exception) {
                error(e.message ?: ApiException.GENERIC)
            } finally { draftsLoading = false }
        }
    }

    /** Web: recoverSale(): general percentage off, lines with their discounts kept as manual. */
    fun recoverDraft(draft: DraftSale) {
        val now = System.currentTimeMillis()
        val recovered = draft.raw.arr("details")?.mapNotNull { it as? JsonObject }?.mapIndexedNotNull { i, d ->
            val productJson = d.obj("product") ?: return@mapIndexedNotNull null
            val product = PosMappers.product(productJson)
            val amount = dec(d.str("amount")).takeIf { it.signum() > 0 } ?: BigDecimal.ONE
            val discount = dec(d.str("discount"))
            // Web: setDetails -> normalizeDetailPricing(detail, document = true):
            // the line keeps the price it was saved with (source "document").
            val savedPrice = d.str("price")?.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }
            CartLine(
                product = product,
                amount = amount,
                amountText = amount.plain(),
                price = savedPrice ?: product.price,
                discount = discount,
                isEdited = discount.signum() > 0,
                manualDiscountQuantity = if (discount.signum() > 0) amount else null,
                lastUpdated = now - i,
                customPrice = savedPrice,
                priceSource = if (savedPrice != null) PriceSource.DOCUMENT else PriceSource.BASE,
            )
        }.orEmpty()
        generalDiscount = GeneralDiscount()
        selectedSurchargeId = null
        draft.raw.obj("customer")?.let { selectCustomer(PosMappers.customer(it)) }
        commit(recovered, full = true)
        info("Venta recuperada exitosamente")
    }

    fun deleteDraft(draft: DraftSale) {
        viewModelScope.launch {
            try {
                extras.deleteDraftSale(draft.id)
                draftSales = draftSales.filter { it.id != draft.id }
                info("Venta eliminada exitosamente")
            } catch (e: Exception) { error("Error al eliminar la venta guardada") }
        }
    }

    // ── quote mode (web: posStore.quoteMode + salePanel saveQuote) ──────
    var quoteMode by mutableStateOf(false); private set
    var quoteSaving by mutableStateOf(false); private set

    /** Web: the "Cotizar" button is disabled without can('create', 'quotes') or settings.has_quotes. */
    val canQuote: Boolean get() = session.hasQuotes && session.can("create", "quotes")
    val quotePdfDefault: String get() = session.quotePdfDefault

    fun toggleQuoteMode() {
        if (!quoteMode && !canQuote) { error("No tienes permiso para crear cotizaciones"); return }
        quoteMode = !quoteMode
        info(if (quoteMode) "Modo cotización activado" else "Modo venta activado")
    }

    /**
     * Web: saveQuote() -> POST /billing/quotes { observation, payment_terms,
     * details[{ product, amount, price, discount, total }], checkout_id,
     * subsidiary_id, person_id }, then the PDF per "PDF Resumido / Detallado /
     * No mostrar PDF", and (web on Android) the quote ticket in the printers app.
     */
    fun saveQuote(observation: String, paymentTerms: String, pdfChoice: String, onDone: () -> Unit) {
        if (lines.isEmpty()) { error("No hay productos para cotizar"); return }
        if (observation.isBlank() || paymentTerms.isBlank()) { error("Debes llenar todos los campos"); return }
        quoteSaving = true
        viewModelScope.launch {
            try {
                val checkoutNow = checkout ?: cashRegister?.let { resolveCheckout(it) }
                val body = buildJsonObject {
                    put("observation", observation.trim())
                    put("payment_terms", paymentTerms.trim())
                    putJsonArray("details") {
                        lines.forEach { l ->
                            addJsonObject {
                                put("product", l.product.raw)
                                put("amount", SaleMath.decimalString(l.amount))
                                put("price", SaleMath.decimalString(l.price))
                                put("discount", SaleMath.decimalString(l.amounts.discount))
                                put("total", SaleMath.decimalString(l.amounts.total))
                            }
                        }
                    }
                    put("checkout_id", checkoutNow?.id ?: "")
                    put("subsidiary_id", subsidiary.id)
                    put("person_id", customer?.id ?: "")
                }
                val quote = extras.saveQuote(body)
                info("Cotización Guardada")
                val id = quote?.str("id")
                if (id != null && pdfChoice != "none") {
                    pdfTitle = "Cotización ${quote?.str("number") ?: ""}".trim()
                    salePdfLoading = true
                    salePdfJob?.cancel()
                    salePdfJob = viewModelScope.launch {
                        try { salePdf = extras.quotePdf(id, pdfChoice == "simple", c.app.cacheDir) } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) { error(e.message ?: "Error al generar el PDF.") } finally { salePdfLoading = false }
                    }
                }
                // Web on Android always sends the quote ticket to the printers app.
                if (id != null) c.printer.send("wanqaraprintermobile:///IMPRESION_COTIZACION,$id")
                lines = emptyList(); cartAmounts.clear(); summary = SaleMath.Summary.EMPTY
                quoteMode = false
                onDone()
            } catch (e: Exception) {
                error(e.message ?: ApiException.GENERIC)
            } finally { quoteSaving = false }
        }
    }

    // ── last sale (web: "Pdf Última Venta" / "Reimprimir Última Venta") ──
    val hasLastSale: Boolean get() = lastSaleId != null

    private fun restoreLastSale() {
        if (lastSaleId != null) return
        lastSaleId = lastSalePrefs.getString("id_${subsidiary.id}", null)
        lastSaleDocumentType = lastSalePrefs.getString("type_${subsidiary.id}", null)
    }

    fun showLastSalePdf() {
        val id = lastSaleId ?: run { error("Aún no hay una venta en esta sesión"); return }
        loadSalePdf(id)
    }

    fun reprintLastSale() {
        val id = lastSaleId ?: run { error("Aún no hay una venta en esta sesión"); return }
        val orderPrintId = lastSalePrefs.getString("order_print_${subsidiary.id}", null)
        val result = if (isRestaurant && orderPrintId != null) {
            val codes = lastSalePrefs.getString("printer_codes_${subsidiary.id}", "").orEmpty().split(",").filter { it.isNotBlank() }
            c.printer.send(PosPrinting.restaurantReprintUrl(lastSaleDocumentType, id, orderPrintId, codes, usesKds))
        } else c.printer.printSale(lastSaleDocumentType, id, false)
        when (result) {
            PrinterAppLauncher.Result.Sent -> info("Comprobante Impreso")
            PrinterAppLauncher.Result.AppMissing -> error("Instala la app Wanqara Impresoras para imprimir.")
            PrinterAppLauncher.Result.NotPrintable -> error("Error al Imprimir Comprobante")
        }
    }

    // ── product info (web: productsPanel/selectedProductOptions.vue) ────
    var infoProduct by mutableStateOf<Product?>(null); private set
    var infoStock by mutableStateOf<List<StockRow>?>(null); private set

    fun openProductInfo(product: Product) {
        infoProduct = product
        infoStock = null
        viewModelScope.launch {
            infoStock = runCatching { extras.productStock(product.id) }.getOrElse { emptyList() }
        }
    }

    fun closeProductInfo() { infoProduct = null; infoStock = null }

    // ════════════════════════════════════════════════════════════════════
    // Restaurant POS (web: views/restaurant_pos/Home.vue, components/restaurant_pos/*,
    // the restaurant actions of posStore and the restaurant paymentMethodsView)
    // ════════════════════════════════════════════════════════════════════

    val restaurantRepo by lazy { RestaurantRepository(c.api) }

    /** Web: `bussiness_type === Restaurante` (rechecked once the enums arrive: the field is a uuid). */
    var isRestaurant by mutableStateOf(BusinessTypes.isRestaurant(subsidiary.businessType)); private set

    /** Web: subsidiary `uses_turn` / `uses_kds`. */
    val usesTurn: Boolean get() = subsidiary.raw.bool("uses_turn")
    val usesKds: Boolean get() = subsidiary.raw.bool("uses_kds")

    /** Web: `SaleData.order` (collected table order, or the delivery / pickup choice). */
    var order by mutableStateOf<RestaurantOrder?>(null); private set
    /** Web: `posStore.isFromOrder` — the lines are a collected order's pending units. */
    var fromOrder by mutableStateOf(false); private set
    /** Web: `DeliveryData.data` — the delivery customer chosen in "Método de Entrega". */
    var deliveryData by mutableStateOf<Delivery?>(null); private set
    /** Web: `SaleData.order_turn`. */
    var orderTurn by mutableStateOf<String?>(null); private set
    /** Web: `SaleData.additional_tip` (Propina Adicional). */
    var additionalTip by mutableStateOf<BigDecimal?>(null); private set
    /** Web: `SaleData.observation` ("Agregar Observación", both POS variants). */
    var saleObservation by mutableStateOf(""); private set

    val additionalTipAmount: BigDecimal get() = if (isRestaurant) additionalTip ?: BigDecimal.ZERO else BigDecimal.ZERO

    /** Web: modeCard.vue / posStore.RestaurantOrderType. */
    val restaurantMode: String get() = RestaurantPos.mode(order, lines.isNotEmpty(), fromOrder)

    /** The lines the sale panel lists: restaurant extras are summed into their own lines but not shown. */
    val visibleLines: List<CartLine> get() = if (isRestaurant) lines.filter { !it.product.isExtra } else lines

    /** Web: "Cobrar pedidos" needs can('list', 'orders') and no delivery / pickup in progress. */
    val canCollectOrders: Boolean get() = session.can("list", "orders") && order?.deliveryRecord == null && order?.type == null
    /** Web: "Delivery" is disabled while collecting an order. */
    val canChooseDelivery: Boolean get() = order?.id == null
    /** Web: "Guardar esta Venta" is disabled with a delivery or pickup set. */
    val canSaveDraft: Boolean get() = !(isRestaurant && (order?.deliveryRecord != null || order?.type != null))

    enum class RestaurantDialog { ORDERS, DELIVERY, TURN, TIP, OBSERVATION }
    var restaurantDialog by mutableStateOf<RestaurantDialog?>(null); private set

    fun openRestaurantDialog(d: RestaurantDialog) {
        when (d) {
            RestaurantDialog.ORDERS -> { if (!canCollectOrders) return; loadOrders() }
            RestaurantDialog.DELIVERY -> if (!canChooseDelivery) return
            else -> Unit
        }
        restaurantDialog = d
    }

    fun closeRestaurantDialog() { restaurantDialog = null }

    /** Web: Home.vue deleteItems / paymentMethodsView after a restaurant sale. */
    private fun resetRestaurantSale() {
        order = null
        fromOrder = false
        deliveryData = null
        orderTurn = null
        additionalTip = null
        saleObservation = ""
    }

    // ── orders (web: restaurants/orderSelector.vue) ─────────────────────
    var orders by mutableStateOf<List<RestaurantOrderCard>>(emptyList()); private set
    var ordersLoading by mutableStateOf(false); private set
    /** Web: areaFilter.vue — null = "Todas". */
    var ordersAreaId by mutableStateOf<String?>(null); private set

    fun loadOrders() {
        ordersLoading = true
        viewModelScope.launch {
            try { orders = restaurantRepo.pendingOrders(subsidiary.id) } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally { ordersLoading = false }
        }
    }

    fun filterOrdersByArea(areaId: String?) { ordersAreaId = areaId }

    /**
     * Web: "Cobrar" -> addOrderToSale: deleteAdditionalTip, setOrderID(id,
     * status), addOrderToDetail(order) (the cart is replaced by the pending
     * units, general percentage off) and setOrderTable(table).
     */
    fun collectOrder(card: RestaurantOrderCard) {
        val orderLines = RestaurantMappers.orderLines(card.raw)
        if (orderLines.isEmpty()) { error("La orden no tiene productos pendientes de pago"); return }
        additionalTip = null
        generalDiscount = GeneralDiscount()
        selectedSurchargeId = null
        deliveryData = null
        order = RestaurantOrder(id = card.id, status = card.status, table = card.table)
        fromOrder = true
        lines = emptyList()
        commit(orderLines, full = true)
        restaurantDialog = null
    }

    // ── delivery (web: orderProductsPanel/deliverySelector.vue + fragments/deliveriesList.vue) ──
    var deliveries by mutableStateOf<List<Delivery>>(emptyList()); private set
    var deliveriesLoading by mutableStateOf(false); private set
    /** The phone [deliveries] belongs to (web: the debounced phone of the query key). */
    var deliveriesPhone by mutableStateOf<String?>(null); private set
    var deliverySaving by mutableStateOf(false); private set
    private var deliveriesJob: Job? = null

    /** Web: refDebounced(phone, 500) + useDeliveries(phone): only 10-digit phones are searched. */
    fun searchDeliveries(phone: String, debounceMs: Long = 500) {
        deliveriesJob?.cancel()
        if (!RestaurantPos.isSearchablePhone(phone)) { deliveriesPhone = null; deliveries = emptyList(); return }
        deliveriesJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            deliveriesLoading = true
            try {
                deliveries = restaurantRepo.deliveries(phone)
                deliveriesPhone = phone
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error(e.message ?: ApiException.GENERIC)
            } finally { deliveriesLoading = false }
        }
    }

    /**
     * Web: deliveriesList submitDeliveryForm: PATCH when editing ("Direcciones
     * actualizadas correctamente"), POST otherwise ("Entrega creada
     * correctamente"), then the list is fetched again. [onError] gets the
     * backend message shown under the form.
     */
    fun saveDelivery(
        editing: Delivery?,
        name: String,
        phone: String,
        observation: String,
        invoicePersonId: String?,
        addresses: List<DeliveryAddress>,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (deliverySaving) return
        deliverySaving = true
        viewModelScope.launch {
            try {
                val body = restaurantRepo.deliveryBody(name, phone, observation, invoicePersonId, addresses)
                if (editing != null) {
                    restaurantRepo.updateDelivery(editing.id, body)
                    info("Direcciones actualizadas correctamente")
                } else {
                    restaurantRepo.createDelivery(body)
                    info("Entrega creada correctamente")
                }
                deliveries = restaurantRepo.deliveries(deliveriesPhone ?: phone.trim())
                onDone()
            } catch (e: Exception) {
                onError((e as? ApiException.Http)?.message ?: "Error al guardar la entrega. Por favor, inténtelo de nuevo.")
            } finally { deliverySaving = false }
        }
    }

    /**
     * Web: saveDeliveryData(): setOrderType(mode), setDeliveryData(delivery)
     * (its invoice person becomes the customer) and, for "Delivery", the
     * delivery record of the chosen address.
     */
    fun saveDeliverySelection(mode: String, delivery: Delivery?, address: DeliveryAddress?) {
        val isDelivery = mode == RestaurantPos.TYPE_DELIVERY
        val addressId = address?.id
        if (isDelivery && (delivery == null || addressId == null)) return
        val record = if (isDelivery && delivery != null && addressId != null) {
            DeliveryRecord(addressId, delivery.id, delivery.invoicePersonId.orEmpty(), delivery.observation)
        } else null
        order = (order ?: RestaurantOrder()).copy(type = mode, deliveryRecord = record)
        deliveryData = if (isDelivery) delivery else null
        delivery?.takeIf { isDelivery }?.invoicePerson?.let { selectCustomer(it) }
        restaurantDialog = null
    }

    /** Web: the ✕ of the delivery card (deleteDeliveryData + deleteDeliveryRecord). */
    fun removeDelivery() {
        order = order?.copy(type = null, deliveryRecord = null)?.takeIf { it.id != null }
        deliveryData = null
    }

    /** The chosen delivery address (web: DeliveryData.data.addresses.find(address_id)). */
    val deliveryAddress: DeliveryAddress?
        get() = order?.deliveryRecord?.addressId?.let { id -> deliveryData?.addresses?.firstOrNull { it.id == id } }

    // ── turn, additional tip, observation ───────────────────────────────
    /** Web: turnAssign.vue "Asignar". */
    fun assignTurn(turn: String) {
        val value = turn.trim()
        if (value.isEmpty()) return
        orderTurn = value
        restaurantDialog = null
    }

    fun removeTurn() { orderTurn = null }

    /** Web: saleOptionsSidebar saveAdditionalTip(). */
    fun saveAdditionalTip(text: String) {
        val amount = dec(text)
        if (amount.signum() <= 0) return
        if (amount.compareTo(additionalTip ?: BigDecimal.ZERO) == 0) {
            info("El monto de propina es el mismo que el actual")
            restaurantDialog = null
            return
        }
        additionalTip = amount
        info("Propina adicional de ${com.wanqara.posnative.core.money.formatCurrency(amount)} guardada correctamente")
        restaurantDialog = null
    }

    /** Web: saleOptionsSidebar deleteAdditionalTip(). */
    fun deleteAdditionalTip() {
        if ((additionalTip ?: BigDecimal.ZERO).signum() <= 0) {
            info("No hay propina adicional para eliminar")
        } else {
            additionalTip = null
            info("Propina adicional eliminada correctamente")
        }
        restaurantDialog = null
    }

    /** Web: addSaleObservation.vue "Guardar" / "Eliminar Observación". */
    fun saveSaleObservation(text: String) { saleObservation = text; restaurantDialog = null }
    fun deleteSaleObservation() { saleObservation = ""; restaurantDialog = null }

    // ── extras and observations per unit (web: restaurant selectedProductOptions.vue) ──
    var extrasCatalog by mutableStateOf<ExtrasCatalog?>(null); private set
    var extrasLoading by mutableStateOf(false); private set
    var extrasError by mutableStateOf(false); private set
    private var extrasKey: Pair<String, Boolean>? = null
    private var extrasJob: Job? = null

    /** Web: useProductExtrasGroups(productId, warehouseId, showGeneralExtras). */
    fun loadExtras(productId: String, includeGeneral: Boolean) {
        val wh = warehouseId ?: return
        val key = productId to includeGeneral
        if (key == extrasKey && (extrasCatalog != null || extrasLoading)) return
        extrasKey = key
        extrasJob?.cancel()
        extrasLoading = true
        extrasError = false
        extrasJob = viewModelScope.launch {
            try {
                extrasCatalog = restaurantRepo.extras(productId, wh, includeGeneral)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                extrasError = true
                extrasCatalog = null
            } finally { extrasLoading = false }
        }
    }

    /**
     * Web: saveChanges() -> setAdditionalInformation(productId, expanded copies),
     * then syncExtraDetails() (done by [commit]).
     */
    fun saveAdditionalInfo(productId: String, items: List<Pair<AdditionalInfo, Int>>) {
        commit(RestaurantPos.setAdditionalInfo(lines, productId, RestaurantPos.expandCopies(items)))
    }

    // ── printing (web: usePosSalePrinting restaurant variant) ───────────
    private fun orderPrintOf(sale: JsonObject): Pair<String, List<String>> {
        val orderPrint = sale.obj("order")?.obj("order_print")
        val codes = orderPrint?.arr("order_print_details")?.flatMap { d ->
            (d as? JsonObject)?.arr("printers")?.mapNotNull { (it as? JsonObject)?.str("code") }.orEmpty()
        }.orEmpty()
        return (orderPrint?.str("id") ?: "") to PosPrinting.collectPrinterCodes(listOf(codes))
    }

    /** Web: buildRestaurantAndroidPrintUrl with the order print of the sale response. */
    private fun restaurantPrintUrl(sale: JsonObject, saleId: String, mode: String): String {
        val (orderPrintId, codes) = orderPrintOf(sale)
        return PosPrinting.restaurantPrintUrl(sale.str("document_type") ?: documentType, saleId, orderPrintId, codes, mode, usesKds, openDrawer)
    }

    /** Kept for "Reimprimir Última Venta" (web: posStore.lastSale.order.order_print). */
    private fun rememberOrderPrint(sale: JsonObject) {
        val (orderPrintId, codes) = orderPrintOf(sale)
        lastSalePrefs.edit()
            .putString("order_print_${subsidiary.id}", orderPrintId.takeIf { it.isNotBlank() })
            .putString("printer_codes_${subsidiary.id}", codes.joinToString(","))
            .apply()
    }

    // Last in the class: Kotlin runs initializers in declaration order, and
    // load() starts on Main.immediate, so every property above must exist first.
    init { load() }
}
