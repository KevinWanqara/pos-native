package com.wanqara.posnative.feature.auth.ui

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.wanqara.posnative.R
import com.wanqara.posnative.core.session.Session
import com.wanqara.posnative.core.session.Subsidiary
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.WqIcons
import kotlinx.coroutines.delay

/**
 * Web: `modules/admin/views/SubsidiarySelector.vue` — the page the
 * `requiresSubsidiary` guard (`guards/hasPermissions.ts`) opens after login.
 * Same layout (blue welcome panel + list), same texts, and the same
 * auto-selection when the user has exactly one subsidiary
 * ("Auto-seleccionando: …" → "✓ … seleccionada automáticamente" → continue).
 * Nothing is preselected, like the web (`selectedSubsidiary.value = null`).
 */
@Composable
fun SubsidiaryPickerScreen(session: Session, onPick: (String) -> Unit, onLogout: () -> Unit) {
    val subsidiaries = session.subsidiaries
    var selectedId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var autoSelecting by remember { mutableStateOf(false) }
    var autoMessage by remember { mutableStateOf<String?>(null) }

    fun handleContinue() {
        val id = selectedId
        if (id == null) {
            error = "Por favor selecciona una sucursal para continuar"
            return
        }
        error = null
        onPick(id)
    }

    // Web: checkForAutoSelection()
    LaunchedEffect(subsidiaries.size) {
        val single = subsidiaries.singleOrNull() ?: return@LaunchedEffect
        delay(100)
        autoSelecting = true
        autoMessage = "Auto-seleccionando: ${single.name}"
        delay(500)
        selectedId = single.id
        autoMessage = "✓ ${single.name} seleccionada automáticamente"
        delay(750)
        autoMessage = null
        autoSelecting = false
        handleContinue()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(WqColors.White)) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                WelcomePanel(session, Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    SelectionPanel(
                        subsidiaries, selectedId, error, autoSelecting, autoMessage,
                        onSelect = { selectedId = it; error = null },
                        onContinue = ::handleContinue,
                        onLogout = onLogout,
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                WelcomePanel(session, Modifier.fillMaxWidth(), compact = true)
                SelectionPanel(
                    subsidiaries, selectedId, error, autoSelecting, autoMessage,
                    onSelect = { selectedId = it; error = null },
                    onContinue = ::handleContinue,
                    onLogout = onLogout,
                )
            }
        }
    }
}

/** Left panel: `bg-linear-to-br from-primary/90 to-secondary/90`, white logo, user box. */
@Composable
private fun WelcomePanel(session: Session, modifier: Modifier, compact: Boolean = false) {
    Box(
        modifier.background(
            Brush.linearGradient(listOf(WqColors.Primary.copy(alpha = 0.9f), WqColors.Secondary.copy(alpha = 0.9f))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(if (compact) 16.dp else 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painterResource(R.drawable.logo_horizontal),
                "Wanqara Logo",
                colorFilter = ColorFilter.tint(WqColors.White),
                modifier = Modifier.height(if (compact) 32.dp else 48.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text("¡Bienvenido de vuelta!", color = WqColors.White, fontSize = if (compact) 22.sp else 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
            Text(
                "Selecciona la sucursal con la que deseas trabajar para continuar .",
                color = WqColors.White.copy(alpha = 0.9f),
                fontSize = if (compact) 14.sp else 17.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(WqColors.White.copy(alpha = 0.1f))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(WqColors.White), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Person, null, tint = WqColors.Primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(session.userName.ifBlank { "Usuario" }, color = WqColors.White, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                    Text(session.userEmail, color = WqColors.White.copy(alpha = 0.8f), fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun SelectionPanel(
    subsidiaries: List<Subsidiary>,
    selectedId: String?,
    error: String?,
    autoSelecting: Boolean,
    autoMessage: String?,
    onSelect: (String) -> Unit,
    onContinue: () -> Unit,
    onLogout: () -> Unit,
) {
    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp)) {
        Image(painterResource(R.drawable.logo_horizontal), "Wanqara Logo", Modifier.height(36.dp))
        Spacer(Modifier.height(16.dp))
        Text("Seleccionar Sucursal", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = WqColors.TextPrimary)
        Text("Elige tu sucursal para acceder al sistema", fontSize = 15.sp, color = WqColors.TextSecondary)
        Spacer(Modifier.height(20.dp))

        error?.let {
            Text(
                it,
                color = WqColors.ErrorStrong,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(WqColors.LightError).padding(12.dp),
            )
            Spacer(Modifier.height(16.dp))
        }

        if (subsidiaries.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(WqIcons.Store, null, tint = WqColors.TextSecondary, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(8.dp))
                Text("Sin sucursales asignadas", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary)
                Text(
                    "No tienes sucursales disponibles. Contacta al administrador para obtener acceso.",
                    fontSize = 14.sp,
                    color = WqColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                OutlineButton("Volver al Login", onLogout)
            }
            return
        }

        autoMessage?.let { msg ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(WqColors.PrimaryLighten5).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (msg.startsWith("✓")) {
                    Icon(Icons.Filled.CheckCircle, null, tint = WqColors.Primary, modifier = Modifier.size(18.dp))
                } else {
                    CircularProgressIndicator(Modifier.size(18.dp), color = WqColors.Primary, strokeWidth = 2.dp)
                }
                Spacer(Modifier.width(12.dp))
                Text(msg, color = WqColors.Primary, fontSize = 14.sp)
            }
            Spacer(Modifier.height(16.dp))
        }

        Row {
            Text("Sucursales disponibles (${subsidiaries.size})", fontSize = 13.sp, color = WqColors.TextSecondary)
            if (subsidiaries.size == 1) {
                Text(" - Se seleccionará automáticamente", fontSize = 13.sp, color = WqColors.Info, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(subsidiaries, key = { it.id }) { sub ->
                SubsidiaryCard(
                    sub = sub,
                    selected = sub.id == selectedId,
                    single = subsidiaries.size == 1,
                    autoSelecting = autoSelecting,
                    onClick = { if (!autoSelecting) onSelect(sub.id) },
                )
            }
        }
        Spacer(Modifier.height(28.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlineButton("Cerrar Sesión", onLogout, Modifier.weight(1f))
            PrimaryButton(
                if (autoSelecting) "Auto-seleccionando..." else "Continuar",
                onClick = onContinue,
                enabled = selectedId != null && !autoSelecting,
                loading = autoSelecting,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SubsidiaryCard(sub: Subsidiary, selected: Boolean, single: Boolean, autoSelecting: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(8.dp)
    val highlight = selected || (autoSelecting && single)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) WqColors.PrimaryLighten5 else WqColors.White)
            .border(if (highlight) 2.dp else 1.dp, if (highlight) WqColors.Primary else WqColors.BorderColor, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(WqColors.PrimaryLighten5),
            contentAlignment = Alignment.Center,
        ) {
            if (sub.imagePath != null) {
                val request = remember(sub.imagePath) { ImageRequest.Builder(context).data(sub.imagePath).size(96).build() }
                AsyncImage(request, "Subsidiary", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(WqIcons.Store, null, tint = WqColors.Primary, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(sub.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WqColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub.address ?: "Sin dirección registrada", fontSize = 13.sp, color = WqColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub.phone?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Phone, null, tint = WqColors.TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(it, fontSize = 12.sp, color = WqColors.TextSecondary)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(selectedColor = WqColors.Primary),
            )
            if (single) {
                Text(
                    "Auto",
                    fontSize = 10.sp,
                    color = WqColors.Info,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(WqColors.LightInfo).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/** Vuetify `v-btn variant="outlined"` (grey). */
@Composable
private fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, WqColors.InputBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = WqColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
