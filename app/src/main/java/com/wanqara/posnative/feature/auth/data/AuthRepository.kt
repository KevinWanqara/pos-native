package com.wanqara.posnative.feature.auth.data

import com.wanqara.posnative.core.network.ApiClient
import com.wanqara.posnative.core.network.ApiException
import com.wanqara.posnative.core.network.QueryParams
import com.wanqara.posnative.core.network.arr
import com.wanqara.posnative.core.network.obj
import com.wanqara.posnative.core.network.str
import com.wanqara.posnative.core.network.with
import com.wanqara.posnative.core.session.SessionStore
import com.wanqara.posnative.feature.auth.domain.LoginValidator
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Web: `modules/auth/composables/useAuth.ts` (`signIn` -> POST /general/login)
 * plus the success watcher in `loginForm.vue`.
 */
class AuthRepository(private val api: ApiClient, private val sessions: SessionStore) {

    /**
     * The printers app checks the RUC first (GET /tenants/verify-ruc). We do the
     * same when the tenant is a RUC so a typo gets a clear message instead of a
     * generic login error. Domains (non-numeric tenants) skip this check.
     */
    suspend fun verifyTenant(tenant: String) {
        if (!LoginValidator.isRuc(tenant)) return
        try {
            api.get("tenants/verify-ruc", QueryParams.of("ruc" to tenant))
        } catch (e: ApiException.Http) {
            if (e.code == 404 || e.code == 422) throw ApiException.Http(e.code, buildJsonObject {
                put("message", "No encontramos una empresa con ese RUC.")
            })
            // Any other answer (e.g. the endpoint is not enabled for this
            // host) should not block the login itself.
        }
    }

    /** Web: `signIn({ email, password })` + `loginStore` + `setLoginSettings`. */
    suspend fun login(tenant: String, email: String, password: String) {
        val normalizedTenant = LoginValidator.normalizeTenant(tenant)
        api.token = null
        api.tenant = normalizedTenant
        verifyTenant(normalizedTenant)

        val response = api.post("general/login", buildJsonObject {
            put("email", email)
            put("password", password)
        })
        val data = response.obj("data") ?: throw ApiException.Http(500, null)
        val token = data.str("token") ?: throw ApiException.Http(500, null)
        val user = data.obj("user") ?: JsonObject(emptyMap())
        val settings = data.obj("setting") ?: JsonObject(emptyMap())

        sessions.saveLogin(normalizedTenant, email, token, stripSubsidiaryImages(user), settings)
    }

    /** loginForm.vue blanks `subsidiaries[].image.base64` before storing the user. */
    private fun stripSubsidiaryImages(user: JsonObject): JsonObject {
        val subsidiaries = user.arr("subsidiaries") ?: return user
        val cleaned = JsonArray(subsidiaries.map { el ->
            val sub = el as? JsonObject ?: return@map el
            val image = sub.obj("image") ?: return@map sub
            sub.with("image" to image.with("base64" to JsonPrimitive("")))
        })
        return user.with("subsidiaries" to cleaned)
    }

    fun logout() = sessions.logout()
}
