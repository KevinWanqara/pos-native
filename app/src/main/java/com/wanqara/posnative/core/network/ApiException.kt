package com.wanqara.posnative.core.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * HTTP failures with the backend's Laravel-style body
 * `{ message, errors: { field: [..] }, stock: [..] }`, the same shape the web
 * reads from `AxiosError.response.data`.
 */
sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {

    class Network(cause: Throwable) : ApiException("Sin conexión. Revisa tu red e intenta nuevamente.", cause)

    class Http(val code: Int, val body: JsonObject?) : ApiException(extractMessage(code, body))

    /** Web: `error.response.data.message`. */
    val serverMessage: String?
        get() = (this as? Http)?.body?.let { (it["message"] as? JsonPrimitive)?.contentOrNull }

    /** Web: `Object.values(error.response.data.errors).flat()`. */
    val fieldErrors: Map<String, List<String>>
        get() {
            val errors = (this as? Http)?.body?.get("errors") as? JsonObject ?: return emptyMap()
            return errors.mapValues { (_, v) ->
                when (v) {
                    is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    is JsonPrimitive -> listOfNotNull(v.contentOrNull)
                    else -> emptyList()
                }
            }
        }

    companion object {
        /** Web fallback in loginForm.vue / paymentMethodsView.vue. */
        const val GENERIC = "¡Algo no salió bien! Intenta nuevamente o verifica tus datos."

        private fun extractMessage(code: Int, body: JsonObject?): String {
            val msg = (body?.get("message") as? JsonPrimitive)?.contentOrNull
            return when {
                !msg.isNullOrBlank() -> msg
                code == 401 -> "Sesión expirada. Por favor, inicia sesión nuevamente."
                code == 402 -> "Tu suscripción no está activa."
                else -> GENERIC
            }
        }
    }
}
