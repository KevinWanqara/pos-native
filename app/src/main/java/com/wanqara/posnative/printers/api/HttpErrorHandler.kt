package com.wanqara.posnative.printers.api

import android.util.Log

/**
 * Centralized HTTP/network error handler.
 * Maps HTTP status codes and network exceptions to actionable user-facing messages in Spanish.
 */
object HttpErrorHandler {

    private const val TAG = "HttpErrorHandler"

    /**
     * Converts any exception thrown by Retrofit/OkHttp into a user-friendly message.
     */
    fun handle(e: Exception, context: String = ""): String {
        val prefix = if (context.isNotBlank()) "$context: " else ""
        val message = when (e) {
            is retrofit2.HttpException -> handleHttpCode(e.code(), e.message())
            is java.net.UnknownHostException ->
                "Sin conexión a internet — verifique que el dispositivo tiene acceso a la red"
            is java.net.SocketTimeoutException ->
                "Tiempo de espera agotado — el servidor no respondió. Intente nuevamente"
          is java.net.ConnectException ->
                "No se pudo conectar al servidor — verifique su conexión a internet"
            is javax.net.ssl.SSLHandshakeException ->
                if (e.message?.contains("Trust anchor for certification path not found", ignoreCase = true) == true) {
                    "No se pudo validar el certificado TLS del servidor — verifique que el servidor entregue una cadena válida"
                } else {
                    "Error de seguridad en la conexión — verifique la fecha/hora del dispositivo"
                }
            is javax.net.ssl.SSLException ->
                "Error de conexión segura: ${e.message}"
            is java.io.IOException ->
                "Error de comunicación: ${e.message ?: "conexión interrumpida"}"
            is com.google.gson.JsonSyntaxException ->
                "Respuesta del servidor con formato inesperado"
            is com.google.gson.JsonParseException ->
                "Error procesando la respuesta del servidor"
            else ->
                "Error inesperado: ${e.message ?: "sin detalles"}"
        }
        Log.e(TAG, "$prefix$message", e)
        return "$prefix$message"
    }

    /**
     * Maps HTTP status codes to descriptive Spanish messages.
     */
    fun handleHttpCode(code: Int, serverMessage: String? = null): String {
        return when (code) {
            400 -> "Solicitud inválida — los datos enviados no son correctos (400)"
            401 -> "Sesión expirada — inicie sesión nuevamente (401)"
            403 -> "Acceso denegado — no tiene permisos para esta operación (403)"
            404 -> "Recurso no encontrado — el elemento solicitado no existe (404)"
            408 -> "Tiempo de espera agotado en el servidor (408)"
            409 -> "Conflicto — el recurso fue modificado por otro usuario (409)"
            413 -> "Los datos enviados son demasiado grandes (413)"
            422 -> "Datos de validación incorrectos: ${serverMessage ?: "verifique los campos"} (422)"
            429 -> "Demasiadas solicitudes — espere un momento e intente nuevamente (429)"
            500 -> "Error interno del servidor — contacte a soporte técnico (500)"
            502 -> "El servidor no está disponible temporalmente (502)"
            503 -> "Servidor en mantenimiento — intente en unos minutos (503)"
            504 -> "El servidor tardó demasiado en responder (504)"
            else -> "Error del servidor: código $code${serverMessage?.let { " — $it" } ?: ""}"
        }
    }

    /**
     * Extracts a short error body from a Retrofit HttpException when possible.
     * Useful for 422 validation errors where the server returns field-level details.
     */
    fun extractErrorBody(e: retrofit2.HttpException): String? {
        return try {
            val body = e.response()?.errorBody()?.string()
            if (body.isNullOrBlank()) return null
            // Try to parse as JSON and extract "message" field
            val json = org.json.JSONObject(body)
            json.optString("message", null) ?: json.optString("error", null)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Full handler for HttpException that tries to extract server error body first.
     */
    fun handleHttp(e: retrofit2.HttpException, context: String = ""): String {
        val prefix = if (context.isNotBlank()) "$context: " else ""
        val serverDetail = extractErrorBody(e)
        val baseMessage = if (serverDetail != null) {
            handleHttpCode(e.code(), serverDetail)
        } else {
            handleHttpCode(e.code(), e.message())
        }
        Log.e(TAG, "$prefix HTTP ${e.code()} — $baseMessage", e)
        return "$prefix$baseMessage"
    }
}
