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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.money.dec
import com.wanqara.posnative.core.money.formatCurrency
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.InputLabel
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.SquareIconButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.core.ui.WqTextField
import com.wanqara.posnative.feature.pos.data.City
import com.wanqara.posnative.feature.pos.data.PosMappers
import com.wanqara.posnative.feature.pos.data.Province
import com.wanqara.posnative.feature.pos.domain.model.Customer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// ════════════════════════════════════════════════════════════════════════
// Web: modules/admin/components/POSPersonSelector.vue ("Personas")
// ════════════════════════════════════════════════════════════════════════

/**
 * Client list: "Busca lo que necesites..." (700 ms debounce, filter[search]),
 * add-client button, rows with Nombre / código / días de crédito, N° Identidad,
 * Cupos (disponible / usado / total) and Tarifa. Tapping a row assigns it.
 * Paging is infinite scroll instead of the web's v-pagination.
 */
@Composable
internal fun PersonSelectorDialog(vm: PosViewModel, onDismiss: () -> Unit, onAddClient: () -> Unit) {
    WideDialog(onDismiss, fillHeight = true) {
        DialogHeader("Personas", onClose = onDismiss)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WqTextField(
                value = vm.peopleQuery,
                onValueChange = vm::onPeopleQuery,
                placeholder = "Busca lo que necesites...",
                leadingIcon = Icons.Filled.Search,
                modifier = Modifier.weight(1f),
                trailing = if (vm.peopleQuery.isNotEmpty()) {
                    { Icon(Icons.Filled.Close, "Limpiar", Modifier.clickable { vm.onPeopleQuery("") }, tint = WqColors.TextSecondary) }
                } else null,
            )
            Spacer(Modifier.width(8.dp))
            SquareIconButton(WqIcons.AccountPlus, onAddClient, WqColors.White, WqColors.Primary, size = 44.dp, contentDescription = "Agregar cliente")
        }
        Spacer(Modifier.height(4.dp))
        if (vm.peopleLoading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = WqColors.Primary)
        else Spacer(Modifier.height(2.dp))

        val state = rememberLazyListState()
        val nearEnd by remember {
            derivedStateOf {
                val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val total = state.layoutInfo.totalItemsCount
                total > 0 && last >= total - 4
            }
        }
        LaunchedEffect(nearEnd) { if (nearEnd) vm.loadMorePeople() }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.people.isEmpty() && !vm.peopleLoading) {
                Text("Sin resultados", color = WqColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
            }
            LazyColumn(state = state, modifier = Modifier.fillMaxWidth()) {
                items(vm.people, key = { it.id }) { person ->
                    PersonRow(person) { vm.assignPerson(person); onDismiss() }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedAction("Cancelar", onDismiss, Modifier.fillMaxWidth())
    }
}

@Composable
private fun PersonRow(person: Customer, onClick: () -> Unit) {
    val raw = person.raw
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(person.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                raw.str("code")?.let { Text(it, fontSize = 11.sp, color = WqColors.TextSecondary) }
                raw.str("credit")?.takeIf { dec(it).signum() > 0 }?.let {
                    Text("Días de Crédito: $it días", fontSize = 11.sp, color = WqColors.TextSecondary)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(person.identity, fontSize = 13.sp, color = WqColors.TextPrimary, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { QuotaInfo(raw) }
            Spacer(Modifier.width(8.dp))
            TariffChip(raw)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(WqColors.BorderColor))
}

/** Web: the "Cupos" column (Disp / Usado bar / Total, or "Sin Cupo Asignado"). */
@Composable
private fun QuotaInfo(raw: JsonObject) {
    val quota = dec(raw.str("quota"))
    val available = raw.str("available_quota")
    if (quota.signum() <= 0) {
        Text("Sin Cupo Asignado", fontSize = 11.sp, color = WqColors.TextSecondary)
        return
    }
    if (available == null) {
        Text("Total: ${raw.str("quota")}", fontSize = 11.sp, color = WqColors.TextSecondary)
        return
    }
    val used = quota - dec(available)
    Column(Modifier.fillMaxWidth(0.92f)) {
        Row {
            Text("Disp: $$available", fontSize = 11.sp, color = WqColors.TextSecondary, modifier = Modifier.weight(1f))
            Text("Usado: ${formatCurrency(used)}", fontSize = 11.sp, color = WqColors.TextSecondary)
        }
        val fraction = (used.toFloat() / quota.toFloat()).coerceIn(0f, 1f)
        Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(WqColors.Grey200)) {
            Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(WqColors.Primary))
        }
        Row {
            Text("0", fontSize = 10.sp, color = WqColors.TextSecondary, modifier = Modifier.weight(1f))
            Text("Total:${raw.str("quota")}", fontSize = 10.sp, color = WqColors.TextSecondary)
        }
    }
}

/** Web: the "Tarifa" column: first discount (description, n% (type)) or "Sin tarifa". */
@Composable
private fun TariffChip(raw: JsonObject) {
    val d = raw.arr("discounts")?.firstOrNull() as? JsonObject
    if (d == null) {
        Text("Sin tarifa", fontSize = 11.sp, color = WqColors.TextSecondary)
        return
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, WqColors.Primary, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(d.str("description") ?: "", fontSize = 11.sp, color = WqColors.Primary, maxLines = 1)
        Text("${d.str("discount") ?: "0"}% (${d.str("type") ?: ""})", fontSize = 11.sp, color = WqColors.Primary)
    }
}

// ════════════════════════════════════════════════════════════════════════
// Web: modules/admin/components/shared/quickClientCreation.vue ("Agregar Cliente")
// ════════════════════════════════════════════════════════════════════════

/** The form's values, compared with the lookup before saving (web: quickClientChangedFields). */
private data class ClientForm(
    val identity: String,
    val name: String,
    val email: String,
    val phone: String,
    val address: String,
    val cityId: String?,
    val credit: String,
    val quota: String,
)

private fun blankToNull(v: String?): String? = v?.trim()?.takeIf { it.isNotEmpty() }

private fun firstText(arr: JsonArray?): String? =
    arr?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.content?.let(::blankToNull) }

/** Web: shownValue() of each SHOWN_FIELDS entry of a looked-up client. */
private fun shown(lookup: JsonObject): ClientForm {
    val addr = lookup.arr("addresses")?.firstOrNull() as? JsonObject
    return ClientForm(
        identity = blankToNull(lookup.str("identity")) ?: "",
        name = blankToNull(lookup.str("name")) ?: "",
        email = firstText(lookup.arr("emails")) ?: "",
        phone = firstText(lookup.arr("phones")) ?: "",
        address = blankToNull(addr?.str("address")) ?: "",
        cityId = blankToNull(addr?.str("city_id")),
        credit = blankToNull(lookup.str("credit")) ?: "",
        quota = blankToNull(lookup.str("quota")) ?: "",
    )
}

private val EMAIL_REGEX = Regex(".+@.+\\..+")

/**
 * Opens with [initialIdentity] (the "Ingresa Cédula o RUC" text, or the
 * current client for "Editar cliente") and looks it up at once with
 * POST /general/cadastres/identity: the backend answers from its own people
 * and otherwise from the SRI registry. Same fields and rules as the web.
 */
@Composable
internal fun QuickClientDialog(vm: PosViewModel, initialIdentity: String, onDismiss: () -> Unit) {
    val codes = vm.identityCodes
    var codeId by remember { mutableStateOf<String?>(null) }
    var identity by remember { mutableStateOf(initialIdentity) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var province by remember { mutableStateOf<Province?>(null) }
    var city by remember { mutableStateOf<City?>(null) }
    var credit by remember { mutableStateOf("") }
    var quota by remember { mutableStateOf("") }
    var editable by remember { mutableStateOf(false) }
    var lookup by remember { mutableStateOf<JsonObject?>(null) }
    var lookedUp by remember { mutableStateOf<String?>(null) }
    var showConfig by remember { mutableStateOf(false) }
    var triedSave by remember { mutableStateOf(false) }
    // City of the lookup, matched once the provinces arrive.
    var pendingCityId by remember { mutableStateOf<String?>(null) }

    val code = codes.firstOrNull { it.id == codeId }

    fun codeFor(length: Int, withPassport: Boolean): String? = when (length) {
        10 -> codes.firstOrNull { it.code == "C" }?.id
        13 -> codes.firstOrNull { it.code == "R" }?.id
        else -> if (withPassport) codes.firstOrNull { it.code == "P" }?.id else null
    }

    fun fill(data: JsonObject) {
        lookup = data
        data.str("identity_code_id")?.let { id -> codeId = id }
        name = data.str("name") ?: ""
        identity = data.str("identity") ?: identity
        lookedUp = identity
        firstText(data.arr("emails"))?.let { email = it }
        firstText(data.arr("phones"))?.let { phone = it }
        (data.arr("addresses")?.firstOrNull() as? JsonObject)?.let { a ->
            address = a.str("address") ?: ""
            pendingCityId = a.str("city_id")
        }
        data.str("address")?.let { address = it }
        data.str("phone")?.let { phone = it }
        data.str("email")?.let { email = it }
        credit = data.str("credit") ?: ""
        quota = data.str("quota") ?: ""
        editable = true
    }

    fun lookupNow() {
        val text = identity.trim()
        if (text.isEmpty() || vm.cadastreLoading) return
        lookedUp = text
        vm.lookupIdentity(text) { data ->
            when {
                data == null -> {
                    // Web (lookup error): C / R by length, then the form opens empty.
                    if (codeId == null) codeFor(text.length, withPassport = false)?.let { codeId = it }
                    lookup = null
                    editable = true
                }
                data.str("identity") == Customer.FINAL_CONSUMER_IDENTITY -> {
                    vm.assignPerson(PosMappers.customer(data))
                    onDismiss()
                }
                else -> fill(data)
            }
        }
    }

    LaunchedEffect(Unit) { if (initialIdentity.isNotBlank()) lookupNow() }
    // Web: whenIdentityCodesLoaded — the type by length when the catalog arrives.
    LaunchedEffect(codes) {
        if (codeId == null && initialIdentity.isNotBlank() && codes.isNotEmpty()) codeId = codeFor(initialIdentity.trim().length, withPassport = true)
    }
    LaunchedEffect(pendingCityId, vm.provinces) {
        val id = pendingCityId ?: return@LaunchedEffect
        val p = vm.provinces.firstOrNull { pr -> pr.cities.any { it.id == id } } ?: return@LaunchedEffect
        province = p
        city = p.cities.firstOrNull { it.id == id }
        pendingCityId = null
    }

    // Field rules (web: the v-text-field :rules).
    val identityError = when {
        identity.isBlank() -> "El numero de identificación es obligatorio"
        code?.code == "C" && identity.length != 10 -> "La cédula debe tener 10 dígitos"
        code?.code == "R" && identity.length != 13 -> "El RUC debe tener 13 dígitos"
        else -> null
    }
    val nameError = if (name.isBlank()) "El nombre es obligatorio" else null
    val emailError = if (email.isNotBlank() && !EMAIL_REGEX.matches(email.trim())) "El Correo no es válido" else null
    val phoneError = when {
        phone.isNotBlank() && phone.trim().length < 7 -> "El Telefono debe tener al menos 7 dígitos"
        vm.requirePhone && phone.isBlank() -> "El teléfono es obligatorio"
        else -> null
    }
    val addressError = if (vm.requireAddress && address.isBlank()) "La dirección es obligatoria" else null
    val cityError = if (vm.requireCity && city == null) "La ciudad es obligatoria" else null
    // Web: isFormValid (identity type + identity + name) shows "Guardar Cliente".
    val formValid = code != null && identity.isNotBlank() && name.isNotBlank()
    val needsLookup = !editable || identity.trim() != lookedUp

    fun submit() {
        triedSave = true
        if (!editable || vm.clientSaving) return
        if (!formValid) { vm.showNotice("Completa los datos obligatorios del cliente"); return }
        val firstError = identityError ?: nameError ?: emailError ?: phoneError ?: addressError ?: cityError
        if (firstError != null) { vm.showNotice(firstError, isError = true); return }
        val form = ClientForm(identity.trim(), name.trim(), email.trim(), phone.trim(), address.trim(), city?.id, credit.trim(), quota.trim())
        val changed = lookup?.let { shown(it) != form } ?: true
        vm.saveQuickClient(buildPersonBody(form, codeId!!, city, lookup), lookup, changed, onDismiss)
    }

    WideDialog(onDismiss) {
        DialogHeader("Agregar Cliente", "Los datos mínimos para emitirle un documento", onClose = onDismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            InputLabel("Tipo de Identificación", isRequired = true)
            SelectField(
                value = code?.name,
                placeholder = "Seleccione un tipo de identificación",
                options = codes.map { it.id to it.name },
                onSelect = { codeId = it },
                loading = codes.isEmpty(),
                isError = code == null,
            )
            Spacer(Modifier.height(10.dp))
            InputLabel("Número de identificación", isRequired = true)
            Row(verticalAlignment = Alignment.Top) {
                WqTextField(
                    value = identity,
                    onValueChange = { identity = it.trim() },
                    placeholder = "Ingrese el número de identificación",
                    leadingIcon = WqIcons.CardAccount,
                    enabled = code != null,
                    keyboardType = if (code?.code == "P") KeyboardType.Text else KeyboardType.Number,
                    error = if (triedSave || identity.isNotEmpty()) identityError else null,
                    onDone = { if (needsLookup) lookupNow() else submit() },
                    modifier = Modifier.weight(1f),
                )
                if (code != null) {
                    Spacer(Modifier.width(8.dp))
                    val canSearch = !vm.cadastreLoading && !(code.code == "C" && identity.length != 10) && !(code.code == "R" && identity.length != 13)
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (canSearch) WqColors.Primary else WqColors.Grey200)
                            .clickable(enabled = canSearch) { lookupNow() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (vm.cadastreLoading) CircularProgressIndicator(Modifier.size(20.dp), color = WqColors.White, strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Search, "Buscar", tint = WqColors.White)
                    }
                }
            }
            if (code == null) {
                Notice(
                    "Formato de identificación invalido\nSeleccione un tipo de identificación para continuar",
                    WqColors.Warning,
                    Icons.Filled.Warning,
                )
            }
            if (!editable) {
                Spacer(Modifier.height(12.dp))
                Notice(
                    "Ingrese el número de identificación y presione Enter o el botón de búsqueda para consultar los datos del cliente.",
                    WqColors.Primary,
                    Icons.Filled.Search,
                )
            } else {
                Spacer(Modifier.height(10.dp))
                InputLabel("Nombre ", isRequired = true)
                WqTextField(name, { name = it }, leadingIcon = WqIcons.Tag, error = if (triedSave) nameError else null)
                Spacer(Modifier.height(6.dp))
                InputLabel("Correo (Opcional)")
                WqTextField(email, { email = it }, placeholder = "Ingrese el correo", leadingIcon = Icons.Filled.Email, keyboardType = KeyboardType.Email, error = emailError)
                Spacer(Modifier.height(6.dp))
                InputLabel(if (vm.requirePhone) "Teléfono" else "Teléfono  (Opcional)", isRequired = vm.requirePhone)
                WqTextField(
                    phone,
                    { v -> phone = v.filter { it.isDigit() } },
                    placeholder = "Ingrese el teléfono",
                    leadingIcon = Icons.Filled.Phone,
                    keyboardType = KeyboardType.Phone,
                    error = if (phone.isNotBlank() || triedSave) phoneError else null,
                )
                Spacer(Modifier.height(6.dp))
                InputLabel(if (vm.requireAddress) "Dirección" else "Dirección  (Opcional)", isRequired = vm.requireAddress)
                WqTextField(address, { address = it }, placeholder = "Ingrese la dirección", leadingIcon = Icons.Filled.LocationOn, error = if (triedSave) addressError else null)
                if (vm.requireCity) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            InputLabel("Provincia", isRequired = true)
                            SelectField(
                                value = province?.name,
                                placeholder = "Seleccione la provincia",
                                options = vm.provinces.map { it.id to it.name },
                                onSelect = { id -> province = vm.provinces.firstOrNull { it.id == id }; city = null },
                                loading = vm.provinces.isEmpty(),
                                isError = province == null,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            InputLabel("Ciudad", isRequired = true)
                            SelectField(
                                value = city?.name,
                                placeholder = "Seleccione la ciudad",
                                options = province?.cities.orEmpty().map { it.id to it.name },
                                onSelect = { id -> city = province?.cities?.firstOrNull { it.id == id } },
                                enabled = province != null,
                                isError = city == null,
                            )
                        }
                    }
                    if (triedSave && cityError != null) Text(cityError, color = WqColors.ErrorStrong, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                // Web: "Configuraciones" (which company settings shape this form).
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, WqColors.Primary, RoundedCornerShape(6.dp))
                        .clickable { showConfig = !showConfig }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Configuraciones", color = WqColors.Primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Icon(if (showConfig) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = WqColors.Primary, modifier = Modifier.size(18.dp))
                }
                if (showConfig) {
                    Column(Modifier.padding(top = 6.dp)) {
                        ConfigLine("Usa cupo de cliente", vm.session.usesCustomerQuota)
                        ConfigLine("Usa expiración de deuda", vm.session.usesDebtExpiration)
                        ConfigLine("Ubicación requerida", vm.requireCity)
                    }
                }
                if (vm.session.usesCustomerQuota) {
                    Spacer(Modifier.height(10.dp))
                    InputLabel("Días de Crédito")
                    WqTextField(credit, { v -> credit = v.filter { it.isDigit() } }, leadingIcon = Icons.Filled.DateRange, keyboardType = KeyboardType.Number)
                }
                if (vm.session.usesDebtExpiration) {
                    Spacer(Modifier.height(6.dp))
                    InputLabel("Límite de Deuda")
                    WqTextField(quota, { quota = it }, placeholder = "0.00", leadingIcon = WqIcons.Cash, keyboardType = KeyboardType.Decimal)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedAction("Cancelar", onDismiss, Modifier.weight(1f))
            if (formValid) {
                PrimaryButton(
                    "Guardar Cliente",
                    onClick = { submit() },
                    modifier = Modifier.weight(1f),
                    loading = vm.clientSaving,
                    enabled = editable,
                    height = 44.dp,
                )
            }
        }
    }
}

/**
 * Web: buildPersonPayload(person) for POST /pos/people. The looked-up client's
 * own fields (commercial name, tariff, roles, first address row) are kept and
 * the dialog's values laid over them; the first address is sent only when it
 * has text or a city.
 */
private fun buildPersonBody(form: ClientForm, identityCodeId: String, city: City?, lookup: JsonObject?): JsonObject = buildJsonObject {
    put("identity_code_id", identityCodeId)
    put("identity", form.identity)
    put("name", form.name)
    lookup?.str("commercial_name")?.let { put("commercial_name", it) }
    lookup?.get("discounts")?.let { put("discounts", it) }
    put("phones", if (form.phone.isNotEmpty()) buildJsonArray { add(JsonPrimitive(form.phone)) } else JsonNull)
    put("emails", if (form.email.isNotEmpty()) buildJsonArray { add(JsonPrimitive(form.email)) } else JsonNull)
    if (form.address.isNotEmpty() || city != null) {
        val base = lookup?.arr("addresses")?.firstOrNull() as? JsonObject
        put(
            "addresses",
            buildJsonArray {
                add(
                    buildJsonObject {
                        base?.forEach { (k, v) -> if (k != "address" && k != "city_id" && k != "city") put(k, v) }
                        put("address", form.address)
                        if (city != null) {
                            put("city_id", city.id)
                            put("city", city.raw)
                        }
                    },
                )
            },
        )
    }
    val roles = (lookup?.arr("roles")?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()).toMutableList()
    if ("Cliente" !in roles) roles += "Cliente"
    put("roles", buildJsonArray { roles.forEach { add(JsonPrimitive(it)) } })
    put("credit", blankToNull(form.credit)?.let { JsonPrimitive(it) } ?: JsonNull)
    put("quota", blankToNull(form.quota)?.let { JsonPrimitive(it) } ?: JsonNull)
}

@Composable
private fun ConfigLine(label: String, on: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(
            if (on) Icons.Filled.CheckCircle else Icons.Filled.Close,
            null,
            tint = if (on) WqColors.Success else WqColors.ErrorStrong,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary)
    }
}

@Composable
internal fun Notice(text: String, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, color, RoundedCornerShape(6.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, color = WqColors.TextPrimary)
    }
}

/** Vuetify `v-select variant="outlined" density="compact"`. */
@Composable
internal fun SelectField(
    value: String?,
    placeholder: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    isError: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (enabled) WqColors.White else WqColors.Grey100)
                .border(1.dp, if (isError && enabled) WqColors.ErrorStrong else WqColors.InputBorder, RoundedCornerShape(6.dp))
                .clickable(enabled = enabled && options.isNotEmpty()) { open = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value ?: placeholder,
                color = if (value == null) WqColors.TextSecondary else WqColors.TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (loading) CircularProgressIndicator(Modifier.size(16.dp), color = WqColors.Primary, strokeWidth = 2.dp)
            else Icon(Icons.Filled.ArrowDropDown, null, tint = WqColors.TextSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            options.forEach { (id, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onSelect(id) })
            }
        }
    }
}

/** Web: the client box's city line when settings require a city. */
@Composable
internal fun CustomerCityLine(customer: Customer) {
    val cityName = (customer.raw.arr("addresses")?.firstOrNull() as? JsonObject)?.obj("city")?.str("name")
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.LocationOn, null, tint = if (cityName != null) WqColors.Primary else WqColors.Warning, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text("Ciudad: ${cityName ?: "N/A"}", fontSize = 12.sp, color = WqColors.TextSecondary)
            Text(
                if (cityName != null) "Configuración aplicada - Ciudad asignada" else "Configuración pendiente - Ciudad no asignada",
                fontSize = 11.sp,
                color = if (cityName != null) WqColors.Success else WqColors.ErrorStrong,
            )
        }
    }
}
