package com.wanqara.posnative.printers.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.wanqara.posnative.printers.api.Setting
import com.wanqara.posnative.printers.api.UserDetails

/**
 * Printers app: `data/AppStorage.kt`. In the POS the printers section has no
 * login of its own: it reads the POS session ("wanqara_pos_session", written by
 * core/session/SessionStore.kt), so the token, tenant (X-tenant), API host,
 * company settings (`setting.printers`) and user are the ones the cashier
 * logged in with. Only the company settings refreshed by "Actualizar
 * configuración" are kept apart, in the printers' own preferences.
 */
object AppStorage {
    private const val SESSION_PREFS = "wanqara_pos_session"
    private const val PRINTER_PREFS = "wanqara_printers_prefs"
    private const val K_TOKEN = "token"
    private const val K_TENANT = "tenant"
    private const val K_HOST = "api_host"
    private const val K_USER = "user"
    private const val K_SETTINGS = "settings"
    private const val K_PRINTER_SETTINGS = "printer_settings"

    const val DEFAULT_API_HOST = com.wanqara.posnative.BuildConfig.DEFAULT_API_HOST

    private fun session(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)

    private fun printers(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PRINTER_PREFS, Context.MODE_PRIVATE)

    /** X-tenant of the POS session (RUC or subdomain). */
    fun getRuc(context: Context): String? = session(context).getString(K_TENANT, null)?.takeIf { it.isNotBlank() }

    fun getToken(context: Context): String? = session(context).getString(K_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun getApiHost(context: Context): String =
        session(context).getString(K_HOST, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_API_HOST

    /** Company settings: the copy refreshed from base-info, else the one of the POS login. */
    fun getSettings(context: Context): String? =
        printers(context).getString(K_PRINTER_SETTINGS, null) ?: session(context).getString(K_SETTINGS, null)

    /** Printers app ListPrintersScreen "Actualizar": keeps the fresh base-info for printing. */
    fun saveSettings(context: Context, settings: Setting) {
        printers(context).edit { putString(K_PRINTER_SETTINGS, Gson().toJson(settings)) }
    }

    fun getUserData(context: Context): UserDetails? {
        val raw = session(context).getString(K_USER, null) ?: return null
        return runCatching {
            val o = @Suppress("DEPRECATION") JsonParser().parse(raw).asJsonObject
            fun s(key: String) = o.get(key)?.takeIf { !it.isJsonNull }?.asString ?: ""
            UserDetails(id = s("id"), name = s("name"), email = s("email"), full_image_path = s("full_image_path"))
        }.getOrNull()
    }

    /** Session expiry is handled by the POS (its API client logs out on 401). */
    fun handleSessionExpiry(context: Context) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context, "Sesión inválida, por favor reingrese", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
