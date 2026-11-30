package com.wanqara.posnative.feature.auth.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanqara.posnative.core.network.ApiException
import com.wanqara.posnative.feature.auth.data.AuthRepository
import com.wanqara.posnative.feature.auth.domain.LoginValidator
import kotlinx.coroutines.launch

/**
 * Web: `modules/auth/components/loginForm.vue` (vee-validate + yup schema,
 * `onSubmit` -> `signIn`). Errors show after the first submit, then live, like
 * vee-validate's default behaviour.
 */
class LoginViewModel(
    private val auth: AuthRepository,
    initialTenant: String,
    initialEmail: String,
) : ViewModel() {
    var tenant by mutableStateOf(initialTenant); private set
    var email by mutableStateOf(initialEmail); private set
    var password by mutableStateOf(""); private set
    var passwordVisible by mutableStateOf(false); private set
    var errors by mutableStateOf(LoginValidator.Errors()); private set
    var loading by mutableStateOf(false); private set
    var serverError by mutableStateOf<String?>(null); private set

    private var submitted = false

    fun onTenant(v: String) { tenant = v.trim(); revalidate() }
    fun onEmail(v: String) { email = v.trim(); revalidate() }
    fun onPassword(v: String) { password = v; revalidate() }
    fun togglePassword() { passwordVisible = !passwordVisible }

    private fun revalidate() {
        serverError = null
        if (submitted) errors = LoginValidator.validate(tenant, email, password)
    }

    fun submit() {
        if (loading) return
        submitted = true
        errors = LoginValidator.validate(tenant, email, password)
        if (!errors.isValid) return
        loading = true
        serverError = null
        viewModelScope.launch {
            try {
                // On success the session flow emits and MainActivity routes away.
                auth.login(tenant, email, password)
            } catch (e: ApiException) {
                serverError = when {
                    e is ApiException.Http && e.code == 401 -> "Credenciales incorrectas."
                    else -> e.message
                }
            } catch (e: Exception) {
                serverError = ApiException.GENERIC
            } finally {
                loading = false
            }
        }
    }
}
