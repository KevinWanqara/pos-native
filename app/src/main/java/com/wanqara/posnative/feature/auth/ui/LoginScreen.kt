package com.wanqara.posnative.feature.auth.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wanqara.posnative.AppContainer
import com.wanqara.posnative.R
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.InputLabel
import com.wanqara.posnative.core.ui.PrimaryButton
import com.wanqara.posnative.core.ui.WqIcons
import com.wanqara.posnative.core.ui.WqTextField
import androidx.compose.material3.Icon

/**
 * Web: `modules/auth/views/login.vue` + `components/loginForm.vue`.
 * Wide screens: banner on the left, form on the right (the web's split layout).
 * Narrow screens: form only, like the web below the `md` breakpoint.
 */
@Composable
fun LoginScreen(container: AppContainer) {
    val vm: LoginViewModel = viewModel {
        LoginViewModel(container.auth, container.sessions.lastTenant, container.sessions.lastEmail)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(WqColors.White)) {
        val wide = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                Image(
                    painter = painterResource(R.drawable.login_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                LoginForm(vm, Modifier.widthIn(max = 420.dp).padding(horizontal = 24.dp, vertical = 32.dp))
            }
        }
    }
}

@Composable
private fun LoginForm(vm: LoginViewModel, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(
            painter = painterResource(R.drawable.logo_horizontal),
            contentDescription = "Wanqara",
            modifier = Modifier.height(44.dp),
        )
        Spacer(Modifier.height(24.dp))
        Text("Iniciar Sesión", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = WqColors.TextPrimary)
        Text(
            "Accede a Wanqara usando tu correo electrónico y contraseña",
            fontSize = 14.sp,
            color = WqColors.TextSecondary,
        )
        Spacer(Modifier.height(20.dp))

        // Native-only field: the web reads the tenant from its subdomain.
        InputLabel("RUC o dominio de la empresa", isRequired = true)
        WqTextField(
            value = vm.tenant,
            onValueChange = vm::onTenant,
            placeholder = "1790000000001 o miempresa",
            error = vm.errors.ruc,
        )
        Spacer(Modifier.height(8.dp))

        InputLabel("Correo Electrónico", isRequired = true)
        WqTextField(
            value = vm.email,
            onValueChange = vm::onEmail,
            placeholder = "ejemplo@correo.com",
            keyboardType = KeyboardType.Email,
            error = vm.errors.email,
        )
        Spacer(Modifier.height(8.dp))

        InputLabel("Contraseña", isRequired = true)
        WqTextField(
            value = vm.password,
            onValueChange = vm::onPassword,
            placeholder = "••••••••",
            keyboardType = KeyboardType.Password,
            visualTransformation = if (vm.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailing = {
                Icon(
                    WqIcons.Visibility,
                    contentDescription = "Mostrar contraseña",
                    tint = if (vm.passwordVisible) WqColors.Primary else WqColors.TextSecondary,
                    modifier = Modifier.clickable(onClick = vm::togglePassword).padding(8.dp),
                )
            },
            error = vm.errors.password,
            onDone = vm::submit,
        )

        Text(
            "¿Olvidaste la contraseña?",
            color = WqColors.Primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.End).padding(vertical = 8.dp),
        )

        vm.serverError?.let {
            Text(
                it,
                color = WqColors.ErrorStrong,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WqColors.LightError)
                    .padding(10.dp),
            )
            Spacer(Modifier.height(8.dp))
        }

        PrimaryButton(
            text = "Iniciar Sesión",
            onClick = vm::submit,
            loading = vm.loading,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
