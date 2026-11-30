# Function map: web POS ↔ native POS

Search this file by a web name (`addProductToDetail`, `paymentMethodsView.vue`) or a
native name (`PosCart.add`, `PaymentScreen`). Same format as the printers app's
`docs/FUNCTION_MAP.md` so the two native POS versions can be compared row by row.

- Web paths are relative to `wanqara-10-front/src` (branch `develop`).
- Native paths are relative to `app/src/main/java/com/wanqara/posnative`.
- "Same" in Notes means the behaviour and messages were ported 1:1. Anything else says what changed.

---

## 1. Session, login and API

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `api/axios.ts` | axios instance (`https://{VITE_API_URL}/v1`) | `core/network/ApiClient.kt` | `ApiClient`, `get`, `post`, `url` | OkHttp. Host from `BuildConfig.DEFAULT_API_HOST` (`POS_API_HOST`). `version = "v2"` for sales. |
| `api/axios.ts` | request interceptor (Bearer token, `X-tenant`) | `core/network/ApiClient.kt` | OkHttp interceptor in `ApiClient` | Web reads tenant from the subdomain; native from the login field. |
| `api/axios.ts` | response interceptor 401 → logout + "Sesión expirada…" | `core/network/ApiClient.kt`, `MainActivity.kt` | `SessionEvent.Expired` → `AppRoot` | Same message. |
| `api/axios.ts` | response interceptor 402 → subscription error | `core/network/ApiClient.kt`, `MainActivity.kt` | `SessionEvent.SubscriptionError` | Shows a snackbar instead of the web subscription page. |
| `api/axios.ts` (error handling in views) | `error.response.data.message` / `errors` | `core/network/ApiException.kt` | `ApiException.serverMessage`, `fieldErrors`, `GENERIC` | Same generic text. |
| `stores/userStore.ts` | `token`, `user`, `logout()` | `core/session/SessionStore.kt` | `SessionStore.session`, `saveLogin`, `logout` | SharedPreferences instead of encrypted localStorage. |
| `stores/settingsStore.ts` | settings getters (`moves_inventory`, `use_edocument`, …) | `core/session/Session.kt` | `Session.movesInventory`, `useEdocument`, `usesDetailedPayment`, `signatureExpire` | Same keys. |
| `stores/userStore.ts` (`user.user_setting`) | `document_type`, `ticket_print`, `open_chash_register`, `uses_cash_default_payment`, `is_products_panel_first` | `core/session/Session.kt` | `preferredDocumentType`, `ticketPrint`, `openCashDrawer`, `usesCashDefaultPayment`, `isProductsPanelFirst` | Same keys (including the `open_chash_register` typo). |
| `stores/userStore.ts` (`user.subsidiaries`) | subsidiary list | `core/session/Session.kt` | `Session.subsidiaries`, `Subsidiary.from` | `image.base64` is blanked to save memory. |
| `modules/auth/composables/useAuth.ts` | `signIn` → `POST /general/login` | `feature/auth/data/AuthRepository.kt` | `AuthRepository.login` | Same endpoint and body. |
| — (printers app) | `GET /tenants/verify-ruc` | `feature/auth/data/AuthRepository.kt` | `AuthRepository.verifyTenant` | Only when the tenant is a 13-digit RUC. |
| `modules/auth/components/loginForm.vue` | yup schema (email, password) | `feature/auth/domain/LoginValidator.kt` | `validateEmail`, `validatePassword`, `validate` | Same messages and same email regex. |
| — | tenant from subdomain | `feature/auth/domain/LoginValidator.kt` | `validateRuc`, `normalizeTenant`, `isRuc` | Native only: RUC or subdomain field. |
| `modules/auth/components/loginForm.vue` | `onSubmit`, loading, server error | `feature/auth/ui/LoginViewModel.kt` | `LoginViewModel.submit` | Errors show after first submit, then live (vee-validate default). |
| `modules/auth/views/Login.vue` + `loginForm.vue` | split layout (banner + form) | `feature/auth/ui/LoginScreen.kt` | `LoginScreen`, `LoginForm` | Banner hidden under 840 dp, like the web `md` breakpoint. |
| `guards/hasPermissions.ts` | `requiresSubsidiary` → `select-subsidiary` | `MainActivity.kt`, `core/session/SessionStore.kt` | `AppRoot` (`selectedSubsidiary == null`), `saveLogin` (clears the selection) | Shown after every login. |
| `modules/admin/views/SubsidiarySelector.vue` | page layout, `selectSubsidiary`, `handleContinue`, `handleLogout` | `feature/auth/ui/SubsidiaryPickerScreen.kt` | `SubsidiaryPickerScreen`, `WelcomePanel`, `SelectionPanel`, `SubsidiaryCard` | Same texts ("¡Bienvenido de vuelta!", "Seleccionar Sucursal", "Continuar"). |
| `modules/admin/views/SubsidiarySelector.vue` | `checkForAutoSelection` (single subsidiary) | `feature/auth/ui/SubsidiaryPickerScreen.kt` | `LaunchedEffect` in `SubsidiaryPickerScreen` | Same 500 ms + 750 ms messages, then continues. |
| `stores/userStore.ts` | `setSubsidiary` / change subsidiary | `core/session/SessionStore.kt`, `feature/pos/ui/PosViewModel.kt` | `selectSubsidiary`, `clearSubsidiary`, `changeSubsidiary` | "Cambiar sucursal" in the sale panel ⋯ menu and on the cash opening screen. |

## 2. Routing and app shell

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `router/index.ts` + `modules/pos/router/index.ts` | POS routes | `MainActivity.kt`, `feature/pos/ui/PosRoot.kt` | `AppRoot` (`when` on session), `PosRoot` (`when` on `PosViewModel.Stage`) | No navigation library. |
| `modules/pos/guards/isCashRegisterOpen.ts` | redirect to opening when no register | `feature/pos/ui/PosViewModel.kt` | `load()` → `Stage.OPEN_CASH_REGISTER` | Same rule. |
| `components/shared/SnackbarNotification.vue` | `showSnackbar(text, type)` | `core/ui/Snackbar.kt` | `Notifier.show`, `WqSnackbarHost`, `LocalNotifier` | One snackbar replaces the previous one. |
| `theme/LightTheme.ts` | `BLUE_THEME` colors | `core/theme/Color.kt`, `core/theme/Theme.kt` | `WqColors`, `WanqaraTheme` | Same hex values. |
| `components/shared/Fragments/InputLabel.vue` | label with `*` | `core/ui/Components.kt` | `InputLabel` | |
| Vuetify `v-text-field` / `v-btn` | inputs, buttons | `core/ui/Components.kt` | `WqTextField`, `CompactField`, `PrimaryButton`, `TonalButton`, `SquareIconButton`, `KeyBadge` | `CompactField` is a light `BasicTextField` for dense lists. |
| Iconify `mdi--*` icons | icons | `core/ui/WqIcons.kt` | `WqIcons.*` | Only the icons used; no `material-icons-extended`. |

## 3. Cash register

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `modules/pos/composable/useCashRegister.ts` | `GET /pos/users/subsidiaries/{id}/get-cash-register` | `feature/pos/data/PosRepository.kt` | `PosRepository.cashRegister` | |
| `modules/pos/utils/warehouse.ts` | `extractCashRegisterFromPayload` | `feature/pos/data/PosMappers.kt` | `PosMappers.cashRegister` | Same fallbacks (`cash_register`, `open_cash_register`, `active_cash_register`). |
| `modules/pos/utils/warehouse.ts` | `resolveCashRegisterWarehouse`, `resolveActiveWarehouse` | `feature/pos/ui/PosViewModel.kt` | `PosViewModel.warehouse`, `warehouseId` | Register warehouse, else subsidiary main warehouse. |
| `modules/pos/composable/useCheckouts.ts` | `GET /pos/subsidiaries/{id}/get-allowed-checkouts?filter[active]=true` | `feature/pos/data/PosRepository.kt` | `PosRepository.allowedCheckouts` | |
| `modules/pos/composable/useCashRegisterMutations.ts` | `POST /pos/cash-registers` | `feature/pos/data/PosRepository.kt` | `PosRepository.openCashRegister` | Same body `{ opening, checkout: { id }, warehouse_id }`. |
| `modules/pos/views/cashRegisterInitialization.vue`, `components/cashRegister/opening/CheckoutPickList.vue`, `OpeningAmountField.vue` | opening form | `feature/pos/ui/OpenCashRegisterScreen.kt` | `OpenCashRegisterScreen`, `PosViewModel.openCashRegister` | Money counter and last-close summary not ported. |
| `modules/pos/utils/cashRegisterOpening.ts` | `sanitizeAmountInput` (2 decimals) | `feature/pos/ui/PosViewModel.kt` | `onOpeningAmount` | |

## 4. Catalog (products panel)

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `modules/pos/composable/useProducts.ts` + `components/productsPanel/gridView.vue` | `GET /inventory/products-list` (`filter[mode]=02`, `filter[id_warehouse]`, `filter[show_on_sale]`, `filter[search]`, `filter[categories][]`, `include[]=images`, `per_page=100`) | `feature/pos/data/PosRepository.kt` | `PosRepository.products` | Same query. |
| `components/productsPanel/gridView.vue` | infinite scroll `loadMore` | `feature/pos/ui/PosViewModel.kt`, `ProductsPanel.kt` | `PosViewModel.loadMore`, `ProductGrid` | Loads the next page 12 items before the end. |
| `components/productsPanel/searchProduct.vue` | `changeSearchMode` (button "Nombre / Código", F1), `user_setting.search_type` | `feature/pos/ui/ProductsPanel.kt`, `PosViewModel.kt`, `core/session/Session.kt` | `SearchBar`, `toggleSearchMode`, `SearchMode`, `Session.searchTypeCode` | Same labels and placeholders ("Buscar por nombre" / "Buscar por código"). |
| `components/productsPanel/searchProduct.vue` | `watch(search)` (Nombre: 300 ms, 2+ chars), Enter → `searchProduct` | `feature/pos/ui/PosViewModel.kt` | `onSearch`, `onSearchSubmit` | Hardware scanner Enter handled as a key event too. |
| `composable/useProductLocalFirstSearch.ts` | local-first filtering while the request runs | `feature/pos/ui/PosViewModel.kt` | `filterLoadedProducts` | Filters the loaded page on each keystroke. |
| `components/productsPanel/productSearchHelpers.ts` | `applyProductSearchMode` (`mode=barcode`, `settings[integer_weight]`, `settings[weight]`), `getProductCodeSearchCandidates` | `feature/pos/data/PosRepository.kt`, `feature/pos/ui/PosViewModel.kt` | `products(barcodeMode, weight, integerWeight)`, `codeCandidates` | |
| `components/productsPanel/gridView.vue` | `addLocalExactCodeProductIfAvailable`, `handleMatchedCodeSearchProduct` | `feature/pos/ui/PosViewModel.kt` | `onSearchSubmit` (cart + loaded products first, then backend; 1 result → add) | |
| `composable/usePosProductsFirstPageCache.ts` | first catalog page cache | `feature/pos/data/PosRepository.kt` | `cachedFirstPage`, `firstPageCache` (8 entries) | Painted instantly, refreshed in the background. |
| `modules/pos/composable/useCategories.ts`, `posCategoriesCache.ts` | `GET /pos/categories?sort=-order` | `feature/pos/data/PosRepository.kt` | `PosRepository.categories` | In-memory cache. |
| `components/productsPanel/filterButtons.vue` | category chips | `feature/pos/ui/ProductsPanel.kt` | `CategoriesBar`, `CategoryChip` | Same backend colors. |
| `components/productsPanel/productCard.vue` | card (image, name, price, stock dot) | `feature/pos/ui/ProductsPanel.kt` | `ProductCard`, `ProductImage`, `displayPrice`, `stockColor` | Images decoded at 192 px, RGB_565. |
| `components/fragments/cardAmountButton.vue` | top-right "+" / quantity, tap → −/🗑 qty + (collapses after 2 s) | `feature/pos/ui/ProductsPanel.kt`, `PosViewModel.kt` | `CardAmount`, `cartAmounts`, `increaseProduct`, `decreaseProduct` | `cartAmounts` is a state map keyed by product id, so only the touched card redraws. |
| `components/productsPanel/listView.vue` | list view | `feature/pos/ui/ProductsPanel.kt` | `ProductRow` | "Cambiar Vista". |
| `components/productsPanel/panelActions.vue` | legend + options bar | `feature/pos/ui/ProductsPanel.kt` | `BottomBar`, `Legend` | "Más Opciones" is the ⋮ menu (see 6b); "Cambiar Panel" not ported. |
| `modules/pos/composable/useProductImage.ts` | image URL | `feature/pos/data/PosMappers.kt` | `PosMappers.imageUrl` | |
| `modules/pos/models/Product.ts` | `Product` | `feature/pos/domain/model/PosModels.kt` | `Product` | Keeps `raw` for the sale payload. |

## 5. Cart, discounts and sale math

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `stores/posStore.ts` | `addProductToDetail` | `feature/pos/domain/PosCart.kt` | `PosCart.add` → `AddResult` | Same stock clamp. |
| `stores/posStore.ts` | `increaseDetailAmount` / `decreaseDetailAmount` | `feature/pos/domain/PosCart.kt` | `PosCart.increase` / `decrease` | |
| `stores/posStore.ts` | `updateDetailAmount` (`COMPOSING_DECIMAL_AMOUNT`) | `feature/pos/domain/PosCart.kt` | `PosCart.updateAmount` | Keeps "1." while typing. |
| `stores/posStore.ts` | `deleteProduct` | `feature/pos/domain/PosCart.kt` | `PosCart.delete` | |
| `stores/posStore.ts` | `updateDetailsWithDiscount` | `feature/pos/domain/PosCart.kt`, `feature/pos/ui/PosViewModel.kt` | `PosCart.recalculate`, `PosViewModel.commit` | General > manual > automatic. Native recalculates only changed lines (all lines on customer / general discount change). |
| `stores/posStore.ts` | `generalPercentage` / `deleteGeneralPercentage` | `feature/pos/domain/PosCart.kt`, `ui/PosViewModel.kt` | `GeneralDiscount`, `setGeneralDiscount`, `setGeneralRecharge` | Discount and recharge (`isRecharge`, see 6b). |
| `components/fragments/generalPercentageButton.vue` | general discount dialog | `feature/pos/ui/SalePanel.kt` | `GeneralDiscountDialog` | |
| `components/salePanel/selectedProductOptions.vue` | "Opciones del Producto": `handlePriceSelection`, `calculateTaxedPrice`, `calculateBasePrice`, `isDiscountValid`, `validateDiscount`, `validateButton`, `saveChanges`, `deleteProductFunction` | `feature/pos/ui/ProductOptionsDialog.kt`, `ui/PosViewModel.kt`, `feature/pos/domain/ProductOptions.kt` | `ProductOptionsDialog`, `saveLineOptions`, `deleteLine`, `ProductOptions.taxedPrice`, `basePrice`, `isDiscountValid`, `percentageDiscount`, `fixedDiscount`, `initialDiscount`, `exactPriceType` | Opens from the row's ⋮. Tipo de Precio needs `settings.has_product_rates` and `can('change_price_type','pos')`; price fields need `can('change_price','pos')`; discount needs `can('apply_individual_discount','pos')` and no general discount. Combos only show totals. Full screen with Eliminar / Guardar at the bottom on phones. |
| `stores/posStore.ts` | `setProductDetailPrice`, `assignDiscountDetail`, `setManualDiscountInput` / `getManualDiscountInputForDetail` | `feature/pos/domain/PosCart.kt` | `PosCart.setLinePrice`, `assignDiscount`, `CartLine.customPrice` / `priceSource` / `manualInput` | `customPrice` is `pricing.priceBeforeRecharge`; a recharge multiplies it. `PosCart.setManualDiscount` is kept for tests. |
| `utils/productOptionsTotals.ts` | `previewProductOptionsTotals`, `summarizeComboDetail` | `feature/pos/domain/ProductOptions.kt` | `preview`, `comboTotals` | |
| `components/salePanel/priceTypeModal.vue`, `composable/usePriceTypeApplication.ts` | "Tipo de precio a toda la venta", `applyPriceTypeToSale`, `priceTypeCounters`, `hasAlternativePrices`, `allowsPriceType` | `feature/pos/ui/ProductOptionsDialog.kt`, `ui/PosViewModel.kt`, `domain/PosCart.kt`, `domain/ProductOptions.kt`, `domain/model/PosModels.kt` | `PriceTypeDialog`, `applyPriceTypeToSale`, `PosCart.applyPriceTypeToAll`, `countWithList`, `hasAlternativePrices`, `Product.allowsPriceType` | ⋮ menu "Aplicar tipo de precio", disabled with no A/B/C prices in the sale. |
| `utils/comboSummaryMath.ts` | `isComboSummaryProduct`, `buildPosComboParts`, `splitComboSummaryParts`, `appendComboSummaryBuckets` | `feature/pos/domain/SaleMath.kt`, `domain/PosCart.kt` | `SaleMath.comboParts`, combo branch of `SaleMath.summary`, `CartLine.comboParts` | Each part taxed at its partner's rates; the line discount is shared by gross. decimal.js arithmetic (20 digits). |
| `utils/detailPricing.ts` | `createCatalogPricing` (combo price = Σ relation bases), `priceDetailRelations` (recharge on the parts), `normalizeDetailPricing` (saved sales keep their price) | `feature/pos/domain/PosCart.kt`, `domain/SalePayload.kt`, `ui/PosViewModel.kt` | `CartLine.basePrice`, `CartLine.multiplier`, `SalePayload.productForPayload`, `recoverDraft` | The relations are rewritten only in the payload. |
| `utils/calculations.ts`, `utils/comboRelationRows.ts` | `calculateComboTaxedPrice`, `buildRelationRows` | `feature/pos/domain/model/PosModels.kt`, `domain/ProductOptions.kt`, `ui/SalePanel.kt`, `ui/ProductsPanel.kt` | `Product.comboTaxedPrice`, `ProductOptions.comboTaxedUnitPrice`, `RelationRows`, `displayPrice` | Row chevron shows "Productos Relacionados" (combos and subproducts). |
| `composables/useProductTypes.ts`, `modules/auth/composables/useEnum.ts` | `isProductType`, `FALLBACK_PRODUCT_TYPE_IDS`, `GET /general/enums` | `feature/pos/domain/model/PosEnums.kt`, `data/PosRepository.kt` | `ProductTypes`, `BusinessTypes`, `PosRepository.enums` | Loaded when the POS opens; the web's fallback ids apply until then. |
| `stores/posStore.ts` | `resetSale` | `feature/pos/ui/PosViewModel.kt` | `clearSale` | "Limpiar Venta". |
| `stores/posStore.ts` | `resetDocumentType` | `feature/pos/ui/PosViewModel.kt` | `resetDocumentType`, `electronicInvoiceAllowed` | Same rule. |
| `modules/pos/components/Calculations.ts` | `applyBestDiscount` | `feature/pos/domain/Discounts.kt` | `Discounts.best` | |
| `modules/pos/components/Calculations.ts` | `filterValidDiscounts` | `feature/pos/domain/Discounts.kt` | `Discounts.isValidNow` | Date UTC, time local, weekday. |
| `modules/pos/components/Calculations.ts` | `calculateDiscountByMultiple`, `calculatePercentageDiscount`, `calculateFixedDiscountPerBatch`, `calculateFixedDiscountAboveMinimum` | `feature/pos/domain/Discounts.kt` | `byMultiple`, `percentageAboveMinimum`, `fixedPerBatch`, `fixedAboveMinimum` | |
| `modules/pos/utils/saleMath.ts` | `roundSaleMathDecimal`, `roundSaleMathDisplayDecimal`, `roundSaleMathTotalDecimal` | `feature/pos/domain/SaleMath.kt` | `roundInternal`, `roundDisplay`, `roundTotal` | 15 dp HALF_DOWN internal. |
| `modules/pos/utils/saleMath.ts` | `calculateSaleLineAmounts`, `clampSaleLineDiscount`, `calculateSalePercentageDiscount`, `calculateSaleRowTaxedPrice` | `feature/pos/domain/SaleMath.kt` | `lineAmounts`, `clampLineDiscount`, `percentageDiscount`, `taxedUnitPrice` | Checked against backend fixtures (`SaleMathTest`). |
| `modules/pos/utils/saleMath.ts` | `buildSaleSummary` / `buildPosSummary` | `feature/pos/domain/SaleMath.kt`, `PosCart.kt` | `SaleMath.summary`, `PosCart.summary` | |
| `modules/pos/utils/saleMath.ts` (`decimal.js` helpers) | `toSaleMathDecimal`, currency format | `core/money/Decimals.kt` | `dec`, `plain`, `formatCurrency`, `formatQuantity` | |
| `components/salePanel.vue`, `salePanelTobar.vue`, `saleActions.vue` | sale panel header, footer, "Terminar Venta" (F4) | `feature/pos/ui/SalePanel.kt` | `SalePanel`, `SaleHeader`, `TotalsFooter` | Under 520 dp (the sale panel is 360–460 dp, or the phone screen) "Descuento General" and "Limpiar Venta" become 36 dp icon buttons and the logo shrinks, so the ⋮ options button keeps its size instead of being squeezed out. |
| `components/salePanel/productRow.vue` | detail row | `feature/pos/ui/SalePanel.kt` | `CartRow` | Prices with or without taxes per `show_full_price`; a discounted line shows the discounted total over the struck original. |
| `modules/pos/views/Home.vue` | layout, F1/F4, "Debes agregar productos a la venta" | `feature/pos/ui/PosHomeScreen.kt`, `PosViewModel.kt` | `PosHomeScreen`, `PhoneLayout`, `goToPayment` | Phones get a products/sale toggle. |

## 6. Customer and document type

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `modules/pos/composable/useClients.ts` | `GET /pos/people?filter[roles]=Cliente&filter[search]&include=addresses` | `feature/pos/data/PosRepository.kt` | `PosRepository.searchCustomers` | |
| `modules/pos/views/Home.vue` | default "9999999999999" customer | `feature/pos/data/PosRepository.kt` | `PosRepository.finalConsumer` | Cached. |
| `components/salePanel/searchClient.vue` | client card, "Editar cliente", "Buscar cliente", "Ingresa Cédula o RUC" (`triggerClientSearch`, `openQuickEditClient`, `triggerPersonSearch`), city line (`require_city`) | `feature/pos/ui/SalePanel.kt`, `CustomerDialogs.kt`, `PosViewModel.kt` | `CustomerBox`, `InfoLine`, `CustomerCityLine`, `openQuickClient`, `openDialog(PEOPLE)` | Enter or 🔍 opens the quick client form with that identity, like the web. Edit is disabled for 9999999999999. |
| `modules/admin/components/POSPersonSelector.vue` | "Personas" list (`usePOSQueryPersons`: `GET /pos/people` filter[roles]=Cliente, filter[search], include=discounts,addresses, sort=-created_at), 700 ms debounce, add-client button | `feature/pos/data/PosExtrasRepository.kt`, `feature/pos/ui/CustomerDialogs.kt`, `PosViewModel.kt` | `PosExtrasRepository.people`, `PersonSelectorDialog`, `PersonRow`, `QuotaInfo`, `TariffChip`, `openPeople`, `onPeopleQuery`, `loadMorePeople`, `assignPerson` | Rows: Nombre, código, días de crédito, N° Identidad, Cupos (Disp / Usado / Total, "Sin Cupo Asignado"), Tarifa ("Sin tarifa"). Infinite scroll instead of v-pagination. |
| `modules/admin/components/shared/quickClientCreation.vue` | "Agregar Cliente" form: `getPersonData` (`POST /general/cadastres/identity`, own records then SRI), identity types (`GET /general/identity-codes?filter[show]=true`), provinces (`GET /general/provinces?include=cities`), `submit`, `buildPersonPayload`, `savePosPersonMutations` (`POST /pos/people`) | `feature/pos/data/PosExtrasRepository.kt`, `feature/pos/ui/CustomerDialogs.kt`, `PosViewModel.kt` | `cadastre`, `identityCodes`, `provinces`, `savePosPerson`, `QuickClientDialog`, `buildPersonBody`, `lookupIdentity`, `saveQuickClient`, `loadClientCatalogs` | Same rules: type by length (C 10, R 13, else P), "La cédula debe tener 10 dígitos" / "El RUC debe tener 13 dígitos", name required, email `.+@.+\..+`, phone ≥ 7, `require_phone` / `require_address` / `require_city` (`settings.required_config_params.person_client_forms`), Días de Crédito when `uses_customer_quota`, Límite de Deuda when `uses_debt_expiration`, "Configuraciones" panel. 9999999999999 is assigned at once. |
| `modules/admin/pages/persons/utils/quickClientLookup.ts` | `quickClientChangedFields`, `withLookupTariff` | `feature/pos/ui/CustomerDialogs.kt`, `PosViewModel.kt` | `shown`, `ClientForm` equality, `saveQuickClient` | An untouched looked-up client is assigned without saving (WS-1343); a saved one keeps the lookup's tariff when the ids match. |
| `stores/settingsStore.ts` | `getValidatorValue(configKey, validatorKey)` | `core/session/Session.kt` | `Session.validatorValue` | |
| `stores/posStore.ts` | `setCustomer` | `feature/pos/ui/PosViewModel.kt` | `selectCustomer` | Re-runs discounts (customer discounts). |
| `stores/posStore.ts` / `useDocumentTypes.ts` | `setDocumentType` | `feature/pos/ui/PosViewModel.kt`, `SalePanel.kt` | `onDocumentType`, dropdown in `CustomerBox` | Only "01" and "03". |

## 6b. Sale options: ⋮ menu, saved sales, quotes, surcharge, product info

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `components/salePanel/saleOptionsSidebar.vue`, `productsPanel/optionsSidebar.vue`, `productsPanel.vue` ("Cotizar") | sale options sidebars | `feature/pos/ui/PosDialogs.kt` | `PosOptionsButton`, `MenuRow`, `PosDialogsHost` | One ⋮ menu next to the product search (and in the sale header): (restaurant: Cobrar pedidos, Delivery), Ventas Guardadas, Guardar esta Venta, Activar/Desactivar Cotización, Aplicar Descuento, Aplicar Recargo, Aplicar tipo de precio, (restaurant: Agregar/Modificar Propina Adicional), Agregar Observación, Reimprimir Última Venta, Pdf Última Venta, Cambiar sucursal, Cerrar sesión. |
| `components/salePanel/addSaleObservation.vue` | "Agregar Observación a la Venta", `setSaleObservation` | `feature/pos/ui/RestaurantDialogs.kt`, `PosViewModel.kt` | `SaleObservationDialog`, `saveSaleObservation`, `deleteSaleObservation`, `saleObservation` | Both POS versions. Sent as `observation`; cleared after each sale and with "Limpiar Venta". |
| `components/salePanel.vue` | "Guardar Venta" dialog, `handleSavedSale` (`POST /pos/draft-sales` with details, customer_id, summary, subsidiary, label_identity) | `feature/pos/ui/PosDialogs.kt`, `PosViewModel.kt`, `PosExtrasRepository.kt` | `SaveSaleDialog`, `saveDraft`, `saveDraftSale` | Clears the sale and goes back to the final consumer, like the web. |
| `views/savedSales.vue`, `components/savedSales/SavedSaleRow.vue`, `composable/useDraftSales.ts`, `useDraftSalesMutations.ts` | list (`GET /pos/draft-sales/get-by-logged-user`), search, expand, `recoverSale` + `keepRecoveredDiscounts`, delete (`DELETE /pos/draft-sales/{id}/delete-owned`) | `feature/pos/ui/PosDialogs.kt`, `PosViewModel.kt`, `PosExtrasRepository.kt` | `SavedSalesDialog`, `SavedSaleRow`, `loadDrafts`, `recoverDraft`, `deleteDraft`, `draftSales`, `deleteDraftSale` | A dialog instead of a page. Recovering drops the general discount/surcharge and keeps line discounts as manual. |
| `stores/posStore.ts` | `quoteMode`, `switchQuoteMode`; `productsPanel.vue` gate (`can('create','quotes')`, `settings.has_quotes`) | `feature/pos/ui/PosViewModel.kt`, `core/session/Session.kt` | `quoteMode`, `toggleQuoteMode`, `canQuote`, `Session.can`, `Session.hasQuotes` | Quote mode skips stock checks (`canMoveInventory`). "Terminar Venta" becomes "Guardar Cotización"; "Limpiar Venta" becomes "Limpiar Cotización". |
| `components/salePanel.vue` | `handleOpenQuoteForm`, `saveQuote` (`POST /billing/quotes`), `handleQuoteSavedSuccess`, `runCustomQuotePdf` (`GET /billing/quotes/{id}/custom-pdf-base64`, `mode=simple`), `IMPRESION_COTIZACION` | `feature/pos/ui/PosDialogs.kt`, `PosViewModel.kt`, `PosExtrasRepository.kt` | `QuoteDialog`, `saveQuote`, `quotePdf` | Observación *, Términos de pago *, PDF Resumido / Detallado / No mostrar PDF (default `user_setting.quote_pdf_default`). The quote ticket goes to the printers app (web on Android) and the PDF shows per the choice. |
| `components/fragments/generalPercentageButton.vue`, `composable/useSurcharges.ts` | "Aplicar Recargo", preset surcharges (`GET /pos/surcharges?filter[is_active]=true`), `applySaleRecharge`, `deleteGeneralPercentage`, "Descuento/Recargo general: n%" | `feature/pos/ui/PosDialogs.kt`, `SalePanel.kt`, `PosViewModel.kt`, `feature/pos/domain/PosCart.kt` | `SurchargeDialog`, `SaleHeader`, `setGeneralRecharge`, `loadSurcharges`, `GeneralDiscount(isRecharge)` | Recharge multiplies each unit price by (1 + n/100). Only percentage surcharges in (0, 100]. |
| `components/salePanel.vue`, `saleOptionsSidebar.vue` | `showPdfLastSale`, `printLastSale`, `posStore.lastSale` | `feature/pos/ui/PosViewModel.kt` | `showLastSalePdf`, `reprintLastSale`, `rememberLastSale`, `restoreLastSale` | Last sale id kept per subsidiary in app preferences. |
| `components/productsPanel/selectedProductOptions.vue` | product info: Galería, Producto, SKUS ("Sin SKU"), Descripcion, Inventario (`GET /inventory/products/{id}/get-kardex`), "Este Producto no tiene inventario" | `feature/pos/ui/PosDialogs.kt`, `ProductsPanel.kt`, `PosViewModel.kt`, `PosExtrasRepository.kt` | `ProductInfoDialog`, `InfoSection`, `openProductInfo`, `productStock`, `productImages` | Opens on a long press on a card or list row. |
| `components/fragments/cardAmountButton.vue`, `productsPanel/listView.vue` | quantity badge / controls | `feature/pos/ui/ProductsPanel.kt` | `CardAmount`, `AmountStepper`, `ListAmount` | Cards: bigger quantity badge, tap to expand. List: − / 🗑, quantity and + always visible. |

## 7. Payment and saving the sale

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `modules/pos/composable/usePaymentMethods.ts` | `GET /pos/payment-methods?filter[active]=true&sort=order` | `feature/pos/data/PosRepository.kt` | `PosRepository.paymentMethods` | |
| `modules/pos/utils/paymentFlow.ts` | `planAddPaymentMethod` | `feature/pos/domain/PaymentFlow.kt` | `PaymentFlow.planAdd` → `AddPlan` | Same messages. |
| `modules/pos/utils/paymentFlow.ts` | `computePaymentValidation`, `computePendingAmount` | `feature/pos/domain/PaymentFlow.kt` | `PaymentFlow.validate` → `Validation` | |
| `modules/pos/utils/paymentFlow.ts` | `isCashMethod`, `sumNonCashPayments`, `sumCashPayments`, `computeSaleTarget` | `feature/pos/domain/PaymentFlow.kt` | `isCash`, `sumNonCash`, `sumCash`, `saleTarget` | |
| `modules/pos/utils/paymentFlow.ts` | `adjustCashPaymentsForMutation`, `dedupePaymentsByMethodId`, `mapPaymentsToSelectedMethods` | `feature/pos/domain/PaymentFlow.kt` | `adjustForMutation` | |
| `utils/cashOptions.ts` | `sugerirPagos` | `feature/pos/domain/PaymentFlow.kt` | `cashSuggestions` | Same suggestions. |
| `components/payments/paymentMethodsView.vue`, `views/paymentMethods.vue` | payment screen | `feature/pos/ui/PaymentScreen.kt` | `PaymentScreen`, `SwitchTab`, `TopBar`, `MethodsList`, `MethodRow`, `SelectedCard`, `CashSuggestions` | Phones: "MÉTODOS (n)" / "RESUMEN" switch like the web. Choosing a method (50 dp card row, check when assigned) only adds it; amounts are set in the summary. Cash suggestions open from a dropdown next to the amount. |
| `components/payments/paymentMethodsView.vue` | "Ver PDF" toggle (`user_setting.show_pdf`) | `feature/pos/ui/PaymentScreen.kt`, `PosViewModel.kt`, `core/session/Session.kt` | `Toggle("Ver PDF")`, `showPdf`, `toggleShowPdf`, `Session.showPdf` | |
| `components/salePanel.vue` | `showPdfLastSale`, `downloadPdfMutation` (`GET /billing/sales/{id}/custom-pdf-base64`) | `feature/pos/data/PosRepository.kt`, `PosViewModel.kt`, `core/ui/PdfDialog.kt` | `salePdf`, `loadSalePdf`, `closeSalePdf`, `PdfDialog` | Base64 decoded to a cache file, rendered with the platform `PdfRenderer` (no WebView). |
| `stores/posStore.ts` (`initializeSale`, `setCheckoutID`), `composable/useEnsureSaleDataAssigned.ts`, `composable/useCheckouts.ts` | the sale's `checkout {id, code}`: the row of `GET /pos/subsidiaries/{id}/get-allowed-checkouts` whose id is the open register's `checkout_id` | `feature/pos/ui/PosViewModel.kt` | `checkout`, `resolveCheckout` | Same rule as the web: the allowed checkouts list first (exact id, code required). The checkout embedded in the register or the subsidiary is only a fallback when that list cannot load. The register's `checkout_code` is no longer used: it was taken first before and is not the checkout's code, which failed the backend `checkout.code` validation. |
| `components/payments/paymentMethodsView.vue` | `saveSale` | `feature/pos/ui/PosViewModel.kt` | `saveSale` | "Venta Realizada", then print. |
| `stores/posStore.ts` | `initializeSale`, `prepareSaleCopyForMutation` | `feature/pos/domain/SalePayload.kt` | `SalePayload.Input`, `build` | Built once at save time instead of kept in a persisted store. |
| `modules/pos/utils/saleMath.ts` | `serializeSaleForMutation`, `serializeSaleDetailForMutation`, `serializeSaleSummaryForMutation` | `feature/pos/domain/SalePayload.kt` | `build`, `detail`, `summary` | Same field names and plain decimal strings. |
| `modules/pos/composable/useSaleMutations.ts` | `saveSaleMutation` (`apiV2.post("/pos/sales")`) | `feature/pos/data/PosRepository.kt` | `PosRepository.saveSale` | |

## 8. Printing (printers app)

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `modules/pos/utils/printing.ts` | `buildStandardAndroidPrintUrl` | `core/print/PosPrinting.kt` | `PosPrinting.standardPrintUrl` | `wanqaraprintermobile:///IMPRESION_RECIBO,<id>&openDrawer=…` / `IMPRESION_FACTURA_ELECTRONICA`. |
| `modules/pos/utils/printing.ts` | `buildOpenDrawerOption` | `core/print/PosPrinting.kt` | `openDrawerOption` | |
| `modules/pos/utils/printing.ts` | `collectPrinterCodes`, `buildComandaCommands`, `buildRestaurantAndroidPrintUrl` | `core/print/PosPrinting.kt` | `collectPrinterCodes`, `comandaCommands`, `restaurantPrintUrl`, `restaurantReprintUrl` | Restaurant sales: the order print of the sale response (`order.order_print`) gives the comanda printer codes. "Reimprimir Última Venta" reuses the order print kept per subsidiary. |
| `modules/pos/composable/usePosSalePrinting.ts` | `printMobileReceipt` (`window.location.href = schema`) | `core/print/PrinterAppLauncher.kt` | `PrinterAppLauncher.printSale`, `send` | The URL goes to the in-app print queue (`PrintJobQueueManager.enqueue`, section 10) instead of an Intent to the printers app. |
| `components/shared/AndroidPrinterAppCard.vue` | store link when the printers app is missing | — | — | Not needed: printing is built in. `Result.AppMissing` is kept for callers but is never returned. |
| `modules/pos/composable/useOpenCashDrawer.ts` | "Abrir Gaveta" | `feature/pos/ui/PosViewModel.kt` | `openDrawerOnly` | Placeholder: needs a drawer-only schema in the printers app. |

## 9. Restaurant POS (subsidiary `bussiness_type` = Restaurante)

| Web file | Web function / component | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `views/restaurant_pos/Home.vue`, `stores/posStore.ts` | restaurant variant, `bussiness_type` check | `feature/pos/ui/PosViewModel.kt`, `feature/pos/domain/model/PosEnums.kt` | `isRestaurant`, `BusinessTypes.isRestaurant` | Rechecked once the enums load (the field is a uuid). Same screens; the restaurant parts show only when it is on. |
| `components/restaurant_pos/productsPanel.vue`, `composable/useProducts.ts` (restaurant) | catalog without extras, size/color and series products | `feature/pos/data/PosRepository.kt` | `products(restaurant = true)`, `cachedFirstPage` | `filter[is_extra]=false`, `exclude[product_types][]` Talla_Color and Serie. |
| `components/restaurant_pos/salePanel/modeCard.vue` | sale mode (Venta rápida, Pedido en mesa, Entrega a domicilio, Retiro en local), `setRestaurantOrderType` | `feature/pos/domain/RestaurantPos.kt`, `feature/pos/ui/RestaurantSalePanel.kt` | `RestaurantPos.mode`, `orderTypeValue`, `RestaurantModeRow` | Same rules. "Venta: Rápida", "Área / Estación", "Delivery: Domicilio / Retiro en local". |
| `components/restaurants/orderSelector.vue`, `areaFilter.vue`, `composable/useRestaurantOrders.ts` | "Cobrar pedidos" (`GET /pos/orders`, statuses Pendiente + Esperando Pago of the subsidiary's areas), area filter, `addOrderToSale` | `feature/pos/ui/RestaurantDialogs.kt`, `feature/pos/data/RestaurantRepository.kt`, `RestaurantMappers.kt`, `PosViewModel.kt` | `OrdersDialog`, `OrderCard`, `pendingOrders`, `orderCard`, `orderLines`, `collectOrder`, `RestaurantPos.orderCardTotals` | Card: table, #, TOTAL/PARCIAL, amount, "n de m items", "Cobrar". The areas come from the orders (no extra request). Collecting replaces the cart with the pending units at the order price. While collecting: no new products, no + or typed amount, no options; − and 🗑 still work. |
| `components/restaurant_pos/orderProductsPanel/deliverySelector.vue`, `fragments/deliveriesList.vue`, `fragments/deliveryClientAssignment.vue`, `composable/useDeliveries.ts`, `useDeliveryMutations.ts` | "Método de Entrega": Delivery / Retiro en Local, phone lookup (`GET /restaurant/deliveries?filter[phone]`), address picker, "Nueva entrega" / "Editar entrega" (`POST` / `PATCH /restaurant/deliveries`), invoice client, `saveDeliveryData` | `feature/pos/ui/RestaurantDialogs.kt`, `RestaurantRepository.kt`, `PosViewModel.kt` | `DeliveryDialog`, `DeliveryCard`, `DeliveryFormDialog`, `deliveries`, `createDelivery`, `updateDelivery`, `searchDeliveries`, `saveDelivery`, `saveDeliverySelection` | 10-digit phone, 500 ms debounce, same validation messages. The invoice person becomes the sale's customer. |
| `components/restaurant_pos/salePanel.vue` | delivery summary card, `deleteDeliveryData` + `deleteDeliveryRecord` | `feature/pos/ui/RestaurantSalePanel.kt`, `PosViewModel.kt` | `DeliverySummaryCard`, `removeDelivery`, `deliveryAddress` | Removing it goes back to "Venta rápida" (the web leaves an empty order, which reads as pickup). |
| `components/restaurant_pos/salePanel/selectedProductOptions.vue` (tab "Información Adicional") | items per unit, copies, `availableSlots`, `saveChanges` → `setAdditionalInformation` + `syncExtraDetails` | `feature/pos/ui/ExtrasDialogs.kt`, `ProductOptionsDialog.kt`, `feature/pos/domain/RestaurantPos.kt`, `PosViewModel.kt` | `AdditionalInfoTab`, `AdditionalInfoDraft`, `RestaurantPos.expandCopies`, `availableSlots`, `setAdditionalInfo`, `syncExtras`, `saveAdditionalInfo` | Opens on this tab. Each extra becomes its own cart line (amount = count over all units) that the sale panel does not list. |
| `components/restaurant_pos/salePanel/extrasSelectionDialog.vue`, `composable/restaurants/useProductExtrasGroups.ts` | extras by related category (`GET /inventory/related-extras`, `GET /inventory/products-list?filter[is_extra]=true`), stock label, quantities, "Listo" | `feature/pos/ui/ExtrasDialogs.kt`, `RestaurantRepository.kt`, `RestaurantMappers.kt` | `ExtrasSelectionDialog`, `ExtraRow`, `extras`, `extrasCatalog`, `RestaurantPos.taxedPrice` | Same stock rule (−1 = not counted). Already chosen extras are kept even if the list no longer shows them (the web drops them). The "Incluir extras generales" switch is commented out on the web, so it is not shown. |
| `components/restaurant_pos/salePanel/observationsSelectionDialog.vue` | frequent observations, custom ones, "Esa observación ya fue agregada" | `feature/pos/ui/ExtrasDialogs.kt` | `ObservationsSelectionDialog` | Text still typed is included on "Listo", like the web. |
| `components/restaurant_pos/salePanel/orderProductRow.vue` | per-unit extras / observations under the row, read-only amount while collecting | `feature/pos/ui/SalePanel.kt`, `RestaurantSalePanel.kt` | `CartRow(locked)`, `AdditionalInfoLines` | |
| `components/salePanel/saleOptionsSidebar.vue` (restaurant) | "Agregar / Modificar Propina Adicional", `saveAdditionalTip`, `deleteAdditionalTip` | `feature/pos/ui/RestaurantDialogs.kt`, `PosViewModel.kt` | `AdditionalTipDialog`, `saveAdditionalTip`, `deleteAdditionalTip` | Same messages. Shown as "Propina Adicional" and "Total" in the totals and the payment screen. |
| `modules/pos/utils/paymentFlow.ts` (additional tip) | one non-cash method with a tip, cash clears earlier payments, the non-cash payment absorbs the tip | `feature/pos/domain/PaymentFlow.kt`, `SalePayload.kt` | `planAdd(additionalTip)`, `validate(additionalTip)`, `saleTarget`, `applyTipAdjustment` | Same messages. |
| `components/restaurant_pos/salePanel/turnAssign.vue` | "Asignar un Turno" (subsidiary `uses_turn`) | `feature/pos/ui/RestaurantDialogs.kt`, `PaymentScreen.kt`, `PosViewModel.kt` | `TurnDialog`, `assignTurn`, `removeTurn` | Asked on "Terminar Venta" for a quick sale; "Turno Asignado : n" with ✕ on the payment screen. |
| `composable/useOrderSaleMutations.ts`, `stores/posStore.ts` | `apiV2.post("/pos/sales/restaurant")` with `order`, `order_details`, `order_turn`, `additional_tip`, `additional_information` | `feature/pos/domain/SalePayload.kt`, `RestaurantRepository.kt`, `PosViewModel.kt` | `SalePayload.Restaurant`, `RestaurantPos.orderJson`, `additionalInfoJson`, `saveSale` | Quick sale: `order_details` = the lines. Collected order: `order_details` = [] and the order id / status / table. |

---

## 10. Impresoras (the printers app built in)

Printer-side paths are relative to `Printers-Wanqara20-Android/app/src/main/java/com/printerswanqara`. The code was copied into `printers/` with the package renamed to `com.wanqara.posnative.printers`; everything not listed below is the same file and function.

| Printers app file | Function / screen | Native file | Native function / composable | Notes |
|---|---|---|---|---|
| `MainActivity.kt` | Scaffold, top bar, "+" button, NavHost (`list_printers`, `add_printer`, `edit_printer/{printerId}`, `configure_printer`, `diagnostics`, `printer_test`) | `printers/ui/PrintersSection.kt`, `feature/pos/ui/PosRoot.kt`, `PosViewModel.kt`, `PosDialogs.kt` | `PrintersSection`, `printersOpen`, `openPrinters`, `closePrinters`, ⋮ "Impresoras" | Opens over the POS from the ⋮ menu. No login, domain validation, onboarding, in-app update or POS route: back on the list returns to the POS. Settings and diagnostics are in the top bar. Asks for the notification permission like `maybeRequestNotificationPermission`. |
| `ui/screens/BackgroundActivity.kt` | `wanqaraprintermobile:` / `send-to-print` intents → `PrintJobQueueManager.enqueue` | `core/print/PrinterAppLauncher.kt` | `send`, `printSale` | Same queue call, without the Intent hop. |
| `data/AppStorage.kt` | token, RUC (`X-tenant`), API host, settings, user | `printers/data/AppStorage.kt` | `getToken`, `getRuc`, `getApiHost`, `getSettings`, `saveSettings`, `getUserData`, `handleSessionExpiry` | Read from the POS session (`wanqara_pos_session`), so the printers use the same login. Only the settings refreshed from base-info are stored apart. Login, logout, onboarding and host switching are not ported (the POS owns them). |
| `api/ApiService.kt` | `ApiClient` (Retrofit, Bearer + `X-tenant`, 401), sales / quotes / orders / order print / cash register / payment account / base-info services, print-server services | `printers/api/ApiService.kt` | `ApiClient` | Base URL `https://<session host>/api/v1/`. The printers app's own native POS (`createPosApi`) is not ported. |
| `data/database/*` (Room `printers_db`) | `PrinterDAO`, `PrintersEntity`, `DatabaseProvider`, `DBConnection` | `printers/data/database/JsonPrinterStore.kt`, `DatabaseProvider.kt`, `dao/PrinterDAO.kt`, `entities/PrintersEntity.kt` | `JsonPrinterStore` | Same DAO operations over a JSON list in private preferences (no Room / annotation processor). Printers saved in the printers app are not copied; add them again here. |
| `data/database/repositories/PrinterRepository.kt`, `domain/**` | add (one printer per document type), list, edit, delete | `printers/data/database/repositories/PrinterRepository.kt`, `printers/domain/**` | same | Same. |
| `core/print/**` | `Discrimination` (command → document → printer), `PrinterBuilder`, `TicketSections`, `PrinterHelpers`, `EscposCoffee`, `SchemaParser`, `NetworkPrintHandler`, print tests | `printers/core/print/**` | same | Same ESC/POS output (DantSu ESCPOS-ThermalPrinter 3.3.0, escpos-coffee 4.1.0 from JitPack). |
| `core/print/queue/*` | `PrintJobQueueManager`, `PrintJobWorker` (WorkManager, connectedDevice foreground), `PrintJobNotifier`, `PrintJobRetryReceiver`, `PrintError` | `printers/core/print/queue/*`, `AndroidManifest.xml` | same | Notifications open the POS. Manifest: Bluetooth / foreground service / notification permissions, `SystemForegroundService` override and the retry receiver. |
| `data/bluetooth/*`, `utils/NetworkScanner.kt` | Bluetooth discovery and connection, Wi-Fi printer scan | `printers/data/bluetooth/*`, `printers/utils/NetworkScanner.kt` | same | Same. |
| `ui/screens/list`, `add`, `edit`, `configure`, `tests`, `home`, `message`, `ui/theme` | printer list (group by document), add Bluetooth / USB / Wi-Fi / server printer, edit, company print settings, test prints | `printers/ui/screens/**`, `printers/ui/theme/*` | `ListPrintersScreen`, `AddPrinterScreen`, `EditPrinterScreen`, `ConfigurePrinterScreen`, `PrinterTestScreen` | Same screens and theme. "Reiniciar Onboarding" was removed from the list. |
| `DiagnosticsScreen.kt` | ping / TCP / test print diagnostics, persistent log | `printers/DiagnosticsScreen.kt` | `DiagnosticsScreen` | Same, without the hidden developer host switch. |

## Native → Web (reverse index)

| Native file | Native symbol | Web counterpart |
|---|---|---|
| `MainActivity.kt` | `AppRoot` | `router/index.ts`, `api/axios.ts` interceptors |
| `WanqaraPosApp.kt` | `AppContainer`, `newImageLoader` | `main.ts` plugins (no direct equivalent) |
| `core/network/ApiClient.kt` | `ApiClient` | `api/axios.ts` |
| `core/network/ApiException.kt` | `ApiException` | error handling in views |
| `core/network/QueryParams.kt` | `QueryParams` | axios `params` / qs |
| `core/network/JsonExt.kt` | `str`, `obj`, `arr`, `dataArray` | TS optional chaining on responses |
| `core/session/Session.kt` | `Session`, `Subsidiary` | `stores/userStore.ts`, `stores/settingsStore.ts` |
| `core/session/SessionStore.kt` | `SessionStore` | `stores/userStore.ts` (persisted) |
| `core/money/Decimals.kt` | `dec`, `formatCurrency` | `decimal.js` + currency filters |
| `core/print/PosPrinting.kt` | `PosPrinting` | `modules/pos/utils/printing.ts` |
| `core/print/PrinterAppLauncher.kt` | `PrinterAppLauncher` | `modules/pos/composable/usePosSalePrinting.ts` (and printers app `BackgroundActivity`) |
| `printers/**` | Impresoras section | `Printers-Wanqara20-Android` (see section 10) |
| `core/theme/Color.kt`, `Theme.kt` | `WqColors`, `WanqaraTheme` | `theme/LightTheme.ts` |
| `core/ui/Components.kt` | `InputLabel`, `WqTextField`, `PrimaryButton`, … | `components/shared/Fragments/*`, Vuetify |
| `core/ui/Snackbar.kt` | `Notifier` | `components/shared/SnackbarNotification.vue` |
| `core/ui/WqIcons.kt` | `WqIcons` | Iconify `mdi--*` |
| `feature/auth/data/AuthRepository.kt` | `login`, `verifyTenant`, `logout` | `modules/auth/composables/useAuth.ts` |
| `feature/auth/domain/LoginValidator.kt` | `validate` | `modules/auth/components/loginForm.vue` (yup) |
| `feature/auth/ui/LoginViewModel.kt`, `LoginScreen.kt` | `LoginViewModel`, `LoginScreen` | `modules/auth/views/Login.vue`, `loginForm.vue` |
| `feature/auth/ui/SubsidiaryPickerScreen.kt` | `SubsidiaryPickerScreen`, `SubsidiaryCard` | `modules/admin/views/SubsidiarySelector.vue` |
| `feature/pos/data/PosRepository.kt` | `products`, `categories`, `paymentMethods`, `searchCustomers`, `cashRegister`, `allowedCheckouts`, `openCashRegister`, `saveSale` | `modules/pos/composable/useProducts.ts`, `useCategories.ts`, `usePaymentMethods.ts`, `useClients.ts`, `useCashRegister.ts`, `useCheckouts.ts`, `useCashRegisterMutations.ts`, `useSaleMutations.ts` |
| `feature/pos/data/PosMappers.kt` | `product`, `customer`, `cashRegister`, … | `modules/pos/models/*`, `utils/warehouse.ts` |
| `feature/pos/domain/model/PosModels.kt` | `Product`, `Customer`, `PaymentMethod`, `Payment`, `Checkout`, `CashRegister`, `DocumentType` | `modules/pos/models/*` |
| `feature/pos/domain/SaleMath.kt` | `SaleMath` | `modules/pos/utils/saleMath.ts` |
| `feature/pos/domain/Discounts.kt` | `Discounts` | `modules/pos/components/Calculations.ts` |
| `feature/pos/domain/PosCart.kt` | `PosCart`, `CartLine`, `GeneralDiscount` | `stores/posStore.ts` cart actions |
| `feature/pos/domain/PaymentFlow.kt` | `PaymentFlow` | `modules/pos/utils/paymentFlow.ts`, `utils/cashOptions.ts` |
| `feature/pos/domain/SalePayload.kt` | `SalePayload` | `stores/posStore.ts` (`initializeSale`), `saleMath.ts` (`serializeSaleForMutation`) |
| `feature/pos/ui/PosViewModel.kt` | `PosViewModel` | `modules/pos/views/Home.vue`, `stores/posStore.ts`, `components/payments/paymentMethodsView.vue`, `views/cashRegisterInitialization.vue` |
| `feature/pos/ui/PosRoot.kt` | `PosRoot` | `modules/pos/router/index.ts`, `guards/isCashRegisterOpen.ts` |
| `core/ui/PdfDialog.kt` | `PdfDialog` | `components/salePanel.vue` PDF dialog |
| `feature/pos/ui/OpenCashRegisterScreen.kt` | `OpenCashRegisterScreen` | `modules/pos/views/cashRegisterInitialization.vue` |
| `feature/pos/ui/PosHomeScreen.kt` | `PosHomeScreen`, `PhoneLayout` | `modules/pos/views/Home.vue` |
| `feature/pos/ui/ProductsPanel.kt` | `ProductsPanel`, `ProductCard`, `CardAmount`, `CategoriesBar`, `BottomBar` | `modules/pos/components/productsPanel.vue`, `productsPanel/*` |
| `feature/pos/ui/SalePanel.kt` | `SalePanel`, `SaleHeader`, `CartRow`, `CustomerBox`, `TotalsFooter`, `GeneralDiscountDialog` | `modules/pos/components/salePanel.vue`, `salePanel/*`, `fragments/generalPercentageButton.vue` |
| `feature/pos/ui/CustomerDialogs.kt` | `PersonSelectorDialog`, `QuickClientDialog`, `SelectField`, `CustomerCityLine` | `admin/components/POSPersonSelector.vue`, `admin/components/shared/quickClientCreation.vue`, `salePanel/searchClient.vue` |
| `feature/pos/ui/ProductOptionsDialog.kt` | `ProductOptionsDialog`, `PriceTypeDialog` | `salePanel/selectedProductOptions.vue`, `salePanel/priceTypeModal.vue` |
| `feature/pos/domain/ProductOptions.kt` | `ProductOptions` | `selectedProductOptions.vue` script, `utils/productOptionsTotals.ts`, `utils/detailPricing.ts`, `composable/usePriceTypeApplication.ts` |
| `feature/pos/domain/model/PosEnums.kt` | `ProductTypes`, `BusinessTypes` | `composables/useProductTypes.ts`, `const/SubsidiaryEnum.ts` |
| `feature/pos/ui/PosDialogs.kt` | `PosOptionsButton`, `PosDialogsHost`, `SaveSaleDialog`, `SavedSalesDialog`, `QuoteDialog`, `SurchargeDialog`, `ProductInfoDialog` | `salePanel/saleOptionsSidebar.vue`, `productsPanel/optionsSidebar.vue`, `views/savedSales.vue`, `salePanel.vue` (quote, save dialogs), `productsPanel/selectedProductOptions.vue` |
| `feature/pos/data/PosExtrasRepository.kt` | `people`, `cadastre`, `identityCodes`, `provinces`, `savePosPerson`, `surcharges`, `saveDraftSale`, `draftSales`, `deleteDraftSale`, `saveQuote`, `quotePdf`, `productStock` | `usePOSQueryPersons`, `useCadastresMutations`, `useIdentityCodes`, `useProvinces`, `usePersonMutations`, `useSurcharges`, `useDraftSales(Mutations)`, `useQuoteMutations`, kardex query |
| `feature/pos/ui/PaymentScreen.kt` | `PaymentScreen`, `MethodsList`, `SelectedCard` | `modules/pos/components/payments/paymentMethodsView.vue` |
| `feature/pos/domain/RestaurantPos.kt` | `RestaurantPos`, `AdditionalInfo`, `ExtraEntry`, `RestaurantOrder`, `DeliveryRecord` | `restaurant_pos/salePanel/modeCard.vue`, `selectedProductOptions.vue`, `stores/posStore.ts` (restaurant actions) |
| `feature/pos/data/RestaurantRepository.kt`, `RestaurantMappers.kt` | `pendingOrders`, `deliveries`, `createDelivery`, `updateDelivery`, `extras`, `saveSale`, `orderLines`, `delivery`, `extrasCatalog` | `useRestaurantOrders.ts`, `useDeliveries.ts`, `useDeliveryMutations.ts`, `restaurants/useProductExtrasGroups.ts`, `useOrderSaleMutations.ts` |
| `feature/pos/ui/RestaurantDialogs.kt` | `RestaurantDialogsHost`, `OrdersDialog`, `DeliveryDialog`, `DeliveryFormDialog`, `TurnDialog`, `AdditionalTipDialog`, `SaleObservationDialog` | `restaurants/orderSelector.vue`, `deliverySelector.vue`, `fragments/deliveriesList.vue`, `turnAssign.vue`, `saleOptionsSidebar.vue`, `addSaleObservation.vue` |
| `feature/pos/ui/ExtrasDialogs.kt` | `AdditionalInfoTab`, `ExtrasSelectionDialog`, `ObservationsSelectionDialog` | `restaurant_pos/salePanel/selectedProductOptions.vue`, `extrasSelectionDialog.vue`, `observationsSelectionDialog.vue` |
| `feature/pos/ui/RestaurantSalePanel.kt` | `RestaurantModeRow`, `DeliverySummaryCard`, `AdditionalInfoLines` | `restaurant_pos/salePanel/modeCard.vue`, `restaurant_pos/salePanel.vue`, `orderProductRow.vue` |

---

## Not ported yet

These web features are out of the prototype. The native code returns a clear message
where the cashier could hit them.

- Detailed payments: bank, card, received cheque, petty cash and accounts receivable dialogs (`views/paymentMethodsComponents/*`). `PaymentFlow.planAdd` answers with `MSG_NEEDS_DETAIL` when `uses_detailed_payment` is on.
- Series, lots and weight (scale) products.
- Consuming a quote into a sale (`consumeQuotes.vue`), offline sales.
- Restaurant order actions other than "Cobrar": partial payment (Cobro Parcial), adding or removing products of an existing order, closing an order, joining tables, and the table map (`/restaurant/subsidiaries/{id}?include=areas.tables`).
- Cash movements, closing the register and its PDF.
- Cash in/out, closing the register, "Cambiar Panel".
- Keyboard shortcut hints (F1, F4): hidden on purpose, the hardware keys still work.
- Drawer-only opening ("Abrir Gaveta" without a sale): the printers code has `openCashDrawer` but no command for it yet.
- Copying the printers saved in the separate printers app: printers are configured again in "Impresoras".
