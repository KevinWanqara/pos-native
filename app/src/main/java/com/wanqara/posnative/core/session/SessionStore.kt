package com.wanqara.posnative.core.session

import android.content.Context
import com.wanqara.posnative.core.network.ApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * The app's own login session, independent from the printers app and the web.
 *
 * Web: `stores/userStore.ts` (token, user, selected subsidiary; `logout()`) and
 * `stores/settingsStore.ts`, persisted by pinia-plugin-persistedstate.
 *
 * Stored in private SharedPreferences (allowBackup=false). It is read once at
 * startup and kept in memory; writes only happen on login, subsidiary change and
 * logout.
 */
class SessionStore(context: Context, private val api: ApiClient, private val json: Json) {
    private val prefs = context.getSharedPreferences("wanqara_pos_session", Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(load())
    val session: StateFlow<Session?> = _session

    /** Last tenant/email typed, prefilled on the login form. */
    val lastTenant: String get() = prefs.getString(K_LAST_TENANT, "") ?: ""
    val lastEmail: String get() = prefs.getString(K_LAST_EMAIL, "") ?: ""

    init {
        _session.value?.let { applyToClient(it) }
    }

    private fun load(): Session? {
        val token = prefs.getString(K_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            Session(
                tenant = prefs.getString(K_TENANT, "") ?: "",
                apiHost = prefs.getString(K_HOST, api.apiHost) ?: api.apiHost,
                token = token,
                user = json.parseToJsonElement(prefs.getString(K_USER, "{}") ?: "{}").jsonObject,
                settings = json.parseToJsonElement(prefs.getString(K_SETTINGS, "{}") ?: "{}").jsonObject,
                selectedSubsidiaryId = prefs.getString(K_SUBSIDIARY, null),
            )
        }.getOrNull()
    }

    private fun applyToClient(s: Session?) {
        api.token = s?.token
        api.tenant = s?.tenant
        if (s != null) api.apiHost = s.apiHost
    }

    /** Web: `loginStore(response)` + `setLoginSettings(response.data.setting)`. */
    fun saveLogin(tenant: String, email: String, token: String, user: JsonObject, settings: JsonObject) {
        // Web: after login the router guard (requiresSubsidiary) sends the user to
        // modules/admin/views/SubsidiarySelector.vue, which auto-selects a single one.
        val session = Session(tenant, api.apiHost, token, user, settings, null)
        prefs.edit()
            .putString(K_TENANT, tenant)
            .putString(K_HOST, api.apiHost)
            .putString(K_TOKEN, token)
            .putString(K_USER, user.toString())
            .putString(K_SETTINGS, settings.toString())
            .remove(K_SUBSIDIARY)
            .putString(K_LAST_TENANT, tenant)
            .putString(K_LAST_EMAIL, email)
            .apply()
        applyToClient(session)
        _session.value = session
    }

    /** Back to the subsidiary selection (web: "Cambiar sucursal"). */
    fun clearSubsidiary() {
        val s = _session.value ?: return
        prefs.edit().remove(K_SUBSIDIARY).apply()
        _session.value = s.copy(selectedSubsidiaryId = null)
    }

    /** Web: `setSelectedSubsidiary(subsidiary)`. */
    fun selectSubsidiary(id: String) {
        val s = _session.value ?: return
        prefs.edit().putString(K_SUBSIDIARY, id).apply()
        _session.value = s.copy(selectedSubsidiaryId = id)
    }

    /** Web: `userStore.logout()` — also on 401 ("Sesión expirada..."). */
    fun logout() {
        prefs.edit()
            .remove(K_TOKEN).remove(K_USER).remove(K_SETTINGS).remove(K_SUBSIDIARY)
            .apply()
        applyToClient(null)
        _session.value = null
    }

    private companion object {
        const val K_TOKEN = "token"
        const val K_TENANT = "tenant"
        const val K_HOST = "api_host"
        const val K_USER = "user"
        const val K_SETTINGS = "settings"
        const val K_SUBSIDIARY = "subsidiary_id"
        const val K_LAST_TENANT = "last_tenant"
        const val K_LAST_EMAIL = "last_email"
    }
}
