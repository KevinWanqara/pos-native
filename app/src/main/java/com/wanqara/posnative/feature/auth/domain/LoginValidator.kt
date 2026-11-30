package com.wanqara.posnative.feature.auth.domain

/**
 * Port of the login form validation in
 * `wanqara-10-front/src/modules/auth/components/loginForm.vue` (yup schema):
 *
 * ```
 * mail: string().email("Debe ser una dirección de correo válida.")
 *               .required("El correo electrónico es un campo es obligatorio.")
 * password: string().min(6, "Debe tener al menos 6 caracteres")
 *                   .required("Password es requerido")
 * ```
 *
 * The web resolves the tenant from the subdomain (utils/tenantDomain.ts); the
 * app has no subdomain, so like the printers app it asks for the company RUC
 * and sends it as the `X-tenant` header.
 */
object LoginValidator {
    const val MSG_EMAIL_REQUIRED = "El correo electrónico es un campo es obligatorio."
    const val MSG_EMAIL_INVALID = "Debe ser una dirección de correo válida."
    const val MSG_PASSWORD_REQUIRED = "Password es requerido"
    const val MSG_PASSWORD_MIN = "Debe tener al menos 6 caracteres"
    const val MSG_RUC_REQUIRED = "El RUC o dominio de la empresa es obligatorio."
    const val MSG_RUC_INVALID = "El RUC debe tener 13 dígitos."
    const val MSG_DOMAIN_INVALID = "El dominio solo puede tener letras, números y guiones."

    /** Web: DNS_LABEL in utils/tenantDomain.ts (tenant = first label of the host). */
    private val DNS_LABEL = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")

    /**
     * yup's email regex (yup v1 `rEmail`), so the same addresses pass or fail
     * in both apps.
     */
    private val YUP_EMAIL = Regex(
        "^[a-zA-Z0-9.!#$%&'*+\\/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$",
    )

    data class Errors(
        val ruc: String? = null,
        val email: String? = null,
        val password: String? = null,
    ) {
        val isValid: Boolean get() = ruc == null && email == null && password == null
    }

    fun validateEmail(email: String): String? = when {
        email.isEmpty() -> MSG_EMAIL_REQUIRED
        !YUP_EMAIL.matches(email) -> MSG_EMAIL_INVALID
        else -> null
    }

    /** yup `required` fails on ""; `min(6)` counts characters. */
    fun validatePassword(password: String): String? = when {
        password.isEmpty() -> MSG_PASSWORD_REQUIRED
        password.length < 6 -> MSG_PASSWORD_MIN
        else -> null
    }

    /**
     * The tenant: a 13-digit RUC (what the printers app asks for) or the
     * subdomain the web runs on (e.g. "comercios" for comercios.wanqara.app).
     */
    fun validateRuc(ruc: String): String? {
        val value = normalizeTenant(ruc)
        return when {
            value.isEmpty() -> MSG_RUC_REQUIRED
            value.all { it.isDigit() } -> if (value.length == 13) null else MSG_RUC_INVALID
            !DNS_LABEL.matches(value) -> MSG_DOMAIN_INVALID
            else -> null
        }
    }

    fun normalizeTenant(value: String): String = value.trim().lowercase()

    fun isRuc(value: String): Boolean = normalizeTenant(value).let { it.length == 13 && it.all(Char::isDigit) }

    fun validate(ruc: String, email: String, password: String): Errors =
        Errors(validateRuc(ruc), validateEmail(email), validatePassword(password))
}
